package com.beyondthecosmos.workbench;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Workbench: an engineer's steel bench two blocks long. */
public final class WorkbenchContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, BeyondTheCosmos.MOD_ID);

    public static final DeferredBlock<WorkbenchBlock> WORKBENCH = BLOCKS.register("workbench", () -> new WorkbenchBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .noOcclusion().pushReaction(PushReaction.DESTROY)));
    public static final DeferredItem<WorkbenchItem> WORKBENCH_ITEM = ITEMS.register("workbench",
            () -> new WorkbenchItem(WORKBENCH.get(), new Item.Properties()));
    public static final DeferredHolder<RecipeType<?>, RecipeType<WorkbenchRecipe>> RECIPE_TYPE = RECIPE_TYPES.register("workbench",
            () -> RecipeType.simple(CelestialBodies.id("workbench")));
    public static final DeferredHolder<RecipeSerializer<?>, WorkbenchRecipe.Serializer> SERIALIZER = RECIPE_SERIALIZERS.register("workbench",
            WorkbenchRecipe.Serializer::new);

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(WORKBENCH_ITEM.get());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        RECIPE_TYPES.register(bus);
        RECIPE_SERIALIZERS.register(bus);
    }
    private WorkbenchContent() {}
}
