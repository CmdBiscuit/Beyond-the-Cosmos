package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.space.BlockHeat;
import com.beyondthecosmos.space.ReentryNews;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

public final class ReentryHeat {
    private record Craft(Long2FloatOpenHashMap kelvin, long when) {}
    private static final Map<UUID, Craft> CRAFTS = new HashMap<>();
    public static int burnedShown;

    public static void received(ReentryNews.Heat heat) {
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        if (heat.blocks().length == 0) {
            CRAFTS.remove(heat.craft());
            return;
        }
        var kelvin = new Long2FloatOpenHashMap(heat.blocks().length);
        for (int i = 0; i < heat.blocks().length; i++) kelvin.put(heat.blocks()[i], heat.kelvin()[i]);
        CRAFTS.put(heat.craft(), new Craft(kelvin, game.level.getGameTime()));
    }

    public static float kelvin(UUID craft, long block) {
        Craft known = fresh(craft);
        return known == null ? 0 : known.kelvin().get(block);
    }
    @Nullable public static Long2FloatOpenHashMap hot(UUID craft) {
        Craft known = fresh(craft);
        return known == null ? null : known.kelvin();
    }
    public static double hottestShare(UUID craft, Level level) {
        Craft known = fresh(craft);
        if (known == null) return 0;
        double most = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (var entry : known.kelvin().long2FloatEntrySet()) {
            pos.set(entry.getLongKey());
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            most = Math.max(most, entry.getFloatValue() / BlockHeat.limit(state));
        }
        return most;
    }

    @Nullable private static Craft fresh(UUID craft) {
        Craft known = CRAFTS.get(craft);
        var level = Minecraft.getInstance().level;
        if (known == null || level == null) return null;
        long age = level.getGameTime() - known.when();
        if (age < 0 || age > 14) {
            CRAFTS.remove(craft);
            return null;
        }
        return known;
    }

    public static void burned(ReentryNews.Burned burned) {
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        burnedShown++;
        RandomSource random = game.level.random;
        var state = Block.stateById(burned.state());
        double vx = burned.vx() / 20 * 0.9, vy = burned.vy() / 20 * 0.9, vz = burned.vz() / 20 * 0.9;
        for (int i = 0; i < 18; i++) {
            double x = burned.x() + random.nextGaussian() * 0.4, y = burned.y() + random.nextGaussian() * 0.4, z = burned.z() + random.nextGaussian() * 0.4;
            double s = 0.6 + 0.4 * random.nextDouble();
            game.level.addParticle(i % 3 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, true, x, y, z,
                    vx * s + random.nextGaussian() * 0.15, vy * s + random.nextGaussian() * 0.15, vz * s + random.nextGaussian() * 0.15);
            if (i % 2 == 0) game.level.addParticle(ParticleTypes.LARGE_SMOKE, true, x, y, z, vx * s * 0.8, vy * s * 0.8, vz * s * 0.8);
            if (!state.isAir() && i % 3 == 1) game.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, x, y, z,
                    vx * s + random.nextGaussian() * 0.2, vy * s + random.nextGaussian() * 0.2, vz * s + random.nextGaussian() * 0.2);
        }
        if (game.player != null && game.player.position().distanceToSqr(burned.x(), burned.y(), burned.z()) < 64 * 64)
            game.level.playLocalSound(burned.x(), burned.y(), burned.z(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.BLOCKS, 1.0f, 0.6f + random.nextFloat() * 0.3f, false);
    }

    private ReentryHeat() {}
}
