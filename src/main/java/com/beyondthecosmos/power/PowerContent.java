package com.beyondthecosmos.power;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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

public final class PowerContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, BeyondTheCosmos.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY = COMPONENTS.register("energy",
            () -> DataComponentType.<Integer>builder().persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    private static BlockBehaviour.Properties metal(MapColor colour) {
        return BlockBehaviour.Properties.of().mapColor(colour).strength(2, 6).sound(SoundType.METAL).requiresCorrectToolForDrops();
    }
    public static final DeferredBlock<SolarPanelBlock> SOLAR_PANEL = BLOCKS.register("solar_panel",
            () -> new SolarPanelBlock(metal(MapColor.COLOR_BLUE).strength(1.5f, 4).noOcclusion()));
    public static final DeferredBlock<TrackingPanelBlock> TRACKING_SOLAR_PANEL = BLOCKS.register("tracking_solar_panel",
            () -> new TrackingPanelBlock(metal(MapColor.METAL).strength(2, 6).noOcclusion()));
    public static final DeferredBlock<CableBlock> POWER_CABLE = BLOCKS.register("power_cable",
            () -> new CableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.5f).sound(SoundType.WOOL).noOcclusion()));
    public static final DeferredBlock<SealedCableBlock> SEALED_POWER_CABLE = BLOCKS.register("sealed_power_cable",
            () -> new SealedCableBlock(metal(MapColor.COLOR_GRAY)));
    public static final DeferredBlock<BatteryBlock> BATTERY = BLOCKS.register("battery", () -> new BatteryBlock(metal(MapColor.SNOW)));
    public static final DeferredBlock<ElectrolyserBlock> ELECTROLYSER = BLOCKS.register("electrolyser",
            () -> new ElectrolyserBlock(metal(MapColor.COLOR_BLACK).lightLevel(state -> state.getValue(ElectrolyserBlock.LAMP) == ElectrolyserBlock.Lamp.RUN ? 3 : 0)));
    public static final DeferredBlock<FusionReactorBlock> FUSION_REACTOR = BLOCKS.register("fusion_reactor",
            () -> new FusionReactorBlock(metal(MapColor.COLOR_BLACK).strength(4, 12).lightLevel(state -> switch (state.getValue(FusionReactorBlock.LAMP)) {
                case RUN -> 10;
                case IDLE -> 6;
                default -> 0;
            })));

    public static final DeferredItem<BlockItem> SOLAR_PANEL_ITEM = ITEMS.registerSimpleBlockItem(SOLAR_PANEL);
    public static final DeferredItem<BlockItem> TRACKING_SOLAR_PANEL_ITEM = ITEMS.registerSimpleBlockItem(TRACKING_SOLAR_PANEL);
    public static final DeferredItem<BlockItem> POWER_CABLE_ITEM = ITEMS.registerSimpleBlockItem(POWER_CABLE);
    public static final DeferredItem<BlockItem> SEALED_POWER_CABLE_ITEM = ITEMS.registerSimpleBlockItem(SEALED_POWER_CABLE);
    public static final DeferredItem<BlockItem> BATTERY_ITEM = ITEMS.register("battery", () -> new BlockItem(BATTERY.get(), new Item.Properties().component(ENERGY, 0)));
    public static final DeferredItem<BlockItem> ELECTROLYSER_ITEM = ITEMS.registerSimpleBlockItem(ELECTROLYSER);
    public static final DeferredItem<BlockItem> FUSION_REACTOR_ITEM = ITEMS.registerSimpleBlockItem(FUSION_REACTOR);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarPanelBlockEntity>> SOLAR_PANEL_ENTITY = BLOCK_ENTITIES.register("solar_panel",
            () -> BlockEntityType.Builder.of(SolarPanelBlockEntity::new, SOLAR_PANEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TrackingPanelBlockEntity>> TRACKING_PANEL_ENTITY = BLOCK_ENTITIES.register("tracking_solar_panel",
            () -> BlockEntityType.Builder.of(TrackingPanelBlockEntity::new, TRACKING_SOLAR_PANEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableBlockEntity>> CABLE_ENTITY = BLOCK_ENTITIES.register("power_cable",
            () -> BlockEntityType.Builder.of(CableBlockEntity::new, POWER_CABLE.get(), SEALED_POWER_CABLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBlockEntity>> BATTERY_ENTITY = BLOCK_ENTITIES.register("battery",
            () -> BlockEntityType.Builder.of(BatteryBlockEntity::new, BATTERY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectrolyserBlockEntity>> ELECTROLYSER_ENTITY = BLOCK_ENTITIES.register("electrolyser",
            () -> BlockEntityType.Builder.of(ElectrolyserBlockEntity::new, ELECTROLYSER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FusionReactorBlockEntity>> FUSION_REACTOR_ENTITY = BLOCK_ENTITIES.register("fusion_reactor",
            () -> BlockEntityType.Builder.of(FusionReactorBlockEntity::new, FUSION_REACTOR.get()).build(null));

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(SOLAR_PANEL_ITEM.get());
        output.accept(TRACKING_SOLAR_PANEL_ITEM.get());
        output.accept(POWER_CABLE_ITEM.get());
        output.accept(SEALED_POWER_CABLE_ITEM.get());
        output.accept(BATTERY_ITEM.get());
        var full = new ItemStack(BATTERY_ITEM.get());
        full.set(ENERGY.get(), BatteryBlockEntity.CAPACITY);
        output.accept(full);
        output.accept(ELECTROLYSER_ITEM.get());
        output.accept(FUSION_REACTOR_ITEM.get());
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(PowerContent::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        for (var type : List.of(SOLAR_PANEL_ENTITY.get(), TRACKING_PANEL_ENTITY.get(), CABLE_ENTITY.get(), BATTERY_ENTITY.get()))
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (node, side) -> ((PowerNode) node).outside);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ELECTROLYSER_ENTITY.get(), (it, side) -> it.energy());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ELECTROLYSER_ENTITY.get(), (it, side) -> it.tank());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ELECTROLYSER_ENTITY.get(), (it, side) -> it.inlet());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, FUSION_REACTOR_ENTITY.get(), (it, side) -> it.energy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, FUSION_REACTOR_ENTITY.get(), (it, side) -> it.inlet());
    }
    private PowerContent() {}
}
