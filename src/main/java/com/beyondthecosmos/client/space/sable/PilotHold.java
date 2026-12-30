package com.beyondthecosmos.client.space.sable;

import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.space.sable.CabinEyes;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.UUID;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The one at a ship's controls keeps their place in its cabin in a world too. */
public final class PilotHold {
    private record Kept(UUID craft, Vec3 spot) {}
    @Nullable private static Kept kept;
    private static final double STRAY = 2000;
    private static final int STRAY_FOR = 20;
    private static int stray;

    public static boolean holds() { return kept != null; }

    public static void note(LocalPlayer player) {
        if (RocketControlClient.panel() == null) {
            if (CabinEyes.applies(player.level())) kept = null;
            return;
        }
        var freeze = (PlayerFreezeExtension) player;
        UUID frozen = freeze.sable$getFrozenToSubLevel();
        var anchor = frozen == null ? null : freeze.sable$getFrozenToSubLevelAnchor();
        if (anchor != null) kept = new Kept(frozen, new Vec3(anchor.x(), anchor.y(), anchor.z()));
        else if (CabinEyes.applies(player.level())) {
            UUID craft = SableCrew.heldCraft();
            Vec3 spot = craft == null || !craft.equals(SableCrew.lastHeldCraft()) ? null : SableCrew.lastHeldSpot();
            kept = spot == null ? null : new Kept(craft, spot);
        }
    }

    public static void tick(LocalPlayer player) {
        var panel = RocketControlClient.panel();
        if (panel == null || player.isPassenger() || player.getAbilities().flying || player.isSpectator() || player.isDeadOrDying()) {
            letGo(player);
            return;
        }
        if (((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null) return;
        if (!(SableCompanion.INSTANCE.getContaining(player.level(), panel) instanceof ClientSubLevel ship) || ship.isRemoved()) return;
        Pose3dc pose = ship.logicalPose();
        double eye = player.getEyeHeight();
        if (kept == null || !kept.craft().equals(ship.getUniqueId())) {
            if (SableCompanion.INSTANCE.getTrackingSubLevel(player) != ship) { kept = null; return; }
            double half = player.getBbHeight() / 2;
            kept = new Kept(ship.getUniqueId(), pose.transformPositionInverse(player.position().add(0, half, 0)).subtract(0, half, 0));
        }
        Vec3 place = pose.transformPosition(kept.spot().add(0, eye, 0)).subtract(0, eye, 0);
        if (place.distanceTo(player.position()) > STRAY && stray++ < STRAY_FOR) return;
        stray = 0;
        player.setPos(place);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(ship);
    }

    private static void letGo(LocalPlayer player) {
        Kept was = kept;
        kept = null;
        stray = 0;
        if (was == null || player.isPassenger() || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(was.craft()) instanceof ClientSubLevel ship) || ship.isRemoved()) return;
        double half = player.getBbHeight() / 2;
        Vec3 place = ship.logicalPose().transformPosition(was.spot().add(0, half, 0)).subtract(0, half, 0);
        if (place.distanceTo(player.position()) < 3) player.setPos(place);
    }

    private PilotHold() {}
}
