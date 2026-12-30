package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** The gentle pull over a rock of the belt. */
public final class RockPull {
    public static final double SHARE = 0.1;
    public static final double OVER = 128;

    public static Vec3 at(SpaceFrame.Slot slot, Vec3 local) {
        double share = share(slot, local);
        return share == 0 ? Vec3.ZERO : new Vec3(0, -11 * share, 0);
    }
    public static double share(Vec3 local) { return share(SpaceFrame.at(local), local); }
    public static double share(SpaceFrame.Slot slot, Vec3 local) {
        if (!RockSlots.is(slot)) return 0;
        int rock = RockSlots.rock(slot);
        if (rock < 0) return 0;
        double reach = 1.3 * Belt.size(rock) / 2 + 4;
        double dx = local.x - slot.middle().x, dy = local.y - slot.middle().y, dz = local.z - slot.middle().z;
        if (dx * dx + dz * dz > (reach + 16) * (reach + 16)) return 0;
        return dy > -reach - 8 && dy < reach + OVER ? SHARE : 0;
    }
    public static boolean over(Vec3 local) { return share(local) > 0; }
    public static boolean nearRock(Vec3 local) {
        var slot = SpaceFrame.at(local);
        int rock = RockSlots.rock(slot);
        if (rock < 0) return false;
        return local.distanceTo(slot.middle()) < 1.3 * Belt.size(rock) / 2 + 400;
    }
    private RockPull() {}
}
