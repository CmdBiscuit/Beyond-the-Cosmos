package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Titan's world: its seas' liquid. */
public final class TitanContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTIONS = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES = DeferredRegister.create(Registries.BIOME_SOURCE, BeyondTheCosmos.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> METHANE_TYPE = FLUID_TYPES.register("liquid_methane", () -> new FluidType(FluidType.Properties.create()
            .descriptionId("block.beyondthecosmos.liquid_methane")
            .density(450).viscosity(200).temperature(94).lightLevel(0)
            .canSwim(true).canDrown(true).canExtinguish(true).supportsBoating(true).canPushEntity(true).canHydrate(false).canConvertToSource(true)
            .fallDistanceModifier(0f).motionScale(0.012)
            .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL).sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> METHANE = FLUIDS.register("liquid_methane", () -> new BaseFlowingFluid.Source(methane()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_METHANE = FLUIDS.register("flowing_liquid_methane", () -> new BaseFlowingFluid.Flowing(methane()));
    public static final DeferredBlock<LiquidBlock> METHANE_BLOCK = BLOCKS.register("liquid_methane",
            () -> new LiquidBlock(METHANE.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).mapColor(MapColor.TERRACOTTA_BROWN)));
    public static final DeferredItem<BucketItem> METHANE_BUCKET = ITEMS.register("liquid_methane_bucket",
            () -> new BucketItem(METHANE.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    private static BaseFlowingFluid.Properties methane() {
        return new BaseFlowingFluid.Properties(METHANE_TYPE, METHANE, FLOWING_METHANE).block(METHANE_BLOCK).bucket(METHANE_BUCKET)
                .slopeFindDistance(4).levelDecreasePerBlock(1).tickRate(4).explosionResistance(100);
    }

    public static final DeferredBlock<Block> ORGANIC_SAND = BLOCKS.register("organic_sand",
            () -> new ColoredFallingBlock(new ColorRGBA(0x4A3628), BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.5f).sound(SoundType.SAND)));
    public static final DeferredBlock<Block> ICE_PEBBLES = BLOCKS.register("ice_pebbles",
            () -> new ColoredFallingBlock(new ColorRGBA(0x9C8F80), BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_LIGHT_GRAY).strength(0.6f).sound(SoundType.GRAVEL)));
    public static final DeferredBlock<Block> THOLIN_MUD = BLOCKS.registerSimpleBlock("tholin_mud",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BLACK).strength(0.5f).sound(SoundType.MUD));
    public static final DeferredBlock<Block> XANADU_ICE = BLOCKS.registerSimpleBlock("xanadu_ice",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.5f, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> ORGANIC_SAND_ITEM = ITEMS.registerSimpleBlockItem(ORGANIC_SAND);
    public static final DeferredItem<BlockItem> ICE_PEBBLES_ITEM = ITEMS.registerSimpleBlockItem(ICE_PEBBLES);
    public static final DeferredItem<BlockItem> THOLIN_MUD_ITEM = ITEMS.registerSimpleBlockItem(THOLIN_MUD);
    public static final DeferredItem<BlockItem> XANADU_ICE_ITEM = ITEMS.registerSimpleBlockItem(XANADU_ICE);

    static {
        DENSITY_FUNCTIONS.register("titan_terrain", () -> TitanGeography.Density.MAP_CODEC);
        BIOME_SOURCES.register("titan", () -> TitanGeography.Biomes.CODEC);
    }

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(ORGANIC_SAND_ITEM.get());
        output.accept(ICE_PEBBLES_ITEM.get());
        output.accept(THOLIN_MUD_ITEM.get());
        output.accept(XANADU_ICE_ITEM.get());
        output.accept(METHANE_BUCKET.get());
    }

    public static void register(IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        DENSITY_FUNCTIONS.register(bus);
        BIOME_SOURCES.register(bus);
    }
    private TitanContent() {}
}
