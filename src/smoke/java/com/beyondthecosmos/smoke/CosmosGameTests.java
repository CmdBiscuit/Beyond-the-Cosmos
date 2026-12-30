package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.ChunkSavePace;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.OldLayout;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.Rail;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceSections;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.world.CosmosContent;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CosmosGameTests {
    @GameTest(template = "empty", batch = "real_orbits")
    public static void leaving_a_worlds_reach_goes_round_the_sun(GameTestHelper helper) {
        var earth = CelestialBodies.EARTH;
        var moon = CelestialBodies.MOON;
        double muEarth = Gravity.mu(earth);
        double month = moon.orbitPeriodTicks();
        for (int i = 0; i < 8; i++) {
            double t = month * i / 8, speed = moon.orbitalVelocity(t).length() * 20, expected = Math.sqrt(muEarth / moon.center(t).length());
            helper.assertTrue(Math.abs(speed / expected - 1) < 0.002, "The Moon must go round Earth as fast as its pull needs: " + speed + " against " + expected);
        }
        double earthSpeed = CelestialBodies.sunPosition(0.5).subtract(CelestialBodies.sunPosition(-0.5)).length() * 20;
        double earthExpected = Math.sqrt(Gravity.sunMu() / MarsOrbit.earthRadius());
        helper.assertTrue(Math.abs(earthSpeed / earthExpected - 1) < 0.002, "Earth must go round the Sun as fast as its pull needs: " + earthSpeed + " against " + earthExpected);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Earth's year %d ticks at %.1f blocks a second, the Moon's month %d ticks at %.1f; Earth's reach %.0f (alone within %.0f)",
                MarsOrbit.earthYear(), earthSpeed, (long) month, Math.sqrt(muEarth / moon.center(0).length()),
                Gravity.far(earth, 0), Gravity.near(earth, 0)));
        double grown = Math.sqrt(CelestialBody.KSP_SCALE);
        double far = Gravity.far(earth, 0), low = 2 * earth.halfSize();
        Vec3 sunward = CelestialBodies.sunPosition(0).normalize(), ahead = new Vec3(-sunward.z, 0, sunward.x);
        Vec3[] sides = {sunward, sunward.scale(-1), ahead, ahead.scale(-1)};
        String[] names = {"sunward", "far side", "ahead", "behind"};
        for (int s = 0; s < 4; s++) for (double gentle : new double[] {2, 15}) {
            double vinf = gentle * grown;
            Vec3 at = sides[s].scale(low), prograde = new Vec3(0, 1, 0).cross(sides[s]).normalize();
            Vec3 velocity = prograde.scale(Math.sqrt(vinf * vinf + 2 * muEarth / low));
            boolean[] byMoon = {false};
            double[] state = follow(at, velocity, 0, 64 * 3600 * grown, (p, v, t) -> {
                if (moon.center(t).distanceTo(p) < Gravity.moonReach(t)) byMoon[0] = true;
                return p.length() > far * 1.001;
            });
            Vec3 out = new Vec3(state[0], state[1], state[2]), moving = new Vec3(state[3], state[4], state[5]);
            double t = state[6];
            helper.assertTrue(byMoon[0] || out.length() > far, "Leaving at " + vinf + " on the " + names[s] + " must get out of Earth's reach (at " + out.length() + " after " + t / 20 + " s)");
            if (out.length() <= far) {
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: leaving Earth on the %s at %.0f: swung by the Moon on the way, still in Earth's reach after %.0f s (%.0f out)",
                        names[s], vinf, t / 20, out.length()));
                continue;
            }
            double leaving = moving.length();
            double well = muEarth / far, energy = Math.abs(leaving * leaving - vinf * vinf) / 2;
            if (!byMoon[0]) helper.assertTrue(energy < 0.006 * well + 0.6 * vinf, "It must leave Earth's reach as fast as Kepler's orbit says: " + leaving + " for " + vinf + " on the " + names[s]);
            var sun = Gravity.sun(t);
            var round = Orbit.of(sun.mu(), out.subtract(sun.center()), moving.subtract(sun.velocity().scale(20)));
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: leaving Earth on the %s at %.0f: out after %.0f s at %.2f blocks a second%s, round the Sun %.0f to %.0f (e %.2f)",
                    names[s], vinf, t / 20, leaving, byMoon[0] ? " (swung by the Moon on the way)" : "", round.lowest(), round.highest(), round.eccentricity()));
            if (byMoon[0]) continue;
            if (gentle == 2) helper.assertTrue(round.closed() && round.lowest() > CelestialBodies.sunHalfSize(),
                    "A craft gently leaving Earth on the " + names[s] + " must go round the Sun: " + round.lowest() + " to " + round.highest());
        }
        double outside = far * 1.01, pass = 3 * earth.halfSize();
        Vec3 from = ahead.scale(Math.sqrt(outside * outside - pass * pass)).add(sunward.scale(pass)), toward = ahead.scale(-20);
        boolean cameIn = false;
        for (double start : new double[] {0, month / 3, 2 * month / 3, month / 6}) {
            double[] nearest = {Double.MAX_VALUE, 0, Double.NaN};
            boolean[] byMoon = {false};
            double down = 1.8 * earth.halfSize();
            follow(from, toward, start, 75 * 3600, (p, v, t) -> {
                if (moon.center(t).distanceTo(p) < Gravity.moonReach(t)) byMoon[0] = true;
                if (Double.isNaN(nearest[2]) && p.length() < far) nearest[2] = v.length();
                if (p.length() < nearest[0]) { nearest[0] = p.length(); nearest[1] = v.length(); }
                return p.length() < down || p.length() > far && !Double.isNaN(nearest[2]) && p.length() > nearest[0] * 1.5;
            });
            double crossed = nearest[2], kepler = Math.sqrt(crossed * crossed + 2 * muEarth / nearest[0]);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: coming into Earth's reach at %.2f from game time %.0f: at its nearest (%.0f) going %.1f, %.1f by Kepler%s",
                    crossed, start, nearest[0], nearest[1], kepler, byMoon[0] ? "; swung by the Moon on the way" : ""));
            if (byMoon[0]) continue;
            cameIn = true;
            helper.assertTrue(Math.abs(nearest[1] / kepler - 1) < 0.01, "Coming in at " + crossed + ", at its nearest (" + nearest[0] + ") it must go as fast as from far away: "
                    + nearest[1] + " against " + kepler);
            break;
        }
        helper.assertTrue(cameIn, "Coming into Earth's reach must be tried once clear of the Moon");
        double apo = 3 * far, a = (low + apo) / 2;
        Vec3 bound = new Vec3(0, 1, 0).cross(sides[1]).normalize().scale(Math.sqrt(muEarth * (2 / low - 1 / a)));
        boolean clear = false;
        for (double start : new double[] {0, month / 3, 2 * month / 3}) {
            double[] farthest = {0}, lowest = {Double.MAX_VALUE};
            boolean[] byMoon = {false};
            follow(sides[1].scale(low), bound, start, 7 * 24 * 3600, (p, v, t) -> {
                if (moon.center(t).distanceTo(p) < Gravity.moonReach(t)) byMoon[0] = true;
                farthest[0] = Math.max(farthest[0], p.length());
                boolean back = farthest[0] > Gravity.near(earth, t);
                if (back) lowest[0] = Math.min(lowest[0], p.length());
                return p.length() > far || p.length() < earth.halfSize() || back && p.length() < 2 * low && v.dot(p) > 0;
            });
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: bound to Earth (Kepler's highest point %.0f), from game time %.0f it turned back %.0f out"
                    + " and came back down to %.0f (began %.0f)%s", apo, start, farthest[0], lowest[0], low, byMoon[0] ? "; swung by the Moon on the way" : ""));
            if (byMoon[0]) continue;
            clear = true;
            helper.assertTrue(farthest[0] < far, "An orbit bound to Earth must stay within its reach: it got " + farthest[0] + " out (reach " + far + ")");
            helper.assertTrue(Math.abs(lowest[0] - low) < 0.02 * low, "An orbit bound to Earth must come back to its lowest point, its way round kept: " + lowest[0] + " against " + low);
            break;
        }
        helper.assertTrue(clear, "An orbit bound to Earth must be tried once clear of the Moon");
        helper.succeed();
    }
    private static double[] follow(Vec3 at, Vec3 velocity, double time, double seconds, Stop stop) {
        double end = time + 20 * seconds;
        while (time < end) {
            var ruler = Gravity.ruler(at, time);
            double r = Math.max(1, ruler.center().distanceTo(at));
            Vec3 a1 = Gravity.at(at, velocity, time);
            double dt = Math.min(0.01 * Math.sqrt(r * r * r / ruler.mu()), 0.02 * Math.max(velocity.length(), 1) / Math.max(a1.length(), 1.0E-9));
            dt = Math.clamp(dt, 0.02, 30);
            Vec3 p2 = at.add(velocity.scale(dt / 2)), v2 = velocity.add(a1.scale(dt / 2));
            Vec3 a2 = Gravity.at(p2, v2, time + 10 * dt);
            Vec3 p3 = at.add(v2.scale(dt / 2)), v3 = velocity.add(a2.scale(dt / 2));
            Vec3 a3 = Gravity.at(p3, v3, time + 10 * dt);
            Vec3 p4 = at.add(v3.scale(dt)), v4 = velocity.add(a3.scale(dt));
            Vec3 a4 = Gravity.at(p4, v4, time + 20 * dt);
            at = at.add(velocity.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(dt / 6));
            velocity = velocity.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(dt / 6));
            time += 20 * dt;
            if (stop.test(at, velocity, time)) break;
        }
        return new double[] {at.x, at.y, at.z, velocity.x, velocity.y, velocity.z, time};
    }
    private interface Stop { boolean test(Vec3 at, Vec3 velocity, double time); }

    @GameTest(template = "empty")
    public static void old_cube_saves_move_out_with_the_grown_worlds(GameTestHelper helper) {
        helper.assertTrue(!PlanetShape.round(), "The GameTest world must have cube planets");
        helper.assertTrue(OldLayout.same(OldLayout.NOW) && !OldLayout.same(3)
                && !OldLayout.same(1), "In a cube world only the layout now may stand as it is");
        double t = helper.getLevel().getGameTime();
        var earth = CelestialBodies.EARTH;
        var moon = CelestialBodies.MOON;
        double muThen = OldLayout.earthMuThen(3), muNow = Gravity.mu(earth);
        StringBuilder report = new StringBuilder();
        Vec3 at = new Vec3(3_500, 200, 0), v = new Vec3(0, 0, -1.05 * Math.sqrt(muThen / 3_500));
        var moved = OldLayout.moved(at, v, t, 3);
        sameShape(helper, report, "low round Earth", Orbit.of(muThen, at, v),
                Orbit.of(muNow, moved.at(), moved.velocity()), CelestialBody.ROUND_SIZE, moved.around(), "earth");
        helper.assertTrue(Orbit.of(muNow, moved.at(), moved.velocity()).lowest() > earth.halfSize() + earth.entryClearance(),
                "A low orbit round the first cube Earth must come out over the grown one's crossing");
        at = new Vec3(0, 0, -100_000);
        v = new Vec3(Math.sqrt(muThen / 100_000), 0, 0);
        moved = OldLayout.moved(at, v, t, 3);
        double fits = Math.min(CelestialBody.ROUND_SIZE, Gravity.NEAR * Gravity.hill(earth) / 100_000);
        var high = Orbit.of(muNow, moved.at(), moved.velocity());
        sameShape(helper, report, "high round Earth", Orbit.of(muThen, at, v), high, fits, moved.around(), "earth");
        helper.assertTrue(high.highest() < Gravity.near(earth, t) * 1.000001,
                "A high orbit round the first cube Earth must stay where Earth pulls alone: " + high.highest());
        var mars = CelestialBodies.MARS;
        double muMarsThen = Gravity.mu(mars) / (CelestialBody.ROUND_SIZE * CelestialBody.ROUND_SIZE);
        Vec3 marsThen = OldLayout.planetThen(mars, 3, t);
        Vec3 marsVelocityThen = OldLayout.planetThen(mars, 3, t + 0.5).subtract(OldLayout.planetThen(mars, 3, t - 0.5)).scale(20);
        Vec3 byMars = new Vec3(0, 0, 3_000), roundMars = new Vec3(Math.sqrt(muMarsThen / 3_000), 0, 0);
        moved = OldLayout.moved(marsThen.add(byMars), marsVelocityThen.add(roundMars), t, 3);
        sameShape(helper, report, "Mars", Orbit.of(muMarsThen, byMars, roundMars), Orbit.of(Gravity.mu(mars),
                moved.at().subtract(mars.center(t)), moved.velocity().subtract(mars.orbitalVelocity(t).scale(20))), CelestialBody.ROUND_SIZE, moved.around(), "mars");
        var earthAir = Atmosphere.EARTH;
        for (int from = 4; from <= 5; from++) {
            helper.assertTrue(!OldLayout.same(from), "Layout " + from + " had the inner worlds a sixth of their size now");
            double grew = CelestialBody.ROUND_SIZE / OldLayout.layout(from).size();
            double muEarthThen = OldLayout.earthMuThen(from), halfThen = earth.halfSize() / grew;
            at = new Vec3(halfThen * 1.4, 100, 0);
            v = new Vec3(0, 0, -1.1 * Math.sqrt(muEarthThen / at.length()));
            moved = OldLayout.moved(at, v, t, from);
            sameShape(helper, report, "Earth from layout " + from, Orbit.of(muEarthThen, at, v),
                    Orbit.of(muNow, moved.at(), moved.velocity()), grew, moved.around(), "earth");
            double lowThen = halfThen * 1.12;
            at = new Vec3(0, 0, lowThen);
            v = new Vec3(Math.sqrt(muEarthThen / lowThen), 0, 0);
            moved = OldLayout.moved(at, v, t, from);
            double airTop = Atmosphere.top(earthAir), lifted = (earth.halfSize() + 1.05 * airTop) / lowThen;
            helper.assertTrue(lifted > grew, "Grown with Earth, an orbit " + lowThen + " blocks out in layout " + from + " must come down in its air now");
            var low = Orbit.of(muNow, moved.at(), moved.velocity());
            sameShape(helper, report, "Earth just over its air from layout " + from, Orbit.of(muEarthThen, at, v), low, lifted, moved.around(), "earth");
            helper.assertTrue(low.lowest() > earth.halfSize() + airTop, "A low orbit over Earth's air as it was must come out over its air now: " + low.lowest() + " against " + (earth.halfSize() + airTop));
            Vec3 marsThenAt = OldLayout.planetThen(mars, from, t);
            Vec3 marsVelocityThenAt = OldLayout.planetThen(mars, from, t + 0.5).subtract(OldLayout.planetThen(mars, from, t - 0.5)).scale(20);
            double muMarsFrom = Gravity.mu(mars) / (grew * grew);
            Vec3 by = new Vec3(0, 500, mars.halfSize() / grew * 1.5), going = new Vec3(Math.sqrt(muMarsFrom / by.length()), 0, 0);
            moved = OldLayout.moved(marsThenAt.add(by), marsVelocityThenAt.add(going), t, from);
            sameShape(helper, report, "Mars from layout " + from, Orbit.of(muMarsFrom, by, going), Orbit.of(Gravity.mu(mars),
                    moved.at().subtract(mars.center(t)), moved.velocity().subtract(mars.orbitalVelocity(t).scale(20))), grew, moved.around(), "mars");
            helper.assertTrue(marsThenAt.distanceTo(mars.center(t)) > 1_000_000, "Mars must stand elsewhere than it did in layout " + from + " for this test to tell");
        }
        helper.assertTrue(!OldLayout.same(6), "Layout 6 had the giants a sixth of their size now");
        at = new Vec3(earth.halfSize() * 1.2, 100, 0);
        v = new Vec3(0, 0, -1.05 * Math.sqrt(muNow / at.length()));
        moved = OldLayout.moved(at, v, t, 6);
        helper.assertTrue(moved.at().distanceTo(at) < 1.0E-6 && moved.velocity().distanceTo(v) < 1.0E-9 && "earth".equals(moved.around()),
                "An orbit round Earth from layout 6 must stay as it is: " + moved);
        Vec3 byMarsNow = mars.center(t).add(0, 500, mars.halfSize() * 1.5), roundMarsNow = mars.orbitalVelocity(t).scale(20).add(Math.sqrt(Gravity.mu(mars) / (mars.halfSize() * 1.5)), 0, 0);
        moved = OldLayout.moved(byMarsNow, roundMarsNow, t, 6);
        helper.assertTrue(moved.at().distanceTo(byMarsNow) < 1.0E-6 && moved.velocity().distanceTo(roundMarsNow) < 1.0E-9 && "mars".equals(moved.around()),
                "An orbit by Mars from layout 6 must stay as it is: " + moved);
        double muMoonThen = Gravity.mu(moon) / (CelestialBody.ROUND_SIZE * CelestialBody.ROUND_SIZE);
        Vec3 moonThen = OldLayout.moonThen(3, t);
        Vec3 moonVelocityThen = OldLayout.moonThen(3, t + 0.5).subtract(OldLayout.moonThen(3, t - 0.5)).scale(20);
        Vec3 off = new Vec3(0, 2_000, 0), round = new Vec3(Math.sqrt(muMoonThen / 2_000), 0, 0);
        moved = OldLayout.moved(moonThen.add(off), moonVelocityThen.add(round), t, 3);
        sameShape(helper, report, "the Moon", Orbit.of(muMoonThen, off, round), Orbit.of(Gravity.mu(moon),
                moved.at().subtract(moon.center(t)), moved.velocity().subtract(moon.orbitalVelocity(t).scale(20))), CelestialBody.ROUND_SIZE, moved.around(), "moon");
        Vec3 sunThen = OldLayout.sunThen(3, t);
        Vec3 sunVelocityThen = OldLayout.sunThen(3, t + 0.5).subtract(OldLayout.sunThen(3, t - 0.5)).scale(20);
        double muSunThen = Gravity.SUN_STRENGTH * muThen;
        off = new Vec3(0, 0, -1.3 * 300_000);
        round = new Vec3(1.1 * Math.sqrt(muSunThen / (1.3 * 300_000)), 0, 0);
        moved = OldLayout.moved(sunThen.add(off), sunVelocityThen.add(round), t, 3);
        Vec3 sunNow = CelestialBodies.sunPosition(t), sunVelocityNow = CelestialBodies.sunPosition(t + 0.5).subtract(CelestialBodies.sunPosition(t - 0.5)).scale(20);
        sameShape(helper, report, "the Sun", Orbit.of(muSunThen, off, round), Orbit.of(Gravity.sunMu(),
                moved.at().subtract(sunNow), moved.velocity().subtract(sunVelocityNow)), CelestialBodies.ROUND_DISTANCE, moved.around(), "sun");
        System.out.println("COSMOS_TEST: old cube saves:" + report);
        helper.succeed();
    }
    private static void sameShape(GameTestHelper helper, StringBuilder report, String what, Orbit then, Orbit now,
                                  double grow, String around, String expected) {
        report.append(String.format(Locale.ROOT, " round %s (as %s) e %.4f -> %.4f, lowest %.0f -> %.0f (x%.3f), highest %.0f -> %.0f (x%.3f), x%.2f wanted;",
                what, around, then.eccentricity(), now.eccentricity(), then.lowest(), now.lowest(), now.lowest() / then.lowest(), then.highest(), now.highest(),
                now.highest() / then.highest(), grow));
        helper.assertTrue(around.equals(expected), "An orbit round " + what + " must be moved as round it, not " + around);
        helper.assertTrue(Math.abs(now.eccentricity() - then.eccentricity()) < 1.0E-6, "An orbit round " + what + " must keep its shape: e "
                + then.eccentricity() + " then " + now.eccentricity());
        helper.assertTrue(Math.abs(now.lowest() / then.lowest() - grow) < 1.0E-6 * grow && Math.abs(now.highest() / then.highest() - grow) < 1.0E-6 * grow,
                "An orbit round " + what + " must grow " + grow + " times: lowest x" + now.lowest() / then.lowest() + ", highest x" + now.highest() / then.highest());
    }

    @GameTest(template = "empty", batch = "space_clock")
    public static void the_worlds_go_by_the_space_clock(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        double before = SpaceTime.saved(server), shift = SpaceTime.TEST;
        helper.assertTrue(SpaceTime.ahead() == before + shift, "The server's space clock is the saved amount and the test shift ahead: "
                + SpaceTime.ahead() + " against " + before + " + " + shift);
        long period = 1_000;
        helper.assertTrue(Math.abs(SpaceTime.phase(250 - before - shift, period) - Math.PI / 2) < 1.0E-9, "A quarter of a period on is a quarter turn");
        double[] times = {0, 1_234.5, 3_000_000, 40_000_000.25};
        double ahead = 777_777;
        List<Vec3> thenPlaces = new ArrayList<>();
        List<Double> thenTurns = new ArrayList<>();
        for (double time : times) {
            for (var body : CelestialBodies.ALL) thenPlaces.add(body.center(time + ahead));
            thenPlaces.add(CelestialBodies.sunPosition(time + ahead));
            thenTurns.add(CelestialBodies.MOON.rotationRadians(time + ahead));
            thenTurns.add(CelestialBodies.MERCURY.rotationRadians(time + ahead));
        }
        Vec3 marsNow = CelestialBodies.MARS.center(1_234.5);
        SpaceTime.set(server, before + ahead);
        String wrong = null;
        try {
            if (SpaceTime.saved(server) != before + ahead) wrong = "The amount set must be the amount kept";
            if (SpaceTime.at(100) != 100 + before + ahead + shift) wrong = "A game time by the space clock is that much ahead";
            if (SpaceTime.game(SpaceTime.at(100)) != 100) wrong = "And back again";
            int place = 0, turn = 0;
            for (double time : times) {
                for (var body : CelestialBodies.ALL) {
                    Vec3 now = body.center(time), then = thenPlaces.get(place++);
                    if (now.distanceTo(then) > 1.0E-3) wrong = body.id() + " at " + time + " with the clock " + ahead + " ahead must stand where it stood at " + (time + ahead) + ": " + now + " against " + then;
                }
                Vec3 sun = CelestialBodies.sunPosition(time), sunThen = thenPlaces.get(place++);
                if (sun.distanceTo(sunThen) > 1.0E-3) wrong = "The Sun at " + time + ": " + sun + " against " + sunThen;
                for (var body : List.of(CelestialBodies.MOON, CelestialBodies.MERCURY)) {
                    double now = body.rotationRadians(time), then = thenTurns.get(turn++), apart = now - then;
                    apart -= 2 * Math.PI * Math.rint(apart / (2 * Math.PI));
                    if (Math.abs(apart) > 1.0E-9) wrong = body.id() + " at " + time + " must be turned as at " + (time + ahead) + ": " + now + " against " + then;
                }
            }
            if (CelestialBodies.MARS.center(1_234.5).distanceTo(marsNow) < 10_000) wrong = "Mars must have moved on with the clock 777,777 ticks ahead";
        } finally {
            SpaceTime.set(server, before);
        }
        helper.assertTrue(wrong == null, String.valueOf(wrong));
        helper.assertTrue(CelestialBodies.MARS.center(1_234.5).distanceTo(marsNow) < 1.0E-6 && SpaceTime.saved(server) == before,
                "Put back, the worlds stand where they did");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "space_clock")
    public static void a_slot_on_a_rail_is_kept_in_the_save(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = CelestialBodies.EARTH;
        double radius = earth.halfSize() * 2.5, speed = Math.sqrt(Gravity.mu(earth) / radius);
        long now = helper.getLevel().getGameTime();
        double clock = SpaceTime.at(now);
        Vec3 place = new Vec3(radius * 0.6, 40, -radius * 0.8), velocity = new Vec3(-speed * 0.8, 3, -speed * 0.6), drift = new Vec3(1.5, 0.25, -2);
        var slot = SpaceSlots.openRail(server, clock, place, velocity, 0, now, drift);
        helper.assertTrue(slot != null && slot.rail() != null, "A slot on a rail must open");
        try {
            slot.rail().rail().ahead(clock + 3_000);
            slot.rail().rail().forget(clock + 1_000);
            var next = SpaceSlots.openRail(server, slot.rail(), slot.toTrue(slot.middle().add(900, 0, -700), now + 600), now + 600);
            helper.assertTrue(next != null && next.rail() != null, "A second slot on the same path must open");
            try {
                var state = SpaceSlots.state(server);
                var loaded = SpaceSlots.State.load(state.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
                double worst = 0, speeds = 0, apart = 0;
                for (var kept : new SpaceFrame.Slot[] {slot, next}) {
                    SpaceFrame.Slot again = null;
                    for (var each : loaded.slots()) if (each.id().equals(kept.id())) again = each;
                    helper.assertTrue(again != null && again.rail() != null, "The slot on a rail must be in the save: " + kept.id());
                    for (double later : new double[] {1_000, 1_234.5, 2_000, 6_000, 20_000}) {
                        worst = Math.max(worst, again.origin(now + later).distanceTo(kept.origin(now + later)));
                        speeds = Math.max(speeds, again.velocity(now + later).distanceTo(kept.velocity(now + later)));
                    }
                }
                for (double later : new double[] {600, 2_000, 20_000})
                    apart = Math.max(apart, next.origin(now + later).subtract(slot.origin(now + later)).distanceTo(next.origin(now + 600).subtract(slot.origin(now + 600))));
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail slots saved and loaded: origins %.6f blocks off at the most, speeds %.8f a tick; two on one path %.6f blocks off staying apart as they were", worst, speeds, apart));
                helper.assertTrue(worst < 0.01, "A slot on a rail loaded from the save must go where it went: " + worst + " blocks off");
                helper.assertTrue(speeds < 1.0E-5, "A slot on a rail loaded from the save must go as fast as it went: " + speeds + " blocks a tick off");
                helper.assertTrue(apart < 1.0E-6, "Two slots on one path must stay as they were against each other: " + apart + " blocks off");
            } finally { SpaceSlots.close(server, next); }
        } finally { SpaceSlots.close(server, slot); }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "space_clock")
    public static void a_rail_is_the_path_gravity_gives(GameTestHelper helper) {
        Rail.conics = false;
        try { theStepsOfARail(helper); } finally { Rail.conics = true; }
        helper.succeed();
    }
    private static void theStepsOfARail(GameTestHelper helper) {
        var earth = CelestialBodies.EARTH;
        double mu = Gravity.mu(earth), start = 12_345;
        double radius = earth.halfSize() * 2.5, speed = Math.sqrt(mu / radius);
        double lap = 20 * 2 * Math.PI * Math.sqrt(radius * radius * radius / mu);
        Vec3 place = new Vec3(radius, 0, 0), velocity = new Vec3(0, 0, -speed);
        var rail = new Rail(start, place, velocity, 0);
        Vec3 home = rail.place(start + lap);
        double farthest = 0, nearest = Double.MAX_VALUE;
        for (int i = 0; i <= 64; i++) {
            double r = rail.place(start + lap * i / 64.0).length();
            farthest = Math.max(farthest, r); nearest = Math.min(nearest, r);
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail: a lap of %.1f ticks at %.0f blocks in %d steps: back %.2f blocks from its start, %.2f to %.2f blocks from Earth's middle; low %s",
                lap, radius, rail.steps(), home.distanceTo(place), nearest, farthest, rail.low()));
        helper.assertTrue(home.distanceTo(place) < 5, "A circular orbit must come back to its start after a lap: " + home.distanceTo(place) + " blocks off");
        helper.assertTrue(farthest - radius < 1 && radius - nearest < 1, "A circular orbit must keep its height: " + nearest + " to " + farthest);
        helper.assertTrue(rail.steps() > 380 && rail.steps() < 420, "A lap must take some 400 steps: " + rail.steps());
        helper.assertTrue(rail.low() == Double.POSITIVE_INFINITY, "A circular orbit over the air meets none: " + rail.low());
        helper.assertTrue(Math.abs(Rail.round(place, start) - lap) < 2, "Once round at that height is the orbit's own lap");
        Vec3 fast = new Vec3(0, 0, -speed * Math.sqrt(2 * 3.0 / (1 + 3.0)));
        var ellipse = new Rail(start, place, fast, 0);
        var kepler = Orbit.of(mu, place, fast);
        double off = 0;
        for (double seconds : new double[] {500, 2_000, 5_000, 9_000}) {
            var then = kepler.after(seconds);
            off = Math.max(off, then.at(then.anomaly()).distanceTo(ellipse.place(start + seconds * 20)));
        }
        helper.assertTrue(off < 5, "While Earth pulls alone a rail is Kepler's orbit: " + off + " blocks off");
        var again = new Rail(start, place, fast, 0);
        again.ahead(start + 200_000);
        var knot = again.knot(start + 60_000);
        var from = new Rail(knot.time(), knot.place(), knot.velocity(), 0);
        for (double time : new double[] {150_000, 90_000, 61_000}) {
            Vec3 one = ellipse.place(start + time), other = again.place(start + time), third = from.place(start + time);
            helper.assertTrue(one.equals(other) && one.equals(third), "The same start gives the same path, step for step, however it is asked: " + one + ", " + other + ", " + third);
            Vec3 speedThere = ellipse.velocity(start + time), before = ellipse.place(start + time - 1), after = ellipse.place(start + time + 1);
            helper.assertTrue(speedThere.distanceTo(after.subtract(before).scale(10)) < 0.01, "A rail's speed is how its place changes: " + speedThere + " against " + after.subtract(before).scale(10));
        }
        var fall = new Rail(start, place, new Vec3(-speed, 0, 0), 0);
        fall.ahead(start + lap);
        helper.assertTrue(fall.low() < start + lap && fall.lowWorld() == earth, "A fall into Earth must be seen ahead: " + fall.low());
        double height = fall.place(fall.low()).length() / earth.halfSize();
        helper.assertTrue(height > 1 && height < 2.2, "The first moment in the air is near the world: " + height + " of its half size from its middle");
        double away = speed * 1.6, infinity = Math.sqrt(away * away - 2 * mu / radius);
        var escape = new Rail(start, place, new Vec3(0, 0, -away), 0);
        double far = Gravity.far(earth, start), time = start;
        while (escape.place(time).length() < far * 1.01 && time < start + 4_000_000) time += 2_000;
        double left = escape.velocity(time).subtract(Gravity.ruler(escape.place(time), time).velocity().scale(0)).length();
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail: an escape at %.0f blocks a second left Earth's reach after %.0f ticks going %.1f against Earth (Kepler's far away: %.1f), in %d steps",
                away, time - start, left, infinity, escape.steps()));
        helper.assertTrue(time < start + 4_000_000, "An escape must leave Earth's reach");
        helper.assertTrue(Math.abs(left - infinity) < 0.03 * infinity + 3, "An escape must leave as fast as Kepler's orbit goes far away: " + left + " against " + infinity);
    }

    @GameTest(template = "empty", batch = "space_clock")
    public static void a_rail_is_one_ellipse_where_one_world_pulls_alone(GameTestHelper helper) {
        SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> { railsAsOneEllipse(helper); return null; }));
        helper.succeed();
    }
    private static void railsAsOneEllipse(GameTestHelper helper) {
        var earth = CelestialBodies.EARTH;
        double mu = Gravity.mu(earth), start = 12_345;
        double radius = earth.halfSize() * 2.5, speed = Math.sqrt(mu / radius);
        Vec3 place = new Vec3(radius, 0, 0), fast = new Vec3(0, 40, -speed * Math.sqrt(2 * 3.0 / (1 + 3.0)));
        var rail = new Rail(start, place, fast, 0);
        helper.assertTrue(rail.ellipse(), "A closed orbit clear of the air and the Moon is one ellipse");
        double a = 1 / (2 / radius - fast.lengthSqr() / mu), lap = 20 * 2 * Math.PI * Math.sqrt(a * a * a / mu);
        Rail stepped;
        Rail.conics = false;
        double off = 0, speeds = 0;
        try {
            stepped = new Rail(start, place, fast, 0);
            for (double ticks : new double[] {1_000, 20_000, 150_000, 400_000}) {
                off = Math.max(off, stepped.place(start + ticks).distanceTo(rail.place(start + ticks)));
                speeds = Math.max(speeds, stepped.velocity(start + ticks).distanceTo(rail.velocity(start + ticks)));
            }
        } finally { Rail.conics = true; }
        double home = rail.place(start + lap).distanceTo(place), far = rail.place(start + lap * 1_000_000).distanceTo(place);
        Vec3 there = rail.velocity(start + 77_777), before = rail.place(start + 77_776), after = rail.place(start + 77_778);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail as one ellipse: %d steps worked out; against the steps (%d of them) at most %.2f blocks and %.3f blocks a second off over 400,000 ticks;"
                + " back %.4f blocks from its start a lap on (%.0f ticks), %.2f a million laps on", rail.steps(), stepped.steps(), off, speeds, home, lap, far));
        helper.assertTrue(rail.steps() == 0, "One ellipse from its start has no steps worked out: " + rail.steps());
        helper.assertTrue(off < 8 && speeds < 0.1, "The ellipse and the steps are the same path: " + off + " blocks, " + speeds + " blocks a second off");
        helper.assertTrue(home < 0.01 && far < 50, "An ellipse comes back to its start, a lap on and a million laps on: " + home + ", " + far);
        helper.assertTrue(there.distanceTo(after.subtract(before).scale(10)) < 0.01, "An ellipse's speed is how its place changes: " + there + " against " + after.subtract(before).scale(10));
        helper.assertTrue(rail.low() == Double.POSITIVE_INFINITY && rail.worked() == Double.POSITIVE_INFINITY, "One ellipse is worked out for good, and meets no air");
        rail.forget(start + 500_000);
        var kept = rail.first();
        var again = new Rail(kept.time(), kept.place(), kept.velocity(), 0);
        helper.assertTrue(again.place(start + 654_321).distanceTo(rail.place(start + 654_321)) < 1.0E-6, "The same path out of the save");
        var moon = CelestialBodies.MOON;
        double moonMu = Gravity.mu(moon), out = moon.halfSize() * 2.5, round = Math.sqrt(moonMu / out);
        double moonLap = 20 * 2 * Math.PI * Math.sqrt(out * out * out / moonMu);
        Vec3 by = moon.center(start).add(out, 0, 0), going = moon.orbitalVelocity(start).scale(20).add(0, 0, -round);
        var lunar = new Rail(start, by, going, 0);
        helper.assertTrue(lunar.ellipse(), "A low orbit round the Moon is one ellipse round it");
        double moonHome = lunar.place(start + moonLap).subtract(moon.center(start + moonLap)).distanceTo(new Vec3(out, 0, 0));
        Rail.conics = false;
        double moonOff;
        try { moonOff = new Rail(start, by, going, 0).place(start + moonLap * 0.7).distanceTo(lunar.place(start + moonLap * 0.7)); }
        finally { Rail.conics = true; }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail round the Moon: back %.3f blocks from its start against the Moon a lap on (%.0f ticks); %.2f blocks off the steps 0.7 of a lap on",
                moonHome, moonLap, moonOff));
        helper.assertTrue(moonHome < 0.5 && moonOff < 8, "Round the Moon the ellipse goes with the Moon: " + moonHome + " blocks off a lap on, " + moonOff + " off the steps");
        var dipping = new Rail(start, place, new Vec3(0, 0, -speed * 0.5), 0);
        dipping.ahead(start + lap);
        helper.assertTrue(!dipping.ellipse() && dipping.low() < start + lap && dipping.lowWorld() == earth, "An orbit that dips into the air goes by steps, and its air is seen ahead");
        double moonOut = moon.center(start).distanceTo(earth.center(start)), reach = Gravity.moonReach(start);
        var toMoon = new Rail(start, place, new Vec3(0, 0, -speed * Math.sqrt(2 * moonOut / (radius + moonOut))), 0);
        helper.assertTrue(!toMoon.ellipse(), "An orbit that reaches the Moon's height goes by steps: the Moon may take it");
        var away = new Rail(start, place, new Vec3(0, 0, -speed * 1.6), 0);
        helper.assertTrue(!away.ellipse(), "An escape is no ellipse");
        double high = moonOut + 2 * reach, highSpeed = Math.sqrt(mu / high);
        helper.assertTrue(high < 0.9 * Gravity.near(earth, start), "Earth pulls alone well past the Moon's reach");
        var beyond = new Rail(start, new Vec3(-high, 0, 0), new Vec3(0, 0, highSpeed), 0);
        helper.assertTrue(beyond.ellipse(), "A circle past the Moon's reach altogether is one ellipse again");
    }

    @GameTest(template = "empty", batch = "space_clock")
    public static void a_rail_into_saturns_reach_goes_as_fine_steps_do(GameTestHelper helper) {
        var saturn = CelestialBodies.SATURN;
        double start = 12_345;
        double[] worst = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
            double far = Gravity.far(saturn, start), mostTime = 0, mostPlace = 0;
            double mu = Gravity.mu(saturn), low = 14.9 * saturn.halfSize();
            double aim = low * Math.sqrt(420 * 420 + 2 * mu / low) / Math.sqrt(420 * 420 + 2 * mu / far);
            var moons = List.of(CelestialBodies.DIONE, CelestialBodies.RHEA, CelestialBodies.TITAN, CelestialBodies.IAPETUS);
            boolean alone = true;
            for (int k = 0; k < 6; k++) {
                double out = far * 1.02 + k * 700_000.0, aside = aim / out;
                Vec3 place = saturn.center(start).add(out, 0, 0);
                Vec3 velocity = saturn.orbitalVelocity(start).scale(20).add(new Vec3(-Math.sqrt(1 - aside * aside), 0, aside).scale(420));
                var rail = new Rail(start, place, velocity, 0);
                double before = start, after = start;
                while (nearing(rail.place(after), rail.velocity(after), saturn, after) && after < start + 6_000_000) { before = after; after += 2_000; }
                while (after - before > 1) {
                    double middle = (before + after) / 2;
                    if (nearing(rail.place(middle), rail.velocity(middle), saturn, middle)) before = middle; else after = middle;
                }
                double railTime = after, railOut = rail.place(after).distanceTo(saturn.center(after));
                Vec3 p = place, v = velocity;
                double time = start, fineTime = Double.NaN, fineOut = Double.NaN, railOff = Double.NaN, moonClear = Double.POSITIVE_INFINITY;
                String moonNearest = "none";
                Set<String> rulers = new LinkedHashSet<>();
                for (int i = 0; i < 400_000; i++) {
                    double apart = p.distanceTo(saturn.center(time));
                    for (var moon : moons) {
                        double off = p.distanceTo(moon.center(time)) - Gravity.far(moon, time);
                        if (off < moonClear) { moonClear = off; moonNearest = moon.id(); }
                    }
                    var ruler = Gravity.ruler(p, time).body();
                    rulers.add(ruler == null ? "sun" : ruler.id());
                    double h = apart < 4_000_000 ? 20 : Math.abs(apart - far) < 150_000 ? 40 : 400, dt = h / 20;
                    Vec3 a1 = Gravity.at(p, v, time);
                    Vec3 p2 = p.add(v.scale(dt / 2)), v2 = v.add(a1.scale(dt / 2)), a2 = Gravity.at(p2, v2, time + h / 2);
                    Vec3 p3 = p.add(v2.scale(dt / 2)), v3 = v.add(a2.scale(dt / 2)), a3 = Gravity.at(p3, v3, time + h / 2);
                    Vec3 p4 = p.add(v3.scale(dt)), v4 = v.add(a3.scale(dt)), a4 = Gravity.at(p4, v4, time + h);
                    Vec3 next = p.add(v.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(dt / 6)), speed = v.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(dt / 6));
                    if (!nearing(next, speed, saturn, time + h)) {
                        double was = closing(p, v, saturn, time), is = closing(next, speed, saturn, time + h), share = was / (was - is);
                        fineTime = time + share * h;
                        fineOut = p.lerp(next, share).distanceTo(saturn.center(fineTime));
                        railOff = rail.place(fineTime).distanceTo(p.lerp(next, share));
                        break;
                    }
                    p = next; v = speed; time += h;
                }
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail into Saturn's reach from %.0f blocks out: nearest %.0f blocks after %.0f s in %d steps; by fine steps %.0f after %.0f s"
                        + " (the rail %.0f blocks from the fine path then); ruled by %s; nearest a moon's reach: %s's, %.0f blocks outside it",
                        out, railOut, (railTime - start) / 20, rail.steps(), fineOut, (fineTime - start) / 20, railOff, rulers, moonNearest, moonClear));
                alone &= rulers.equals(Set.of("sun", "saturn")) && moonClear > 0;
                mostTime = Math.max(mostTime, Math.abs(railTime - fineTime) / 20);
                mostPlace = Math.max(mostPlace, Math.abs(railOut - fineOut));
                if (Double.isNaN(fineTime)) mostTime = Double.NaN;
            }
            return new double[] {mostTime, mostPlace, alone ? 1 : 0};
        }));
        helper.assertTrue(worst[2] == 1, "A way into Saturn's reach for this test must keep to the Sun's and Saturn's pulls, clear of its moons' reaches");
        helper.assertTrue(worst[0] < 10 && worst[1] < 3_000, "A rail coming into Saturn's reach must reach its lowest point when and where the game's gravity has it: "
                + worst[0] + " s and " + worst[1] + " blocks off at the worst");
        helper.succeed();
    }
    @GameTest(template = "empty", batch = "space_clock")
    public static void a_rail_out_through_earths_edge_leaves_as_fast_as_keplers_orbit_says(GameTestHelper helper) {
        var earth = CelestialBodies.EARTH;
        double start = 12_345, excess = 95;
        double[] worst = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
            double mu = Gravity.mu(earth), far = Gravity.far(earth, start), most = 0;
            Vec3 moonward = CelestialBodies.MOON.center(start).subtract(earth.center(start)).multiply(1, 0, 1).normalize();
            Vec3 along = new Vec3(moonward.z, 0, -moonward.x);
            boolean alone = true;
            for (int k = 0; k < 6; k++) {
                double out = earth.halfSize() * (2.5 + 0.13 * k), speed = Math.sqrt(excess * excess + 2 * mu / out);
                Vec3 place = earth.center(start).add(moonward.scale(out));
                Vec3 velocity = earth.orbitalVelocity(start).scale(20).add(along.scale(speed));
                var rail = new Rail(start, place, velocity, 0);
                double before = start, after = start;
                Set<String> rulers = new LinkedHashSet<>();
                while (after < start + 8_000_000) {
                    Vec3 there = rail.place(after);
                    var ruler = Gravity.ruler(there, after).body();
                    rulers.add(ruler == null ? "sun" : ruler.id());
                    if (there.distanceTo(earth.center(after)) > far) break;
                    before = after;
                    after += 20_000;
                }
                while (after - before > 1) {
                    double middle = (before + after) / 2;
                    if (rail.place(middle).distanceTo(earth.center(middle)) > far) after = middle; else before = middle;
                }
                double left = rail.velocity(before).subtract(earth.orbitalVelocity(before).scale(20)).length();
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail out through Earth's edge from %.0f blocks out: left its reach after %.2f hours going %.3f blocks a second against Earth"
                        + " (Kepler's far away: %.3f), in %d steps; ruled by %s", out, (before - start) / 72_000, left, excess, rail.steps(), rulers));
                alone &= rulers.equals(Set.of("earth", "sun"));
                most = Math.max(most, Math.abs(left - excess));
            }
            return new double[] {most, alone ? 1 : 0};
        }));
        helper.assertTrue(worst[1] == 1, "A way out of Earth's reach for this test must keep to Earth's and the Sun's pulls, clear of the Moon's reach");
        helper.assertTrue(worst[0] < 0.1, "A rail must leave Earth's reach as fast as Kepler's orbit says: " + worst[0] + " blocks a second off at the worst");
        helper.succeed();
    }

    private static double closing(Vec3 place, Vec3 velocity, CelestialBody world, double time) {
        Vec3 from = place.subtract(world.center(time));
        return -velocity.subtract(world.orbitalVelocity(time).scale(20)).dot(from) / from.length();
    }
    private static boolean nearing(Vec3 place, Vec3 velocity, CelestialBody world, double time) {
        return closing(place, velocity, world, time) > 0;
    }

    @GameTest(template = "empty")
    public static void time_warp_is_held_by_the_players_the_speed_and_the_game(GameTestHelper helper) {
        int most = TimeWarp.MOST;
        double[] speeds = {0, 900, 1_250, 1_251, 1_666, 1_667, 2_500, 2_501, 5_000, 20_000};
        int[] levels = {4, 4, 4, 3, 3, 2, 2, 1, 1, 1};
        for (int i = 0; i < speeds.length; i++) {
            int level = TimeWarp.bySpeed(speeds[i]);
            helper.assertTrue(level == levels[i], "At " + speeds[i] + " blocks a second the most warp is " + levels[i] + "x, not " + level + "x");
            helper.assertTrue(level * speeds[i] <= TimeWarp.MOST_PACE || level == 1, "Warp " + level + "x at " + speeds[i] + " is past the top pace");
        }
        double[] lefts = {50, 99, 100, 199, 200, 999, 1_000, 2_000_000, 1_999_999, 5.0E9};
        int[] byTarget = {0, 0, 1, 1, 2, 2, 3, 7, 6, 7};
        for (int i = 0; i < lefts.length; i++) {
            int index = TimeWarp.byTarget(lefts[i]);
            helper.assertTrue(index == byTarget[i], lefts[i] + " ticks short of the moment warped to the level is " + byTarget[i] + ", not " + index);
            helper.assertTrue(index == 0 || TimeWarp.rails(index) * 20 <= lefts[i], "Level " + index + " would run past a moment " + lefts[i] + " ticks away within a second");
        }
        helper.assertTrue(TimeWarp.allowed(1, 4, 900, most) == 4, "Asked 4x at 900 blocks a second: 4x");
        helper.assertTrue(TimeWarp.allowed(1, 1, 900, most) == 1, "A player who has not asked holds it at normal speed");
        helper.assertTrue(TimeWarp.allowed(4, 2, 900, most) == 2, "The lowest level asked is the one in force");
        helper.assertTrue(TimeWarp.allowed(4, 4, 2_000, most) == 2, "At 2,000 blocks a second 4x comes down to 2x at once");
        helper.assertTrue(TimeWarp.allowed(4, 4, 900, 3) == 3, "The game keeping up with 3x holds 4x asked at 3x");
        helper.assertTrue(TimeWarp.allowed(2, 4, 9_000, 1) == 1, "Never under normal speed");
        helper.assertTrue(TimeWarp.allowed(3, 4, 1_240, most) == 3, "Just under a threshold the level stays down");
        helper.assertTrue(TimeWarp.allowed(3, 4, 1_180, most) == 4, "A twentieth under it, it goes up");
        helper.assertTrue(TimeWarp.allowed(4, 4, 1_240, most) == 4, "And once up, just under the threshold, it stays up");
        helper.assertTrue(!TimeWarp.slow(4, 80, 1_000_000_000L) && !TimeWarp.slow(4, 80, 1_090_000_000L)
                && TimeWarp.slow(4, 80, 1_110_000_000L), "80 ticks at 4x take a second: 1.11 s is slow, 1.09 s is not");
        helper.assertTrue(!TimeWarp.slow(2, 40, 1_090_000_000L) && TimeWarp.slow(2, 40, 1_110_000_000L),
                "40 ticks at 2x take a second");
        int nothing = TimeWarp.NOTHING, others = TimeWarp.OTHERS, speed = TimeWarp.SPEED,
                behind = TimeWarp.BEHIND, frozen = TimeWarp.FROZEN;
        helper.assertTrue(TimeWarp.why(4, 4, 4, 4, 4, false) == nothing, "What was asked is in force: no reason");
        helper.assertTrue(TimeWarp.why(1, 4, 1, 4, 4, false) == others, "Held by the other players");
        helper.assertTrue(TimeWarp.why(2, 4, 4, 2, 4, false) == speed, "Held by speed");
        helper.assertTrue(TimeWarp.why(2, 4, 4, 4, 2, false) == behind, "Held by the game keeping up");
        helper.assertTrue(TimeWarp.why(2, 4, 3, 2, 4, false) == speed, "The others asked 3x, the speed allows 2x: the speed holds it");
        helper.assertTrue(TimeWarp.why(1, 4, 4, 4, 4, true) == frozen, "Held by frozen ticks");
        helper.assertTrue(TimeWarp.rails(0) == 1 && TimeWarp.rails(1) == 5 && TimeWarp.rails(5) == 1_000
                && TimeWarp.rails(TimeWarp.MOST_RAILS) == 100_000 && TimeWarp.rails(99) == 100_000
                && TimeWarp.rails(-3) == 1, "On-rails warp's levels are 5, 10, 50, 100, 1,000, 10,000 and 100,000 times");
        helper.assertTrue(TimeWarp.railsAllowed(5, false, false) == 5 && TimeWarp.railsAllowed(0, false, false) == 0,
                "On-rails warp runs at the lowest level every player asked for");
        helper.assertTrue(TimeWarp.railsAllowed(5, true, false) == 0, "On-rails warp does not run while anyone is out in space");
        helper.assertTrue(TimeWarp.railsAllowed(5, false, true) == 0, "On-rails warp does not run while the ticks are frozen");
        helper.assertTrue(TimeWarp.level() == 1 && TimeWarp.railsLevel() == 0 && SpaceTime.rate() == 1,
                "The GameTest server runs at normal speed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void live_sun_shares_daylight_and_one_physical_position(GameTestHelper helper) {
        for (double time : new double[] {0, 12345.5, 90_000, 2_200_000, 4_000_000_123.5}) {
            for (long dayTime : new long[] {0, 2000, 6000, 12000, 18000, 23_999}) {
                double vanilla = helper.getLevel().getServer().overworld().dimensionType().timeOfDay(dayTime) * 2 * Math.PI;
                helper.assertTrue(Math.abs(CelestialBodies.daylightAngle(dayTime) - vanilla) < 1.0E-6,
                        "The shared Sun clock must follow Overworld daylight, including time commands.");
                final double t = time, hour = CelestialBodies.daylightAngle(dayTime);
                CelestialBodies.atDayTime(t, dayTime, () -> {
                    Vec3 sun = CelestialBodies.sunPosition(t);
                    helper.assertTrue(CelestialBodies.earthSurfaceSun(4200, -1300, t).distanceTo(sun) < 1.0E-6,
                            "Earth's sky on the spawn face must show the one real Sun.");
                    Vec3 toSun = sun.subtract(CelestialBodies.EARTH.center(t)).normalize();
                    double declination = Math.asin(toSun.dot(CelestialBodies.EARTH.spinAxis()));
                    Vec3 local = CelestialBodies.EARTH.frameAt(4200, -1300, t).toSurface(toSun);
                    helper.assertTrue(Math.abs(local.y - Math.cos(declination) * Math.cos(hour)) < 1.0E-9
                                    && Math.abs(local.x + Math.cos(declination) * Math.sin(hour)) < 1.0E-9
                                    && Math.abs(local.z + Math.sin(declination)) < 1.0E-9,
                            "Earth's Sun must rise, cross east to west and set with vanilla daylight: " + local + " at " + hour);
                    Vec3 low = CelestialBodies.EARTH.spacePosition(new Vec3(4200,64,-1300), t);
                    Vec3 high = CelestialBodies.EARTH.spacePosition(new Vec3(4200,560,-1300), t);
                    helper.assertTrue(sun.subtract(low).normalize().dot(sun.subtract(high).normalize()) > 0.9999999,
                            "Altitude alone must not rotate the Sun down the sky.");
                    return null;
                });
            }
        }
        double north = -1, south = 1;
        long year = MarsOrbit.earthYear();
        for (long t = 0; t < year; t += year / 400) {
            double declination = Math.asin(CelestialBodies.sunPosition(t).normalize().dot(CelestialBodies.EARTH.spinAxis()));
            north = Math.max(north, declination); south = Math.min(south, declination);
        }
        helper.assertTrue(Math.abs(Math.toDegrees(north) - 23.44) < 0.1 && Math.abs(Math.toDegrees(south) + 23.44) < 0.1,
                "Earth's seasons must swing the Sun 23.44 degrees each way: " + Math.toDegrees(north) + " to " + Math.toDegrees(south));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void a_chunk_unload_that_puts_itself_back_waits_for_the_next_pass(GameTestHelper helper) {
        var chunks = helper.getLevel().getChunkSource().chunkMap;
        int[] runs = {0};
        Runnable[] unload = new Runnable[1];
        try {
            var field = ChunkMap.class.getDeclaredField("unloadQueue");
            field.setAccessible(true);
            @SuppressWarnings("unchecked") var queue = (Queue<Runnable>) field.get(chunks);
            unload[0] = () -> { if (++runs[0] < 1000) queue.add(unload[0]); };
            queue.add(unload[0]);
            var pass = ChunkMap.class.getDeclaredMethod("processUnloads", BooleanSupplier.class);
            pass.setAccessible(true);
            try {
                pass.invoke(chunks, (BooleanSupplier) () -> true);
            } finally {
                queue.remove(unload[0]);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not reach Minecraft's chunk unloading", e);
        }
        helper.assertTrue(runs[0] == 1, "An unload that puts itself back must wait for the next pass, not run again at once (it ran "
                + runs[0] + " times in one pass; quitting a world hung so)");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void chunks_left_behind_are_saved_a_few_a_tick_not_all_at_once(GameTestHelper helper) {
        var chunks = helper.getLevel().getChunkSource().chunkMap;
        int line = ChunkSavePace.MINECRAFTS_LINE, over = 300;
        int[] runs = {0};
        Set<Runnable> mine = Collections.newSetFromMap(new IdentityHashMap<>());
        int ranFirst, leftOver, passes, leftAfterSpare;
        long tookFirst;
        try {
            var queueField = ChunkMap.class.getDeclaredField("unloadQueue");
            queueField.setAccessible(true);
            @SuppressWarnings("unchecked") var queue = (Queue<Runnable>) queueField.get(chunks);
            var dropField = ChunkMap.class.getDeclaredField("toDrop");
            dropField.setAccessible(true);
            var toDrop = (LongSet) dropField.get(chunks);
            var pass = ChunkMap.class.getDeclaredMethod("processUnloads", BooleanSupplier.class);
            pass.setAccessible(true);
            var heldDrops = new LongOpenHashSet(toDrop);
            toDrop.clear();
            List<Runnable> held = new ArrayList<>();
            for (Runnable waiting; (waiting = queue.poll()) != null; ) held.add(waiting);
            try {
                for (int i = 0; i < line + over; i++) {
                    Runnable unload = () -> {
                        runs[0]++;
                        long until = System.nanoTime() + 100_000;
                        while (System.nanoTime() < until) Thread.onSpinWait();
                    };
                    mine.add(unload);
                    queue.add(unload);
                }
                long start = System.nanoTime();
                pass.invoke(chunks, (BooleanSupplier) () -> false);
                tookFirst = (System.nanoTime() - start) / 1_000_000;
                ranFirst = runs[0];
                passes = 1;
                while (runs[0] < over && passes < 80) {
                    pass.invoke(chunks, (BooleanSupplier) () -> false);
                    passes++;
                }
                leftOver = over - runs[0];
                pass.invoke(chunks, (BooleanSupplier) () -> true);
                leftAfterSpare = (int) queue.stream().filter(mine::contains).count();
            } finally {
                List<Runnable> late = new ArrayList<>();
                for (Runnable waiting; (waiting = queue.poll()) != null; ) if (!mine.contains(waiting)) late.add(waiting);
                queue.addAll(held);
                queue.addAll(late);
                toDrop.addAll(heldDrops);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not reach Minecraft's chunk unloading", e);
        }
        System.out.println("COSMOS_TEST: chunk saves paced: of " + over + " over Minecraft's 2,000, the first busy pass ran " + ranFirst + " in "
                + tookFirst + " ms, all by pass " + passes + " (" + Math.max(0, leftOver) + " left); a pass with time to spare left " + leftAfterSpare
                + "; " + ChunkSavePace.report());
        helper.assertTrue(ranFirst > 0 && ranFirst < over, "A busy tick must save some of the " + over + " chunks waiting over 2,000, not all at once: " + ranFirst);
        helper.assertTrue(tookFirst < 25, "A busy tick must give the saves over 2,000 a few milliseconds, not all they take (30): " + tookFirst + " ms");
        helper.assertTrue(leftOver <= 0, "Every chunk waiting over 2,000 must be saved within a few seconds of busy ticks: " + leftOver + " left after " + passes + " passes");
        helper.assertTrue(leftAfterSpare == 0, "A tick with time to spare must save every chunk waiting, as Minecraft does: " + leftAfterSpare + " left");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void inclined_moon_rises_above_earth_and_stays_inside_space(GameTestHelper helper) {
        var moon = CelestialBodies.MOON;
        double highest = -1, lowest = 1;
        for (int t = 0; t < CelestialBodies.moonMonth(); t += 100) {
            Vec3 eye = CelestialBodies.EARTH.spacePosition(new Vec3(4200, 70, -1300), t);
            double up = CelestialBodies.EARTH.frameAt(4200, -1300, t).up().dot(moon.center(t).subtract(eye).normalize());
            highest = Math.max(highest, up); lowest = Math.min(lowest, up);
        }
        System.out.println("COSMOS_PROBE: Moon height over the primary Earth face through an orbit: " + lowest + " to " + highest);
        helper.assertTrue(highest > 0.25 && lowest < 0, "The actual Moon must rise over the primary Earth face and set again: " + lowest + " to " + highest);
        for (int i=0; i<64; i++) {
            double time = moon.orbitPeriodTicks() * i / 64.0;
            Vec3 center = moon.center(time);
            double extent = moon.halfSize() + moon.launchClearance() + 16;
            helper.assertTrue(Math.abs(center.y) + extent < CelestialBodies.spaceReach(),
                    "The inclined Moon and its arrival shell must remain within space's reach: y " + center.y + " +- " + extent);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void nothing_in_space_falls_out_of_the_world(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        double x = -Math.floor(3 * CelestialBodies.EARTH.halfSize()) - 0.5, z = x;
        space.setChunkForced((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4, true);
        List<Entity> placed = new ArrayList<>();
        for (double y : new double[] {-3600, 3600}) {
            var stand = EntityType.ARMOR_STAND.create(space);
            stand.moveTo(x, y, z);
            stand.setNoGravity(true);
            space.addFreshEntity(stand);
            var item = new ItemEntity(space, x + 2, y, z, new ItemStack(Items.IRON_INGOT));
            item.setNoGravity(true);
            space.addFreshEntity(item);
            placed.add(stand);
            placed.add(item);
        }
        helper.runAfterDelay(20, () -> {
            try {
                for (Entity entity : placed) {
                    String what = entity.getType().getDescription().getString() + " at Y " + Math.round(entity.getY());
                    helper.assertTrue(!entity.isRemoved(), "Nothing in space may fall out of the world: the " + what + " was dropped");
                    if (entity instanceof LivingEntity living)
                        helper.assertTrue(living.getHealth() == living.getMaxHealth(), "Nothing in space may take void damage: the " + what + " has " + living.getHealth());
                }
            } finally {
                placed.forEach(Entity::discard);
                space.setChunkForced((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void space_makes_no_files_till_something_is_saved_there(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var chunks = space.getChunkSource().chunkMap;
        int x = ((int) Math.floor(3 * CelestialBodies.EARTH.halfSize()) & ~15) + 8, z = -x;
        BlockPos block = new BlockPos(x, 100, z);
        var chunk = new ChunkPos(block);
        var folder = DimensionType.getStorageFolder(CelestialBodies.SPACE, server.getWorldPath(LevelResource.ROOT));
        String name = "r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca";
        Path region = folder.resolve("region").resolve(name), entities = folder.resolve("entities").resolve(name), poi = folder.resolve("poi").resolve(name);
        UUID[] stand = new UUID[1];
        helper.startSequence()
                .thenExecute(() -> {
                    for (var file : List.of(region, entities, poi))
                        helper.assertTrue(Files.notExists(file), "The test's place in space must be one nothing has used: " + file + " is there");
                    helper.assertTrue(chunks.read(chunk).join().isEmpty(), "A chunk of space never saved must read as nothing");
                    chunks.chunkScanner().scanChunk(chunk, new CollectFields(
                            new FieldSelector(IntTag.TYPE, "DataVersion"))).join();
                    noFiles(helper, "looking for a chunk in the files", region, entities, poi);
                    space.setChunkForced(chunk.x, chunk.z, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(space.getChunkSource().getChunkNow(chunk.x, chunk.z) != null && space.areEntitiesLoaded(chunk.toLong()),
                        "The chunk of space and its creatures must load"))
                .thenExecute(() -> {
                    noFiles(helper, "loading an empty chunk of space", region, entities, poi);
                    space.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
                    var armorStand = EntityType.ARMOR_STAND.create(space);
                    armorStand.moveTo(x + 0.5, block.getY() + 1, z + 0.5);
                    armorStand.setNoGravity(true);
                    space.addFreshEntity(armorStand);
                    stand[0] = armorStand.getUUID();
                })
                .thenIdle(2)
                .thenExecute(() -> space.setChunkForced(chunk.x, chunk.z, false))
                .thenWaitUntil(() -> helper.assertTrue(fileSize(region) > 0 && fileSize(entities) > 0 && space.getEntity(stand[0]) == null,
                        "A chunk of space built in must be saved when let go, its files made (region " + fileSize(region) + " bytes, entities " + fileSize(entities) + ")"))
                .thenExecute(() -> {
                    var saved = chunks.read(chunk).join();
                    helper.assertTrue(saved.isPresent() && holds(saved.get(), "minecraft:stone"), "The saved chunk must hold the block built in it");
                    space.setChunkForced(chunk.x, chunk.z, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(space.getChunkSource().getChunkNow(chunk.x, chunk.z) != null && space.areEntitiesLoaded(chunk.toLong()) && space.getEntity(stand[0]) != null,
                        "The chunk of space must load again, its armor stand too"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(space.getBlockState(block).is(Blocks.STONE), "The block built in space must be read back: " + space.getBlockState(block));
                        helper.assertTrue(Files.notExists(poi), "Reading the chunk back (which looks up its points of interest) must make no poi file: " + poi + " is there");
                    } finally {
                        space.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
                        var again = space.getEntity(stand[0]);
                        if (again != null) again.discard();
                        space.setChunkForced(chunk.x, chunk.z, false);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "space_sections", timeoutTicks = 400)
    public static void space_chunks_share_one_empty_section_till_written(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        int x = ((int) Math.floor(3 * CelestialBodies.EARTH.halfSize()) & ~15) + 8, z = x;
        BlockPos block = new BlockPos(x, 100, z);
        var a = new ChunkPos(block);
        var b = new ChunkPos(a.x + 1, a.z);
        int refused = SpaceSections.refused();
        helper.startSequence()
                .thenExecute(() -> {
                    space.setChunkForced(a.x, a.z, true);
                    space.setChunkForced(b.x, b.z, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(space.getChunkSource().getChunkNow(a.x, a.z) != null && space.getChunkSource().getChunkNow(b.x, b.z) != null,
                        "The two chunks of space must load"))
                .thenExecute(() -> {
                    try {
                        var first = space.getChunkSource().getChunkNow(a.x, a.z);
                        var second = space.getChunkSource().getChunkNow(b.x, b.z);
                        var shared = SpaceSections.allShared(first.getSections());
                        helper.assertTrue(shared != null && SpaceSections.allShared(second.getSections()) == shared,
                                "Every section of two new chunks of space must be the one empty section they share");
                        var spaceBiome = shared.getNoiseBiome(0, 0, 0);
                        int emptyBytes = sent(first).length;
                        helper.assertTrue(Arrays.equals(sent(first), written(first)), "An empty chunk of space must be sent as the bytes Minecraft writes of it");
                        space.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
                        int index = first.getSectionIndex(block.getY());
                        var own = first.getSection(index);
                        helper.assertTrue(!(own instanceof SpaceSections.Shared) && own.getBlockState(block.getX() & 15, block.getY() & 15, block.getZ() & 15).is(Blocks.STONE)
                                && space.getBlockState(block).is(Blocks.STONE), "A block placed in space must go in a section of its chunk's own: " + own.getClass().getSimpleName());
                        for (int i = 0; i < first.getSections().length; i++)
                            if (i != index) helper.assertTrue(first.getSection(i) == shared, "Only the section written in may be the chunk's own: section " + i);
                        helper.assertTrue(SpaceSections.allShared(second.getSections()) == shared && shared.hasOnlyAir()
                                && shared.getBlockState(block.getX() & 15, block.getY() & 15, block.getZ() & 15).isAir() && space.getBlockState(block.east(16)).isAir(),
                                "The block must be in that chunk alone: the shared section and the chunk beside it still only air");
                        helper.assertTrue(Arrays.equals(sent(first), written(first)), "A chunk of space built in must be sent as Minecraft writes it");
                        int bx = b.getMinBlockX(), bz = b.getMinBlockZ();
                        int done = server.getCommands().getDispatcher().execute(String.format(Locale.ROOT, "fillbiome %d 96 %d %d 111 %d minecraft:plains", bx, bz, bx + 15, bz + 15),
                                server.createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput());
                        helper.assertTrue(done > 0, "/fillbiome must fill the second chunk's section: " + done);
                        for (int i = 0; i < second.getSections().length; i++)
                            helper.assertTrue(!(second.getSection(i) instanceof SpaceSections.Shared), "A chunk given new biomes must have sections of its own: section " + i);
                        var filled = second.getNoiseBiome(QuartPos.fromBlock(bx + 8), QuartPos.fromBlock(104), QuartPos.fromBlock(bz + 8));
                        helper.assertTrue(filled.is(Biomes.PLAINS), "/fillbiome must give the second chunk its new biome: " + filled);
                        helper.assertTrue(shared.getNoiseBiome(0, 0, 0) == spaceBiome && !spaceBiome.is(Biomes.PLAINS)
                                && first.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(104), QuartPos.fromBlock(z)) == spaceBiome,
                                "The new biome must be in that chunk alone: the shared section and the first chunk still in space's own");
                        helper.assertTrue(Arrays.equals(sent(second), written(second)), "A chunk of space given new biomes must be sent as Minecraft writes it");
                        helper.assertTrue(SpaceSections.refused() == refused, "Nothing may write into the shared section but through its chunk: " + (SpaceSections.refused() - refused) + " writes left out");
                        helper.assertTrue(own.getStates().getClass() == PalettedContainer.class,
                                "A section of a chunk's own must have Minecraft's own stores, locks and all: " + own.getStates().getClass().getName());
                        var clash = new AtomicReference<Throwable>();
                        var start = new CountDownLatch(1);
                        Runnable readMany = () -> {
                            try {
                                start.await();
                                for (int i = 0; i < 20_000 && clash.get() == null; i++) {
                                    var buffer = new FriendlyByteBuf(Unpooled.buffer());
                                    try {
                                        shared.write(buffer);
                                        shared.getStates().pack(Block.BLOCK_STATE_REGISTRY, PalettedContainer.Strategy.SECTION_STATES);
                                    } finally {
                                        buffer.release();
                                    }
                                }
                            } catch (Throwable e) {
                                clash.compareAndSet(null, e);
                            }
                        };
                        var threads = List.of(new Thread(readMany, "space sections test 1"), new Thread(readMany, "space sections test 2"));
                        threads.forEach(Thread::start);
                        start.countDown();
                        for (var thread : threads) thread.join();
                        helper.assertTrue(clash.get() == null, "Two threads at once in the shared section must both be let in: " + clash.get());
                        System.out.println("COSMOS_TEST: space sections: two new chunks shared one, sent as " + emptyBytes + " bytes of sections each (" + sent(first).length
                                + " once built in); a block and new biomes went in sections of their own; two threads at once in the shared one");
                    } catch (CommandSyntaxException e) {
                        throw new GameTestAssertException("/fillbiome failed: " + e.getMessage());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new GameTestAssertException("Interrupted while two threads read the shared section");
                    } finally {
                        space.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
                        space.setChunkForced(a.x, a.z, false);
                        space.setChunkForced(b.x, b.z, false);
                    }
                })
                .thenSucceed();
    }

    private static byte[] sent(LevelChunk chunk) {
        var buffer = new ClientboundLevelChunkPacketData(chunk).getReadBuffer();
        var bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return bytes;
    }
    private static byte[] written(LevelChunk chunk) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var section : chunk.getSections()) (section instanceof SpaceSections.Shared shared ? shared.fresh() : section).write(buffer);
            var bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return bytes;
        } finally {
            buffer.release();
        }
    }

    private static void noFiles(GameTestHelper helper, String when, Path... files) {
        for (var file : files) helper.assertTrue(Files.notExists(file), "Space must make no file " + when + ": " + file + " is there");
    }

    private static long fileSize(Path file) {
        try {
            return Files.size(file);
        } catch (IOException none) {
            return -1;
        }
    }

    private static boolean holds(CompoundTag chunk, String block) {
        var sections = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            var palette = sections.getCompound(i).getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            for (int j = 0; j < palette.size(); j++) if (palette.getCompound(j).getString("Name").equals(block)) return true;
        }
        return false;
    }

    @GameTest(template = "empty")
    public static void deep_cube_entry_cannot_land_below_the_world(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        for (var body : CelestialBodies.ALL) {
            Entity current = EntityType.ARMOR_STAND.create(space);
            Vec3 middle = body.center(space.getGameTime());
            if (StarSystem.of(middle) != StarSystem.SOL) middle = SpaceFrame.of(body).middle();
            current.moveTo(middle); space.addFreshEntity(current);
            try {
                current = SpaceTravel.land(current,body);
                helper.assertTrue(current != null && current.getY() >= body.exitAltitude()-64,
                        "A deep or delayed entry must arrive safely above terrain, not below the damage void.");
            } finally { if(current != null) current.discard(); }
        }
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void seamless_eye_and_flight_projection(GameTestHelper helper) {
        for (var body : CelestialBodies.ALL) for (double time : new double[] {0, 1234.5, 90_000}) {
            Vec3 feet = new Vec3(4200, body.exitAltitude(), -1300);
            var frame = body.frameAt(feet.x, feet.z, time);
            Vec3 inSpace = body.spacePosition(feet, time);
            Vec3 beforeEye = body.spacePosition(feet.add(0,1.62,0), time);
            Vec3 afterEye = inSpace.add(frame.up().scale(1.62 / body.surfaceScale()));
            double fine = Math.max(1.0E-6, inSpace.length() * 2.0E-15);
            helper.assertTrue(beforeEye.distanceTo(afterEye) < fine, "Eye position must remain continuous across the handoff.");
            helper.assertTrue(Math.abs(body.distanceToSurface(inSpace,time) - body.launchClearance()) < fine,
                    "Launch position must use the same altitude scale as the rendered terrain.");
            helper.assertTrue(Math.abs(SpaceEnvironment.flightSpeedAt(inSpace,time,0.05f)*body.surfaceScale()-0.05) < 1.0E-6,
                    "Held flight input must keep the same apparent speed at the boundary.");
            float boundary = SpaceEnvironment.flightSpeedAt(inSpace,time,0.05f), up3 = SpaceEnvironment.flightSpeedAt(inSpace.add(frame.up().scale(3)),time,0.05f);
            double spaceSpeed = CosmosConfig.SPACE_FLIGHT_SPEED.get();
            helper.assertTrue(boundary <= spaceSpeed ? up3 >= Math.min(7 * boundary, spaceSpeed - 1.0E-6) : up3 - spaceSpeed <= (boundary - spaceSpeed) / 50,
                    "Flight must go toward space's own speed as the player climbs away from the surface: " + body.id() + " " + boundary + " at the crossing, " + up3 + " 3 blocks up.");
            Vec3 orbit = body.center(time).add(frame.up().scale(body.halfSize()+body.launchClearance()+20));
            helper.assertTrue(Math.abs(SpaceEnvironment.flightSpeedAt(orbit,time,0.05f)-CosmosConfig.SPACE_FLIGHT_SPEED.get()) < 1.0E-6,
                    "Orbital flight speed must return smoothly away from the local terrain.");
            Vec3 velocity = new Vec3(0.4,0.8,-0.25);
            Vec3 roundTrip = body.motionToSurface(body.motionToSpace(velocity,inSpace,frame,time),inSpace,frame,time);
            helper.assertTrue(roundTrip.distanceTo(velocity) < 1.0E-9, "Scaled flight velocity must round-trip without loss.");
            var ground = CelestialBodies.MOON.faceFrame(CubeFace.SOUTH, 1300);
            for (double blend : new double[] {0,0.2,0.5,0.9,1}) {
                var interpolated = ground.interpolate(frame,blend);
                helper.assertTrue(Math.abs(interpolated.east().dot(interpolated.up())) < 1.0E-9
                        && Math.abs(interpolated.east().length()-1) < 1.0E-9, "The live sky blend must remain a rigid rotation.");
            }
            helper.assertTrue(ground.interpolate(frame,1).toSpace(new Vec3(0,1,0)).distanceTo(frame.up()) < 1.0E-10,
                    "The departure sky must exactly meet the physical space frame.");
        }
        helper.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void registered_dimensions_and_lunar_terrain(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var moon = server.getLevel(CelestialBodies.MOON_DIMENSION);
        helper.assertTrue(space != null && moon != null, "Both dimensions must be registered in the server.");
        helper.assertTrue(space.getBlockState(BlockPos.ZERO).isAir(), "Space must not generate a start platform or terrain.");
        int low = 1000, high = -1000;
        for (int x = 0; x <= 448; x += 64) {
            for (int z = 0; z <= 448; z += 64) {
                moon.getChunk(x >> 4, z >> 4);
                int y = moon.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                low = Math.min(low, y); high = Math.max(high, y);
                var block = moon.getBlockState(new BlockPos(x, y, z));
                helper.assertTrue(MoonGameTests.lunar(block), "Generated lunar surface must be the Moon's own ground: " + x + "," + y + "," + z + " " + block);
                helper.assertTrue(moon.getFluidState(new BlockPos(x, y + 1, z)).isEmpty(), "Lunar terrain must not contain seas.");
                helper.assertTrue(moon.getBlockState(new BlockPos(x, -64, z)).is(Blocks.BEDROCK), "Lunar floor must be bedrock.");
            }
        }
        helper.assertTrue(high - low >= 15, "Moon needs real crater relief rather than a flat surface: " + low + " to " + high);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void approaching_a_cube_corner_preloads_inside_the_world(GameTestHelper helper) {
        var overworld = helper.getLevel().getServer().getLevel(Level.OVERWORLD);
        long time = helper.getLevel().getGameTime();
        double reach = CelestialBodies.EARTH.halfSize() + 60;
        Vec3 nearCorner = CelestialBodies.EARTH.center(time).add(
                CelestialBodies.EARTH.toSpaceDirection(new Vec3(reach, reach, reach), time));
        Vec3 raw = CelestialBodies.EARTH.surfacePosition(nearCorner, 4200, 544, time);
        Vec3 safe = SpaceTravel.insideBorder(overworld, raw);
        var border = overworld.getWorldBorder();
        helper.assertTrue(Math.abs(raw.z) > border.getMaxZ(), "Test must reproduce an out-of-world mapping.");
        helper.assertTrue(border.isWithinBounds(safe.x, safe.z), "Preload and landing positions must stay inside the world border.");
        SpaceTravel.prewarm(overworld, raw);
        overworld.getChunk(((int) Math.floor(safe.x)) >> 4, ((int) Math.floor(safe.z)) >> 4);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void earth_sky_follows_daylight_and_real_moon_orbit(GameTestHelper helper) {
        for (long dayTime = 0; dayTime < 24_000; dayTime += 1700) {
            for (double time : new double[] {0, 36_000, 90_000.5}) {
                CelestialBodies.atDayTime(time, dayTime, () -> {
                    var frame = CelestialBodies.EARTH.frameAt(4200, -1300, time);
                    helper.assertTrue(Math.abs(frame.east().length() - 1) < 1.0E-9 && Math.abs(frame.up().length() - 1) < 1.0E-9
                                    && Math.abs(frame.east().dot(frame.up())) < 1.0E-9 && Math.abs(frame.up().dot(frame.north())) < 1.0E-9
                                    && frame.east().dot(frame.up().cross(frame.north())) > 0.999999,
                            "Earth's sky frame must be a proper rotation, so cube faces are not mirrored.");
                    Vec3 moon = CelestialBodies.MOON.center(time).subtract(CelestialBodies.EARTH.center(time)).normalize();
                    Vec3 sun = CelestialBodies.sunPosition(time).subtract(CelestialBodies.EARTH.center(time)).normalize();
                    Vec3 skySun = frame.toSurface(CelestialBodies.earthSurfaceSun(4200, -1300, time).subtract(CelestialBodies.EARTH.center(time)).normalize());
                    helper.assertTrue(Math.abs(frame.toSurface(moon).dot(skySun) - moon.dot(sun)) < 1.0E-9,
                            "The Moon's angle from the Sun in Earth's sky must match its real orbital position.");
                    return null;
                });
            }
        }
        CelestialBodies.atDayTime(0, 6000, () -> {
            var noon = CelestialBodies.EARTH.frameAt(4200, -1300, 0);
            double later = CelestialBodies.moonMonth() * 0.3;
            helper.assertTrue(noon.toSurface(CelestialBodies.MOON.center(0)).normalize()
                            .dot(noon.toSurface(CelestialBodies.MOON.center(later)).normalize()) < 0.01,
                    "The Moon must move along its orbit in Earth's sky rather than stay at a fixed position.");
            return null;
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cube_projection_handles_distant_bases(GameTestHelper helper) {
        var points = new double[][] {{0, 0}, {4200, -1300}, {-120000, 24000}, {900000, -160000}};
        for (var body : CelestialBodies.ALL) {
            long period = Math.max(body.rotationPeriodTicks(), body.orbitPeriodTicks());
            for (double time : new double[] {0, period / 8.0, period * 0.625, 4_000_000_123.5}) {
              for (var point : points) {
                Vec3 orbit = body.launchPosition(point[0], point[1], time);
                Vec3 back = body.surfacePosition(orbit, point[0], 128, time);
                double fine = CelestialBodies.gargantuaPlanet(body) ? 0.05 : CelestialBodies.airlessMoonWorld(body) ? 0.001 : 0.00001;
                helper.assertTrue(Math.abs(back.x - point[0]) < fine && Math.abs(back.z - point[1]) < fine,
                        "Cube face projection must return to the original surface coordinates: " + body.id() + " " + (back.x - point[0]) + ", " + (back.z - point[1]));
                var frame = body.frameAt(point[0], point[1], time);
                Vec3 velocity = new Vec3(0.25, 0.5, -0.125);
                helper.assertTrue(frame.toSurface(frame.toSpace(velocity)).distanceTo(velocity) < 1.0E-10,
                        "Flight frame must preserve momentum in both directions.");
            }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rotating_cube_bounds_match_visible_faces(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        helper.assertTrue(server.overworld().getGameTime() == server.getLevel(CelestialBodies.SPACE).getGameTime()
                && server.overworld().getGameTime() == server.getLevel(CelestialBodies.MOON_DIMENSION).getGameTime(),
                "All dimensions must share the celestial rotation clock.");
        for (var body : CelestialBodies.ALL) {
            long spin = Math.abs(body.rotationPeriodTicks());
            double quarter = Math.max(spin, body.orbitPeriodTicks()) / 4.0;
            double tilt = body.axialTilt();
            Vec3 pole = body == CelestialBodies.EARTH ? new Vec3(0, 0, -1) : new Vec3(0, 1, 0);
            Vec3 equator = body == CelestialBodies.EARTH ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            for (double time : new double[] {0, quarter, 4_000_000_123.5}) {
                helper.assertTrue(body.toSpaceDirection(pole, time).distanceTo(body.spinAxis()) < 1.0E-10
                                && Math.abs(body.toSpaceDirection(equator, time).dot(body.spinAxis())) < 1.0E-10,
                        "Each world must spin about its own tilted axis: " + body.id() + " " + body.toSpaceDirection(pole, time));
            }
            helper.assertTrue(Math.signum(body.angularSpeed(1000)) == Math.signum(body.rotationPeriodTicks()) || spin == 0,
                    "Each world must turn its own way: " + body.id() + " " + body.angularSpeed(1000));
            helper.assertTrue(Math.abs(body.spinAxis().y - Math.cos(tilt)) < 1.0E-12, "Spin axis tilt for " + body.id());
            for (double time : new double[] {0, quarter / 2, quarter * 2.5, 4_000_000_123.5}) {
                for (var face : CubeFace.values()) {
                    var frame = body.faceFrame(face, time);
                    Vec3 skin = body.center(time).add(frame.up().scale(body.halfSize()));
                    helper.assertTrue(Math.abs(body.distanceToSurface(skin, time)) < Math.max(1.0E-8, 4 * Math.ulp(body.center(time).length())),
                            "Rendered rotating face must lie on the physical cube boundary.");
                    Vec3 approach = skin.add(frame.up().scale(body.entryClearance() + 1));
                    helper.assertTrue(body.distanceToSurface(approach, time) > body.entryClearance(),
                            "Point beyond the rotating entry shell must remain in space.");
                }
            }
            if (spin > 0) {
                double diagonalTime = spin / 8.0;
                Vec3 corner = body == CelestialBodies.EARTH ? new Vec3(body.halfSize() * 0.95, body.halfSize() * 0.95, 0)
                        : new Vec3(body.halfSize() * 0.95, 0, body.halfSize() * 0.95);
                Vec3 rotatedCorner = body.center(diagonalTime).add(body.toSpaceDirection(corner, diagonalTime));
                helper.assertTrue(body.distanceToSurface(rotatedCorner, diagonalTime) < 0
                                && body.distanceToSurface(rotatedCorner.subtract(body.center(diagonalTime)).add(body.center(0)), 0) > 32,
                        "Entry detection must rotate the cube itself, not keep an axis-aligned box.");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void moon_orbit_tracks_entry_and_preserves_relative_motion(GameTestHelper helper) {
        var body = CelestialBodies.MOON;
        double period = body.orbitPeriodTicks();
        double start = SpaceTime.game(0);
        helper.assertTrue(body.center(start).distanceTo(new Vec3(CelestialBodies.moonOrbitRadius() * Math.cos(CelestialBodies.MOON_ORBIT_INCLINATION),
                CelestialBodies.moonOrbitRadius() * Math.sin(CelestialBodies.MOON_ORBIT_INCLINATION), 0)) < 1.0E-9,
                "Moon orbit must start at its configured radius from Earth's center.");
        helper.assertTrue(body.center(start + period / 4).distanceTo(new Vec3(0, 0, -CelestialBodies.moonOrbitRadius())) < 1.0E-8,
                "Moon must move around Earth, not rotate in place.");
        for (double time : new double[] {0, period / 8, period / 2, period - 0.5, 4_000_000_123.5}) {
            helper.assertTrue(Math.abs(body.center(time).length() - CelestialBodies.moonOrbitRadius()) < 1.0E-8, "Orbital radius must stay constant.");
            Vec3 toEarth = body.toBodyDirection(CelestialBodies.EARTH.center(time).subtract(body.center(time)), time).normalize();
            helper.assertTrue(toEarth.x < -Math.cos(CelestialBodies.MOON_ORBIT_INCLINATION) + 1.0E-6, "Moon's near side must always face Earth: " + toEarth);
            Vec3 finiteVelocity = body.center(time + 0.5).subtract(body.center(time - 0.5));
            helper.assertTrue(body.orbitalVelocity(time).distanceTo(finiteVelocity) < 1.0E-6,
                    "Launch velocity must follow the moving Moon.");
        }
        helper.assertTrue(body.center(period - 0.5).distanceTo(body.center(period + 0.5)) < 1.05 * 2 * Math.PI * CelestialBodies.moonOrbitRadius() / period,
                "Orbit must stay continuous when its clock wraps.");
        Vec3 movedSkin = body.center(period / 4).add(0, body.halfSize(), 0);
        helper.assertTrue(Math.abs(body.distanceToSurface(movedSkin, period / 4)) < 1.0E-8
                && body.distanceToSurface(movedSkin, 0) > 5000, "Entry zone must follow the orbiting cube.");

        var moon = helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION);
        var entity = EntityType.ARMOR_STAND.create(moon);
        entity.moveTo(2300, body.exitAltitude(), -500, 35, -20);
        entity.setNoGravity(true);
        moon.addFreshEntity(entity);
        Entity current = entity;
        try {
            Vec3 motion = new Vec3(0.25, 0.5, -0.125);
            entity.setDeltaMovement(motion);
            long time = moon.getGameTime();
            Vec3 expected = body.motionToSpace(motion, body.spacePosition(entity.position(), time), body.frameAt(2300, -500, time), time);
            current = SpaceTravel.launch(entity, body);
            helper.assertTrue(current != null && current.getDeltaMovement().distanceTo(expected) < 1.0E-9,
                    "Moon departure must inherit orbital momentum.");
            current = SpaceTravel.land(current, body);
            helper.assertTrue(current != null && Math.abs(current.getX() - 2300) < 1.0E-6
                    && Math.abs(current.getZ() + 500) < 1.0E-6, "Moving-Moon round trip changed surface coordinates.");
            helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 1.0E-9,
                    "Landing must restore motion relative to the Moon.");
            helper.succeed();
        } finally { if (current != null) current.discard(); }
    }

    @GameTest(template = "empty")
    public static void earth_round_trip_preserves_motion_look_and_equipment(GameTestHelper helper) {
        var earth = helper.getLevel().getServer().overworld();
        LivingEntity entity = EntityType.ARMOR_STAND.create(earth);
        helper.assertTrue(entity != null, "Test entity could not be created.");
        Entity current = entity;
        try {
            entity.moveTo(4200, CelestialBodies.EARTH.exitAltitude(), -1300, 37, -42);
            entity.setNoGravity(true);
            entity.setCustomName(Component.literal("Cosmos expedition equipment"));
            entity.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            earth.addFreshEntity(entity);
            Vec3 motion = new Vec3(0.25, 0.5, -0.125), look = entity.getLookAngle();
            entity.setDeltaMovement(motion);
            current = SpaceTravel.launch(entity, CelestialBodies.EARTH);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Earth launch failed.");
            helper.assertTrue(SpaceTravel.coolingDown(current), "Launch must prevent immediate reverse travel.");
            current = SpaceTravel.land(current, CelestialBodies.EARTH);
            helper.assertTrue(current != null && current.level().dimension().equals(Level.OVERWORLD), "Earth re-entry failed.");
            helper.assertTrue(Math.abs(current.getX() - 4200) < 0.00001 && Math.abs(current.getZ() + 1300) < 0.00001, "Return coordinates drifted.");
            helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 0.00001, "Momentum was lost in the dimension handoff.");
            helper.assertTrue(current.getLookAngle().distanceTo(look) < 0.001, "Camera direction changed during the round trip: expected " + look + " actual " + current.getLookAngle());
            helper.assertTrue(current.getCustomName().getString().equals("Cosmos expedition equipment"), "Entity data was lost.");
            helper.assertTrue(((LivingEntity) current).getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET), "Equipment was lost.");
            helper.assertTrue(current.fallDistance == 0, "Re-entry carried stale fall damage.");
            helper.succeed();
        } finally { if (current != null) current.discard(); }
    }

    @GameTest(template = "empty")
    public static void gravity_is_local_and_restores_after_travel(GameTestHelper helper) {
        var moon = helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION);
        LivingEntity entity = EntityType.ARMOR_STAND.create(moon);
        moon.addFreshEntity(entity);
        Entity current = entity;
        try {
            entity.moveTo(0, 180, 0, 0, 0);
            double base = entity.getAttributeBaseValue(Attributes.GRAVITY);
            SpaceEnvironment.update(entity);
            helper.assertTrue(Math.abs(entity.getAttributeValue(Attributes.GRAVITY) - base / 6) < 1.0E-8, "Moon gravity must be one sixth normal.");
            current = SpaceTravel.launch(entity, CelestialBodies.MOON);
            SpaceEnvironment.update((LivingEntity) current);
            helper.assertTrue(((LivingEntity) current).getAttributeValue(Attributes.GRAVITY) == 0, "Space must have zero gravity.");
            current = SpaceTravel.land(current, CelestialBodies.EARTH);
            SpaceEnvironment.update((LivingEntity) current);
            helper.assertTrue(Math.abs(((LivingEntity) current).getAttributeValue(Attributes.GRAVITY) - base) < 1.0E-8, "Gravity modifier leaked into Earth.");
            helper.succeed();
        } finally { if (current != null) current.discard(); }
    }

    @GameTest(template = "empty")
    public static void occupied_vehicles_are_not_split_by_travel(GameTestHelper helper) {
        var level = helper.getLevel();
        var vehicle = helper.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
        var passenger = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(1, 3, 1));
        try {
            passenger.startRiding(vehicle, true);
            helper.assertTrue(SpaceTravel.launch(passenger, CelestialBodies.EARTH) == null, "Mounted passengers must not be detached and transferred.");
            helper.assertTrue(SpaceTravel.launch(vehicle, CelestialBodies.EARTH) == null, "Vehicles with passengers must await ship support.");
            helper.assertTrue(passenger.getVehicle() == vehicle && passenger.level() == vehicle.level(), "Vehicle occupants became separated.");
            helper.succeed();
        } finally { passenger.discard(); vehicle.discard(); }
    }
}
