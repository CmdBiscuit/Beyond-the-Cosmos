package com.beyondthecosmos.workbench;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Making parts at the Workbench. */
public final class Workbench {
    public static final double EXTRA_REACH = 4;

    public record Make(BlockPos bench, ResourceLocation recipe, boolean many) implements CustomPacketPayload {
        public static final Type<Make> TYPE = new Type<>(CelestialBodies.id("workbench_make"));
        public static final StreamCodec<ByteBuf, Make> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Make::bench,
                ResourceLocation.STREAM_CODEC, Make::recipe, ByteBufCodecs.BOOL, Make::many, Make::new);
        @Override public Type<Make> type() { return TYPE; }
    }

    public enum Result { MADE, TOO_FAR, NO_PART, NO_BLUEPRINT, SHORT }

    public static List<RecipeHolder<WorkbenchRecipe>> parts(RecipeManager recipes) {
        var parts = new ArrayList<>(recipes.getAllRecipesFor(WorkbenchContent.RECIPE_TYPE.get()));
        parts.sort(Comparator.<RecipeHolder<WorkbenchRecipe>>comparingInt(holder -> holder.value().tab().ordinal())
                .thenComparingInt(holder -> BuiltInRegistries.ITEM.getId(holder.value().result().getItem()))
                .thenComparing(holder -> holder.id().toString()));
        return parts;
    }

    public static boolean shown(Player player, WorkbenchRecipe recipe) {
        return !recipe.needsBlueprint() || has(player.getInventory(), recipe.blueprint().get());
    }

    public static boolean has(Inventory inventory, Item item) {
        for (ItemStack stack : usable(inventory)) if (stack.is(item)) return true;
        return false;
    }

    public static List<ItemStack> usable(Inventory inventory) {
        var stacks = new ArrayList<ItemStack>(inventory.items);
        stacks.addAll(inventory.offhand);
        return stacks;
    }

    public static int have(Inventory inventory, WorkbenchRecipe recipe, int index) {
        var stacks = copy(inventory);
        for (int i = 0; i < index; i++) take(stacks, recipe.ingredients().get(i).ingredient(), recipe.ingredients().get(i).count(), null);
        int have = 0;
        for (ItemStack stack : stacks) if (!stack.isEmpty() && recipe.ingredients().get(index).ingredient().test(stack)) have += stack.getCount();
        return have;
    }

    public static int times(Inventory inventory, WorkbenchRecipe recipe, int limit) {
        var stacks = copy(inventory);
        int times = 0;
        while (times < limit && takeAll(stacks, recipe, null)) times++;
        return times;
    }

    public static int stackOf(WorkbenchRecipe recipe) {
        return Math.max(1, recipe.result().getMaxStackSize() / Math.max(1, recipe.result().getCount()));
    }

    public static Result make(ServerPlayer player, BlockPos bench, ResourceLocation id, boolean many) {
        if (!player.level().getBlockState(bench).is(WorkbenchContent.WORKBENCH.get()) || !player.canInteractWithBlock(bench, EXTRA_REACH))
            return Result.TOO_FAR;
        var holder = player.server.getRecipeManager().byKey(id);
        if (holder.isEmpty() || !(holder.get().value() instanceof WorkbenchRecipe recipe)) return Result.NO_PART;
        if (!shown(player, recipe)) return Result.NO_BLUEPRINT;
        Inventory inventory = player.getInventory();
        int wanted = many ? stackOf(recipe) : 1, made = 0;
        var left = new ArrayList<ItemStack>();
        while (made < wanted && times(inventory, recipe, 1) == 1) {
            takeAll(usable(inventory), recipe, left);
            ItemStack part = recipe.result().copy();
            part.onCraftedBy(player.level(), player, part.getCount());
            player.awardStat(Stats.ITEM_CRAFTED.get(part.getItem()), part.getCount());
            inventory.placeItemBackInInventory(part);
            made++;
        }
        if (made == 0) return Result.SHORT;
        for (ItemStack stack : left) inventory.placeItemBackInInventory(stack);
        inventory.setChanged();
        player.level().playSound(null, bench, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8f, 0.9f + player.getRandom().nextFloat() * 0.2f);
        return Result.MADE;
    }

    private static List<ItemStack> copy(Inventory inventory) {
        var stacks = new ArrayList<ItemStack>();
        for (ItemStack stack : usable(inventory)) stacks.add(stack.copy());
        return stacks;
    }

    private static boolean takeAll(List<ItemStack> stacks, WorkbenchRecipe recipe, List<ItemStack> left) {
        for (var ingredient : recipe.ingredients()) if (!take(stacks, ingredient.ingredient(), ingredient.count(), left)) return false;
        return true;
    }

    private static boolean take(List<ItemStack> stacks, Ingredient ingredient, int count, List<ItemStack> left) {
        for (ItemStack stack : stacks) {
            if (count == 0) break;
            if (stack.isEmpty() || !ingredient.test(stack)) continue;
            int took = Math.min(count, stack.getCount());
            if (left != null && stack.hasCraftingRemainingItem()) {
                ItemStack remains = stack.getCraftingRemainingItem();
                if (!remains.isEmpty()) left.add(remains.copyWithCount(remains.getCount() * took));
            }
            stack.shrink(took);
            count -= took;
        }
        return count == 0;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToServer(Make.TYPE, Make.CODEC, (make, context) -> context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) return;
                Result result = make(player, make.bench(), make.recipe(), make.many());
                if (result != Result.MADE)
                    player.displayClientMessage(Component.translatable("message.beyondthecosmos.workbench_" + result.name().toLowerCase(Locale.ROOT)), true);
            }));
        }
        private Network() {}
    }

    private Workbench() {}
}
