package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The ground worlds of Gargantua's three planets. */
public final class GargantuaWorlds {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTIONS = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES = DeferredRegister.create(Registries.BIOME_SOURCE, BeyondTheCosmos.MOD_ID);

    public static final DeferredBlock<Block> TIDAL_SILT = BLOCKS.registerSimpleBlock("tidal_silt",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_CYAN).strength(0.5f).sound(SoundType.MUD));
    public static final DeferredBlock<Block> SHOAL_SAND = BLOCKS.register("shoal_sand",
            () -> new ColoredFallingBlock(new ColorRGBA(0xAEA88F), BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.5f).sound(SoundType.SAND)));
    public static final DeferredBlock<Block> SHOAL_ROCK = BLOCKS.registerSimpleBlock("shoal_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(1.5f, 6).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> RIME_ICE = BLOCKS.registerSimpleBlock("rime_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.6f).sound(SoundType.SNOW));
    public static final DeferredBlock<Block> FROST_ROCK = BLOCKS.registerSimpleBlock("frost_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 6).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> CLOUD_ICE = BLOCKS.registerSimpleBlock("cloud_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(0.5f).sound(SoundType.SNOW));
    public static final DeferredBlock<Block> OCHRE_SAND = BLOCKS.register("ochre_sand",
            () -> new ColoredFallingBlock(new ColorRGBA(0xC68E55), BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.5f).sound(SoundType.SAND)));
    public static final DeferredBlock<Block> RUST_ROCK = BLOCKS.registerSimpleBlock("rust_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_RED).strength(1.5f, 6).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> GREY_BASALT = BLOCKS.registerSimpleBlock("grey_basalt",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.75f, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops());

    public static final DeferredItem<BlockItem> TIDAL_SILT_ITEM = ITEMS.registerSimpleBlockItem(TIDAL_SILT);
    public static final DeferredItem<BlockItem> SHOAL_SAND_ITEM = ITEMS.registerSimpleBlockItem(SHOAL_SAND);
    public static final DeferredItem<BlockItem> SHOAL_ROCK_ITEM = ITEMS.registerSimpleBlockItem(SHOAL_ROCK);
    public static final DeferredItem<BlockItem> RIME_ICE_ITEM = ITEMS.registerSimpleBlockItem(RIME_ICE);
    public static final DeferredItem<BlockItem> FROST_ROCK_ITEM = ITEMS.registerSimpleBlockItem(FROST_ROCK);
    public static final DeferredItem<BlockItem> CLOUD_ICE_ITEM = ITEMS.registerSimpleBlockItem(CLOUD_ICE);
    public static final DeferredItem<BlockItem> OCHRE_SAND_ITEM = ITEMS.registerSimpleBlockItem(OCHRE_SAND);
    public static final DeferredItem<BlockItem> RUST_ROCK_ITEM = ITEMS.registerSimpleBlockItem(RUST_ROCK);
    public static final DeferredItem<BlockItem> GREY_BASALT_ITEM = ITEMS.registerSimpleBlockItem(GREY_BASALT);

    static {
        DENSITY_FUNCTIONS.register("gargantua_terrain", () -> GargantuaGeography.Density.MAP_CODEC);
        BIOME_SOURCES.register("gargantua", () -> GargantuaGeography.Biomes.CODEC);
    }

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(TIDAL_SILT_ITEM.get());
        output.accept(SHOAL_SAND_ITEM.get());
        output.accept(SHOAL_ROCK_ITEM.get());
        output.accept(RIME_ICE_ITEM.get());
        output.accept(FROST_ROCK_ITEM.get());
        output.accept(CLOUD_ICE_ITEM.get());
        output.accept(OCHRE_SAND_ITEM.get());
        output.accept(RUST_ROCK_ITEM.get());
        output.accept(GREY_BASALT_ITEM.get());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        DENSITY_FUNCTIONS.register(bus);
        BIOME_SOURCES.register(bus);
    }
    private GargantuaWorlds() {}
}
