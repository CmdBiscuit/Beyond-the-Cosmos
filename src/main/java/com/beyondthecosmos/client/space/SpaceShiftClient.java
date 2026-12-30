package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.client.space.sable.SableShift;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** A group moved from one slot of space's dimension to another, in the player's game. */
public final class SpaceShiftClient {
    @Nullable private static volatile SpaceShift.Moved waiting;
    public static int shifts;
    public static Vec3 lastBy = Vec3.ZERO;
    public static long lastAt;

    public static void received(SpaceShift.Moved moved) {
        if (moved.withPlayer()) { waiting = moved; return; }
        crafts(moved);
        var player = Minecraft.getInstance().player;
        var vehicle = player == null ? null : player.getVehicle();
        if (vehicle == null) return;
        boolean carried = Arrays.stream(moved.things()).anyMatch(number -> number == vehicle.getId());
        boolean seated = !carried && sable() && SableShift.seatedOn(player, moved.crafts());
        if (!carried && !seated) return;
        Vec3 by = moved.by();
        if (seated) moveBy(player, by);
        if (carried) AheadChunks.slotMove(player.clientLevel, player.position());
        SpaceFrameCamera.shifted(by);
        SpaceSunlight.shifted(by);
        CosmosTravelView.shifted();
        shifts++;
        lastBy = by;
        lastAt = System.nanoTime();
    }
    private static void notTheMove() {
        if (sable()) SableEva.movedByServer();
    }
    private static void moveBy(Entity entity, Vec3 by) {
        entity.setPos(entity.getX() + by.x, entity.getY() + by.y, entity.getZ() + by.z);
        entity.xo += by.x; entity.yo += by.y; entity.zo += by.z;
        entity.xOld += by.x; entity.yOld += by.y; entity.zOld += by.z;
    }

    @Nullable
    public static Vec3 waitingBy() {
        var moved = waiting;
        return moved == null ? null : moved.by();
    }

    public static void teleported(ClientboundPlayerPositionPacket packet) {
        var moved = waiting;
        if (moved == null) { notTheMove(); return; }
        var relative = packet.getRelativeArguments();
        Vec3 by = moved.by();
        if (!relative.contains(RelativeMovement.X) || !relative.contains(RelativeMovement.Y) || !relative.contains(RelativeMovement.Z)
                || Math.abs(packet.getX() - by.x) > 1.0E-6 || Math.abs(packet.getY() - by.y) > 1.0E-6 || Math.abs(packet.getZ() - by.z) > 1.0E-6) { notTheMove(); return; }
        waiting = null;
        crafts(moved);
        var player = Minecraft.getInstance().player;
        if (player != null && (!sable() || !SableCrew.aboard(player)))
            AheadChunks.slotMove(player.clientLevel, player.position());
        Vec3 moved0 = new Vec3(packet.getX(), packet.getY(), packet.getZ());
        SpaceCarry.shifted(moved0, moved.dv());
        SpaceFrameCamera.shifted(moved0);
        SpaceSunlight.shifted(moved0);
        if (sable()) SableCrew.shifted(by);
        CosmosTravelView.shifted();
        shifts++;
        lastBy = by;
        lastAt = System.nanoTime();
    }

    private static void crafts(SpaceShift.Moved moved) {
        if (sable() && !moved.crafts().isEmpty()) SableShift.moved(moved);
        things(moved);
    }

    private static void things(SpaceShift.Moved moved) {
        var level = Minecraft.getInstance().level;
        if (level == null || moved.things().length == 0) return;
        Vec3 by = moved.by();
        for (int number : moved.things()) {
            var thing = level.getEntity(number);
            if (thing == null) continue;
            if (moved.dv().lengthSqr() > 0 && !(thing instanceof PathfinderEntity))
                thing.setDeltaMovement(thing.getDeltaMovement().add(moved.dv()));
            boolean own = thing.isControlledByLocalInstance();
            double toX = thing.lerpTargetX() + by.x, toY = thing.lerpTargetY() + by.y, toZ = thing.lerpTargetZ() + by.z;
            float yRot = thing.lerpTargetYRot(), xRot = thing.lerpTargetXRot();
            moveBy(thing, by);
            Vec3 base = thing.getPositionCodec().getBase();
            thing.syncPacketPositionCodec(base.x + by.x, base.y + by.y, base.z + by.z);
            if (!own) thing.lerpTo(toX, toY, toZ, yRot, xRot, 3);
            for (var rider : thing.getPassengers()) moveBy(rider, by);
            thingsMoved++;
        }
    }
    public static int thingsMoved;

    private static Boolean sable;
    private static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }

    private SpaceShiftClient() {}
}
