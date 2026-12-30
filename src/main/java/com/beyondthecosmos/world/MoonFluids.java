package com.beyondthecosmos.world;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** What fills the empty places a moon's noise generator leaves. */
public final class MoonFluids {
    private static final Aquifer.FluidStatus NONE = new Aquifer.FluidStatus(DimensionType.MIN_Y * 2, Blocks.AIR.defaultBlockState());

    public static Aquifer.FluidPicker picker(NoiseGeneratorSettings settings) {
        var block = settings.defaultBlock();
        var fluid = settings.defaultFluid();
        if (block.is(CosmosContent.IONIAN_ROCK.get()) && fluid.is(Blocks.LAVA)) {
            var lava = fluid;
            return (x, y, z) -> {
                double top = JupiterMoonGeography.at(JupiterMoonLandforms.IO, x, z).lava();
                return Double.isNaN(top) ? NONE : new Aquifer.FluidStatus((int) Math.floor(top), lava);
            };
        }
        if (block.is(CosmosContent.HARD_ICE.get()) && fluid.is(Blocks.WATER)) {
            var ocean = new Aquifer.FluidStatus(settings.seaLevel(), fluid);
            return (x, y, z) -> ocean;
        }
        return null;
    }
    private MoonFluids() {}
}
