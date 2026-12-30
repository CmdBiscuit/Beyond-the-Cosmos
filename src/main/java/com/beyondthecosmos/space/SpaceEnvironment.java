package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.gravity.GravityFalls;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.world.MarsDustStorm;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SpaceEnvironment {
    private static final ResourceLocation GRAVITY = CelestialBodies.id("celestial_gravity");

    public static double gravityFactor(ResourceKey<Level> dimension) {
        if (dimension.equals(CelestialBodies.SPACE)) return 0;
        if (dimension.equals(CelestialBodies.MOON_DIMENSION)) return 1.0 / 6;
        if (dimension.equals(CelestialBodies.MARS_DIMENSION)) return CelestialBodies.MARS_GRAVITY;
        if (dimension.equals(CelestialBodies.VENUS_DIMENSION)) return CelestialBodies.VENUS_GRAVITY;
        if (dimension.equals(CelestialBodies.MERCURY_DIMENSION)) return CelestialBodies.MERCURY_GRAVITY;
        if (dimension.equals(CelestialBodies.JUPITER_DIMENSION)) return CelestialBodies.JUPITER_GRAVITY;
        if (dimension.equals(CelestialBodies.SATURN_DIMENSION)) return CelestialBodies.SATURN_GRAVITY;
        CelestialBody moon = CelestialBodies.airlessMoonOf(dimension);
        if (moon != null) return CelestialBodies.moonGravity(moon);
        if (dimension.equals(CelestialBodies.TITAN_DIMENSION)) return CelestialBodies.moonGravity(CelestialBodies.TITAN);
        return 1;
    }

    public static void update(LivingEntity entity) {
        var dimension = entity.level().dimension();
        var gravity = entity.getAttribute(Attributes.GRAVITY);
        double factor = dimension.equals(CelestialBodies.SPACE) ? RockPull.share(entity.position()) : gravityFactor(dimension);
        if (gravity != null) {
            var current = gravity.getModifier(GRAVITY);
            if (current != null && (factor == 1 || Math.abs(current.amount() - (factor - 1)) > 1.0E-9)) gravity.removeModifier(GRAVITY);
            if (factor != 1 && !gravity.hasModifier(GRAVITY)) {
                gravity.addTransientModifier(new AttributeModifier(GRAVITY, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        stormDrag(entity, dimension);
        if (entity instanceof ServerPlayer player) {
            var data = SpaceTravel.data(player);
            spaceViewDistance(player, data, dimension.equals(CelestialBodies.SPACE));
            var abilities = player.getAbilities();
            boolean boost = dimension.equals(CelestialBodies.SPACE) && (player.isCreative() || player.isSpectator() || player.mayFly());
            if (boost && !data.contains("originalFlyingSpeed")) {
                data.putFloat("originalFlyingSpeed", abilities.getFlyingSpeed());
            }
            if (boost) {
                long time = player.level().getGameTime();
                float speed = flightSpeedAt(SpaceFrame.toTrue(player.position(), time), time, data.getFloat("originalFlyingSpeed"));
                if (Math.abs(abilities.getFlyingSpeed() - speed) > 1.0E-5) {
                    abilities.setFlyingSpeed(speed); player.onUpdateAbilities();
                }
            } else if (data.contains("originalFlyingSpeed")) {
                abilities.setFlyingSpeed(data.getFloat("originalFlyingSpeed"));
                data.remove("originalFlyingSpeed");
                player.onUpdateAbilities();
            }
        }
    }
    private static final ResourceLocation STORM_DRAG = CelestialBodies.id("dust_storm_drag");
    public static final double STORM_SLOWDOWN = 0.45;

    private static void stormDrag(LivingEntity entity, ResourceKey<Level> dimension) {
        var speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || entity.level().isClientSide) return;
        double drag = 0;
        if (dimension.equals(CelestialBodies.MARS_DIMENSION) && !(entity.getVehicle() instanceof PathfinderEntity)) {
            var server = entity.level().getServer();
            float storm = MarsDustStorm.state(server).intensity(server.overworld().getGameTime());
            drag = storm * (CosmosConfig.get(CosmosConfig.DUST_STORM_SLOWDOWN) / 100.0) * (1 - Math.clamp((entity.getY() - 220) / 140, 0, 1));
        }
        var current = speed.getModifier(STORM_DRAG);
        if (current != null && Math.abs(current.amount() + drag) < 0.01) return;
        if (current != null) speed.removeModifier(STORM_DRAG);
        if (drag >= 0.01) speed.addTransientModifier(new AttributeModifier(STORM_DRAG, -drag, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    public static double stormSpeedShare(LivingEntity entity) {
        var speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        var current = speed == null ? null : speed.getModifier(STORM_DRAG);
        return current == null ? 1 : 1 + current.amount();
    }

    public static final int SPACE_VIEW_DISTANCE = 4;
    private static void spaceViewDistance(ServerPlayer player, CompoundTag data, boolean inSpace) {
        var info = player.clientInformation();
        if (inSpace && RockPull.nearRock(player.position())) inSpace = false;
        if (inSpace) {
            if (info.viewDistance() == SPACE_VIEW_DISTANCE) return;
            data.putInt("originalViewDistance", info.viewDistance());
            player.updateOptions(withViewDistance(info, SPACE_VIEW_DISTANCE));
        } else if (data.contains("originalViewDistance")) {
            player.updateOptions(withViewDistance(info, data.getInt("originalViewDistance")));
            data.remove("originalViewDistance");
        }
    }
    private static ClientInformation withViewDistance(ClientInformation info, int distance) {
        return new ClientInformation(info.language(), distance, info.chatVisibility(), info.chatColors(),
                info.modelCustomisation(), info.mainHand(), info.textFilteringEnabled(), info.allowsListing());
    }

    public static float flightSpeedAt(Vec3 position, double gameTime, float original) {
        double space = CosmosConfig.SPACE_FLIGHT_SPEED.get(), speed = space;
        for (var body : CelestialBodies.ALL) {
            double height = Math.max(0, body.distanceToSurface(position, gameTime) - body.launchClearance());
            double own = original / body.surfaceScale(), steps = Math.min(2 * height, 30);
            if (own <= space) speed = Math.min(speed, own * Math.pow(2, steps));
            else speed = Math.max(speed, space + (own - space) * Math.pow(2, -steps));
        }
        return (float) speed;
    }

    public static double sinkSpeed(Vec3 position, double gameTime, double flightSpeed) {
        double above = Double.MAX_VALUE;
        for (var body : CelestialBodies.ALL) above = Math.min(above, body.distanceToSurface(position, gameTime) - body.entryClearance());
        return Math.max(flightSpeed, Math.min(CosmosConfig.SPACE_FLIGHT_SPEED.get(), SINK_PER_BLOCK * Math.max(0, above)));
    }
    public static final double SINK_PER_BLOCK = 0.017;

    @SubscribeEvent
    public static void tick(EntityTickEvent.Pre event) {
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof LivingEntity living
                && !(living instanceof ServerPlayer)) update(living);
    }

    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            update(player);
        }
    }

    @SubscribeEvent
    public static void carry(EntityTickEvent.Post event) {
        var entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player || entity.isPassenger()
                || entity instanceof PathfinderEntity || entity.isNoGravity()
                || !entity.level().dimension().equals(CelestialBodies.SPACE)) return;
        Vec3 moving = entity.getDeltaMovement();
        long time = entity.level().getGameTime();
        Vec3 motion = moving.add(SpaceFrame.gravity(entity.position(), moving.scale(20), time).scale(1 / 400.0));
        if (entity instanceof LivingEntity) motion = motion.subtract(RockPull.at(SpaceFrame.at(entity.position()), entity.position()).scale(1 / 400.0));
        motion = Atmosphere.dragged(CelestialBodies.SPACE, entity.position(), motion, time, Atmosphere.LOOSE);
        if (!(entity instanceof LivingEntity)) motion = motion.add(0, entity.getGravity(), 0);
        entity.setDeltaMovement(motion);
    }

    @SubscribeEvent
    public static void freeFall(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        if (CelestialBodies.airlessMoonOf(living.level().dimension()) == null) { if (!FALLING.isEmpty()) FALLING.remove(living); return; }
        boolean player = living instanceof Player;
        if (living.level().isClientSide ? !(player && ((Player) living).isLocalPlayer()) : player) return;
        if (living.isNoGravity() || living.isPassenger() || living.isFallFlying() || living.isInWaterOrBubble()
                || living.isInLava() || living.onClimbable() || living.isSleeping()
                || player && OtherFlight.flies((Player) living)) { FALLING.remove(living); return; }
        Vec3 moving = living.getDeltaMovement();
        double pull = living.getGravity();
        double[] before = FALLING.get(living);
        double speed;
        if (living.onGround()) speed = 0;
        else if (before != null && Math.abs(moving.y - (before[1] - pull) * AIR_SLOWING) < 1.0E-9) speed = before[0] - pull;
        else speed = moving.y / AIR_SLOWING;
        double left = Math.abs(speed) < STILL ? (speed > 0 ? STILL : -STILL) : speed;
        FALLING.put(living, new double[] {speed, left});
        living.setDeltaMovement(moving.x, left, moving.z);
    }
    private static final Map<LivingEntity, double[]> FALLING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final double AIR_SLOWING = 0.98F;
    private static final double STILL = 0.003;
    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (event.getEntity().level().dimension().equals(CelestialBodies.SPACE)) { if (!GravityFalls.landing(event.getEntity())) event.setCanceled(true); }
        else if (event.getEntity().level().dimension().equals(CelestialBodies.MOON_DIMENSION)) event.setDamageMultiplier(event.getDamageMultiplier() / 6);
        else if (event.getEntity().level().dimension().equals(CelestialBodies.MARS_DIMENSION))
            event.setDamageMultiplier(event.getDamageMultiplier() * (float) CelestialBodies.MARS_GRAVITY);
        else if (event.getEntity().level().dimension().equals(CelestialBodies.VENUS_DIMENSION))
            event.setDamageMultiplier(event.getDamageMultiplier() * (float) CelestialBodies.VENUS_GRAVITY);
        else if (event.getEntity().level().dimension().equals(CelestialBodies.MERCURY_DIMENSION))
            event.setDamageMultiplier(event.getDamageMultiplier() * (float) CelestialBodies.MERCURY_GRAVITY);
        else {
            CelestialBody moon = CelestialBodies.airlessMoonOf(event.getEntity().level().dimension());
            if (moon == null && event.getEntity().level().dimension().equals(CelestialBodies.TITAN_DIMENSION)) moon = CelestialBodies.TITAN;
            if (moon != null) event.setDamageMultiplier(event.getDamageMultiplier() * (float) CelestialBodies.moonGravity(moon));
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) { update(event.getEntity()); }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().contains(SpaceTravel.DATA_KEY)) {
            event.getEntity().getPersistentData().put(SpaceTravel.DATA_KEY,
                    event.getOriginal().getPersistentData().getCompound(SpaceTravel.DATA_KEY).copy());
        }
    }

    private SpaceEnvironment() {}
}
