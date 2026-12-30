package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

public final class OldLayout {
    public static final String NOTE = BeyondTheCosmos.MOD_ID + ":layout";
    public static final int NOW = 7;
    public record Layout(double size, double moonOrbit, double apart, double outer) {}
    private static final Layout GROWN = new Layout(36, 60, 20, 36);
    private static final Layout FARTHER = new Layout(36, 60, 60, 36);
    private static final Layout KSP_INNER = new Layout(CelestialBody.ROUND_SIZE, CelestialBody.ROUND_MOON_ORBIT, CelestialBodies.ROUND_DISTANCE,
            CelestialBody.OUTER_SIZE);
    private static final Layout KSP = new Layout(CelestialBody.ROUND_SIZE, CelestialBody.ROUND_MOON_ORBIT, CelestialBodies.ROUND_DISTANCE,
            CelestialBody.ROUND_SIZE);
    private static final Layout FIRST_CUBES = new Layout(1, 1, 1, 1);
    private static final Layout[] ROUND_LAYOUTS = {null, new Layout(6, 3, 1, 6), new Layout(12, 12, 4, 12), GROWN, GROWN, FARTHER, KSP_INNER, KSP};
    private static final Layout[] CUBE_LAYOUTS = {null, FIRST_CUBES, FIRST_CUBES, FIRST_CUBES, GROWN, FARTHER, KSP_INNER, KSP};
    static double grown(CelestialBody world, int from) {
        var then = layout(from);
        return CelestialBodies.sizeFactor(world) / (CelestialBodies.grewLast(world) ? then.outer() : then.size());
    }
    private static double strengthened(CelestialBody world, double grow) {
        return CelestialBodies.giant(world) || world == CelestialBodies.GARGANTUA || CelestialBodies.wormhole(world) ? grow : grow * grow;
    }
    public static int noted(CompoundTag notes) { return notes.contains(NOTE) ? notes.getInt(NOTE) : 1; }
    public static Layout layout(int number) { return (PlanetShape.round() ? ROUND_LAYOUTS : CUBE_LAYOUTS)[Math.clamp(number, 1, NOW)]; }
    public static boolean same(int from) { return layout(from).equals(layout(NOW)); }

    public record Moved(Vec3 at, Vec3 velocity, String around) {}
    public record Put(Vec3 at, Vec3 velocity, SpaceFrame.Slot slot, String around, boolean placed) {}

    private static final TicketType<ChunkPos> TICKET = TicketType.create("beyondthecosmos_layout", Comparator.comparingLong(ChunkPos::toLong), 200);
    public static int players, pathfinders;

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
    public static final class Login {
        @SubscribeEvent public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player) || !player.level().dimension().equals(CelestialBodies.SPACE)) return;
            if (PlanetShape.pending()) return;
            var data = SpaceTravel.data(player);
            int from = noted(data);
            if (from >= NOW || player.isSpectator() || inPlots(player) || Crafts.held(player)) return;
            if (player.getRootVehicle() instanceof PathfinderEntity craft) {
                if (!craft.getPersistentData().contains(NOTE)) Pathfinders.moveOut(craft, from);
            } else if (!player.isPassenger()) moveOut(player, from);
            data.putInt(NOTE, NOW);
        }
        private Login() {}
    }
    public static boolean inPlots(ServerPlayer player) { return player.getX() >= SpaceSlots.PLOT_CORNER && player.getZ() >= SpaceSlots.PLOT_CORNER; }
    public static void moveOut(ServerPlayer player, int from) {
        ServerLevel space = player.serverLevel();
        Vec3 at = player.position();
        double time = space.getGameTime();
        var put = put(space.getServer(), SpaceFrame.at(at), at, player.getDeltaMovement().scale(20), time, from);
        if (put == null) return;
        if (put.placed()) {
            holdChunks(space, put.at());
            player.connection.teleport(put.at().x, put.at().y, put.at().z, player.getYRot(), player.getXRot());
            player.fallDistance = 0;
            SpaceShift.movedNow(player.getUUID(), space.getGameTime());
        }
        player.setDeltaMovement(put.velocity().scale(1 / 20.0));
        player.hurtMarked = true;
        players++;
        BeyondTheCosmos.LOGGER.info("Moved {} out with the worlds round {} (from layout {}): {} -> {} in slot {}", player.getName().getString(), put.around(), from,
                at, put.at(), put.slot().id());
    }
    public static void holdChunks(ServerLevel level, Vec3 at) {
        int cx = SectionPos.blockToSectionCoord(at.x), cz = SectionPos.blockToSectionCoord(at.z);
        var chunks = level.getChunkSource();
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int z = cz - 1; z <= cz + 1; z++) {
                var pos = new ChunkPos(x, z);
                chunks.addRegionTicket(TICKET, pos, 2, pos);
            }
        level.getChunk(cx, cz);
    }

    @Nullable public static Put put(MinecraftServer server, SpaceFrame.Slot slot, Vec3 local, Vec3 velocity, double time, int from) {
        if (same(from)) return null;
        SpaceFrame.Slot was = from < 7 ? slotThen(server, local) : slot;
        if (was.follows() != null) return grownRound(server, was, slot, local, velocity, time, from);
        if (was.deep()) return deepThen(server, was, slot, local, velocity, time, from);
        Vec3 truly = was.toTrue(local, time), going = was.trueVelocity(velocity, time);
        var moved = moved(truly, going, time, from);
        if (moved.at().distanceToSqr(truly) < 1 && moved.velocity().distanceToSqr(going) < 1.0E-4 && sameSquare(was, slot)) return null;
        return putAt(server, moved.at(), moved.velocity(), time, moved.around(), local);
    }
    @Nullable private static Put putAt(MinecraftServer server, Vec3 at, Vec3 velocity, double time, String around, Vec3 from) {
        SpaceFrame.Slot to = DeepSpace.slotFor(server, at, time);
        if (to == null) {
            BeyondTheCosmos.LOGGER.warn("Nothing moved out with the worlds from {}: every slot of deep space is in use", from);
            return null;
        }
        return new Put(to.toLocal(at, time), to.localVelocity(velocity, time), to, around, true);
    }
    private static boolean sameSquare(SpaceFrame.Slot a, SpaceFrame.Slot b) {
        return a.id().equals(b.id()) && a.middle().equals(b.middle()) && a.reach() == b.reach();
    }
    @Nullable private static Put grownRound(MinecraftServer server, SpaceFrame.Slot was, SpaceFrame.Slot now, Vec3 local, Vec3 velocity, double time, int from) {
        CelestialBody planet = was.follows();
        if (planet == null || was.rail() != null) return null;
        double grow = grown(planet, from);
        if (Math.abs(grow - 1) < 1.0E-9 && sameSquare(was, now)) return null;
        Vec3 center = planet.center(time), going = planet.orbitalVelocity(time).scale(20);
        Moved moved = round(planet, center.add(local.subtract(was.middle())), going.add(velocity), center, going, time, from, grow);
        return putAt(server, moved.at(), moved.velocity(), time, planet.id(), local);
    }
    private static Moved round(CelestialBody world, Vec3 at, Vec3 velocity, Vec3 centerThen, Vec3 velocityThen, double time, int from, double grow) {
        Vec3 off = at.subtract(centerThen), against = velocity.subtract(velocityThen);
        double strength = strengthened(world, grow), k = grow;
        if (!CelestialBodies.wormhole(world)) k = clearOfAir(world, Orbit.of(Gravity.mu(world) / strength, off, against), from, grow, Gravity.near(world, time));
        return new Moved(world.center(time).add(off.scale(k)), world.orbitalVelocity(time).scale(20).add(against.scale(Math.sqrt(strength / k))), world.id());
    }
    @Nullable private static Put deepThen(MinecraftServer server, SpaceFrame.Slot was, SpaceFrame.Slot now, Vec3 local, Vec3 velocity, double time, int from) {
        Vec3 here = was.toTrue(local, time), going = was.trueVelocity(velocity, time);
        int seen = Math.max(from, 4), relayed = SpaceSlots.relayedFrom(server);
        Moved moved = null;
        if (was.rail() == null && relayed > 0 && seen >= relayed) {
            Vec3 truly = seen == relayed ? here.subtract(was.anchor()).add(SpaceSlots.anchorThen(server, was.anchor())) : here;
            moved = moved(truly, going, time, seen);
        }
        if (moved == null || moved.around().equals("sun")) {
            Vec3 speed = sunVelocity(going, time, seen);
            if (!sameSquare(was, now)) return putAt(server, here, speed, time, "sun", local);
            return speed.distanceToSqr(going) < 1.0E-4 ? null : new Put(local, was.localVelocity(speed, time), was, "sun", false);
        }
        if (moved.at().distanceToSqr(here) < 1 && sameSquare(was, now))
            return moved.velocity().distanceToSqr(going) < 1.0E-4 ? null : new Put(local, was.localVelocity(moved.velocity(), time), was, moved.around(), false);
        return putAt(server, moved.at(), moved.velocity(), time, moved.around(), local);
    }
    static SpaceFrame.Slot slotThen(MinecraftServer server, Vec3 local) {
        SpaceFrame.Slot now = SpaceFrame.at(local);
        if (now == SpaceFrame.TEST) return now;
        double x = Math.abs(local.x), z = Math.abs(local.z);
        if (x < SquaresThen.EARTH_PART && z < SquaresThen.EARTH_PART) return SpaceFrame.EARTH;
        for (SpaceFrame.Slot slot : SquaresThen.ALL) if (slot.holds(local)) return slot;
        SpaceFrame.Slot rock = RockSlots.at(local);
        if (rock != null) return rock;
        if (x < SpaceSlots.INNER && z < SpaceSlots.INNER) return SpaceFrame.EARTH;
        for (SpaceFrame.Slot slot : SpaceFrame.deepSlots()) if (slot.holds(local)) return slot;
        for (SpaceFrame.Slot slot : SpaceSlots.retired(server)) if (slot.holds(local)) return slot;
        return SpaceFrame.EARTH;
    }
    static final class SquaresThen {
        static final double EARTH_PART = 21_500_000 - 2_400_000;
        private static final double GIANT_REACH = 2_900_000, REACH = 1_100_000, GIANT_OUT = EARTH_PART + GIANT_REACH;
        private static final double NEAR = EARTH_PART + REACH + 150_000, FAR = NEAR + 2 * REACH + 100_000;
        private static final double SOUTH = GIANT_OUT - GIANT_REACH - REACH - 150_000, NORTH = SOUTH - 2 * REACH - 100_000;
        private static final double JOVIAN_EAST = GIANT_REACH + REACH + 150_000, JOVIAN_WEST = JOVIAN_EAST + 2 * REACH + 100_000;
        private static final double MOUTH_SIDE = 2_400_000 + 150_000 + REACH, ROW_STEP = 2 * REACH + 150_000;
        static final List<SpaceFrame.Slot> ALL = List.of(SpaceFrame.MARS, SpaceFrame.VENUS, SpaceFrame.MERCURY,
                square(CelestialBodies.JUPITER, 0, GIANT_OUT, GIANT_REACH),
                square(CelestialBodies.CERES, -NEAR, NEAR, REACH), square(CelestialBodies.VESTA, -FAR, NEAR, REACH),
                square(CelestialBodies.PALLAS, -NEAR, FAR, REACH), square(CelestialBodies.HYGIEA, -FAR, FAR, REACH),
                square(CelestialBodies.SATURN, GIANT_OUT, -GIANT_OUT, GIANT_REACH),
                square(CelestialBodies.TITAN, NEAR, -SOUTH, REACH), square(CelestialBodies.RHEA, FAR, -SOUTH, REACH),
                square(CelestialBodies.IAPETUS, NEAR, -NORTH, REACH), square(CelestialBodies.DIONE, FAR, -NORTH, REACH),
                square(CelestialBodies.IO, -JOVIAN_EAST, NEAR, REACH), square(CelestialBodies.EUROPA, -JOVIAN_WEST, NEAR, REACH),
                square(CelestialBodies.GANYMEDE, -JOVIAN_EAST, FAR, REACH), square(CelestialBodies.CALLISTO, -JOVIAN_WEST, FAR, REACH),
                square(CelestialBodies.WORMHOLE, NEAR, -MOUTH_SIDE, REACH), square(CelestialBodies.FAR_WORMHOLE, -NEAR, MOUTH_SIDE, REACH),
                square(CelestialBodies.PANTAGRUEL, -NEAR, MOUTH_SIDE + ROW_STEP, REACH),
                square(CelestialBodies.PANURGE, -NEAR, MOUTH_SIDE + 2 * ROW_STEP, REACH),
                square(CelestialBodies.THELEME, -NEAR, MOUTH_SIDE + 3 * ROW_STEP, REACH));
        private static SpaceFrame.Slot square(CelestialBody world, double x, double z, double reach) {
            return new SpaceFrame.Slot(world.id(), new Vec3(x, 0, z), reach, Vec3.ZERO, world);
        }
        private SquaresThen() {}
    }
    private static double clearOfAir(CelestialBody world, Orbit orbit, int from, double k, double most) {
        Atmosphere.Kind kind = Atmosphere.kindOf(world);
        double lowest = orbit.lowest(), highest = orbit.highest(), grow = grown(world, from);
        if (kind == null || Math.abs(grow - 1) < 1.0E-9 || !(lowest > 0) || !Double.isFinite(highest)) return k;
        double halfThen = world.halfSize() / grow, scaleThen = world.surfaceScale() * grow;
        if (lowest < halfThen + Atmosphere.topAt(kind, halfThen, scaleThen, Atmosphere.setExit(kind))) return k;
        double needed = (world.halfSize() + 1.05 * Atmosphere.top(kind)) / lowest;
        return needed > k && highest * needed < most ? needed : k;
    }
    public static Moved moved(Vec3 at, Vec3 velocity, double time, int from) {
        Moved outer = outerMoved(at, velocity, time, from);
        if (outer != null) return outer;
        var then = layout(from);
        if (sameInner(from)) {
            if (at.distanceTo(moonThen(from, time)) < moonReachThen(from)) return new Moved(at, velocity, "moon");
            CelestialBody ruled = ruledThen(at, time, from);
            return new Moved(at, velocity, ruled == null ? "sun" : ruled.id());
        }
        double grow = CelestialBody.ROUND_SIZE / then.size(), faster = Math.sqrt(grow);
        Vec3 moonThen = moonThen(from, time);
        if (at.distanceTo(moonThen) < moonReachThen(from)) {
            var moon = CelestialBodies.MOON;
            Vec3 moonVelocityThen = moonThen(from, time + 0.5).subtract(moonThen(from, time - 0.5)).scale(20);
            return new Moved(moon.center(time).add(at.subtract(moonThen).scale(grow)),
                    moon.orbitalVelocity(time).scale(20).add(velocity.subtract(moonVelocityThen).scale(faster)), "moon");
        }
        CelestialBody ruled = ruledThen(at, time, from);
        if (ruled == CelestialBodies.EARTH) {
            double k = earthGrowth(at, velocity, from, grow);
            k = clearOfAir(ruled, Orbit.of(earthMuThen(from), at, velocity), from, k, Gravity.NEAR * earthReachThen(NOW));
            return new Moved(at.scale(k), velocity.scale(grow / Math.sqrt(k)), "earth");
        }
        if (ruled != null) {
            Vec3 planetThen = planetThen(ruled, from, time);
            Vec3 planetVelocityThen = planetThen(ruled, from, time + 0.5).subtract(planetThen(ruled, from, time - 0.5)).scale(20);
            Vec3 off = at.subtract(planetThen), against = velocity.subtract(planetVelocityThen);
            double k = clearOfAir(ruled, Orbit.of(Gravity.mu(ruled) / (grow * grow), off, against), from, grow, Gravity.near(ruled, time));
            return new Moved(ruled.center(time).add(off.scale(k)),
                    ruled.orbitalVelocity(time).scale(20).add(against.scale(grow / Math.sqrt(k))), ruled.id());
        }
        Vec3 sunThen = sunThen(from, time), sunNow = CelestialBodies.sunPosition(time);
        double apart = CelestialBodies.ROUND_DISTANCE / then.apart();
        return new Moved(clear(sunNow.add(at.subtract(sunThen).scale(apart)), time), sunVelocity(velocity, time, from), "sun");
    }
    public static Vec3 sunVelocity(Vec3 velocity, double time, int from) {
        var then = layout(from);
        double grow = CelestialBody.ROUND_SIZE / then.size(), apart = CelestialBodies.ROUND_DISTANCE / then.apart();
        Vec3 sunVelocityThen = sunThen(from, time + 0.5).subtract(sunThen(from, time - 0.5)).scale(20);
        Vec3 sunVelocityNow = CelestialBodies.sunPosition(time + 0.5).subtract(CelestialBodies.sunPosition(time - 0.5)).scale(20);
        return sunVelocityNow.add(velocity.subtract(sunVelocityThen).scale(Math.sqrt(grow * grow / apart)));
    }
    public static Vec3 anchorMoved(Vec3 anchor, double time, int from) {
        double apart = CelestialBodies.ROUND_DISTANCE / layout(from).apart();
        Vec3 now = CelestialBodies.sunPosition(time).add(anchor.subtract(sunThen(from, time)).scale(apart));
        return new Vec3(now.x, 0, now.z);
    }
    public static Vec3 anchorUnmoved(Vec3 anchor, double time, int from) {
        double apart = CelestialBodies.ROUND_DISTANCE / layout(from).apart();
        Vec3 then = sunThen(from, time).add(anchor.subtract(CelestialBodies.sunPosition(time)).scale(1 / apart));
        return new Vec3(then.x, 0, then.z);
    }
    private static boolean sameInner(int from) {
        var then = layout(from);
        var now = layout(NOW);
        return then.size() == now.size() && then.moonOrbit() == now.moonOrbit() && then.apart() == now.apart();
    }

    @Nullable private static Moved outerMoved(Vec3 at, Vec3 velocity, double time, int from) {
        if (from < 5 || from >= 7) return null;
        CelestialBody world = outerRuledThen(at, time, from);
        if (world == null) return null;
        Vec3 center = outerThen(world, from, time), going = outerThen(world, from, time + 0.5).subtract(outerThen(world, from, time - 0.5)).scale(20);
        return round(world, at, velocity, center, going, time, from, grown(world, from));
    }
    @Nullable private static CelestialBody outerRuledThen(Vec3 at, double time, int from) {
        double region = Gargantua.REGION / grown(CelestialBodies.GARGANTUA, from);
        if (at.distanceToSqr(Gargantua.ORIGIN) < region * region) {
            for (CelestialBody planet : CelestialBodies.GARGANTUA_PLANETS) if (withinThen(planet, at, time, from)) return planet;
            return CelestialBodies.GARGANTUA;
        }
        for (CelestialBody giant : List.of(CelestialBodies.JUPITER, CelestialBodies.SATURN)) {
            double reach = giantReachThen(giant);
            if (at.distanceToSqr(outerThen(giant, from, time)) >= reach * reach) continue;
            for (CelestialBody moon : CelestialBodies.PLANET_MOONS)
                if (orbitOf(moon).parent() == giant && withinThen(moon, at, time, from)) return moon;
            return giant;
        }
        return null;
    }
    private static double giantReachThen(CelestialBody giant) {
        boolean jupiter = giant == CelestialBodies.JUPITER;
        double share = jupiter ? 0.534 : 0.19325, distance = jupiter ? JupiterOrbit.jupiterRadius() : SaturnOrbit.saturnRadius();
        return Gravity.FAR * share * distance * FARTHER.apart() / CelestialBodies.ROUND_DISTANCE;
    }
    private static boolean withinThen(CelestialBody moon, Vec3 at, double time, int from) {
        MoonOrbit orbit = orbitOf(moon);
        CelestialBody parent = orbit.parent();
        double muThen = Gravity.mu(moon) / strengthened(moon, grown(moon, from));
        double parentMuThen = Gravity.mu(parent) / strengthened(parent, grown(parent, from));
        double reach = Gravity.FAR * radiusThen(moon, from) * Math.cbrt(muThen / (3 * parentMuThen));
        return at.distanceToSqr(outerThen(moon, from, time)) < reach * reach;
    }
    private static MoonOrbit orbitOf(CelestialBody moon) {
        MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
        return orbit != null ? orbit : CelestialBodies.gargantuaOrbit(moon.id());
    }
    private static double radiusThen(CelestialBody moon, int from) {
        MoonOrbit orbit = orbitOf(moon);
        CelestialBody parent = orbit.parent();
        double grow = grown(parent, from);
        return moon == CelestialBodies.IAPETUS && from < 7 ? CelestialBodies.IAPETUS_RADII_THEN * parent.halfSize() / grow : orbit.radius() / grow;
    }
    static Vec3 outerThen(CelestialBody body, int from, double time) {
        double earthRadius = sunDistanceThen(from), sunMu = Gravity.SUN_STRENGTH * earthMuThen(from);
        if (body == CelestialBodies.JUPITER) return JupiterOrbit.center(time, earthRadius, sunMu);
        if (body == CelestialBodies.SATURN) return SaturnOrbit.center(time, earthRadius, sunMu);
        if (body == CelestialBodies.GARGANTUA) return Gargantua.ORIGIN;
        if (body == CelestialBodies.WORMHOLE) return Gargantua.nearMouth(outerThen(CelestialBodies.SATURN, from, time),
                SaturnOrbit.yearAngle(time, earthRadius, sunMu), Gargantua.NEAR_MOUTH_OUT / grown(body, from));
        if (body == CelestialBodies.FAR_WORMHOLE) return Gargantua.farMouth(SaturnOrbit.yearAngle(time, earthRadius, sunMu),
                Gargantua.FAR_MOUTH_OUT / grown(body, from));
        MoonOrbit orbit = orbitOf(body);
        CelestialBody parent = orbit.parent();
        double radius = radiusThen(body, from);
        long period = Gravity.periodTicks(radius, Gravity.mu(parent) / strengthened(parent, grown(parent, from)));
        return outerThen(parent, from, time).add(orbit.fromParent(time, radius, period));
    }
    static Vec3 clear(Vec3 place, double time) {
        for (CelestialBody body : CelestialBodies.VISIBLE) place = clearOf(place, body.center(time), 1.5 * body.halfSize());
        return clearOf(place, CelestialBodies.sunPosition(time), 1.5 * CelestialBodies.sunHalfSize());
    }
    private static Vec3 clearOf(Vec3 place, Vec3 center, double least) {
        Vec3 off = place.subtract(center);
        double distance = off.length();
        if (distance >= least) return place;
        return center.add(distance < 1 ? new Vec3(least, 0, 0) : off.scale(least / distance));
    }

    @Nullable private static CelestialBody ruledThen(Vec3 at, double time, int from) {
        CelestialBody best = null;
        double strongest = 0;
        for (CelestialBody body : Gravity.PLANETS) {
            if (CelestialBodies.giant(body) || CelestialBodies.inBelt(body)) continue;
            double far = reachThen(body, from), distance2 = planetThen(body, from, time).distanceToSqr(at);
            if (distance2 >= far * far) continue;
            double pull = Gravity.mu(body) / Math.max(1, distance2);
            if (pull > strongest) { strongest = pull; best = body; }
        }
        return best;
    }
    public static Vec3 planetThen(CelestialBody body, int from, double time) {
        double earthRadius = sunDistanceThen(from), sunMu = Gravity.SUN_STRENGTH * earthMuThen(from);
        return switch (body.id()) {
            case "mars" -> MarsOrbit.center(time, earthRadius, sunMu);
            case "venus" -> VenusOrbit.center(time, earthRadius, sunMu);
            case "mercury" -> MercuryOrbit.center(time, earthRadius, sunMu);
            default -> Vec3.ZERO;
        };
    }
    public static double reachThen(CelestialBody body, int from) { return Gravity.FAR * Gravity.hill(body) * layout(from).apart() / CelestialBodies.ROUND_DISTANCE; }

    private static double earthGrowth(Vec3 at, Vec3 velocity, int from, double grow) {
        Orbit orbit = Orbit.of(earthMuThen(from), at, velocity);
        double highest = orbit.highest(), lowest = orbit.lowest();
        if (!Double.isFinite(highest) || highest <= 0) return grow;
        double fits = Gravity.NEAR * earthReachThen(NOW) / highest;
        if (fits >= grow) return grow;
        var earth = CelestialBodies.EARTH;
        return lowest * fits > 1.05 * (earth.halfSize() + earth.entryClearance()) ? fits : grow;
    }

    public static double earthMuThen(int from) {
        double size = CelestialBodies.EARTH.roundHalfSize() * layout(from).size() / CelestialBody.ROUND_SIZE;
        return Gravity.surfaceGravity(CelestialBodies.EARTH) * size * size;
    }
    private static double sunDistanceThen(int from) { return MarsOrbit.earthRadius() * layout(from).apart() / CelestialBodies.ROUND_DISTANCE; }
    private static double earthReachThen(int from) { return sunDistanceThen(from) * Math.cbrt(1 / (3 * Gravity.SUN_STRENGTH)); }
    private static double moonReachThen(int from) {
        return CelestialBodies.MOON_ORBIT_RADIUS * layout(from).moonOrbit() * Math.pow(Gravity.mu(CelestialBodies.MOON) / Gravity.mu(CelestialBodies.EARTH), 0.4);
    }
    public static Vec3 moonThen(int from, double time) {
        double radius = CelestialBodies.MOON_ORBIT_RADIUS * layout(from).moonOrbit();
        long month = Gravity.periodTicks(radius, earthMuThen(from));
        double angle = SpaceTime.phase(time + CelestialBodies.moonShift(), month), tilt = CelestialBodies.MOON_ORBIT_INCLINATION;
        double x = radius * Math.cos(angle);
        return new Vec3(x * Math.cos(tilt), x * Math.sin(tilt), -radius * Math.sin(angle));
    }
    public static Vec3 sunThen(int from, double time) {
        double distance = sunDistanceThen(from);
        long year = Gravity.periodTicks(distance, Gravity.SUN_STRENGTH * earthMuThen(from));
        double angle = SpaceTime.phase(time, year);
        return new Vec3(-distance * Math.cos(angle), 0, -distance * Math.sin(angle));
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
    public static final class Pathfinders {
        @SubscribeEvent public static void tick(ServerTickEvent.Pre event) {
            var space = event.getServer().getLevel(CelestialBodies.SPACE);
            if (space == null || PlanetShape.pending()) return;
            for (var craft : space.getEntities(EntityTypeTest.forClass(PathfinderEntity.class), each -> true)) {
                var data = craft.getPersistentData();
                if (data.contains(NOTE) && data.getInt(NOTE) >= NOW) continue;
                if (data.contains(NOTE)) moveOut(craft, data.getInt(NOTE));
                data.putInt(NOTE, NOW);
            }
        }
        static void moveOut(PathfinderEntity craft, int from) {
            craft.getPersistentData().putInt(NOTE, NOW);
            if (!(craft.level() instanceof ServerLevel space) || !space.dimension().equals(CelestialBodies.SPACE)) return;
            Vec3 at = craft.position();
            var put = put(space.getServer(), SpaceFrame.at(at), at, Vec3.ZERO, space.getGameTime(), from);
            if (put == null || !put.placed()) return;
            holdChunks(space, put.at());
            craft.teleportTo(put.at().x, put.at().y, put.at().z);
            for (var rider : craft.getPassengers()) if (rider instanceof ServerPlayer player) SpaceShift.movedNow(player.getUUID(), space.getGameTime());
            pathfinders++;
            BeyondTheCosmos.LOGGER.info("Moved a Pathfinder out with the worlds round {} (from layout {}, {} aboard): {} -> {} in slot {}", put.around(), from,
                    craft.getPassengers().size(), at, put.at(), put.slot().id());
        }
        private Pathfinders() {}
    }

    private OldLayout() {}
}
