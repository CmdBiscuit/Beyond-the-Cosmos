package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderHull;
import com.beyondthecosmos.spacecraft.PathfinderInput;
import com.beyondthecosmos.spacecraft.PathfinderFlightAction;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Client side of the Pathfinder. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PathfinderControls {
    private static final String CATEGORY = "key.categories.beyondthecosmos";
    public static final KeyMapping DESCEND = new KeyMapping("key.beyondthecosmos.descend", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping PITCH_UP = new KeyMapping("key.beyondthecosmos.pitch_up", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UP, CATEGORY);
    public static final KeyMapping PITCH_DOWN = new KeyMapping("key.beyondthecosmos.pitch_down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_DOWN, CATEGORY);
    public static final KeyMapping ROLL_LEFT = new KeyMapping("key.beyondthecosmos.roll_left", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT, CATEGORY);
    public static final KeyMapping ROLL_RIGHT = new KeyMapping("key.beyondthecosmos.roll_right", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT, CATEGORY);
    public static final KeyMapping AUTOMATIC_FLIGHT = new KeyMapping("key.beyondthecosmos.automatic_flight", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping[] ALL = {AUTOMATIC_FLIGHT, DESCEND, PITCH_UP, PITCH_DOWN, ROLL_LEFT, ROLL_RIGHT};
    private static PathfinderEntity standingOn;
    public static boolean ridingAlong() { return standingOn != null && !standingOn.isRemoved(); }
    private static Vec3 standingAt;

    private static float axis(KeyMapping positive, KeyMapping negative) { return (positive.isDown() ? 1 : 0) - (negative.isDown() ? 1 : 0); }

    private static float forward, turn, vertical, pitch, roll;
    private static boolean boost;

    @SubscribeEvent public static void pilot(ClientTickEvent.Pre event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        boolean toggle = false;
        while (AUTOMATIC_FLIGHT.consumeClick()) toggle = true;
        if (player == null || !(player.getVehicle() instanceof PathfinderEntity craft) || craft.getControllingPassenger() != player) return;
        if (toggle && game.screen == null) PacketDistributor.sendToServer(new PathfinderFlightAction(craft.getId(), craft.epoch()));
        var options = game.options;
        forward = axis(options.keyUp, options.keyDown); turn = axis(options.keyLeft, options.keyRight);
        vertical = axis(options.keyJump, DESCEND); pitch = axis(PITCH_UP, PITCH_DOWN); roll = axis(ROLL_RIGHT, ROLL_LEFT);
        boost = options.keySprint.isDown();
        if (game.screen != null) { forward = turn = vertical = pitch = roll = 0; boost = false; }
        craft.receiveInput(player, forward, turn, vertical, pitch, roll, boost);
    }

    @SubscribeEvent public static void report(ClientTickEvent.Post event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !(player.getVehicle() instanceof PathfinderEntity craft) || craft.getControllingPassenger() != player) return;
        PacketDistributor.sendToServer(new PathfinderInput(forward, turn, vertical, pitch, roll, boost, craft));
    }

    @SubscribeEvent(priority = EventPriority.LOW) public static void hull(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || game.level == null || player.isPassenger() || player.isSpectator()) { standingOn = null; return; }
        if (standingOn != null && !standingOn.isRemoved() && standingAt != null) {
            Vec3 shift = standingOn.modelToWorld(standingAt).subtract(standingOn.previousModelToWorld(standingAt));
            if (shift.lengthSqr() > 1.0E-10 && shift.lengthSqr() < 64) player.setPos(player.position().add(shift));
            player.setYRot(player.getYRot() + (standingOn.getYRot() - standingOn.yRotO));
        }
        standingOn = null;
        for (var craft : game.level.getEntitiesOfClass(PathfinderEntity.class, player.getBoundingBox().inflate(6))) {
            if (!PathfinderHull.near(craft, player)) continue;
            double radius = player.getBbWidth() / 2, height = player.getBbHeight();
            boolean upright = craft.up().y > 0.7;
            Vec3 feet = player.position();
            // Weightless about the hull in space there is no "down" to fall through: a player sunk into a wing or the hull
            // is lifted back onto it, never pushed sideways off it.
            boolean floating = !craft.inAtmosphere() && PathfinderHull.aboard(craft, feet);
            var push = PathfinderHull.resolve(craft, feet, radius, height, floating ? 1.2 : upright ? player.maxUpStep() : 0);
            Vec3 shift = push.feet().subtract(feet);
            if (shift.lengthSqr() > 1.0E-10) {
                player.setPos(push.feet());
                Vec3 velocity = player.getDeltaMovement();
                if (shift.lengthSqr() > 1.0E-10) {
                    Vec3 normal = shift.normalize();
                    double into = velocity.dot(normal);
                    if (into < 0) velocity = velocity.subtract(normal.scale(into));
                }
                player.setDeltaMovement(velocity);
            }
            if (push.supported() && upright) {
                player.setOnGround(true);
                player.fallDistance = 0;
                if (player.getDeltaMovement().y < 0) player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
                standingOn = craft;
                standingAt = craft.worldToModel(player.position());
            } else if (!craft.inAtmosphere() && PathfinderHull.aboard(craft, player.position())) {
                standingOn = craft;
                standingAt = craft.worldToModel(player.position());
            }
        }
    }
    private PathfinderControls() {}
}
