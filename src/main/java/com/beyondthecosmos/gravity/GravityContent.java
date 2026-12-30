package com.beyondthecosmos.gravity;

import com.beyondthecosmos.BeyondTheCosmos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Ship gravity: the Gravity Generator. */
public final class GravityContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BeyondTheCosmos.MOD_ID);

    public static final DeferredBlock<GravityGeneratorBlock> GRAVITY_GENERATOR = BLOCKS.register("gravity_generator", () -> new GravityGeneratorBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(GravityGeneratorBlock.LIT) ? 6 : 0)));
    public static final DeferredItem<BlockItem> GRAVITY_GENERATOR_ITEM = ITEMS.registerSimpleBlockItem(GRAVITY_GENERATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GravityGeneratorBlockEntity>> GRAVITY_GENERATOR_ENTITY = BLOCK_ENTITIES.register("gravity_generator",
            () -> BlockEntityType.Builder.of(GravityGeneratorBlockEntity::new, GRAVITY_GENERATOR.get()).build(null));

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(GRAVITY_GENERATOR_ITEM.get());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(GravityContent::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, GRAVITY_GENERATOR_ENTITY.get(), (it, side) -> it.energy());
    }
    private GravityContent() {}
}
