package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.space.CelestialBodies;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Where Minecraft keeps a player aboard a craft in space. */
public final class CabinEyes {
    public static boolean applies(Level level) { return level.dimension().equals(CelestialBodies.SPACE); }

    public static Vec3 place(Player player, Pose3dc pose, Vec3 spot) {
        if (!applies(player.level())) return pose.transformPosition(spot);
        double eye = player.getEyeHeight();
        return pose.transformPosition(spot.add(0, eye, 0)).subtract(0, eye, 0);
    }
    public static Vec3 feet(Player player, Pose3dc pose, Vec3 place) {
        if (!applies(player.level())) return pose.transformPositionInverse(place);
        double eye = player.getEyeHeight();
        return pose.transformPositionInverse(place.add(0, eye, 0)).subtract(0, eye, 0);
    }
    public static Vector3d place(Player player, Pose3dc pose, Vector3d spot) { return vector(place(player, pose, new Vec3(spot.x, spot.y, spot.z))); }
    public static Vector3d feet(Player player, Pose3dc pose) { return vector(feet(player, pose, player.position())); }
    private static Vector3d vector(Vec3 v) { return new Vector3d(v.x, v.y, v.z); }

    private CabinEyes() {}
}
