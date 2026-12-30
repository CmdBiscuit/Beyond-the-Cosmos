package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.Shelf;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.gravity.GravityContent;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rooms.RoomsContent;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.suit.SuitContent;
import com.beyondthecosmos.workbench.WorkbenchContent;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CosmosContent {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTIONS =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, BeyondTheCosmos.MOD_ID);
    public static final DeferredBlock<Block> MOON_STONE = BLOCKS.registerSimpleBlock("moon_stone",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(1.5f, 6).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> MOON_REGOLITH = BLOCKS.registerSimpleBlock("moon_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> MARE_REGOLITH = BLOCKS.registerSimpleBlock("mare_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> MARE_BASALT = BLOCKS.registerSimpleBlock("mare_basalt",
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(1.5f, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> BRIGHT_MOON_REGOLITH = BLOCKS.registerSimpleBlock("bright_moon_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.CLAY).strength(0.5f).sound(SoundType.SAND));
    public static final DeferredItem<BlockItem> MOON_STONE_ITEM = ITEMS.registerSimpleBlockItem(MOON_STONE);
    public static final DeferredItem<BlockItem> MOON_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(MOON_REGOLITH);
    public static final DeferredItem<BlockItem> MARE_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(MARE_REGOLITH);
    public static final DeferredItem<BlockItem> MARE_BASALT_ITEM = ITEMS.registerSimpleBlockItem(MARE_BASALT);
    public static final DeferredItem<BlockItem> BRIGHT_MOON_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(BRIGHT_MOON_REGOLITH);

    public static final DeferredBlock<Block> MARTIAN_STONE = BLOCKS.registerSimpleBlock("martian_stone",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).strength(1.5f, 6).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> MARTIAN_SAND = BLOCKS.registerSimpleBlock("martian_sand",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredItem<BlockItem> MARTIAN_STONE_ITEM = ITEMS.registerSimpleBlockItem(MARTIAN_STONE);
    public static final DeferredItem<BlockItem> MARTIAN_SAND_ITEM = ITEMS.registerSimpleBlockItem(MARTIAN_SAND);

    public static final DeferredBlock<Block> VENUSIAN_BASALT = BLOCKS.registerSimpleBlock("venusian_basalt",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).strength(1.5f, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> VENUSIAN_REGOLITH = BLOCKS.registerSimpleBlock("venusian_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.6f).sound(SoundType.GRAVEL));
    public static final DeferredBlock<Block> VENUSIAN_TESSERA = BLOCKS.registerSimpleBlock("venusian_tessera",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_LIGHT_GRAY).strength(2f, 6).sound(SoundType.TUFF).requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> VENUSIAN_BASALT_ITEM = ITEMS.registerSimpleBlockItem(VENUSIAN_BASALT);
    public static final DeferredItem<BlockItem> VENUSIAN_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(VENUSIAN_REGOLITH);
    public static final DeferredItem<BlockItem> VENUSIAN_TESSERA_ITEM = ITEMS.registerSimpleBlockItem(VENUSIAN_TESSERA);

    public static final DeferredBlock<Block> MERCURIAN_REGOLITH = BLOCKS.registerSimpleBlock("mercurian_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_LIGHT_GRAY).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> MERCURIAN_ROCK = BLOCKS.registerSimpleBlock("mercurian_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(1.5f, 6).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> BRIGHT_MERCURIAN_REGOLITH = BLOCKS.registerSimpleBlock("bright_mercurian_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.CLAY).strength(0.5f).sound(SoundType.SAND));
    public static final DeferredItem<BlockItem> MERCURIAN_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(MERCURIAN_REGOLITH);
    public static final DeferredItem<BlockItem> MERCURIAN_ROCK_ITEM = ITEMS.registerSimpleBlockItem(MERCURIAN_ROCK);
    public static final DeferredItem<BlockItem> BRIGHT_MERCURIAN_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(BRIGHT_MERCURIAN_REGOLITH);

    public static final DeferredBlock<Block> ICE_REGOLITH = BLOCKS.registerSimpleBlock("ice_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> DUSKY_ICE_REGOLITH = BLOCKS.registerSimpleBlock("dusky_ice_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> HARD_ICE = BLOCKS.registerSimpleBlock("hard_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(1.5f, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> BRIGHT_ICE = BLOCKS.registerSimpleBlock("bright_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(1.5f, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> CASSINI_DUST = BLOCKS.registerSimpleBlock("cassini_dust",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BLACK).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredItem<BlockItem> ICE_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(ICE_REGOLITH);
    public static final DeferredItem<BlockItem> DUSKY_ICE_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(DUSKY_ICE_REGOLITH);
    public static final DeferredItem<BlockItem> HARD_ICE_ITEM = ITEMS.registerSimpleBlockItem(HARD_ICE);
    public static final DeferredItem<BlockItem> BRIGHT_ICE_ITEM = ITEMS.registerSimpleBlockItem(BRIGHT_ICE);
    public static final DeferredItem<BlockItem> CASSINI_DUST_ITEM = ITEMS.registerSimpleBlockItem(CASSINI_DUST);

    public static final DeferredBlock<Block> SULPHUR_REGOLITH = BLOCKS.registerSimpleBlock("sulphur_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> RED_SULPHUR = BLOCKS.registerSimpleBlock("red_sulphur",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> SULPHUR_FROST = BLOCKS.registerSimpleBlock("sulphur_frost",
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.5f).sound(SoundType.SNOW));
    public static final DeferredBlock<Block> IONIAN_BASALT = BLOCKS.registerSimpleBlock("ionian_basalt",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5f, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> IONIAN_ROCK = BLOCKS.registerSimpleBlock("ionian_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_YELLOW).strength(1.5f, 6).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> STAINED_ICE = BLOCKS.registerSimpleBlock("stained_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(1.5f, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> SEAFLOOR_ROCK = BLOCKS.registerSimpleBlock("seafloor_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(2f, 6).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> DARK_REGOLITH = BLOCKS.registerSimpleBlock("dark_regolith",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> GROOVED_ICE = BLOCKS.registerSimpleBlock("grooved_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.5f, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> CALLISTAN_DUST = BLOCKS.registerSimpleBlock("callistan_dust",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BLACK).strength(0.6f).sound(SoundType.SAND));
    public static final DeferredBlock<Block> DIRTY_ICE = BLOCKS.registerSimpleBlock("dirty_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).strength(1.5f, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> SULPHUR_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(SULPHUR_REGOLITH);
    public static final DeferredItem<BlockItem> RED_SULPHUR_ITEM = ITEMS.registerSimpleBlockItem(RED_SULPHUR);
    public static final DeferredItem<BlockItem> SULPHUR_FROST_ITEM = ITEMS.registerSimpleBlockItem(SULPHUR_FROST);
    public static final DeferredItem<BlockItem> IONIAN_BASALT_ITEM = ITEMS.registerSimpleBlockItem(IONIAN_BASALT);
    public static final DeferredItem<BlockItem> IONIAN_ROCK_ITEM = ITEMS.registerSimpleBlockItem(IONIAN_ROCK);
    public static final DeferredItem<BlockItem> STAINED_ICE_ITEM = ITEMS.registerSimpleBlockItem(STAINED_ICE);
    public static final DeferredItem<BlockItem> SEAFLOOR_ROCK_ITEM = ITEMS.registerSimpleBlockItem(SEAFLOOR_ROCK);
    public static final DeferredItem<BlockItem> DARK_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem(DARK_REGOLITH);
    public static final DeferredItem<BlockItem> GROOVED_ICE_ITEM = ITEMS.registerSimpleBlockItem(GROOVED_ICE);
    public static final DeferredItem<BlockItem> CALLISTAN_DUST_ITEM = ITEMS.registerSimpleBlockItem(CALLISTAN_DUST);
    public static final DeferredItem<BlockItem> DIRTY_ICE_ITEM = ITEMS.registerSimpleBlockItem(DIRTY_ICE);

    public static final DeferredBlock<Block> NICKEL_ORE = BLOCKS.registerSimpleBlock("nickel_ore",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3, 3).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> DEEPSLATE_NICKEL_ORE = BLOCKS.registerSimpleBlock("deepslate_nickel_ore",
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(4.5f, 3).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> NICKEL_ORE_ITEM = ITEMS.registerSimpleBlockItem(NICKEL_ORE);
    public static final DeferredItem<BlockItem> DEEPSLATE_NICKEL_ORE_ITEM = ITEMS.registerSimpleBlockItem(DEEPSLATE_NICKEL_ORE);
    public static final DeferredItem<Item> RAW_NICKEL = ITEMS.registerSimpleItem("raw_nickel");
    public static final DeferredItem<Item> NICKEL_INGOT = ITEMS.registerSimpleItem("nickel_ingot");

    static {
        DENSITY_FUNCTIONS.register("lunar_craters", () -> MoonTerrainDensity.MAP_CODEC);
        DENSITY_FUNCTIONS.register("martian_terrain", () -> MarsTerrainDensity.MAP_CODEC);
        DENSITY_FUNCTIONS.register("venusian_terrain", () -> VenusTerrainDensity.MAP_CODEC);
        DENSITY_FUNCTIONS.register("mercurian_terrain", () -> MercuryTerrainDensity.MAP_CODEC);
        DENSITY_FUNCTIONS.register("icy_moon_terrain", () -> IcyMoonTerrainDensity.MAP_CODEC);
        DENSITY_FUNCTIONS.register("jupiter_moon_terrain", () -> JupiterMoonTerrainDensity.MAP_CODEC);
        BIOME_SOURCES.register("moon", () -> MoonBiomeSource.CODEC);
        BIOME_SOURCES.register("mars", () -> MarsBiomeSource.CODEC);
        BIOME_SOURCES.register("venus", () -> VenusBiomeSource.CODEC);
        BIOME_SOURCES.register("mercury", () -> MercuryBiomeSource.CODEC);
        BIOME_SOURCES.register("icy_moon", () -> IcyMoonBiomeSource.CODEC);
        BIOME_SOURCES.register("jupiter_moon", () -> JupiterMoonBiomeSource.CODEC);
        TABS.register("cosmos", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.beyondthecosmos"))
                .icon(() -> MOON_REGOLITH_ITEM.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(MOON_STONE_ITEM.get());
                    output.accept(MOON_REGOLITH_ITEM.get());
                    output.accept(MARE_REGOLITH_ITEM.get());
                    output.accept(MARE_BASALT_ITEM.get());
                    output.accept(BRIGHT_MOON_REGOLITH_ITEM.get());
                    output.accept(MARTIAN_STONE_ITEM.get());
                    output.accept(MARTIAN_SAND_ITEM.get());
                    output.accept(VENUSIAN_BASALT_ITEM.get());
                    output.accept(VENUSIAN_REGOLITH_ITEM.get());
                    output.accept(VENUSIAN_TESSERA_ITEM.get());
                    output.accept(MERCURIAN_REGOLITH_ITEM.get());
                    output.accept(MERCURIAN_ROCK_ITEM.get());
                    output.accept(BRIGHT_MERCURIAN_REGOLITH_ITEM.get());
                    output.accept(ICE_REGOLITH_ITEM.get());
                    output.accept(DUSKY_ICE_REGOLITH_ITEM.get());
                    output.accept(HARD_ICE_ITEM.get());
                    output.accept(BRIGHT_ICE_ITEM.get());
                    output.accept(CASSINI_DUST_ITEM.get());
                    output.accept(SULPHUR_REGOLITH_ITEM.get());
                    output.accept(RED_SULPHUR_ITEM.get());
                    output.accept(SULPHUR_FROST_ITEM.get());
                    output.accept(IONIAN_BASALT_ITEM.get());
                    output.accept(IONIAN_ROCK_ITEM.get());
                    output.accept(STAINED_ICE_ITEM.get());
                    output.accept(SEAFLOOR_ROCK_ITEM.get());
                    output.accept(DARK_REGOLITH_ITEM.get());
                    output.accept(GROOVED_ICE_ITEM.get());
                    output.accept(CALLISTAN_DUST_ITEM.get());
                    output.accept(DIRTY_ICE_ITEM.get());
                    TitanContent.addToTab(output);
                    GargantuaWorlds.addToTab(output);
                    output.accept(NICKEL_ORE_ITEM.get());
                    output.accept(DEEPSLATE_NICKEL_ORE_ITEM.get());
                    output.accept(RAW_NICKEL.get());
                    output.accept(NICKEL_INGOT.get());
                    WorkbenchContent.addToTab(output);
                    RocketryContent.addToTab(output);
                    FuelContent.addToTab(output);
                    SuitContent.addToTab(output);
                    RoomsContent.addToTab(output);
                    PowerContent.addToTab(output);
                    GravityContent.addToTab(output);
                    OresContent.addToTab(output);
                    if (!Shelf.pathfinderShelved())
                        output.accept(SpacecraftContent.PATHFINDER_ITEM.get());
                }).build());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        DENSITY_FUNCTIONS.register(bus);
        BIOME_SOURCES.register(bus);
    }
    private CosmosContent() {}
}
