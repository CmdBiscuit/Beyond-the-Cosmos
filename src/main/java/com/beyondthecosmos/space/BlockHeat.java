package com.beyondthecosmos.space;

import com.beyondthecosmos.rocketry.CarbonHeatShieldBlock;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** How hot a block of a craft can get before it burns away. */
public final class BlockHeat {
    public static final double FLAMMABLE = 700, GLASS = 1100, DEFAULT = 1200, STONE = 1500, METAL = 1800, ENGINE = 2400,
            HARDEST = 2700, SHIELD = 3300, SHIELD_SPENT = 2200;
    private static final Map<BlockState, Double> KNOWN = new IdentityHashMap<>();

    public static double limit(BlockState state) {
        Double known;
        synchronized (KNOWN) { known = KNOWN.get(state); }
        if (known != null) return known;
        double limit = work(state);
        synchronized (KNOWN) { KNOWN.put(state, limit); }
        return limit;
    }

    private static double work(BlockState state) {
        if (state.getBlock() instanceof CarbonHeatShieldBlock)
            return state.getValue(HeatShieldBlock.ABLATOR) > 0 ? CarbonHeatShieldBlock.LIMIT : CarbonHeatShieldBlock.SPENT;
        if (state.getBlock() instanceof HeatShieldBlock) return state.getValue(HeatShieldBlock.ABLATOR) > 0 ? SHIELD : SHIELD_SPENT;
        if (state.getBlock() instanceof ThrusterBlock thruster) return thruster.heatLimit();
        if (state.getBlock() instanceof RcsThrusterBlock) return ENGINE;
        float resistance = state.getBlock().getExplosionResistance();
        if (resistance >= 600) return HARDEST;
        if (state.ignitedByLava()) return FLAMMABLE;
        SoundType sound = state.getSoundType();
        if (sound == SoundType.METAL || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.ANVIL
                || sound == SoundType.CHAIN || sound == SoundType.LANTERN || sound == SoundType.COPPER_BULB || sound == SoundType.COPPER_GRATE
                || sound == SoundType.HEAVY_CORE || sound == SoundType.VAULT) return METAL;
        if (sound == SoundType.GLASS) return GLASS;
        if (state.requiresCorrectToolForDrops() && resistance >= 6) return STONE;
        return DEFAULT;
    }

    private BlockHeat() {}
}
