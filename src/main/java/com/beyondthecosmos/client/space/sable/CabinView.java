package com.beyondthecosmos.client.space.sable;

import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.UUID;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The view from a craft's cabin goes on in it across the edge of space. */
public final class CabinView {
    private static final double WINDOW = 2, SPRING = 9;
    private static final double FAR = 4;
    private static final int SETTLED = 2;

    @Nullable private static UUID craft;
    @Nullable private static ResourceKey<Level> world;
    private static Vec3 shown = Vec3.ZERO;
    private static boolean seated;
    private static long at;
    private static long crossed;
    private static int backSince = -1;
    private static Vec3 off = Vec3.ZERO, going = Vec3.ZERO;

    @Nullable public static Vec3 place(LocalPlayer player, Vec3 camera, float partial) {
        long now = System.nanoTime();
        double since = (now - at) / 1.0E9;
        var dimension = player.level().dimension();
        if (!dimension.equals(world)) {
            crossed = craft != null && since < 3 ? now : 0;
            backSince = -1;
            off = going = Vec3.ZERO;
            world = dimension;
        }
        UUID aboard = SableCrew.craftAboard(player);
        if (crossed != 0 && now - crossed > WINDOW * 1.0E9) crossed = 0;
        UUID id = crossed != 0 ? craft : aboard;
        if (id == null || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(id) instanceof ClientSubLevel on) || on.isRemoved()) return null;
        Pose3dc pose = on.renderPose(partial);
        Vec3 here = pose.transformPositionInverse(camera);
        if (crossed != 0) {
            boolean back = seated ? player.isPassenger()
                    : id.equals(aboard) && ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() == null;
            if (!back) backSince = -1;
            else if (backSince < 0) backSince = player.tickCount;
            at = now;
            if (backSince < 0 || player.tickCount - backSince < SETTLED) return pose.transformPosition(shown);
            crossed = 0;
            off = shown.subtract(here);
            if (off.length() > FAR) off = Vec3.ZERO;
        } else if (!id.equals(craft) || since > 3) off = going = Vec3.ZERO;
        else if (!off.equals(Vec3.ZERO)) come(Math.min(since, 0.1));
        craft = id;
        shown = here.add(off);
        seated = player.isPassenger();
        at = now;
        return off.equals(Vec3.ZERO) ? null : pose.transformPosition(shown);
    }
    private static void come(double seconds) {
        double fade = Math.exp(-SPRING * seconds);
        Vec3 push = going.add(off.scale(SPRING));
        off = off.add(push.scale(seconds)).scale(fade);
        going = going.subtract(push.scale(SPRING * seconds)).scale(fade);
        if (off.lengthSqr() < 1.0E-8) off = going = Vec3.ZERO;
    }

    private CabinView() {}
}
