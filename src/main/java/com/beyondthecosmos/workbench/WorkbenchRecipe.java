package com.beyondthecosmos.workbench;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import com.beyondthecosmos.Shelf;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

/** A part made at the Workbench. */
public final class WorkbenchRecipe implements Recipe<RecipeInput> {
    public enum Tab implements StringRepresentable {
        ENGINES, CONTROL, LANDING, STRUCTURE, SUIT, POWER, MATERIALS, BLUEPRINTS;
        public static final Codec<Tab> CODEC = StringRepresentable.fromEnum(Tab::values);
        public static final StreamCodec<ByteBuf, Tab> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Tab::ordinal);
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    private final Tab tab;
    private final List<SizedIngredient> ingredients;
    private final Optional<Item> blueprint;
    private final ItemStack result;
    @Nullable private final Boolean blueprintNeeded;

    public WorkbenchRecipe(Tab tab, List<SizedIngredient> ingredients, Optional<Item> blueprint, ItemStack result) {
        this(tab, ingredients, blueprint, result, null);
    }
    private WorkbenchRecipe(Tab tab, List<SizedIngredient> ingredients, Optional<Item> blueprint, ItemStack result, @Nullable Boolean blueprintNeeded) {
        this.tab = tab;
        this.ingredients = List.copyOf(ingredients);
        this.blueprint = blueprint;
        this.result = result;
        this.blueprintNeeded = blueprintNeeded;
    }

    public Tab tab() { return tab; }
    public List<SizedIngredient> ingredients() { return ingredients; }
    public Optional<Item> blueprint() { return blueprint; }
    public ItemStack result() { return result; }

    public boolean needsBlueprint() {
        if (blueprint.isEmpty()) return false;
        return blueprintNeeded != null ? blueprintNeeded : Shelf.blueprintsNeeded() || tab == Tab.BLUEPRINTS;
    }

    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return result.copy(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return true; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return result; }
    @Override public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> all = NonNullList.create();
        for (var ingredient : ingredients) all.add(ingredient.ingredient());
        return all;
    }
    @Override public boolean isSpecial() { return true; }
    @Override public boolean showNotification() { return false; }
    @Override public ItemStack getToastSymbol() { return new ItemStack(WorkbenchContent.WORKBENCH_ITEM.get()); }
    @Override public RecipeSerializer<?> getSerializer() { return WorkbenchContent.SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return WorkbenchContent.RECIPE_TYPE.get(); }

    public static final class Serializer implements RecipeSerializer<WorkbenchRecipe> {
        private static final MapCodec<WorkbenchRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Tab.CODEC.fieldOf("tab").forGetter(WorkbenchRecipe::tab),
                ExtraCodecs.nonEmptyList(SizedIngredient.FLAT_CODEC.listOf()).fieldOf("ingredients").forGetter(WorkbenchRecipe::ingredients),
                BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("blueprint").forGetter(WorkbenchRecipe::blueprint),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(WorkbenchRecipe::result))
                .apply(instance, WorkbenchRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<SizedIngredient>> INGREDIENTS = SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list());
        private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Item>> BLUEPRINT = ByteBufCodecs.optional(ByteBufCodecs.registry(Registries.ITEM));
        private static final StreamCodec<RegistryFriendlyByteBuf, WorkbenchRecipe> STREAM_CODEC = StreamCodec.of((buffer, recipe) -> {
            Tab.STREAM_CODEC.encode(buffer, recipe.tab);
            INGREDIENTS.encode(buffer, recipe.ingredients);
            BLUEPRINT.encode(buffer, recipe.blueprint);
            ItemStack.STREAM_CODEC.encode(buffer, recipe.result);
            buffer.writeBoolean(recipe.needsBlueprint());
        }, buffer -> {
            Tab tab = Tab.STREAM_CODEC.decode(buffer);
            List<SizedIngredient> ingredients = INGREDIENTS.decode(buffer);
            Optional<Item> blueprint = BLUEPRINT.decode(buffer);
            ItemStack result = ItemStack.STREAM_CODEC.decode(buffer);
            return new WorkbenchRecipe(tab, ingredients, blueprint, result, buffer.readBoolean());
        });
        @Override public MapCodec<WorkbenchRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, WorkbenchRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
