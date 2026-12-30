package com.beyondthecosmos.ores;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.suit.SuitContent;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every world's own ore, what it is made into, and the things found and used with them. */
public final class OresContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, BeyondTheCosmos.MOD_ID);

    private static BlockBehaviour.Properties ore(MapColor color, float hardness, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(hardness, 3).sound(sound).requiresCorrectToolForDrops();
    }

    public static final DeferredBlock<Block> ILMENITE_ORE = BLOCKS.register("ilmenite_ore",
            () -> new DropExperienceBlock(ConstantInt.of(0), ore(MapColor.COLOR_BLACK, 3.5f, SoundType.BASALT)));
    public static final DeferredBlock<Block> PERCHLORATE_CRUST = BLOCKS.register("perchlorate_crust",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.TERRACOTTA_WHITE, 2f, SoundType.CALCITE)));
    public static final DeferredBlock<Block> METAL_FROST = BLOCKS.register("metal_frost",
            () -> new DropExperienceBlock(ConstantInt.of(0), ore(MapColor.METAL, 3f, SoundType.METAL)));
    public static final DeferredBlock<Block> GRAPHITE_ORE = BLOCKS.register("graphite_ore",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.COLOR_GRAY, 3f, SoundType.DEEPSLATE)));
    public static final DeferredBlock<Block> IRIDIUM_ORE = BLOCKS.register("iridium_ore",
            () -> new DropExperienceBlock(ConstantInt.of(0), ore(MapColor.RAW_IRON, 5f, SoundType.METAL)));
    public static final DeferredBlock<Block> METEORIC_IRON = BLOCKS.register("meteoric_iron",
            () -> new DropExperienceBlock(ConstantInt.of(0), ore(MapColor.COLOR_BROWN, 5f, SoundType.NETHERITE_BLOCK)));
    public static final DeferredBlock<Block> AMMONIA_ICE = BLOCKS.register("ammonia_ice",
            () -> new DropExperienceBlock(UniformInt.of(0, 1), BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(1.2f, 1)
                    .sound(SoundType.GLASS).friction(0.9f).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> SULPHUR_CRYSTALS = BLOCKS.register("sulphur_crystals",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.COLOR_YELLOW, 1.5f, SoundType.AMETHYST)));
    public static final DeferredBlock<Block> HELIUM3_FROST = BLOCKS.register("helium3_frost",
            () -> new DropExperienceBlock(UniformInt.of(1, 3), BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2f, 2)
                    .sound(SoundType.GLASS).lightLevel(state -> 5).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> OXYGEN_FROST = BLOCKS.register("oxygen_frost",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.COLOR_LIGHT_BLUE, 1.5f, SoundType.GLASS)));
    public static final DeferredBlock<Block> SILICA_FROST = BLOCKS.register("silica_frost",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.QUARTZ, 1.5f, SoundType.GLASS)));
    public static final DeferredBlock<Block> THOLIN_CRUST = BLOCKS.register("tholin_crust",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.TERRACOTTA_BROWN, 1.2f, SoundType.MUD_BRICKS)));
    public static final DeferredBlock<Block> FORSTERITE_ORE = BLOCKS.register("forsterite_ore",
            () -> new DropExperienceBlock(ConstantInt.of(0), ore(MapColor.COLOR_GREEN, 3.5f, SoundType.BASALT)));
    public static final DeferredBlock<Block> SALT_CRUST = BLOCKS.register("salt_crust",
            () -> new DropExperienceBlock(UniformInt.of(0, 1), ore(MapColor.TERRACOTTA_WHITE, 1.5f, SoundType.CALCITE)));
    public static final DeferredBlock<Block> MAGNETITE_ORE = BLOCKS.register("magnetite_ore",
            () -> new DropExperienceBlock(ConstantInt.of(0), ore(MapColor.COLOR_BLACK, 3.5f, SoundType.DEEPSLATE)));
    public static final DeferredBlock<Block> DEUTERIUM_ICE = BLOCKS.register("deuterium_ice",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.COLOR_LIGHT_BLUE, 1.5f, SoundType.GLASS)));
    public static final DeferredBlock<Block> HYDROCARBON_CRUST = BLOCKS.register("hydrocarbon_crust",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), ore(MapColor.TERRACOTTA_YELLOW, 1.2f, SoundType.MUD_BRICKS)));

    public static final DeferredItem<BlockItem> ILMENITE_ORE_ITEM = ITEMS.registerSimpleBlockItem(ILMENITE_ORE);
    public static final DeferredItem<BlockItem> PERCHLORATE_CRUST_ITEM = ITEMS.registerSimpleBlockItem(PERCHLORATE_CRUST);
    public static final DeferredItem<BlockItem> METAL_FROST_ITEM = ITEMS.registerSimpleBlockItem(METAL_FROST);
    public static final DeferredItem<BlockItem> GRAPHITE_ORE_ITEM = ITEMS.registerSimpleBlockItem(GRAPHITE_ORE);
    public static final DeferredItem<BlockItem> IRIDIUM_ORE_ITEM = ITEMS.registerSimpleBlockItem(IRIDIUM_ORE);
    public static final DeferredItem<BlockItem> METEORIC_IRON_ITEM = ITEMS.registerSimpleBlockItem(METEORIC_IRON);
    public static final DeferredItem<BlockItem> AMMONIA_ICE_ITEM = ITEMS.registerSimpleBlockItem(AMMONIA_ICE);
    public static final DeferredItem<BlockItem> SULPHUR_CRYSTALS_ITEM = ITEMS.registerSimpleBlockItem(SULPHUR_CRYSTALS);
    public static final DeferredItem<BlockItem> HELIUM3_FROST_ITEM = ITEMS.registerSimpleBlockItem(HELIUM3_FROST);
    public static final DeferredItem<BlockItem> OXYGEN_FROST_ITEM = ITEMS.registerSimpleBlockItem(OXYGEN_FROST);
    public static final DeferredItem<BlockItem> SILICA_FROST_ITEM = ITEMS.registerSimpleBlockItem(SILICA_FROST);
    public static final DeferredItem<BlockItem> THOLIN_CRUST_ITEM = ITEMS.registerSimpleBlockItem(THOLIN_CRUST);
    public static final DeferredItem<BlockItem> FORSTERITE_ORE_ITEM = ITEMS.registerSimpleBlockItem(FORSTERITE_ORE);
    public static final DeferredItem<BlockItem> SALT_CRUST_ITEM = ITEMS.registerSimpleBlockItem(SALT_CRUST);
    public static final DeferredItem<BlockItem> MAGNETITE_ORE_ITEM = ITEMS.registerSimpleBlockItem(MAGNETITE_ORE);
    public static final DeferredItem<BlockItem> DEUTERIUM_ICE_ITEM = ITEMS.registerSimpleBlockItem(DEUTERIUM_ICE);
    public static final DeferredItem<BlockItem> HYDROCARBON_CRUST_ITEM = ITEMS.registerSimpleBlockItem(HYDROCARBON_CRUST);

    public static final DeferredItem<Item> RAW_ILMENITE = ITEMS.registerSimpleItem("raw_ilmenite");
    public static final DeferredItem<Item> TITANIUM_INGOT = ITEMS.registerSimpleItem("titanium_ingot");
    public static final DeferredItem<Item> PERCHLORATE = ITEMS.registerSimpleItem("perchlorate");
    public static final DeferredItem<Item> RAW_GALENA = ITEMS.registerSimpleItem("raw_galena");
    public static final DeferredItem<Item> LEAD_INGOT = ITEMS.registerSimpleItem("lead_ingot");
    public static final DeferredItem<Item> GRAPHITE = ITEMS.registerSimpleItem("graphite");
    public static final DeferredItem<Item> CARBON_FIBRE = ITEMS.registerSimpleItem("carbon_fibre");
    public static final DeferredItem<Item> RAW_IRIDIUM = ITEMS.registerSimpleItem("raw_iridium");
    public static final DeferredItem<Item> IRIDIUM_INGOT = ITEMS.registerSimpleItem("iridium_ingot");
    public static final DeferredItem<Item> SUPERALLOY_INGOT = ITEMS.registerSimpleItem("superalloy_ingot");
    public static final DeferredItem<Item> AMMONIA_CRYSTAL = ITEMS.registerSimpleItem("ammonia_crystal");
    public static final DeferredItem<Item> SULPHUR = ITEMS.registerSimpleItem("sulphur");
    public static final DeferredItem<Item> HELIUM3 = ITEMS.registerSimpleItem("helium3");
    public static final DeferredItem<Item> FROZEN_OXYGEN = ITEMS.registerSimpleItem("frozen_oxygen");
    public static final DeferredItem<Item> SILICA = ITEMS.registerSimpleItem("silica");
    public static final DeferredItem<Item> AEROGEL = ITEMS.registerSimpleItem("aerogel");
    public static final DeferredItem<Item> THOLIN = ITEMS.registerSimpleItem("tholin");
    public static final DeferredItem<Item> RAW_FORSTERITE = ITEMS.registerSimpleItem("raw_forsterite");
    public static final DeferredItem<Item> FORSTERITE_CERAMIC = ITEMS.registerSimpleItem("forsterite_ceramic");
    public static final DeferredItem<Item> EPSOMITE = ITEMS.registerSimpleItem("epsomite");
    public static final DeferredItem<Item> MAGNESIUM_INGOT = ITEMS.registerSimpleItem("magnesium_ingot");
    public static final DeferredItem<Item> RAW_MAGNETITE = ITEMS.registerSimpleItem("raw_magnetite");
    public static final DeferredItem<Item> MAGNETIC_IRON_INGOT = ITEMS.registerSimpleItem("magnetic_iron_ingot");
    public static final DeferredItem<Item> HEAVY_ICE = ITEMS.registerSimpleItem("heavy_ice");
    public static final DeferredItem<Item> DEUTERIUM = ITEMS.registerSimpleItem("deuterium");
    public static final DeferredItem<Item> HYDROCARBON_WAX = ITEMS.registerSimpleItem("hydrocarbon_wax");
    public static final DeferredItem<Item> PLASTIC_SHEET = ITEMS.registerSimpleItem("plastic_sheet");

    public static final DeferredItem<SurveyScannerItem> SURVEY_SCANNER = ITEMS.register("survey_scanner",
            () -> new SurveyScannerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<OxygenCandleItem> OXYGEN_CANDLE = ITEMS.register("oxygen_candle",
            () -> new OxygenCandleItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<TankUpgradeItem> TITANIUM_TANKS = ITEMS.register("titanium_tanks",
            () -> new TankUpgradeItem(new Item.Properties().stacksTo(1), 1));
    public static final DeferredItem<TankUpgradeItem> CRYOGENIC_TANKS = ITEMS.register("cryogenic_tanks",
            () -> new TankUpgradeItem(new Item.Properties().stacksTo(1), 2));
    public static final DeferredItem<TholinResinItem> THOLIN_RESIN = ITEMS.register("tholin_resin",
            () -> new TholinResinItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SuitUpgradeItem> HEAT_LINER = ITEMS.register("heat_liner",
            () -> new SuitUpgradeItem(new Item.Properties().stacksTo(1), SuitUpgradeItem.Kind.HEAT_LINER));
    public static final DeferredItem<ElectrolysisKitItem> ELECTROLYSIS_KIT = ITEMS.register("electrolysis_kit",
            () -> new ElectrolysisKitItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<SuitUpgradeItem> FUSION_PACK = ITEMS.register("fusion_pack",
            () -> new SuitUpgradeItem(new Item.Properties().stacksTo(1), SuitUpgradeItem.Kind.FUSION_PACK));

    public static final DeferredItem<BlueprintItem> BLUEPRINT_MEDIUM_THRUSTER = blueprint("medium_thruster", () -> RocketryContent.MEDIUM_THRUSTER_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_SOLID_ROCKET_BOOSTER = blueprint("solid_rocket_booster", () -> RocketryContent.SOLID_ROCKET_BOOSTER_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_PRESSURE_HULL = blueprint("pressure_hull", () -> RocketryContent.PRESSURE_HULL_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_CARBON_HEAT_SHIELD = blueprint("carbon_heat_shield", () -> RocketryContent.CARBON_HEAT_SHIELD_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_HEAVY_THRUSTER = blueprint("heavy_thruster", () -> RocketryContent.HEAVY_THRUSTER_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_FUSION_TORCH = blueprint("fusion_torch", () -> RocketryContent.FUSION_TORCH_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_HEAT_LINER = blueprint("heat_liner", () -> HEAT_LINER.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_ELECTROLYSIS_KIT = blueprint("electrolysis_kit", () -> ELECTROLYSIS_KIT.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_MAGNETIC_BOOTS = blueprint("magnetic_boots", () -> SuitContent.MAGNETIC_BOOTS.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_FUSION_PACK = blueprint("fusion_pack", () -> FUSION_PACK.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_LANDING_AIRBAGS = blueprint("landing_airbags", () -> RocketryContent.LANDING_AIRBAGS_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_TRACKING_SOLAR_PANEL = blueprint("tracking_solar_panel", () -> PowerContent.TRACKING_SOLAR_PANEL_ITEM.get());
    public static final DeferredItem<BlueprintItem> BLUEPRINT_FUSION_REACTOR = blueprint("fusion_reactor", () -> PowerContent.FUSION_REACTOR_ITEM.get());
    private static DeferredItem<BlueprintItem> blueprint(String part, Supplier<? extends ItemLike> made) {
        return ITEMS.register("blueprint_" + part, () -> new BlueprintItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON), made));
    }

    public static final DeferredHolder<Feature<?>, OreVeins> ORE_VEINS = FEATURES.register("ore_veins", () -> new OreVeins(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<StructureType<?>, StructureType<LostMission>> LOST_MISSION = STRUCTURE_TYPES.register("lost_mission", () -> () -> LostMission.CODEC);
    public static final DeferredHolder<StructureType<?>, StructureType<FloatingCluster>> FLOATING_CLUSTER = STRUCTURE_TYPES.register("floating_cluster", () -> () -> FloatingCluster.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> MISSION_PIECE = PIECES.register("mission", () -> (StructurePieceType) (context, tag) -> new MissionPiece(tag));
    public static final DeferredHolder<StructurePieceType, StructurePieceType> CLUSTER_PIECE = PIECES.register("cluster", () -> (StructurePieceType) (context, tag) -> new FloatingCluster.Piece(tag));

    public static void addToTab(CreativeModeTab.Output output) {
        for (var item : List.of(ILMENITE_ORE_ITEM, PERCHLORATE_CRUST_ITEM, METAL_FROST_ITEM, GRAPHITE_ORE_ITEM, IRIDIUM_ORE_ITEM, METEORIC_IRON_ITEM,
                AMMONIA_ICE_ITEM, SULPHUR_CRYSTALS_ITEM, HELIUM3_FROST_ITEM, OXYGEN_FROST_ITEM, SILICA_FROST_ITEM, THOLIN_CRUST_ITEM,
                FORSTERITE_ORE_ITEM, SALT_CRUST_ITEM, MAGNETITE_ORE_ITEM, DEUTERIUM_ICE_ITEM, HYDROCARBON_CRUST_ITEM))
            output.accept(item.get());
        for (var item : List.of(RAW_ILMENITE, TITANIUM_INGOT, PERCHLORATE, RAW_GALENA, LEAD_INGOT, GRAPHITE, CARBON_FIBRE, RAW_IRIDIUM, IRIDIUM_INGOT,
                SUPERALLOY_INGOT, AMMONIA_CRYSTAL, SULPHUR, HELIUM3, FROZEN_OXYGEN, SILICA, AEROGEL, THOLIN,
                RAW_FORSTERITE, FORSTERITE_CERAMIC, EPSOMITE, MAGNESIUM_INGOT, RAW_MAGNETITE, MAGNETIC_IRON_INGOT, HEAVY_ICE, DEUTERIUM, HYDROCARBON_WAX, PLASTIC_SHEET))
            output.accept(item.get());
        output.accept(SURVEY_SCANNER.get());
        output.accept(OXYGEN_CANDLE.get());
        output.accept(TITANIUM_TANKS.get());
        output.accept(CRYOGENIC_TANKS.get());
        output.accept(THOLIN_RESIN.get());
        output.accept(HEAT_LINER.get());
        output.accept(ELECTROLYSIS_KIT.get());
        output.accept(FUSION_PACK.get());
        for (var item : List.of(BLUEPRINT_MEDIUM_THRUSTER, BLUEPRINT_SOLID_ROCKET_BOOSTER, BLUEPRINT_PRESSURE_HULL, BLUEPRINT_CARBON_HEAT_SHIELD,
                BLUEPRINT_HEAVY_THRUSTER, BLUEPRINT_FUSION_TORCH, BLUEPRINT_HEAT_LINER, BLUEPRINT_ELECTROLYSIS_KIT, BLUEPRINT_MAGNETIC_BOOTS,
                BLUEPRINT_FUSION_PACK, BLUEPRINT_LANDING_AIRBAGS, BLUEPRINT_TRACKING_SOLAR_PANEL, BLUEPRINT_FUSION_REACTOR))
            output.accept(item.get());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        FEATURES.register(bus);
        STRUCTURE_TYPES.register(bus);
        PIECES.register(bus);
        BlueprintsNeeded.register(bus);
    }
    private OresContent() {}
}
