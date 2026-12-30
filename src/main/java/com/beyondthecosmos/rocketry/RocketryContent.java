package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.BlockHeat;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Rockets for crafts built with Create Aeronautics. */
public final class RocketryContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, BeyondTheCosmos.MOD_ID);

    public static final DeferredBlock<ThrusterBlock> BASIC_THRUSTER = BLOCKS.register("basic_thruster", () -> new ThrusterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3, 6).sound(SoundType.COPPER)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(ThrusterBlock.BURNING) ? 12 : 0),
            ThrusterBlock.BASIC_THRUST));
    public static final DeferredBlock<ControlPanelBlock> CONTROL_PANEL = BLOCKS.register("control_panel", () -> new ControlPanelBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(2.5f, 6).sound(SoundType.COPPER).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredBlock<RcsThrusterBlock> RCS_THRUSTER = BLOCKS.register("rcs_thruster", () -> new RcsThrusterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.COPPER).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredBlock<HeatShieldBlock> HEAT_SHIELD = BLOCKS.register("heat_shield", () -> new HeatShieldBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(3, 9).sound(SoundType.DEEPSLATE_TILES).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> HEAT_SHIELD_ITEM = ITEMS.registerSimpleBlockItem(HEAT_SHIELD);
    public static final DeferredBlock<ParachuteBlock> DROGUE_CHUTE = BLOCKS.register("drogue_chute", () -> new ParachuteBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(2, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            ParachuteBlock.Kind.DROGUE));
    public static final DeferredBlock<ParachuteBlock> MAIN_CHUTE = BLOCKS.register("main_chute", () -> new ParachuteBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(2, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            ParachuteBlock.Kind.MAIN));
    public static final DeferredItem<BlockItem> DROGUE_CHUTE_ITEM = ITEMS.registerSimpleBlockItem(DROGUE_CHUTE);
    public static final DeferredItem<BlockItem> MAIN_CHUTE_ITEM = ITEMS.registerSimpleBlockItem(MAIN_CHUTE);

    public static final DeferredBlock<ThrusterBlock> MEDIUM_THRUSTER = BLOCKS.register("medium_thruster", () -> new ThrusterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(4, 8).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(ThrusterBlock.BURNING) ? 13 : 0),
            ThrusterBlock.MEDIUM_THRUST, BlockHeat.ENGINE, 0.5f, 1.35f));
    public static final DeferredBlock<ThrusterBlock> HEAVY_THRUSTER = BLOCKS.register("heavy_thruster", () -> new ThrusterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(5, 10).sound(SoundType.NETHERITE_BLOCK)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(ThrusterBlock.BURNING) ? 14 : 0),
            ThrusterBlock.HEAVY_THRUST, ThrusterBlock.SUPERALLOY_HEAT, 1.0f, 1.7f));
    public static final DeferredBlock<ThrusterBlock> FUSION_TORCH = BLOCKS.register("fusion_torch", () -> new ThrusterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(5, 10).sound(SoundType.NETHERITE_BLOCK)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(ThrusterBlock.BURNING) ? 15 : 2),
            ThrusterBlock.FUSION_THRUST, ThrusterBlock.FUSION_HEAT, 0.875f, 1.45f));
    public static final DeferredBlock<SolidBoosterBlock> SOLID_ROCKET_BOOSTER = BLOCKS.register("solid_rocket_booster", () -> new SolidBoosterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(3, 6).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(ThrusterBlock.BURNING) ? 14 : 0)));
    public static final DeferredBlock<RcsThrusterBlock> TITANIUM_RCS = BLOCKS.register("titanium_rcs", () -> new RcsThrusterBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(3, 8).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            RcsThrusterBlockEntity.TITANIUM_NOZZLE_THRUST));
    public static final DeferredBlock<HeatShieldBlock> CARBON_HEAT_SHIELD = BLOCKS.register("carbon_heat_shield", () -> new CarbonHeatShieldBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(3, 12).sound(SoundType.DEEPSLATE_TILES).requiresCorrectToolForDrops()));
    public static final DeferredBlock<ParachuteBlock> SUPERSONIC_DROGUE_CHUTE = BLOCKS.register("supersonic_drogue_chute", () -> new ParachuteBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            ParachuteBlock.Kind.SUPERSONIC_DROGUE));
    public static final DeferredBlock<ParachuteBlock> LARGE_MAIN_CHUTE = BLOCKS.register("large_main_chute", () -> new ParachuteBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(2, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            ParachuteBlock.Kind.LARGE_MAIN));
    public static final DeferredBlock<LandingStrutBlock> SMALL_LANDING_STRUT = BLOCKS.register("small_landing_strut", () -> new LandingStrutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(2.5f, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            LandingStrutBlock.Size.SMALL));
    public static final DeferredBlock<LandingStrutBlock> LANDING_STRUT = BLOCKS.register("landing_strut", () -> new LandingStrutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            LandingStrutBlock.Size.MEDIUM));
    public static final DeferredBlock<LandingStrutBlock> LARGE_LANDING_STRUT = BLOCKS.register("large_landing_strut", () -> new LandingStrutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(4, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion(),
            LandingStrutBlock.Size.LARGE));
    public static final DeferredBlock<SideLandingStrutBlock> SMALL_SIDE_LANDING_STRUT = BLOCKS.register("small_side_landing_strut", () -> new SideLandingStrutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(2.5f, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            LandingStrutBlock.Size.SMALL));
    public static final DeferredBlock<SideLandingStrutBlock> MEDIUM_SIDE_LANDING_STRUT = BLOCKS.register("medium_side_landing_strut", () -> new SideLandingStrutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            LandingStrutBlock.Size.MEDIUM));
    public static final DeferredBlock<SideLandingStrutBlock> LARGE_SIDE_LANDING_STRUT = BLOCKS.register("large_side_landing_strut", () -> new SideLandingStrutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(4, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion(),
            LandingStrutBlock.Size.LARGE));
    public static final DeferredBlock<LandingAirbagsBlock> LANDING_AIRBAGS = BLOCKS.register("landing_airbags", () -> new LandingAirbagsBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.5f, 3).sound(SoundType.WOOL).noOcclusion()));
    public static final DeferredBlock<Block> PRESSURE_HULL = BLOCKS.registerSimpleBlock("pressure_hull",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(6, 30).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> AEROGEL_PANEL = BLOCKS.registerSimpleBlock("aerogel_panel",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.5f, 4).sound(SoundType.GLASS).noOcclusion()
                    .isViewBlocking((state, level, pos) -> false).isSuffocating((state, level, pos) -> false));
    public static final DeferredItem<BlockItem> MEDIUM_THRUSTER_ITEM = ITEMS.registerSimpleBlockItem(MEDIUM_THRUSTER);
    public static final DeferredItem<BlockItem> HEAVY_THRUSTER_ITEM = ITEMS.registerSimpleBlockItem(HEAVY_THRUSTER);
    public static final DeferredItem<BlockItem> FUSION_TORCH_ITEM = ITEMS.registerSimpleBlockItem(FUSION_TORCH);
    public static final DeferredItem<BlockItem> SOLID_ROCKET_BOOSTER_ITEM = ITEMS.registerSimpleBlockItem(SOLID_ROCKET_BOOSTER);
    public static final DeferredItem<BlockItem> TITANIUM_RCS_ITEM = ITEMS.registerSimpleBlockItem(TITANIUM_RCS);
    public static final DeferredItem<BlockItem> CARBON_HEAT_SHIELD_ITEM = ITEMS.registerSimpleBlockItem(CARBON_HEAT_SHIELD);
    public static final DeferredItem<BlockItem> SUPERSONIC_DROGUE_CHUTE_ITEM = ITEMS.registerSimpleBlockItem(SUPERSONIC_DROGUE_CHUTE);
    public static final DeferredItem<BlockItem> LARGE_MAIN_CHUTE_ITEM = ITEMS.registerSimpleBlockItem(LARGE_MAIN_CHUTE);
    public static final DeferredItem<BlockItem> SMALL_LANDING_STRUT_ITEM = ITEMS.registerSimpleBlockItem(SMALL_LANDING_STRUT);
    public static final DeferredItem<BlockItem> LANDING_STRUT_ITEM = ITEMS.registerSimpleBlockItem(LANDING_STRUT);
    public static final DeferredItem<BlockItem> LARGE_LANDING_STRUT_ITEM = ITEMS.registerSimpleBlockItem(LARGE_LANDING_STRUT);
    public static final DeferredItem<BlockItem> SMALL_SIDE_LANDING_STRUT_ITEM = ITEMS.registerSimpleBlockItem(SMALL_SIDE_LANDING_STRUT);
    public static final DeferredItem<BlockItem> MEDIUM_SIDE_LANDING_STRUT_ITEM = ITEMS.registerSimpleBlockItem(MEDIUM_SIDE_LANDING_STRUT);
    public static final DeferredItem<BlockItem> LARGE_SIDE_LANDING_STRUT_ITEM = ITEMS.registerSimpleBlockItem(LARGE_SIDE_LANDING_STRUT);
    public static final DeferredItem<BlockItem> LANDING_AIRBAGS_ITEM = ITEMS.registerSimpleBlockItem(LANDING_AIRBAGS);
    public static final DeferredItem<BlockItem> PRESSURE_HULL_ITEM = ITEMS.registerSimpleBlockItem(PRESSURE_HULL);
    public static final DeferredItem<BlockItem> AEROGEL_PANEL_ITEM = ITEMS.registerSimpleBlockItem(AEROGEL_PANEL);
    public static final DeferredItem<BlockItem> BASIC_THRUSTER_ITEM = ITEMS.registerSimpleBlockItem(BASIC_THRUSTER);
    public static final DeferredItem<BlockItem> CONTROL_PANEL_ITEM = ITEMS.registerSimpleBlockItem(CONTROL_PANEL);
    public static final DeferredItem<BlockItem> RCS_THRUSTER_ITEM = ITEMS.registerSimpleBlockItem(RCS_THRUSTER);
    public static final DeferredItem<ThrusterLinkerItem> THRUSTER_LINKER = ITEMS.register("thruster_linker",
            () -> new ThrusterLinkerItem(new Item.Properties().stacksTo(1)));

    public static final DeferredBlock<DecouplerBlock> STACK_DECOUPLER = BLOCKS.register("stack_decoupler", () -> new DecouplerBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops(),
            DecouplerBlock.Kind.STACK));
    public static final DeferredBlock<DecouplerBlock> RADIAL_DECOUPLER = BLOCKS.register("radial_decoupler", () -> new DecouplerBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 6).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
            DecouplerBlock.Kind.RADIAL));
    public static final DeferredItem<BlockItem> STACK_DECOUPLER_ITEM = ITEMS.registerSimpleBlockItem(STACK_DECOUPLER);
    public static final DeferredItem<BlockItem> RADIAL_DECOUPLER_ITEM = ITEMS.registerSimpleBlockItem(RADIAL_DECOUPLER);
    public static final DeferredBlock<DockingPortBlock> DOCKING_PORT = BLOCKS.register("docking_port", () -> new DockingPortBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(DockingPortBlock.DOCKED) ? 4 : 0)));
    public static final DeferredItem<BlockItem> DOCKING_PORT_ITEM = ITEMS.registerSimpleBlockItem(DOCKING_PORT);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ThrusterBlockEntity>> THRUSTER_ENTITY = BLOCK_ENTITIES.register("thruster",
            () -> BlockEntityType.Builder.of(ThrusterBlockEntity::create, BASIC_THRUSTER.get(), MEDIUM_THRUSTER.get(), HEAVY_THRUSTER.get(),
                    FUSION_TORCH.get(), SOLID_ROCKET_BOOSTER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControlPanelBlockEntity>> CONTROL_PANEL_ENTITY = BLOCK_ENTITIES.register("control_panel",
            () -> BlockEntityType.Builder.of(ControlPanelBlockEntity::new, CONTROL_PANEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RcsThrusterBlockEntity>> RCS_ENTITY = BLOCK_ENTITIES.register("rcs_thruster",
            () -> BlockEntityType.Builder.of(RcsThrusterBlockEntity::create, RCS_THRUSTER.get(), TITANIUM_RCS.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ParachuteBlockEntity>> PARACHUTE_ENTITY = BLOCK_ENTITIES.register("parachute",
            () -> BlockEntityType.Builder.of(ParachuteBlockEntity::new, DROGUE_CHUTE.get(), MAIN_CHUTE.get(), SUPERSONIC_DROGUE_CHUTE.get(),
                    LARGE_MAIN_CHUTE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DecouplerBlockEntity>> DECOUPLER_ENTITY = BLOCK_ENTITIES.register("decoupler",
            () -> BlockEntityType.Builder.of(DecouplerBlockEntity::new, STACK_DECOUPLER.get(), RADIAL_DECOUPLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DockingPortBlockEntity>> DOCKING_PORT_ENTITY = BLOCK_ENTITIES.register("docking_port",
            () -> BlockEntityType.Builder.of(DockingPortBlockEntity::create, DOCKING_PORT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LandingStrutBlockEntity>> LANDING_STRUT_ENTITY = BLOCK_ENTITIES.register("landing_strut",
            () -> BlockEntityType.Builder.of(LandingStrutBlockEntity::new, SMALL_LANDING_STRUT.get(), LANDING_STRUT.get(), LARGE_LANDING_STRUT.get(),
                    SMALL_SIDE_LANDING_STRUT.get(), MEDIUM_SIDE_LANDING_STRUT.get(), LARGE_SIDE_LANDING_STRUT.get()).build(null));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> LINKED_PANEL = COMPONENTS.register("linked_panel",
            () -> DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build());

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(BASIC_THRUSTER_ITEM.get());
        output.accept(RCS_THRUSTER_ITEM.get());
        output.accept(CONTROL_PANEL_ITEM.get());
        output.accept(THRUSTER_LINKER.get());
        output.accept(HEAT_SHIELD_ITEM.get());
        output.accept(DROGUE_CHUTE_ITEM.get());
        output.accept(MAIN_CHUTE_ITEM.get());
        output.accept(STACK_DECOUPLER_ITEM.get());
        output.accept(RADIAL_DECOUPLER_ITEM.get());
        output.accept(DOCKING_PORT_ITEM.get());
        for (var item : List.of(MEDIUM_THRUSTER_ITEM, HEAVY_THRUSTER_ITEM, FUSION_TORCH_ITEM, SOLID_ROCKET_BOOSTER_ITEM, TITANIUM_RCS_ITEM,
                CARBON_HEAT_SHIELD_ITEM, SUPERSONIC_DROGUE_CHUTE_ITEM, LARGE_MAIN_CHUTE_ITEM, SMALL_LANDING_STRUT_ITEM, LANDING_STRUT_ITEM, LARGE_LANDING_STRUT_ITEM,
                SMALL_SIDE_LANDING_STRUT_ITEM, MEDIUM_SIDE_LANDING_STRUT_ITEM, LARGE_SIDE_LANDING_STRUT_ITEM, LANDING_AIRBAGS_ITEM, PRESSURE_HULL_ITEM, AEROGEL_PANEL_ITEM))
            output.accept(item.get());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        COMPONENTS.register(bus);
    }
    private RocketryContent() {}
}
