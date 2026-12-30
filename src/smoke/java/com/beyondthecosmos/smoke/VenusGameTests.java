package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.ores.OreVeins;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.VenusOrbit;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.VenusGeography;
import com.beyondthecosmos.world.VenusLandforms;
import com.beyondthecosmos.world.VenusLandforms.Region;
import java.util.EnumSet;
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
public final class VenusGameTests {
    public static Vec3 surfaceAt(double lat, double lon) {
        var body = CelestialBodies.VENUS;
        double[] d = VenusLandforms.direction(lat, lon);
        double toFace = body.halfSize() / Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2])));
        Vec3 space = body.center(0).add(body.toSpaceDirection(new Vec3(d[0], d[1], d[2]).scale(toFace + 0.5 * CelestialBodies.SIZE_SCALE * CelestialBody.ROUND_SIZE), 0));
        return body.surfacePosition(space, 0, 0, 0);
    }
    static VenusGeography.Column column(double lat, double lon) {
        Vec3 at = surfaceAt(lat, lon);
        return VenusGeography.at(at.x, at.z);
    }
    public static final double[][] SITES = {{22, -35}, {63.2, 3.2}, {1.5, -165.4}, {-14.6, 155.8}, {-2.8, 85.6}, {-56, -6}};
    public static final Region[] SITE_REGIONS = {Region.PLAINS, Region.MOUNTAINS, Region.VOLCANOES, Region.RIFTS, Region.HIGHLANDS, Region.LAVA_FIELDS};
    public static boolean rightTop(Region region, BlockState top) {
        return switch (region) {
            case PLAINS -> top.is(CosmosContent.VENUSIAN_REGOLITH.get()) || top.is(CosmosContent.VENUSIAN_BASALT.get());
            case HIGHLANDS, MOUNTAINS -> top.is(CosmosContent.VENUSIAN_TESSERA.get());
            case LAVA_FIELDS, VOLCANOES -> top.is(CosmosContent.VENUSIAN_BASALT.get());
            case RIFTS -> top.is(CosmosContent.VENUSIAN_REGOLITH.get()) || top.is(CosmosContent.VENUSIAN_TESSERA.get())
                    || top.is(CosmosContent.VENUSIAN_BASALT.get());
        };
    }

    @GameTest(template = "empty")
    public static void venus_terrain_follows_the_orbital_art(GameTestHelper helper) {
        VenusGeography.Column plains = column(22, -35), maxwell = column(65.2, 4.2), lakshmi = column(68, -22), maat = column(1.5, -165.4),
                atla = column(10, -150), diana = column(-14.6, 155.8), ovda = column(-2.8, 85.6), fortuna = column(70, 40);
        System.out.println("COSMOS_PROBE: Venus plains " + plains + ", Maxwell " + maxwell + ", Lakshmi " + lakshmi + ", Maat flank " + maat
                + ", Diana " + diana + ", Ovda " + ovda + ", Fortuna " + fortuna);
        helper.assertTrue(maxwell.region() == Region.MOUNTAINS && maxwell.height() > 250, "Maxwell Montes must be Venus's great mountains: " + maxwell);
        helper.assertTrue(lakshmi.height() > plains.height() + 60, "Lakshmi Planum must be a high plateau: " + lakshmi + " vs " + plains);
        helper.assertTrue(maat.region() == Region.VOLCANOES && maat.height() > atla.height() + 40, "Maat Mons must rise over Atla Regio: " + maat + " vs " + atla);
        helper.assertTrue(diana.region() == Region.RIFTS && diana.height() < VenusLandforms.DATUM - 40, "Diana Chasma must be a deep rift: " + diana);
        helper.assertTrue(ovda.region() == Region.HIGHLANDS && fortuna.region() == Region.HIGHLANDS, "Aphrodite's Ovda Regio and Ishtar's Fortuna Tessera must be highlands");
        helper.assertTrue(column(-56, -6).region() == Region.LAVA_FIELDS, "Mylitta Fluctus must be a lava-flow field");
        double[] d = VenusLandforms.direction(-23.5, 141.25);
        var field = VenusLandforms.at(d[0], d[1], d[2]);
        helper.assertTrue(Math.abs(field.lat() + 23.5) < 1e-9 && Math.abs(field.lon() - 141.25) < 1e-9, "The landform field must map latitude and longitude back exactly");
        var seen = EnumSet.noneOf(Region.class);
        double highest = -1e9;
        for (double lat = -88; lat <= 88; lat += 4) for (double lon = -180; lon < 180; lon += 4) {
            var c = column(lat, lon);
            helper.assertTrue(c.height() >= -40 && c.height() <= 312, "Venus terrain must stay inside its world: " + c.height() + " at " + lat + "," + lon);
            seen.add(c.region());
            if (Math.abs(lat - 65) > 6 || Math.abs(lon - 3) > 12) highest = Math.max(highest, c.height());
        }
        helper.assertTrue(seen.size() == Region.values().length, "Every Venus region must turn up: " + seen);
        helper.assertTrue(maxwell.height() > highest, "Maxwell Montes must be the highest point: " + maxwell.height() + " vs " + highest);
        helper.assertTrue(Math.abs(SpaceEnvironment.gravityFactor(CelestialBodies.VENUS_DIMENSION) - 0.9) < 1e-9, "Venus gravity must be 0.9 g");
        helper.succeed();
    }

    static double venusSunHeight(Vec3 surface, double time, double dayTime) {
        var body = CelestialBodies.VENUS;
        return CelestialBodies.atDayTime(time, dayTime, () -> {
            Vec3 at = body.spacePosition(surface, time);
            Vec3 sun = CelestialBodies.venusSurfaceSun(surface.x, surface.z, time).subtract(at).normalize();
            return body.frameAt(surface.x, surface.z, time).up().dot(sun);
        });
    }
    @GameTest(template = "empty")
    public static void venus_days_are_long_and_backwards(GameTestHelper helper) {
        double rate = CelestialBodies.DAY_RATE;
        for (double lat : new double[] {0, 40, -40}) for (double lon : new double[] {20, -120, 160}) {
            Vec3 site = surfaceAt(lat, lon);
            double previous = venusSunHeight(site, 0, 0), last = Double.NaN;
            int sunrises = 0;
            for (int t = 125; t < 1_000_000; t += 125) {
                double h = venusSunHeight(site, t, t * rate);
                if (previous < 0 && h >= 0) {
                    helper.assertTrue(Double.isNaN(last) || Math.abs(t - last - CelestialBodies.VENUS_SOLAR_DAY / rate) <= 250,
                            "A Venus day must last two days (" + (t - last) + " ticks at " + lat + "," + lon + ")");
                    final int at = t;
                    Vec3 toSun = CelestialBodies.atDayTime(t, t * rate, () -> CelestialBodies.VENUS.toBodyDirection(
                            CelestialBodies.sunPosition(at).subtract(CelestialBodies.VENUS.center(at)), at)).normalize();
                    double subsolar = Math.toDegrees(Math.atan2(-toSun.z, toSun.x)) + VenusLandforms.LON_OFFSET;
                    double west = ((lon - subsolar) % 360 + 540) % 360 - 180;
                    helper.assertTrue(Math.abs(west - 90) < 3, "The Sun must rise in the west on Venus: " + west + " at " + lat + "," + lon);
                    last = t; sunrises++;
                }
                previous = h;
            }
            helper.assertTrue(sunrises >= 7, "The Sun must rise every Venus day at " + lat + "," + lon + ": " + sunrises);
        }
        helper.assertTrue(venusSunHeight(surfaceAt(0, 0), 0, 6000) > 0.9 && venusSunHeight(surfaceAt(0, 180), 0, 6000) < -0.9,
                "Venus's lit half must face its Sun");
        var venus = CelestialBodies.VENUS;
        Vec3 equator = venus.center(1000).add(venus.toSpaceDirection(new Vec3(1, 0, 0), 1000).scale(venus.halfSize()));
        Vec3 spin = venus.pointVelocity(equator, 1000).subtract(venus.orbitalVelocity(1000));
        Vec3 earthEquator = CelestialBodies.EARTH.center(1000).add(CelestialBodies.EARTH.toSpaceDirection(new Vec3(1, 0, 0), 1000).scale(960));
        Vec3 earthSpin = CelestialBodies.EARTH.pointVelocity(earthEquator, 1000).subtract(CelestialBodies.EARTH.orbitalVelocity(1000));
        double venusSense = venus.spinAxis().dot(equator.subtract(venus.center(1000)).cross(spin));
        double earthSense = CelestialBodies.EARTH.spinAxis().dot(earthEquator.subtract(CelestialBodies.EARTH.center(1000)).cross(earthSpin));
        helper.assertTrue(venusSense < 0 && earthSense > 0, "Venus must turn backwards: " + venusSense + " (Earth " + earthSense + ")");
        double nearest = Double.MAX_VALUE, farthest = 0, sunNear = Double.MAX_VALUE, sunFar = 0;
        long passes = Math.round(1 / (1.0 / VenusOrbit.venusYear() - 1.0 / MarsOrbit.earthYear()));
        for (long t = 0; t < 2 * passes; t += passes / 400) {
            double distance = venus.center(t).length();
            nearest = Math.min(nearest, distance); farthest = Math.max(farthest, distance);
            sunNear = Math.min(sunNear, VenusOrbit.sunDistanceRatio(t)); sunFar = Math.max(sunFar, VenusOrbit.sunDistanceRatio(t));
        }
        System.out.println("COSMOS_PROBE: Venus from Earth " + (int) nearest + " to " + (int) farthest + " blocks, now " + (int) venus.center(0).length()
                + "; from the Sun " + sunNear + " to " + sunFar + " AU");
        double au = CelestialBodies.DISTANCE_SCALE * CelestialBodies.apart();
        helper.assertTrue(nearest > 38_000 * au && nearest < 45_000 * au && farthest > 250_000 * au && farthest < 262_000 * au, "Venus must pass within reach of Earth and swing far behind the Sun");
        helper.assertTrue(venus.center(SpaceTime.game(0)).length() > 56_000 * au && venus.center(SpaceTime.game(0)).length() < 104_000 * au, "A new world must start Venus well off Earth: " + venus.center(SpaceTime.game(0)).length());
        helper.assertTrue(sunNear > 0.715 && sunFar < 0.73, "Venus's orbit must be its real near-circle at 0.72 AU");
        long year = VenusOrbit.venusYear();
        for (long t = 0; t < year; t += year / 50) {
            Vec3 fromSun = venus.center(t).subtract(CelestialBodies.sunPosition(t));
            Vec3 velocity = venus.orbitalVelocity(t).subtract(CelestialBodies.sunPosition(t + 0.5).subtract(CelestialBodies.sunPosition(t - 0.5))).scale(20);
            double expected = Math.sqrt(Gravity.sunMu() * (2 / Math.hypot(fromSun.x, fromSun.z) - 1 / VenusOrbit.venusRadius()));
            helper.assertTrue(Math.abs(Math.hypot(velocity.x, velocity.z) / expected - 1) < 0.005,
                    "Venus must go round the Sun as fast as its pull needs: " + Math.hypot(velocity.x, velocity.z) + " against " + expected);
        }
        for (long t = 0; t < year; t += year / 100)
            helper.assertTrue(Math.abs(venus.center(t).y) + venus.halfSize() + venus.launchClearance() < CelestialBodies.spaceReach(), "Venus must stay within space's reach");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void venus_cloud_tops_lie_between_landing_and_launch(GameTestHelper helper) {
        var venus = CelestialBodies.VENUS;
        double tops = (CelestialBodies.VENUS_CLOUD_TOPS - CelestialBody.SURFACE_DATUM) / venus.surfaceScale();
        helper.assertTrue(tops < venus.entryClearance() && venus.entryClearance() < venus.launchClearance(),
                "Venus's cloud tops must lie below where landings cross over: tops " + tops + ", entry " + venus.entryClearance() + ", launch " + venus.launchClearance());
        helper.assertTrue(CelestialBodies.VENUS_CLOUD_BASE > 300 + 10, "The cloud deck must clear Maxwell Montes");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 800)
    public static void venus_dimension_generates_the_mapped_surface(GameTestHelper helper) {
        ServerLevel venus = helper.getLevel().getServer().getLevel(CelestialBodies.VENUS_DIMENSION);
        helper.assertTrue(venus != null, "The Venus dimension must exist");
        helper.assertTrue(venus.dimensionType().ultraWarm(), "Venus must be too hot for water (water boils away there)");
        for (int i = 0; i < SITES.length; i++) {
            Vec3 at = surfaceAt(SITES[i][0], SITES[i][1]);
            var pos = BlockPos.containing(at);
            venus.getChunk(pos);
            int ground = venus.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var column = VenusGeography.at(pos.getX(), pos.getZ());
            BlockState top = venus.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            System.out.println("COSMOS_PROBE: Venus site " + SITES[i][0] + "," + SITES[i][1] + " ground " + ground + " mapped " + column + " top " + top.getBlock());
            helper.assertTrue(Math.abs(ground - column.height()) < 3, "Venus ground must follow its map at " + SITES[i][0] + "," + SITES[i][1]
                    + ": generated " + ground + ", mapped " + column.height());
            helper.assertTrue(column.region() == SITE_REGIONS[i], "Wrong Venus region at " + SITES[i][0] + "," + SITES[i][1] + ": " + column.region());
            boolean frost = top.is(OresContent.METAL_FROST.get()) && ground - 1 >= OreVeins.FROST_LINE;
            helper.assertTrue(frost || rightTop(column.region(), top), "Wrong Venus surface at " + SITES[i][0] + "," + SITES[i][1] + ": " + top);
            helper.assertTrue(venus.getBlockState(new BlockPos(pos.getX(), -64, pos.getZ())).is(Blocks.BEDROCK), "Venus's floor must be bedrock");
        }
        var plains = BlockPos.containing(surfaceAt(SITES[0][0], SITES[0][1]));
        int rock = 0, grit = 0;
        for (int dx = -24; dx <= 24; dx += 2) for (int dz = -24; dz <= 24; dz += 2) {
            int x = plains.getX() + dx, z = plains.getZ() + dz;
            venus.getChunk(new BlockPos(x, 0, z));
            BlockState top = venus.getBlockState(new BlockPos(x, venus.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z));
            if (top.is(CosmosContent.VENUSIAN_REGOLITH.get())) grit++;
            else if (top.is(CosmosContent.VENUSIAN_BASALT.get()) || top.is(CosmosContent.VENUSIAN_TESSERA.get())) rock++;
        }
        System.out.println("COSMOS_PROBE: Venus plains ground: " + rock + " rock, " + grit + " grit");
        helper.assertTrue(rock > 3 * grit, "Venus's plains must be mostly rock, grit only in patches: " + rock + " rock, " + grit + " grit");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void venus_round_trip_keeps_place_motion_and_gravity(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel venus = server.getLevel(CelestialBodies.VENUS_DIMENSION);
        var body = CelestialBodies.VENUS;
        var entity = EntityType.ARMOR_STAND.create(venus);
        Vec3 site = surfaceAt(22, -35);
        entity.moveTo(site.x, body.exitAltitude(), site.z, 35, -20);
        entity.setNoGravity(true);
        venus.addFreshEntity(entity);
        Entity current = entity;
        try {
            double base = entity.getAttributeBaseValue(Attributes.GRAVITY);
            SpaceEnvironment.update(entity);
            helper.assertTrue(Math.abs(entity.getAttributeValue(Attributes.GRAVITY) - base * CelestialBodies.VENUS_GRAVITY) < 1.0E-8, "Venus gravity must be 0.9 g");
            Vec3 motion = new Vec3(0.25, 0.5, -0.125);
            entity.setDeltaMovement(motion);
            current = SpaceTravel.launch(entity, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Venus launch failed");
            long arrived = current.level().getGameTime();
            helper.assertTrue(SpaceFrame.at(current.position()).equals(SpaceFrame.VENUS),
                    "Leaving Venus must come out in Venus's slot of space");
            helper.assertTrue(Math.abs(body.distanceToSurface(SpaceFrame.toTrue(current.position(), arrived), arrived) - body.launchClearance()) < 0.01,
                    "Leaving Venus must arrive just above it in space");
            current = SpaceTravel.land(current, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.VENUS_DIMENSION), "Venus landing failed");
            helper.assertTrue(Math.abs(current.getX() - site.x) < 1.0E-6 && Math.abs(current.getZ() - site.z) < 1.0E-6, "A Venus round trip changed place");
            helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 1.0E-6, "Landing must restore motion relative to Venus");
            var space = server.getLevel(CelestialBodies.SPACE);
            var deep = EntityType.ARMOR_STAND.create(space);
            deep.moveTo(body.center(space.getGameTime())); space.addFreshEntity(deep);
            var landed = SpaceTravel.land(deep, body);
            helper.assertTrue(landed != null && landed.getY() >= body.exitAltitude() - 64 && landed.getY() > 312, "A deep Venus entry must land above the terrain");
            if (landed != null) landed.discard();
            helper.succeed();
        } finally { if (current != null) current.discard(); }
    }

    private VenusGameTests() {}
}
