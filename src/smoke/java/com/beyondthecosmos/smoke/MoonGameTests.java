package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.MoonGeography;
import com.beyondthecosmos.world.MoonLandforms;
import com.beyondthecosmos.world.MoonLandforms.Region;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MoonGameTests {
    public static Vec3 surfaceAt(double lat, double lon) {
        var body = CelestialBodies.MOON;
        double[] d = MoonLandforms.direction(lat, lon);
        double toFace = body.halfSize() / Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2])));
        Vec3 space = body.center(0).add(body.toSpaceDirection(new Vec3(d[0], d[1], d[2]).scale(toFace + 0.5 * CelestialBodies.SIZE_SCALE * CelestialBody.ROUND_SIZE), 0));
        return body.surfacePosition(space, CelestialBodies.MOON_NEAR_SIDE_X, 0, 0);
    }
    static MoonGeography.Column column(double lat, double lon) {
        Vec3 at = surfaceAt(lat, lon);
        return MoonGeography.at(at.x, at.z);
    }
    static MoonLandforms.Field field(double lat, double lon) {
        double[] d = MoonLandforms.direction(lat, lon);
        return MoonLandforms.at(d[0], d[1], d[2]);
    }
    public static final double[][] SITES = {{29.0, -22.0}, {19.9, -2.9}, {9.62, -19.5}, {-43.31, -10.6}, {51.6, -9.4}, {-30.0, 6.0}, {-89.67, 129.78}};
    public static boolean rightTop(Region region, BlockState top) {
        boolean highland = top.is(CosmosContent.MOON_REGOLITH.get()) || top.is(CosmosContent.MOON_STONE.get());
        boolean mare = top.is(CosmosContent.MARE_REGOLITH.get()) || top.is(CosmosContent.MARE_BASALT.get());
        boolean bright = top.is(CosmosContent.BRIGHT_MOON_REGOLITH.get());
        return switch (region) {
            case HIGHLANDS, MOUNTAINS -> highland;
            case MARIA -> mare;
            case RAYED_HIGHLANDS -> bright || top.is(CosmosContent.MOON_STONE.get());
            case RAYED_MARIA -> bright || top.is(CosmosContent.MARE_BASALT.get());
            case POLAR_ICE -> top.is(Blocks.PACKED_ICE) || top.is(CosmosContent.MOON_REGOLITH.get());
        };
    }
    public static boolean lunar(BlockState state) {
        return state.is(CosmosContent.MOON_REGOLITH.get()) || state.is(CosmosContent.MOON_STONE.get()) || state.is(CosmosContent.MARE_REGOLITH.get())
                || state.is(CosmosContent.MARE_BASALT.get()) || state.is(CosmosContent.BRIGHT_MOON_REGOLITH.get()) || state.is(Blocks.PACKED_ICE);
    }

    @GameTest(template = "empty")
    public static void moon_terrain_follows_the_orbital_art(GameTestHelper helper) {
        var imbrium = column(SITES[0][0], SITES[0][1]);
        var apennines = column(SITES[1][0], SITES[1][1]);
        var copernicus = column(SITES[2][0], SITES[2][1]);
        var plato = column(SITES[4][0], SITES[4][1]);
        var shackleton = column(SITES[6][0], SITES[6][1]);
        System.out.println("COSMOS_PROBE: Moon Imbrium " + imbrium + ", Apennines " + apennines + ", Copernicus floor " + copernicus
                + ", Tycho floor " + column(SITES[3][0], SITES[3][1]) + ", Plato " + plato + ", southern highlands " + column(SITES[5][0], SITES[5][1])
                + ", Shackleton " + shackleton);
        helper.assertTrue(field(SITES[0][0], SITES[0][1]).region() == Region.MARIA || field(SITES[0][0], SITES[0][1]).region() == Region.RAYED_MARIA,
                "Mare Imbrium must be mare: " + field(SITES[0][0], SITES[0][1]));
        for (double[] mare : new double[][] {{33, -16.5}, {28, 17.5}, {8.5, 31}, {17, 59}, {-15.2, 35.5}, {-24.4, -38.6}, {-19, -14}, {20, -55}})
            helper.assertTrue(field(mare[0], mare[1]).mare() > 0.9, "The maria must lie where they do on the real Moon: " + mare[0] + "," + mare[1]);
        helper.assertTrue(apennines.region() == Region.MOUNTAINS && field(SITES[1][0], SITES[1][1]).height() > field(SITES[0][0], SITES[0][1]).height() + 30,
                "The Apennines must stand high over Mare Imbrium: " + apennines + " vs " + imbrium);
        double rim = field(9.62 + 1.53, -20.08).height(), floor = field(SITES[2][0], SITES[2][1]).height();
        helper.assertTrue(rim > floor + 25, "Copernicus must be deep inside its rim: floor " + floor + ", rim " + rim);
        int rayed = 0;
        for (double bearing = 0; bearing < 360; bearing += 5) {
            double lat = -43.31 + 9 * Math.sin(Math.toRadians(bearing)), lon = -11.36 + 9 * Math.cos(Math.toRadians(bearing)) / Math.cos(Math.toRadians(lat));
            if (field(lat, lon).ray() > 0.45) rayed++;
        }
        helper.assertTrue(rayed >= 8, "Tycho's bright rays must run out over the highlands round it: " + rayed + " of 72 bearings");
        helper.assertTrue(plato.region() == Region.MARIA || plato.region() == Region.RAYED_MARIA, "Plato's floor must be dark lava: " + plato);
        helper.assertTrue(shackleton.region() == Region.POLAR_ICE, "Shackleton's floor never sees the Sun and must hold ice: " + shackleton);
        var exact = field(-23.5, 141.25);
        helper.assertTrue(Math.abs(exact.lat() + 23.5) < 1e-9 && Math.abs(exact.lon() - 141.25) < 1e-9, "The landform field must map latitude and longitude back exactly");
        helper.assertTrue(Math.abs(surfaceAt(0, 0).x - CelestialBodies.MOON_NEAR_SIDE_X) < 1 && Math.abs(surfaceAt(0, 0).z) < 1,
                "The middle of the near side must be the middle of the west face: " + surfaceAt(0, 0));
        var heights = new TreeMap<Double, double[]>();
        for (double lat = -88; lat <= 88; lat += 1) for (double lon = -180; lon < 180; lon += 1) {
            heights.put(field(lat, lon).height(), new double[] {lat, lon});
            if (heights.size() > 60) heights.pollFirstEntry();
        }
        var peaks = new ArrayList<double[]>();
        for (double[] near : heights.descendingMap().values())
            if (peaks.size() < 5 && peaks.stream().noneMatch(p -> Math.abs(p[0] - near[0]) < 3 && Math.abs(p[1] - near[1]) < 3)) peaks.add(near);
        double highest = -1e9;
        double[] peak = null;
        for (double[] near : peaks) for (double lat = near[0] - 0.8; lat <= near[0] + 0.8; lat += 0.04)
            for (double lon = near[1] - 0.8; lon <= near[1] + 0.8; lon += 0.04) {
                double h = column(lat, lon).height();
                if (h > highest) { highest = h; peak = new double[] {lat, lon}; }
            }
        System.out.println("COSMOS_PROBE: the Moon's highest ground Y " + highest + " at " + peak[0] + "," + peak[1] + "; exit height " + CelestialBodies.MOON.exitAltitude());
        helper.assertTrue(highest + 40 < CelestialBodies.MOON.exitAltitude() && highest < 190, "The Moon's exit height must clear its highest ground: " + highest);
        var seen = EnumSet.noneOf(Region.class);
        for (double lat = -88; lat <= 88; lat += 2) for (double lon = -180; lon < 180; lon += 2) {
            var c = column(lat, lon);
            helper.assertTrue(c.height() >= -50 && c.height() <= 184, "Moon terrain must stay inside its world: " + c.height() + " at " + lat + "," + lon);
            seen.add(c.region());
        }
        seen.add(shackleton.region());
        helper.assertTrue(seen.size() == Region.values().length, "Every Moon region must turn up: " + seen);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 800)
    public static void moon_dimension_generates_the_mapped_surface(GameTestHelper helper) {
        ServerLevel moon = helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION);
        helper.assertTrue(moon != null, "The Moon dimension must exist");
        for (double[] site : SITES) {
            Vec3 at = surfaceAt(site[0], site[1]);
            var pos = BlockPos.containing(at);
            moon.getChunk(pos);
            int ground = moon.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var column = MoonGeography.at(pos.getX(), pos.getZ());
            BlockState top = moon.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            System.out.println("COSMOS_PROBE: Moon site " + site[0] + "," + site[1] + " at " + pos.getX() + "," + pos.getZ() + " ground " + ground
                    + " mapped " + column + " top " + top.getBlock());
            helper.assertTrue(Math.abs(ground - column.height()) < 3, "Moon ground must follow its map at " + site[0] + "," + site[1]
                    + ": generated " + ground + ", mapped " + column.height());
            helper.assertTrue(rightTop(column.region(), top), "Wrong Moon surface at " + site[0] + "," + site[1] + ": " + top + " for " + column.region());
            helper.assertTrue(moon.getBlockState(new BlockPos(pos.getX(), -64, pos.getZ())).is(Blocks.BEDROCK), "The Moon's floor must be bedrock");
            if (column.region() == Region.MARIA)
                helper.assertTrue(moon.getBlockState(new BlockPos(pos.getX(), ground - 10, pos.getZ())).is(CosmosContent.MARE_BASALT.get()),
                        "Basalt must lie under the mare's dust at " + site[0] + "," + site[1]);
            if (column.region() == Region.POLAR_ICE)
                helper.assertTrue(moon.getBlockState(new BlockPos(pos.getX(), ground - 3, pos.getZ())).is(Blocks.PACKED_ICE), "Ice must lie under Shackleton's floor");
        }
        helper.succeed();
    }

    private MoonGameTests() {}
}
