package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** What a gas giant does to whatever sinks too deep into it. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Crush {
    public static final double HURTS_FROM = 200, GONE_AT = 2500;
    public static final double PRESSURE_HULL = 1390;
    public static Predicate<ServerPlayer> shelter = player -> false;
    private static final ResourceKey<DamageType> CRUSHED = ResourceKey.create(Registries.DAMAGE_TYPE, CelestialBodies.id("crushed"));

    public static double depth(ResourceKey<Level> world, Vec3 at, double time) {
        if (GiantWorld.is(world)) return JupiterWorld.CRUSH_FROM - at.y;
        if (!world.equals(CelestialBodies.SPACE)) return 0;
        var slot = SpaceFrame.at(at);
        if (slot.follows() == null || !CelestialBodies.giant(slot.follows())) return 0;
        return -slot.follows().distanceToSurface(slot.toTrue(at, time), time);
    }

    public static double limit(BlockState state) {
        if (state.is(RocketryContent.PRESSURE_HULL.get())) return PRESSURE_HULL;
        if (state.getBlock() instanceof HeatShieldBlock) return 1400;
        return 300 + (BlockHeat.limit(state) - BlockHeat.FLAMMABLE) * 0.75;
    }
    public static double most(ResourceKey<Level> world) {
        return GiantWorld.is(world) ? JupiterWorld.CRUSH_FROM - JupiterWorld.NOTHING_BELOW : Double.MAX_VALUE;
    }

    @SubscribeEvent public static void player(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !CosmosConfig.GIANTS_CRUSH.get()) return;
        if (player.isCreative() || player.isSpectator()) return;
        long time = player.level().getGameTime();
        double depth = depth(player.level().dimension(), player.position(), time);
        if (depth <= 0) return;
        if (depth >= HURTS_FROM && shelter.test(player)) {
            if (time % 20 == 0) player.displayClientMessage(Component.translatable("hud.beyondthecosmos.crush.sheltered"), true);
            return;
        }
        if (time % 20 == 0) player.displayClientMessage(Component.translatable("hud.beyondthecosmos.crush.warning"), true);
        hurt(player, depth, time);
    }

    @SubscribeEvent public static void other(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player || !CosmosConfig.GIANTS_CRUSH.get()) return;
        var world = entity.level().dimension();
        if (!world.equals(CelestialBodies.SPACE) && !GiantWorld.is(world)) return;
        long time = entity.level().getGameTime();
        double depth = depth(entity.level().dimension(), entity.position(), time);
        if (depth <= 0) return;
        if (entity instanceof LivingEntity living) hurt(living, depth, time);
        else if (depth > GONE_AT && !entity.isVehicle() && !(entity instanceof PathfinderEntity)) entity.discard();
    }

    private static void hurt(LivingEntity living, double depth, long time) {
        if (depth < HURTS_FROM || time % 10 != 0) return;
        var type = living.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CRUSHED);
        living.hurt(new DamageSource(type), (float) (2 * (1 + (depth - HURTS_FROM) / 300)));
    }

    private Crush() {}
}
