package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class PantagruelWaves {
    public static final double PERIOD = 300;
    public static final double SPEED = 40;
    public static final double HEIGHT = 220;
    public static final double AHEAD = 70, BEHIND = 260;
    public static final double SPACING = SPEED * PERIOD;
    public static final double SEA = GargantuaLandforms.SEA_LEVEL;
    private static final ResourceKey<DamageType> WAVE = ResourceKey.create(Registries.DAMAGE_TYPE, CelestialBodies.id("wave"));
    public static Predicate<ServerPlayer> aboard = player -> false;

    public record Wave(int index, Vec3 way, double ahead) {
        public double height() { return heightAt(index, ahead); }
    }
    public static final Vec3 WAY = new Vec3(1, 0, 0);
    public static double heightAt(int n, double ahead) {
        long h = n * 0x9E3779B97F4A7C15L + 0x632BE59BD9B4E019L;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        double tall = HEIGHT * (0.85 + 0.3 * ((h >>> 11) * 0x1.0p-53));
        double w = ahead > 0 ? AHEAD : BEHIND, s = ahead / w;
        return tall * Math.exp(-s * s);
    }
    private static double crest(int n, double seconds) { return SPEED * seconds - (double) n * SPACING; }
    public static double aheadOf(int n, double x, double time) { return x - crest(n, time / 20); }
    public static Wave nearest(double x, double z, double time) {
        double seconds = time / 20;
        int n = (int) Math.rint((SPEED * seconds - x) / SPACING);
        return new Wave(n, WAY, x - crest(n, seconds));
    }
    public static Wave holding(Vec3 at, double time) {
        Wave wave = nearest(at.x, at.z, time);
        double height = wave.height();
        return height > 2 && at.y < SEA + height ? wave : null;
    }
    public static Vec3 thrown(Wave wave) {
        return wave.way().scale(SPEED / 20 * 0.6).add(0, wave.ahead() > 0 ? 0.7 : 0.2, 0);
    }
    public static Vec3 thrown(Wave wave, double y) {
        double up = Math.clamp((SEA + wave.height() - UNDER - y) * 0.25, -0.6, 1.2);
        return wave.way().scale(SPEED / 20 * 0.6).add(0, up, 0);
    }
    private static final double UNDER = 3;

    private static final Map<UUID, Integer> CAUGHT = new HashMap<>();
    public static int caught;

    @SubscribeEvent static void player(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.level().dimension().equals(CelestialBodies.PANTAGRUEL_DIMENSION)) return;
        if (player.isCreative() || player.isSpectator() || aboard.test(player)) return;
        carry(player, player.level().getGameTime());
    }
    @SubscribeEvent static void other(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player || entity.isPassenger() || !entity.level().dimension().equals(CelestialBodies.PANTAGRUEL_DIMENSION)) return;
        carry(entity, entity.level().getGameTime());
    }
    private static void carry(Entity entity, long time) {
        Wave wave = holding(entity.position(), time);
        if (wave == null) return;
        entity.setDeltaMovement(thrown(wave, entity.getY()));
        entity.hurtMarked = true;
        entity.resetFallDistance();
        Integer before = CAUGHT.put(entity.getUUID(), wave.index());
        boolean hit = before == null || before != wave.index();
        if (hit) caught++;
        if (entity instanceof LivingEntity living && (hit || time % 10 == 0) && CosmosConfig.get(CosmosConfig.PANTAGRUEL_WAVES_HURT)) {
            var type = living.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(WAVE);
            living.hurt(new DamageSource(type), hit ? 6 : 2);
        }
        if (CAUGHT.size() > 4096) CAUGHT.clear();
    }

    private PantagruelWaves() {}
}
