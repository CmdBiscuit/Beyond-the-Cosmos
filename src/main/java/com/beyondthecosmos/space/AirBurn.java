package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class AirBurn {
    public static final double BURNS = 15;
    private static final Map<UUID, Vec3> LAST = new HashMap<>();

    @SubscribeEvent public static void player(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var world = player.level().dimension();
        Vec3 now = player.position(), last = LAST.put(player.getUUID(), now);
        if (!world.equals(CelestialBodies.SPACE) || last == null || player.isCreative() || player.isSpectator() || player.isPassenger()
                || Crafts.aboard(player)) return;
        Vec3 moving = now.subtract(last).scale(20);
        if (moving.lengthSqr() > 2000.0 * 2000.0) return;
        burn(player, moving);
    }

    public static void shifted(ServerPlayer player, Vec3 by) {
        Vec3 last = LAST.get(player.getUUID());
        if (last != null) LAST.put(player.getUUID(), last.add(by));
    }

    @SubscribeEvent public static void creature(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living instanceof Player || living.level().isClientSide
                || living.isPassenger() || !living.level().dimension().equals(CelestialBodies.SPACE)) return;
        burn(living, living.getDeltaMovement().scale(20));
    }

    private static void burn(LivingEntity living, Vec3 moving) {
        if (alight(living.level().dimension(), living.position(), moving, living.level().getGameTime()) && living.getRemainingFireTicks() < 30) living.setRemainingFireTicks(40);
    }
    public static boolean alight(ResourceKey<Level> world, Vec3 at, Vec3 moving, double time) {
        if (!CosmosConfig.get(CosmosConfig.PLAYERS_BURN_IN_AIR)) return false;
        var air = Atmosphere.acting(world, at, moving, time);
        if (air == null || air.density() <= 0) return false;
        return Atmosphere.heat(air, moving.subtract(air.wind()).length()) * CosmosConfig.get(CosmosConfig.REENTRY_HEATING) > BURNS;
    }

    private AirBurn() {}
}
