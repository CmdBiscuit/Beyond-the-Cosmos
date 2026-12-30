package com.beyondthecosmos.space;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;

/** On-rails warp for what is out in space. */
public final class Rails {
    public static final int WAIT = 5, THRUST = 6, AIR = 7, HEIGHT = 8, LOW = 9;

    private static volatile boolean wanted;
    static void want(boolean now) {
        if (wanted && !now) { SEEN.clear(); ready = false; riding = List.of(); }
        wanted = now;
    }
    static final double EXACT = 0.002;
    static boolean riding(SpaceFrame.Slot slot) {
        for (Riding each : riding) if (each.slot().equals(slot)) return true;
        return false;
    }
    static boolean wanted() { return wanted || always; }
    public static volatile boolean always = Boolean.getBoolean("beyondthecosmos.railsAlways");

    record Riding(SpaceFrame.Slot slot, boolean players, String name) {}
    private static volatile List<Riding> riding = List.of();
    private static volatile boolean ready;
    private static volatile int why = WAIT;
    private static volatile String whyFor = "";
    static boolean ready() { return ready; }
    static int why() { return why; }
    static String whyFor() { return whyFor; }
    static void found(List<Riding> onRails, boolean all, int reason, String craft) {
        riding = List.copyOf(onRails);
        ready = all;
        why = reason;
        whyFor = craft;
    }

    private record Seen(long time, Vec3 velocity, Vec3 place) {}
    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    static Boolean pushed(UUID key, long time, Vec3 place, Vec3 velocity) {
        Seen before = SEEN.put(key, new Seen(time, velocity, place));
        if (before == null || time <= before.time || time - before.time > 40) return null;
        double seconds = (time - before.time) / 20.0;
        Vec3 pull = Gravity.at(before.place, before.velocity, before.time);
        return velocity.subtract(before.velocity).subtract(pull.scale(seconds)).length() > 0.5;
    }
    static void forget(UUID key) { SEEN.remove(key); }

    private static CelestialBody ended;
    private static String endedFor = "";
    private static volatile String lastEnd = "";
    public static String lastEnd() { return lastEnd; }
    static CelestialBody ended() { return ended; }
    static String endedFor() { return endedFor; }
    private static int held;
    private static String heldFor = "";
    static int held() { return held; }
    static String heldFor() { return heldFor; }
    private static final int LOOK = 5_000;

    static int cap(double spaceTime, int asked) {
        double most = capRate(spaceTime, TimeWarp.rails(asked));
        int level = 0;
        while (level < asked && TimeWarp.rails(level + 1) <= most) level++;
        return level;
    }
    static double capRate(double spaceTime, double asked) {
        ended = null;
        held = 0;
        heldFor = "";
        double most = asked;
        for (Riding each : riding) {
            var railed = each.slot().rail();
            if (railed == null) continue;
            Rail rail = railed.rail();
            double allowed = asked;
            if (each.players()) {
                double byHeight = Rail.round(rail.place(spaceTime), spaceTime) / 140;
                if (byHeight < allowed) { allowed = byHeight; if (allowed < most) { held = HEIGHT; heldFor = ""; } }
            }
            double ahead = spaceTime + Math.max(400, 100 * allowed);
            rail.ahead(ahead, LOOK);
            rail.forget(spaceTime);
            String craft = each.players() ? "" : each.name();
            double worked = rail.worked();
            if (worked < ahead) {
                double byLook = (worked - spaceTime) / 60;
                if (byLook < allowed) { allowed = byLook; if (allowed < most) { held = WAIT; heldFor = ""; } }
            }
            double low = rail.low();
            if (low < Double.POSITIVE_INFINITY) {
                double byLow = (low - spaceTime) / 60;
                if (byLow < allowed) { allowed = byLow; if (allowed < most) { held = LOW; heldFor = craft; } }
                if (byLow < TimeWarp.rails(1)) { ended = rail.lowWorld(); endedFor = each.name(); lastEnd = ended.id() + ":" + endedFor; }
            }
            most = Math.min(most, allowed);
        }
        return most;
    }
    public static List<SpaceFrame.Slot> inUse() {
        List<SpaceFrame.Slot> slots = new ArrayList<>();
        for (Riding each : riding) slots.add(each.slot());
        return slots;
    }
    public static boolean asked() { return wanted; }
    public static boolean allOn() { return ready; }

    static void stopped() { wanted = false; ready = false; riding = List.of(); SEEN.clear(); ended = null; whyFor = ""; heldFor = ""; }

    private Rails() {}
}
