package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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

/** Gargantua's dangers. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class GargantuaHazards {
    private static final ResourceKey<DamageType> HORIZON = ResourceKey.create(Registries.DAMAGE_TYPE, CelestialBodies.id("gargantua")),
            DISK = ResourceKey.create(Registries.DAMAGE_TYPE, CelestialBodies.id("gargantua_disk"));
    public static final double DISK_HALF = 1 / 30.0;
    public static final Vec3 DISK_UP = new Vec3(0, Math.cos(Gargantua.DISK_TILT), Math.sin(Gargantua.DISK_TILT));
    private static final double WARN_HORIZON = 0.5, WARN_DISK = 1.0;

    public static boolean pastHorizon(Vec3 place) { return place.distanceToSqr(Gargantua.ORIGIN) < Gargantua.HORIZON * Gargantua.HORIZON; }
    public static double inDisk(Vec3 place) { return inDisk(place, 0); }
    private static double inDisk(Vec3 place, double more) {
        if (!Gargantua.holds(place)) return 0;
        Vec3 from = place.subtract(Gargantua.ORIGIN);
        double up = from.dot(DISK_UP), out = Math.sqrt(Math.max(0, from.lengthSqr() - up * up));
        if (out < Gargantua.DISK_INNER * Gargantua.HORIZON * 0.9 || out > Gargantua.DISK_OUTER * Gargantua.HORIZON) return 0;
        double half = DISK_HALF * out * (1 + more);
        return Math.max(0, 1 - Math.abs(up) / half);
    }

    @SubscribeEvent public static void player(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.level().dimension().equals(CelestialBodies.SPACE)) return;
        long time = player.level().getGameTime();
        Vec3 place = SpaceFrame.toTrue(player.position(), time);
        if (!Gargantua.holds(place)) return;
        boolean safe = player.isCreative() || player.isSpectator();
        if (pastHorizon(place)) {
            if (!player.isSpectator() && player.isAlive()) GargantuaFall.inside(player, place, time);
            return;
        }
        boolean burns = CosmosConfig.get(CosmosConfig.GARGANTUA_DISK_BURNS);
        double disk = burns ? inDisk(place) : 0;
        if (disk > 0 && !safe) burn(player, time);
        if (time % 20 != 0) return;
        if (disk > 0) player.displayClientMessage(Component.translatable("hud.beyondthecosmos.gargantua.disk"), true);
        else if (place.distanceTo(Gargantua.ORIGIN) < Gargantua.HORIZON * (1 + WARN_HORIZON))
            player.displayClientMessage(Component.translatable("hud.beyondthecosmos.gargantua.horizon"), true);
        else if (burns && inDisk(place, WARN_DISK) > 0) player.displayClientMessage(Component.translatable("hud.beyondthecosmos.gargantua.near_disk"), true);
    }

    @SubscribeEvent public static void other(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player || !entity.level().dimension().equals(CelestialBodies.SPACE)) return;
        long time = entity.level().getGameTime();
        if (time % 5 != 0) return;
        Vec3 place = SpaceFrame.toTrue(entity.position(), time);
        if (!Gargantua.holds(place)) return;
        boolean past = pastHorizon(place), disk = !past && CosmosConfig.get(CosmosConfig.GARGANTUA_DISK_BURNS) && inDisk(place) > 0;
        if (!past && !disk) return;
        if (entity instanceof LivingEntity living && !past) burn(living, time);
        else if (!entity.isVehicle()) entity.discard();
    }

    private static void burn(LivingEntity living, long time) {
        living.igniteForSeconds(10);
        if (time % 5 == 0) living.hurt(source(living, DISK), 12);
    }
    private static DamageSource source(Entity entity, ResourceKey<DamageType> key) {
        return new DamageSource(entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key));
    }

    private GargantuaHazards() {}
}
