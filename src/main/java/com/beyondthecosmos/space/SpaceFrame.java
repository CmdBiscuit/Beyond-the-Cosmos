package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where space's Minecraft dimension meets true space: step 1 of space without an edge. */
public final class SpaceFrame {
    public record Slot(String id, Vec3 middle, double reach, Vec3 anchor, @Nullable CelestialBody follows,
                       @Nullable Railed rail) {
        public Slot(String id, Vec3 middle, double reach, Vec3 anchor) { this(id, middle, reach, anchor, null, null); }
        public Slot(String id, Vec3 middle, double reach, Vec3 anchor, @Nullable CelestialBody follows) { this(id, middle, reach, anchor, follows, null); }
        public boolean still() { return follows == null && rail == null; }
        public boolean holds(Vec3 local) { return Math.abs(local.x - middle.x) <= reach && Math.abs(local.z - middle.z) <= reach; }
        public boolean deep() { return id.startsWith(SpaceSlots.PREFIX); }
        public Vec3 origin(double time) { return rail != null ? rail.origin(time) : follows == null ? anchor : follows.center(time); }
        public Vec3 velocity(double time) {
            return rail != null ? rail.velocity(time) : follows == null ? Vec3.ZERO : follows.orbitalVelocity(time);
        }
        public Vec3 acceleration(double time) {
            return rail != null ? rail.rail().acceleration(SpaceTime.at(time)) : follows == null ? Vec3.ZERO : Gravity.acceleration(follows, time);
        }
        public Vec3 toTrue(Vec3 local, double time) {
            if (rail != null) return local.subtract(middle).add(rail.origin(time));
            if (follows != null) return local.subtract(middle).add(follows.center(time));
            return middle == Vec3.ZERO && anchor == Vec3.ZERO ? local : local.subtract(middle).add(anchor);
        }
        public Vec3 toLocal(Vec3 truePlace, double time) {
            if (rail != null) return truePlace.subtract(rail.origin(time)).add(middle);
            if (follows != null) return truePlace.subtract(follows.center(time)).add(middle);
            return middle == Vec3.ZERO && anchor == Vec3.ZERO ? truePlace : truePlace.subtract(anchor).add(middle);
        }
        public Vec3 trueMotion(Vec3 motion, double time) { return still() ? motion : motion.scale(1 / own()).add(velocity(time)); }
        private double own() { return rail == null ? 1 : SpaceTime.rate(); }
        public Vec3 localMotion(Vec3 motion, double time) { return still() ? motion : motion.subtract(velocity(time)).scale(own()); }
        public Vec3 trueVelocity(Vec3 velocity, double time) { return still() ? velocity : velocity.scale(1 / own()).add(velocity(time).scale(20)); }
        public Vec3 localVelocity(Vec3 velocity, double time) { return still() ? velocity : velocity.subtract(velocity(time).scale(20)).scale(own()); }
    }

    public record Railed(Rail rail, Vec3 offset, Vec3 drift, double since) {
        public Vec3 origin(double time) { return rail.place(SpaceTime.at(time)).subtract(offset).subtract(drift.scale(time - since)); }
        public Vec3 velocity(double time) { return rail.velocity(SpaceTime.at(time)).scale(1 / 20.0).subtract(drift.scale(1 / SpaceTime.rate())); }
    }

    public static final Slot EARTH = new Slot("earth", shift(), Double.POSITIVE_INFINITY, Vec3.ZERO);
    public static final double EARTH_HOLD = 11_000_000;
    public static final double EARTH_PART = 11_600_000;
    public static final Slot TEST = new Slot("earth-test", shift().add(-3_000_000, 0, -3_000_000), 800_000, Vec3.ZERO);
    private static volatile boolean testOpen;
    public static void openTest(boolean open) { testOpen = open; }

    public static final double PLANET_REACH = 2_400_000;
    public static final double PLANET_HOLD = 1_800_000;
    public static final double PLANET_OUT = 21_500_000;
    public static final Slot MARS = new Slot("mars", new Vec3(-PLANET_OUT, 0, 0), PLANET_REACH, Vec3.ZERO, CelestialBodies.MARS);
    public static final Slot VENUS = new Slot("venus", new Vec3(0, 0, -PLANET_OUT), PLANET_REACH, Vec3.ZERO, CelestialBodies.VENUS);
    public static final Slot MERCURY = new Slot("mercury", new Vec3(PLANET_OUT, 0, 0), PLANET_REACH, Vec3.ZERO, CelestialBodies.MERCURY);
    public static final double GIANT_REACH = 12_600_000, GIANT_HOLD = 11_900_000;
    public static final double GIANT_OUT = 29_980_000 - GIANT_REACH;
    public static final Slot JUPITER = new Slot("jupiter", new Vec3(-GIANT_OUT, 0, GIANT_OUT), GIANT_REACH, Vec3.ZERO, CelestialBodies.JUPITER);
    public static final Slot SATURN = new Slot("saturn", new Vec3(GIANT_OUT, 0, -GIANT_OUT), GIANT_REACH, Vec3.ZERO, CelestialBodies.SATURN);
    public static final double MOON_REACH = 1_600_000;
    private static final double SIDE_OUT = SpaceSlots.INNER - 150_000 - MOON_REACH, MOON_STEP = 2 * MOON_REACH + 150_000, SIDE_IN = SIDE_OUT - MOON_STEP;
    public static final double BELT_REACH = 1_100_000;
    private static final double BELT_STEP = 2 * BELT_REACH + 100_000, BELT_WEST_X = -(PLANET_OUT - PLANET_REACH) + BELT_REACH, BELT_EAST_X = BELT_WEST_X + BELT_STEP,
            BELT_OUT_Z = -(SpaceSlots.INNER - 150_000) + BELT_REACH, BELT_IN_Z = BELT_OUT_Z + BELT_STEP;
    public static final Slot CERES = new Slot("ceres", new Vec3(BELT_WEST_X, 0, BELT_IN_Z), BELT_REACH, Vec3.ZERO, CelestialBodies.CERES);
    public static final Slot VESTA = new Slot("vesta", new Vec3(BELT_EAST_X, 0, BELT_IN_Z), BELT_REACH, Vec3.ZERO, CelestialBodies.VESTA);
    public static final Slot PALLAS = new Slot("pallas", new Vec3(BELT_WEST_X, 0, BELT_OUT_Z), BELT_REACH, Vec3.ZERO, CelestialBodies.PALLAS);
    public static final Slot HYGIEA = new Slot("hygiea", new Vec3(BELT_EAST_X, 0, BELT_OUT_Z), BELT_REACH, Vec3.ZERO, CelestialBodies.HYGIEA);
    private static final double KRONIAN_NORTH = PLANET_REACH + 150_000 + MOON_REACH, KRONIAN_SOUTH = KRONIAN_NORTH + MOON_STEP;
    public static final Slot TITAN = new Slot("titan", new Vec3(SIDE_IN, 0, KRONIAN_NORTH), MOON_REACH, Vec3.ZERO, CelestialBodies.TITAN);
    public static final Slot RHEA = new Slot("rhea", new Vec3(SIDE_OUT, 0, KRONIAN_NORTH), MOON_REACH, Vec3.ZERO, CelestialBodies.RHEA);
    public static final Slot IAPETUS = new Slot("iapetus", new Vec3(SIDE_IN, 0, KRONIAN_SOUTH), MOON_REACH, Vec3.ZERO, CelestialBodies.IAPETUS);
    public static final Slot DIONE = new Slot("dione", new Vec3(SIDE_OUT, 0, KRONIAN_SOUTH), MOON_REACH, Vec3.ZERO, CelestialBodies.DIONE);
    private static final double JOVIAN_WEST = -(GIANT_OUT - GIANT_REACH) + 150_000 + MOON_REACH, JOVIAN_EAST = JOVIAN_WEST + MOON_STEP;
    public static final Slot IO = new Slot("io", new Vec3(JOVIAN_WEST, 0, SIDE_IN), MOON_REACH, Vec3.ZERO, CelestialBodies.IO);
    public static final Slot EUROPA = new Slot("europa", new Vec3(JOVIAN_EAST, 0, SIDE_IN), MOON_REACH, Vec3.ZERO, CelestialBodies.EUROPA);
    public static final Slot GANYMEDE = new Slot("ganymede", new Vec3(JOVIAN_WEST, 0, SIDE_OUT), MOON_REACH, Vec3.ZERO, CelestialBodies.GANYMEDE);
    public static final Slot CALLISTO = new Slot("callisto", new Vec3(JOVIAN_EAST, 0, SIDE_OUT), MOON_REACH, Vec3.ZERO, CelestialBodies.CALLISTO);
    private static final double GARGANTUAN_X = -(SpaceSlots.INNER - 150_000 - PLANET_REACH), GARGANTUAN_STEP = 2 * PLANET_REACH + 150_000;
    public static final Slot WORMHOLE = new Slot("wormhole", new Vec3(SIDE_IN, 0, KRONIAN_SOUTH + MOON_STEP), MOON_REACH, Vec3.ZERO, CelestialBodies.WORMHOLE);
    public static final Slot PANTAGRUEL = new Slot("pantagruel", new Vec3(GARGANTUAN_X, 0, -GARGANTUAN_STEP), PLANET_REACH, Vec3.ZERO, CelestialBodies.PANTAGRUEL);
    public static final Slot PANURGE = new Slot("panurge", new Vec3(GARGANTUAN_X, 0, -2 * GARGANTUAN_STEP), PLANET_REACH, Vec3.ZERO, CelestialBodies.PANURGE);
    public static final Slot THELEME = new Slot("theleme", new Vec3(GARGANTUAN_X, 0, -3 * GARGANTUAN_STEP), PLANET_REACH, Vec3.ZERO, CelestialBodies.THELEME);
    public static final Slot FAR_WORMHOLE = new Slot("far_wormhole", new Vec3(GARGANTUAN_X + PLANET_REACH + 150_000 + MOON_REACH, 0, -GARGANTUAN_STEP), MOON_REACH,
            Vec3.ZERO, CelestialBodies.FAR_WORMHOLE);
    public static double hold(Slot slot) {
        return slot.follows() != null && CelestialBodies.giant(slot.follows()) ? GIANT_HOLD : slot.reach() - (PLANET_REACH - PLANET_HOLD);
    }
    public static final List<Slot> PLANETS = List.of(MARS, VENUS, MERCURY, JUPITER, CERES, VESTA, PALLAS, HYGIEA, SATURN,
            TITAN, RHEA, IAPETUS, DIONE, IO, EUROPA, GANYMEDE, CALLISTO, WORMHOLE, FAR_WORMHOLE, PANTAGRUEL, PANURGE, THELEME);
    @Nullable
    public static CelestialBody world(Slot slot) {
        if (slot.follows() != null) return slot.follows();
        return slot.equals(EARTH) || slot.equals(TEST) ? CelestialBodies.EARTH : null;
    }

    private static volatile Slot[] deep = new Slot[0];
    public static void deepSlots(List<Slot> slots) { deep = slots.toArray(Slot[]::new); }
    public static List<Slot> deepSlots() { return List.of(deep); }

    public static Slot at(Vec3 local) {
        if (testOpen && TEST.holds(local)) return TEST;
        double x = Math.abs(local.x), z = Math.abs(local.z);
        if (x * x + z * z < EARTH_PART * EARTH_PART) return EARTH;
        for (Slot slot : PLANETS) if (slot.holds(local)) return slot;
        Slot rock = RockSlots.at(local);
        if (rock != null) return rock;
        if (x < SpaceSlots.INNER && z < SpaceSlots.INNER) return EARTH;
        for (Slot slot : deep) if (slot.holds(local)) return slot;
        return EARTH;
    }
    public static Slot of(CelestialBody body) {
        for (Slot slot : PLANETS) if (slot.follows() == body) return slot;
        return EARTH;
    }
    public static Slot forTrue(Vec3 truePlace, double time) {
        CelestialBody world = DeepSpace.home(truePlace, time);
        if (world == null && Gargantua.holds(truePlace)) return FAR_WORMHOLE;
        return world == null ? EARTH : of(world);
    }

    public static Vec3 toTrue(Vec3 local, double time) { return at(local).toTrue(local, time); }
    public static Vec3 toTrue(double x, double y, double z, double time) { return toTrue(new Vec3(x, y, z), time); }
    public static Vec3 toLocal(Vec3 truePlace, Vec3 near, double time) { return at(near).toLocal(truePlace, time); }
    public static Vec3 trueMotion(Vec3 motion, Vec3 local, double time) { return at(local).trueMotion(motion, time); }
    public static Vec3 localMotion(Vec3 motion, Vec3 local, double time) { return at(local).localMotion(motion, time); }
    public static Vec3 localCarry(Vec3 carry, double weight, Vec3 local, double time) {
        return carry.subtract(at(local).velocity(time).scale(Math.clamp(weight, 0, 1)));
    }

    /** How the worlds near a place in space carry a flyer along there, blocks a tick. */
    public static Vec3 carryAt(Vec3 local, double time) {
        Vec3 place = toTrue(local, time), carry = Vec3.ZERO;
        double weight = 0;
        for (var body : CelestialBodies.ALL) {
            carry = carry.add(body.carryVelocity(place, time));
            weight += body.carryWeight(place, time);
        }
        return localCarry(carry, weight, local, time);
    }

    public static volatile Vec3 quiet;
    public static final double QUIET_RADIUS = 300_000;

    public static Vec3 gravity(Vec3 local, Vec3 velocity, double time) {
        Vec3 calm = quiet;
        if (calm != null && local.distanceToSqr(calm) < QUIET_RADIUS * QUIET_RADIUS) return Vec3.ZERO;
        Slot slot = at(local);
        Vec3 pull = Gravity.at(slot.toTrue(local, time), slot.trueVelocity(velocity, time), time);
        return pull.subtract(slot.acceleration(time)).add(RockPull.at(slot, local));
    }

    public static boolean shifted() { return EARTH.middle() != Vec3.ZERO; }
    public static Slot byId(String id) {
        if (EARTH.id().equals(id)) return EARTH;
        if (TEST.id().equals(id)) return TEST;
        for (Slot slot : PLANETS) if (slot.id().equals(id)) return slot;
        for (Slot slot : deep) if (slot.id().equals(id)) return slot;
        for (Slot slot : RockSlots.all()) if (slot.id().equals(id)) return slot;
        return null;
    }

    private static Vec3 shift() {
        String value = System.getProperty("beyondthecosmos.spaceShift", "").trim();
        if (value.isEmpty()) return Vec3.ZERO;
        String[] parts = value.split(",");
        try {
            double x = Double.parseDouble(parts[0].trim()), z = parts.length > 1 ? Double.parseDouble(parts[parts.length - 1].trim()) : 0;
            if (x == 0 && z == 0) return Vec3.ZERO;
            BeyondTheCosmos.LOGGER.warn("Space's dimension shifted off true space by {}, {} for a test (beyondthecosmos.spaceShift)", x, z);
            return new Vec3(x, 0, z);
        } catch (NumberFormatException e) {
            BeyondTheCosmos.LOGGER.error("beyondthecosmos.spaceShift is not X,Z: {}", value);
            return Vec3.ZERO;
        }
    }

    private SpaceFrame() {}
}
