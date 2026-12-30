package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.MercuryOrbit;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.MercuryGeography;
import com.beyondthecosmos.world.MercuryLandforms;
import com.beyondthecosmos.world.MercuryLandforms.Region;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MercuryGameTests {
    public static Vec3 surfaceAt(double lat, double lon) {
        var body = CelestialBodies.MERCURY;
        double[] d = MercuryLandforms.direction(lat, lon);
        double toFace = body.halfSize() / Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2])));
        Vec3 space = body.center(0).add(body.toSpaceDirection(new Vec3(d[0], d[1], d[2]).scale(toFace + 0.5 * CelestialBodies.SIZE_SCALE * CelestialBody.ROUND_SIZE), 0));
        return body.surfacePosition(space, 0, 0, 0);
    }
    static MercuryGeography.Column column(double lat, double lon) {
        Vec3 at = surfaceAt(lat, lon);
        return MercuryGeography.at(at.x, at.z);
    }
    static MercuryLandforms.Field field(double lat, double lon) {
        double[] d = MercuryLandforms.direction(lat, lon);
        return MercuryLandforms.at(d[0], d[1], d[2]);
    }
    public static final double[][] SITES = {{24, 170}, {47.39, 150.74}, {25.2, 57.6}, {56.2, 16.8}, {-10, 30}, {85.1, -62.6}, {-31.5, -17.3}};
    public static final Region[] SITE_REGIONS = {Region.SMOOTH_PLAINS, Region.MASSIFS, Region.SMOOTH_PLAINS, Region.BRIGHT_RAYS,
            Region.CRATERED_TERRAIN, Region.POLAR_ICE, Region.CHAOTIC_TERRAIN};
    public static final double[] TYAGARAJA = {3.9, -148.9};
    public static boolean rightTop(Region region, BlockState top) {
        boolean regolith = top.is(CosmosContent.MERCURIAN_REGOLITH.get()), rock = top.is(CosmosContent.MERCURIAN_ROCK.get()),
                bright = top.is(CosmosContent.BRIGHT_MERCURIAN_REGOLITH.get());
        return switch (region) {
            case CRATERED_TERRAIN, SMOOTH_PLAINS, CHAOTIC_TERRAIN -> regolith || rock;
            case MASSIFS -> rock;
            case BRIGHT_RAYS -> bright || rock;
            case HOLLOWS -> bright;
            case POLAR_ICE -> top.is(Blocks.PACKED_ICE) || regolith;
        };
    }

    @GameTest(template = "empty")
    public static void mercury_terrain_follows_the_orbital_art(GameTestHelper helper) {
        var caloris = column(24, 170);
        var montes = column(47.39, 150.74);
        var rachmaninoff = column(25.2, 57.6);
        var cratered = column(-10, 30);
        System.out.println("COSMOS_PROBE: Mercury Caloris floor " + caloris + ", Caloris Montes " + montes + ", Rachmaninoff " + rachmaninoff
                + ", cratered terrain " + cratered + ", Hokusai's ejecta " + column(56.2, 16.8) + ", Prokofiev " + column(85.1, -62.6));
        helper.assertTrue(caloris.region() == Region.SMOOTH_PLAINS && montes.region() == Region.MASSIFS && montes.height() > caloris.height() + 80,
                "Caloris must be a basin of smooth plains inside the Caloris Montes: " + caloris + " vs " + montes);
        helper.assertTrue(rachmaninoff.height() < MercuryLandforms.DATUM - 80, "Rachmaninoff's floor must lie deep: " + rachmaninoff);
        helper.assertTrue(column(56.2, 16.8).region() == Region.BRIGHT_RAYS, "Hokusai's ejecta must be bright");
        helper.assertTrue(column(85.1, -62.6).region() == Region.POLAR_ICE, "Prokofiev's shadowed floor must hold ice");
        helper.assertTrue(column(-31.5, -17.3).region() == Region.CHAOTIC_TERRAIN, "Caloris's antipode must be jumbled terrain");
        double low = field(-50.5, -36.2).height(), high = field(-50.5, -34.7).height();
        helper.assertTrue(high > low + 20, "Discovery Rupes must stand as a cliff: " + low + " to " + high);
        var exact = field(-23.5, 141.25);
        helper.assertTrue(Math.abs(exact.lat() + 23.5) < 1e-9 && Math.abs(exact.lon() - 141.25) < 1e-9, "The landform field must map latitude and longitude back exactly");
        double lowest = 1e9, floor = field(25.2, 57.6).height();
        var heights = new TreeMap<Double, double[]>();
        for (double lat = -88; lat <= 88; lat += 1) for (double lon = -180; lon < 180; lon += 1) {
            double h = field(lat, lon).height();
            if (Math.abs(lat - 27.6) > 5 || Math.abs(lon - 57.6) > 6) lowest = Math.min(lowest, h);
            heights.put(h, new double[] {lat, lon});
            if (heights.size() > 60) heights.pollFirstEntry();
        }
        helper.assertTrue(floor < lowest, "Rachmaninoff must be the lowest ground: " + floor + " vs " + lowest);
        var peaks = new ArrayList<double[]>();
        for (double[] near : heights.descendingMap().values())
            if (peaks.size() < 6 && peaks.stream().noneMatch(p -> Math.abs(p[0] - near[0]) < 3 && Math.abs(p[1] - near[1]) < 3)) peaks.add(near);
        double highest = -1e9;
        double[] peak = null;
        for (double[] near : peaks) for (double lat = near[0] - 0.8; lat <= near[0] + 0.8; lat += 0.02)
            for (double lon = near[1] - 0.8; lon <= near[1] + 0.8; lon += 0.02) {
                double h = column(lat, lon).height();
                if (h > highest) { highest = h; peak = new double[] {lat, lon}; }
            }
        System.out.println("COSMOS_PROBE: Mercury's highest ground Y " + highest + " at " + peak[0] + "," + peak[1] + "; exit height " + CelestialBodies.MERCURY.exitAltitude());
        helper.assertTrue(highest + 40 < CelestialBodies.MERCURY.exitAltitude(), "Mercury's exit height must clear its highest ground: " + highest);
        var seen = EnumSet.noneOf(Region.class);
        for (double lat = -88; lat <= 88; lat += 4) for (double lon = -180; lon < 180; lon += 4) {
            var c = column(lat, lon);
            helper.assertTrue(c.height() >= -50 && c.height() <= 260, "Mercury terrain must stay inside its world: " + c.height() + " at " + lat + "," + lon);
            seen.add(c.region());
        }
        Vec3 tyagaraja = surfaceAt(TYAGARAJA[0], TYAGARAJA[1]);
        double[] pit = MercuryGeography.hollowNear(tyagaraja.x, tyagaraja.z);
        helper.assertTrue(pit != null && MercuryGeography.at(pit[0], pit[1]).region() == Region.HOLLOWS, "Tyagaraja must have hollows");
        seen.add(Region.HOLLOWS);
        seen.add(column(85.1, -62.6).region());
        helper.assertTrue(seen.size() == Region.values().length, "Every Mercury region must turn up: " + seen);
        helper.assertTrue(Math.abs(SpaceEnvironment.gravityFactor(CelestialBodies.MERCURY_DIMENSION) - 0.38) < 1e-9, "Mercury gravity must be 0.38 g");
        helper.succeed();
    }

    static double mercurySunHeight(Vec3 surface, double time) {
        var body = CelestialBodies.MERCURY;
        Vec3 at = body.spacePosition(surface, time);
        Vec3 sun = CelestialBodies.mercurySurfaceSun(surface.x, surface.z, time).subtract(at).normalize();
        return body.frameAt(surface.x, surface.z, time).up().dot(sun);
    }
    private static double eastward(double from, double to) {
        return ((MercuryOrbit.subsolarLongitude(to) - MercuryOrbit.subsolarLongitude(from)) % 360 + 540) % 360 - 180;
    }
    @GameTest(template = "empty")
    public static void mercury_days_follow_its_spin_orbit_resonance(GameTestHelper helper) {
        for (double lat : new double[] {0, 40, -40}) for (double lon : new double[] {20, -120, 160}) {
            Vec3 site = surfaceAt(lat, lon);
            double previous = mercurySunHeight(site, 0), last = Double.NaN;
            int sunrises = 0;
            for (int t = 50; t < 400_000; t += 50) {
                double h = mercurySunHeight(site, t);
                if (previous < 0 && h >= 0) {
                    helper.assertTrue(Double.isNaN(last) || Math.abs(t - last - CelestialBodies.MERCURY_SOLAR_DAY) <= 1_500,
                            "A Mercury day must last an hour (" + (t - last) + " ticks at " + lat + "," + lon + ")");
                    double east = ((MercuryOrbit.subsolarLongitude(t) - lon) % 360 + 540) % 360 - 180;
                    helper.assertTrue(Math.abs(east - 90) < 3, "The Sun must rise in the east on Mercury: " + east + " at " + lat + "," + lon);
                    last = t; sunrises++;
                }
                previous = h;
            }
            helper.assertTrue(sunrises >= 5, "The Sun must rise every Mercury day at " + lat + "," + lon + ": " + sunrises);
        }
        var mercury = CelestialBodies.MERCURY;
        double widest = 0;
        for (long t = 0; t < 3_000_000; t += 7_000) {
            double v = MercuryOrbit.yearAngle(t);
            Vec3 real = new Vec3(-Math.cos(v), 0, -Math.sin(v)), own = CelestialBodies.mercurySunPosition(t).subtract(mercury.center(t)).normalize();
            widest = Math.max(widest, Math.toDegrees(Math.acos(Math.clamp(real.dot(own), -1, 1))));
        }
        Vec3 earth = mercury.center(0).scale(-1).normalize(), sun0 = CelestialBodies.mercurySunPosition(0).subtract(mercury.center(0)).normalize();
        System.out.println("COSMOS_PROBE: Mercury's Sun stands at most " + widest + " degrees from the real Sun's place; at the start Earth is "
                + Math.toDegrees(Math.acos(Math.clamp(earth.dot(sun0), -1, 1))) + " degrees from it in Mercury's sky");
        helper.assertTrue(widest < 25, "Mercury's Sun must stand where the real Sun is: up to " + widest + " degrees off");
        int samples = 0, onDisc = 0, beside = 0;
        for (long t = 0; t < 2 * MarsOrbit.earthYear(); t += 600, samples++) {
            Vec3 at = mercury.center(t), sun = CelestialBodies.mercurySunPosition(t).subtract(at).normalize();
            double sunRadius = CelestialBodies.sunHalfSize() / CelestialBodies.mercurySunDistance(t);
            for (var body : new CelestialBody[] {CelestialBodies.EARTH, CelestialBodies.MOON, CelestialBodies.VENUS, CelestialBodies.MARS}) {
                Vec3 to = body.center(t).subtract(at);
                double angle = Math.acos(Math.clamp(to.normalize().dot(sun), -1, 1));
                if (angle < sunRadius + body.halfSize() / to.length()) onDisc++;
                else if (angle < sunRadius * 3) beside++;
            }
        }
        System.out.println("COSMOS_PROBE: from Mercury another world stands on its Sun " + 100.0 * onDisc / samples + "% of the time, in its glow "
                + 100.0 * beside / samples + "%");
        double closest = Double.MAX_VALUE, widestOff = 0;
        long perihelion = 0;
        for (long t = 0; t < CelestialBodies.MERCURY_SOLAR_DAY; t += 10) {
            double ratio = MercuryOrbit.surfaceSunDistanceRatio(t);
            if (ratio < closest) { closest = ratio; perihelion = t; }
            widestOff = Math.max(widestOff, ratio);
        }
        double hot = MercuryOrbit.subsolarLongitude(perihelion);
        System.out.println("COSMOS_PROBE: Mercury's perihelion at game time " + perihelion + ", the Sun over " + hot + " degrees east; Sun from "
                + closest + " to " + widestOff + " AU");
        helper.assertTrue(Math.abs(hot) < 1 || Math.abs(Math.abs(hot) - 180) < 1, "At perihelion the Sun must stand over a hot pole: " + hot);
        helper.assertTrue(closest < 0.31 && widestOff > 0.46, "Mercury's Sun must grow at perihelion and shrink at aphelion: " + closest + " to " + widestOff);
        helper.assertTrue(eastward(perihelion - 800, perihelion) > 0 && eastward(perihelion, perihelion + 800) > 0 && eastward(perihelion, perihelion + 18_000) < -60,
                "The Sun must back up near perihelion and otherwise move west");
        int crossings = 0;
        double offBy = 0;
        for (double off = 0; off <= 5 && crossings != 3; off += 0.25) for (double side : new double[] {1, -1}) {
            if (crossings == 3) break;
            Vec3 warm = surfaceAt(0, hot - 90 + side * off);
            crossings = 0;
            boolean up = mercurySunHeight(warm, perihelion - 3600) > 0;
            for (long t = perihelion - 3600; t <= perihelion + 3600; t += 10) {
                boolean now = mercurySunHeight(warm, t) > 0;
                if (now != up) crossings++;
                up = now;
            }
            offBy = side * off;
        }
        System.out.println("COSMOS_PROBE: Mercury's double sunrise, " + offBy + " degrees east of 90 west of the hot pole");
        helper.assertTrue(crossings == 3, "Near a warm pole the Sun must rise, set and rise again round perihelion: " + crossings + " crossings");
        Vec3 equator = mercury.center(1000).add(mercury.toSpaceDirection(new Vec3(1, 0, 0), 1000).scale(mercury.halfSize()));
        Vec3 spin = mercury.pointVelocity(equator, 1000).subtract(mercury.orbitalVelocity(1000));
        helper.assertTrue(mercury.spinAxis().dot(equator.subtract(mercury.center(1000)).cross(spin)) > 0, "Mercury must turn forwards, as Earth does");
        double nearest = Double.MAX_VALUE, farthest = 0, sunNear = Double.MAX_VALUE, sunFar = 0;
        for (long t = 0; t < 2 * MarsOrbit.earthYear(); t += 6_000) {
            double distance = mercury.center(t).length();
            nearest = Math.min(nearest, distance); farthest = Math.max(farthest, distance);
            sunNear = Math.min(sunNear, MercuryOrbit.sunDistanceRatio(t)); sunFar = Math.max(sunFar, MercuryOrbit.sunDistanceRatio(t));
        }
        System.out.println("COSMOS_PROBE: Mercury from Earth " + (int) nearest + " to " + (int) farthest + " blocks, now " + (int) mercury.center(0).length()
                + "; from the Sun " + sunNear + " to " + sunFar + " AU");
        double au = CelestialBodies.DISTANCE_SCALE * CelestialBodies.apart();
        helper.assertTrue(nearest > 76_000 * au && nearest < 95_000 * au && farthest > 205_000 * au && farthest < 226_000 * au, "Mercury must swing between near Earth and far behind the Sun");
        helper.assertTrue(mercury.center(SpaceTime.game(0)).length() > 76_000 * au && mercury.center(SpaceTime.game(0)).length() < 108_000 * au, "A new world must start Mercury well off Earth: " + mercury.center(SpaceTime.game(0)).length());
        helper.assertTrue(sunNear > 0.30 && sunNear < 0.315 && sunFar > 0.46 && sunFar < 0.47, "Mercury's orbit must be its real ellipse, 0.31 to 0.47 AU");
        long year = MercuryOrbit.mercuryYear();
        for (long t = 0; t < year; t += year / 50) {
            Vec3 fromSun = mercury.center(t).subtract(CelestialBodies.sunPosition(t));
            Vec3 velocity = mercury.orbitalVelocity(t).subtract(CelestialBodies.sunPosition(t + 0.5).subtract(CelestialBodies.sunPosition(t - 0.5))).scale(20);
            double expected = Math.sqrt(Gravity.sunMu() * (2 / Math.hypot(fromSun.x, fromSun.z) - 1 / MercuryOrbit.mercuryRadius()));
            helper.assertTrue(Math.abs(Math.hypot(velocity.x, velocity.z) / expected - 1) < 0.005,
                    "Mercury must go round the Sun as fast as its pull needs: " + Math.hypot(velocity.x, velocity.z) + " against " + expected);
        }
        for (long t = 0; t < year; t += year / 100)
            helper.assertTrue(Math.abs(mercury.center(t).y) + mercury.halfSize() + mercury.launchClearance() < CelestialBodies.spaceReach(), "Mercury must stay within space's reach");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 800)
    public static void mercury_dimension_generates_the_mapped_surface(GameTestHelper helper) {
        ServerLevel mercury = helper.getLevel().getServer().getLevel(CelestialBodies.MERCURY_DIMENSION);
        helper.assertTrue(mercury != null, "The Mercury dimension must exist");
        helper.assertTrue(!mercury.dimensionType().ultraWarm(), "Water must behave on Mercury as on the Moon (information-only rules)");
        for (int i = 0; i < SITES.length; i++) {
            Vec3 at = surfaceAt(SITES[i][0], SITES[i][1]);
            var pos = BlockPos.containing(at);
            mercury.getChunk(pos);
            int ground = mercury.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var column = MercuryGeography.at(pos.getX(), pos.getZ());
            BlockState top = mercury.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            System.out.println("COSMOS_PROBE: Mercury site " + SITES[i][0] + "," + SITES[i][1] + " ground " + ground + " mapped " + column + " top " + top.getBlock());
            helper.assertTrue(Math.abs(ground - column.height()) < 3, "Mercury ground must follow its map at " + SITES[i][0] + "," + SITES[i][1]
                    + ": generated " + ground + ", mapped " + column.height());
            helper.assertTrue(column.region() == SITE_REGIONS[i], "Wrong Mercury region at " + SITES[i][0] + "," + SITES[i][1] + ": " + column.region());
            helper.assertTrue(rightTop(column.region(), top), "Wrong Mercury surface at " + SITES[i][0] + "," + SITES[i][1] + ": " + top);
            helper.assertTrue(mercury.getBlockState(new BlockPos(pos.getX(), -64, pos.getZ())).is(Blocks.BEDROCK), "Mercury's floor must be bedrock");
            if (column.region() == Region.POLAR_ICE)
                helper.assertTrue(mercury.getBlockState(new BlockPos(pos.getX(), ground - 3, pos.getZ())).is(Blocks.PACKED_ICE), "Ice must lie under Prokofiev's floor");
        }
        Vec3 tyagaraja = surfaceAt(TYAGARAJA[0], TYAGARAJA[1]);
        double[] pit = MercuryGeography.hollowNear(tyagaraja.x, tyagaraja.z);
        helper.assertTrue(pit != null, "Tyagaraja must have hollows");
        var pos = BlockPos.containing(pit[0], 0, pit[1]);
        mercury.getChunk(pos);
        int ground = mercury.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        BlockState top = mercury.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
        System.out.println("COSMOS_PROBE: Mercury hollow at " + pos.getX() + "," + pos.getZ() + " radius " + (int) pit[2] + " ground " + ground + " top " + top.getBlock());
        helper.assertTrue(top.is(CosmosContent.BRIGHT_MERCURIAN_REGOLITH.get()), "A hollow's floor must be bright: " + top);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mercury_round_trip_keeps_place_motion_and_gravity(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel mercury = server.getLevel(CelestialBodies.MERCURY_DIMENSION);
        var body = CelestialBodies.MERCURY;
        var entity = EntityType.ARMOR_STAND.create(mercury);
        Vec3 site = surfaceAt(24, 170);
        entity.moveTo(site.x, body.exitAltitude(), site.z, 35, -20);
        entity.setNoGravity(true);
        mercury.addFreshEntity(entity);
        Entity current = entity;
        try {
            double base = entity.getAttributeBaseValue(Attributes.GRAVITY);
            SpaceEnvironment.update(entity);
            helper.assertTrue(Math.abs(entity.getAttributeValue(Attributes.GRAVITY) - base * CelestialBodies.MERCURY_GRAVITY) < 1.0E-8, "Mercury gravity must be 0.38 g");
            Vec3 motion = new Vec3(0.25, 0.5, -0.125);
            entity.setDeltaMovement(motion);
            current = SpaceTravel.launch(entity, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Mercury launch failed");
            long arrived = current.level().getGameTime();
            helper.assertTrue(SpaceFrame.at(current.position()).equals(SpaceFrame.MERCURY),
                    "Leaving Mercury must come out in Mercury's slot of space");
            helper.assertTrue(Math.abs(body.distanceToSurface(SpaceFrame.toTrue(current.position(), arrived), arrived) - body.launchClearance()) < 0.01,
                    "Leaving Mercury must arrive just above it in space");
            current = SpaceTravel.land(current, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.MERCURY_DIMENSION), "Mercury landing failed");
            helper.assertTrue(Math.abs(current.getX() - site.x) < 1.0E-6 && Math.abs(current.getZ() - site.z) < 1.0E-6, "A Mercury round trip changed place");
            helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 1.0E-6, "Landing must restore motion relative to Mercury");
            var space = server.getLevel(CelestialBodies.SPACE);
            var deep = EntityType.ARMOR_STAND.create(space);
            deep.moveTo(body.center(space.getGameTime())); space.addFreshEntity(deep);
            var landed = SpaceTravel.land(deep, body);
            helper.assertTrue(landed != null && landed.getY() >= body.exitAltitude() - 64 && landed.getY() > 200,
                    "A deep Mercury entry must land above the terrain: " + (landed == null ? "none" : landed.getY()));
            if (landed != null) landed.discard();
            helper.succeed();
        } finally { if (current != null) current.discard(); }
    }

    private MercuryGameTests() {}
}
