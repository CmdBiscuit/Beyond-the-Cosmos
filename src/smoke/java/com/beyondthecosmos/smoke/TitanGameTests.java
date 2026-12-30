package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.TitanContent;
import com.beyondthecosmos.world.TitanGeography;
import com.beyondthecosmos.world.TitanLandforms;
import com.beyondthecosmos.world.TitanLandforms.Region;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Titan's world: its ground against its map. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TitanGameTests {
    private static final String BATCH = "titan";

    static TitanGeography.Column column(double lat, double lon) {
        Vec3 at = IcyMoonsGameTests.surfaceAt(CelestialBodies.TITAN, lat, lon);
        return TitanGeography.at(at.x, at.z);
    }
    static boolean settled(int x, int z, Region region) {
        int cellX = 4 * Math.floorDiv(x - 2, 4) + 2, cellZ = 4 * Math.floorDiv(z - 2, 4) + 2;
        for (int dx = 0; dx <= 4; dx += 4) for (int dz = 0; dz <= 4; dz += 4)
            if (TitanGeography.at(cellX + dx, cellZ + dz).region() != region) return false;
        return TitanGeography.at(x, z).region() == region;
    }
    static BlockPos find(double lat, double lon, Region region, double reach) {
        for (int ring = 0; ring * 0.025 <= reach + 1.0E-9; ring++) {
            double out = ring * 0.025;
            int spokes = ring == 0 ? 1 : 6 * ring;
            for (int k = 0; k < spokes; k++) {
                double bearing = 2 * Math.PI * k / spokes, la = lat + out * Math.sin(bearing);
                Vec3 at = IcyMoonsGameTests.surfaceAt(CelestialBodies.TITAN, la, lon + out * Math.cos(bearing) / Math.cos(Math.toRadians(la)));
                int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
                if (settled(x, z, region)) return new BlockPos(x, 0, z);
            }
        }
        return null;
    }
    static BlockPos krakenShoreWest() { return find(71, TitanLandforms.west(318.9), Region.SHORE, 1.0); }
    static BlockPos krakenShoreEast() { return find(71, TitanLandforms.west(286.2), Region.SHORE, 1.0); }
    static boolean rightTop(Region region, BlockState top) {
        return switch (region) {
            case SEA, LAKE, SHORE -> top.is(TitanContent.THOLIN_MUD.get());
            case DUNES, PLAINS -> top.is(TitanContent.ORGANIC_SAND.get());
            case PEBBLES -> top.is(TitanContent.ICE_PEBBLES.get());
            case XANADU -> top.is(TitanContent.XANADU_ICE.get());
            case MOUNTAINS -> top.is(TitanContent.XANADU_ICE.get()) || top.is(CosmosContent.HARD_ICE.get());
        };
    }

    private record Site(String what, double lat, double lon, Region region, double reach) {}
    private static final List<Site> SITES = List.of(
            new Site("Kraken Mare", 71, TitanLandforms.west(302), Region.SEA, 1.0),
            new Site("Ligeia Mare", 79, TitanLandforms.west(248), Region.SEA, 1.0),
            new Site("Punga Mare", 85, TitanLandforms.west(339), Region.SEA, 1.0),
            new Site("Ontario Lacus", -72, TitanLandforms.west(183), Region.SEA, 0.5),
            new Site("the dune sea of Belet", -7, TitanLandforms.west(255), Region.DUNES, 2.0),
            new Site("Xanadu", -12, TitanLandforms.west(100), Region.XANADU, 3.0),
            new Site("where Huygens came down", TitanLandforms.HUYGENS_LAT, TitanLandforms.HUYGENS_LON, Region.PEBBLES, 1.0),
            new Site("Mithrim Montes", -6.5, TitanLandforms.west(129), Region.MOUNTAINS, 1.0));

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void titan_ground_follows_its_map(GameTestHelper helper) {
        for (Site site : SITES) helper.assertTrue(find(site.lat(), site.lon(), site.region(), site.reach()) != null,
                "No " + site.region() + " within " + site.reach() + " degrees of " + site.what() + ": there " + column(site.lat(), site.lon()));
        var kraken = column(71, TitanLandforms.west(302));
        System.out.println("COSMOS_PROBE: Kraken Mare's middle " + kraken);
        helper.assertTrue(kraken.region() == Region.SEA && kraken.height() <= TitanLandforms.SEA_LEVEL - 20 && kraken.height() >= TitanLandforms.SEA_LEVEL - 70,
                "Kraken Mare must be some 20 to 60 blocks deep in its middle: " + kraken);
        double low = 1.0E9, high = -1.0E9, perBlock = 1 / TitanLandforms.BLOCKS_PER_DEGREE;
        for (int k = 0; k < 160; k++) {
            var c = column(-7 + k * perBlock, TitanLandforms.west(255));
            if (c.region() != Region.DUNES) continue;
            low = Math.min(low, c.height()); high = Math.max(high, c.height());
        }
        System.out.println("COSMOS_PROBE: across Belet's dunes the ground from Y " + low + " to " + high);
        helper.assertTrue(high - low >= 4, "Belet's dunes must stand 4 blocks and more over the floors between them: " + low + " to " + high);
        var seen = EnumSet.noneOf(Region.class);
        double lowestDry = 1.0E9;
        for (double lat = -87; lat <= 87; lat += 3) for (double lon = -180; lon < 180; lon += 3) {
            Vec3 at = IcyMoonsGameTests.surfaceAt(CelestialBodies.TITAN, lat, lon);
            if (Math.abs(at.x) > 29_000_000 || Math.abs(at.z) > 29_000_000) continue;
            var c = TitanGeography.at(at.x, at.z);
            seen.add(c.region());
            if (c.region() != Region.SEA && c.region() != Region.LAKE) lowestDry = Math.min(lowestDry, c.height());
        }
        System.out.println("COSMOS_PROBE: Titan's regions " + seen + ", its lowest dry ground Y " + lowestDry);
        helper.assertTrue(lowestDry >= TitanLandforms.SEA_LEVEL, "No dry ground may lie under the seas' level (it would flood): " + lowestDry);
        helper.assertTrue(seen.containsAll(EnumSet.of(Region.SEA, Region.LAKE, Region.SHORE, Region.DUNES, Region.PLAINS, Region.XANADU)), "Each of Titan's regions must turn up: " + seen);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void titan_world_has_seas_of_liquid_methane(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(CelestialBodies.TITAN_DIMENSION);
        helper.assertTrue(level != null, "Titan's world must exist");
        for (Site site : SITES) {
            BlockPos pos = find(site.lat(), site.lon(), site.region(), site.reach());
            helper.assertTrue(pos != null, "No " + site.region() + " near " + site.what());
            int x = pos.getX(), z = pos.getZ();
            level.getChunk(new BlockPos(x, 0, z));
            var column = TitanGeography.at(x, z);
            int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            BlockState top = level.getBlockState(new BlockPos(x, ground - 1, z));
            System.out.println("COSMOS_PROBE: " + site.what() + " at " + x + ", " + z + ": ground " + ground + ", mapped " + column + ", on top " + top.getBlock());
            helper.assertTrue(Math.abs(ground - column.height()) <= 1, site.what() + ": the ground must stand where its map has it: Y " + ground + ", mapped " + column.height());
            helper.assertTrue(rightTop(column.region(), top), site.what() + ": wrong top block for " + column.region() + ": " + top);
            helper.assertTrue(level.getBlockState(new BlockPos(x, level.getMinBuildHeight(), z)).is(Blocks.BEDROCK), site.what() + ": the world's floor must be bedrock");
            boolean wet = column.region() == Region.SEA || column.region() == Region.LAKE;
            if (wet) {
                for (int y = ground; y < TitanLandforms.SEA_LEVEL; y++)
                    helper.assertTrue(level.getFluidState(new BlockPos(x, y, z)).is(TitanContent.METHANE.get()), site.what() + ": liquid methane must fill the sea from its floor up to Y " + (TitanLandforms.SEA_LEVEL - 1) + ": none at Y " + y);
                helper.assertTrue(level.getBlockState(new BlockPos(x, TitanLandforms.SEA_LEVEL, z)).isAir(), site.what() + ": over the sea there must be air");
            } else helper.assertTrue(level.getFluidState(new BlockPos(x, ground, z)).isEmpty(), site.what() + ": dry ground must have nothing liquid on it");
        }
        helper.succeed();
    }

    private static final List<Entity> MADE = new ArrayList<>();
    private static final int FALL_X = 900, FALL_Z = 500;
    private static void takeAway(Entity made) {
        made.discard();
        MADE.remove(made);
    }
    @AfterBatch(batch = BATCH)
    public static void clearUp(ServerLevel level) {
        MADE.forEach(Entity::discard);
        MADE.clear();
        var titan = level.getServer().getLevel(CelestialBodies.TITAN_DIMENSION);
        if (titan != null) titan.setChunkForced(FALL_X >> 4, FALL_Z >> 4, false);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void titan_pulls_a_seventh_in_thick_air(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel level = server.getLevel(CelestialBodies.TITAN_DIMENSION);
        LivingEntity[] faller = new LivingEntity[1];
        BlockPos spot = new BlockPos(FALL_X, 0, FALL_Z);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(level != null, "Titan's world must exist");
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.getChunk((FALL_X >> 4) + dx, (FALL_Z >> 4) + dz);
                    level.setChunkForced(FALL_X >> 4, FALL_Z >> 4, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(level.isPositionEntityTicking(spot), "The spot on Titan must be loaded and ticking"))
                .thenExecute(() -> {
                    double factor = SpaceEnvironment.gravityFactor(CelestialBodies.TITAN_DIMENSION);
                    helper.assertTrue(Math.abs(factor - 0.1378) < 1.0E-9, "Titan must pull 0.1378 of Earth's pull: " + factor);
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, FALL_X, FALL_Z);
                    LivingEntity stand = EntityType.ARMOR_STAND.create(level);
                    stand.moveTo(FALL_X + 0.5, ground + 120, FALL_Z + 0.5, 0, 0);
                    level.addFreshEntity(stand);
                    MADE.add(stand);
                    faller[0] = stand;
                    SpaceEnvironment.update(stand);
                    helper.assertTrue(Math.abs(stand.getAttributeValue(Attributes.GRAVITY) - 0.08 * factor) < 1.0E-8, "A creature on Titan must have its pull: " + stand.getAttributeValue(Attributes.GRAVITY));
                    var fall = new LivingFallEvent(stand, 100, 1);
                    NeoForge.EVENT_BUS.post(fall);
                    helper.assertTrue(Math.abs(fall.getDamageMultiplier() - factor) < 1.0E-6, "A fall on Titan must hurt by its pull: " + fall.getDamageMultiplier());
                    helper.assertTrue(Atmosphere.airy(CelestialBodies.TITAN_DIMENSION) && Atmosphere.at(CelestialBodies.TITAN_DIMENSION, new Vec3(0, 90, 0), 0) != null, "Titan must have air for drag and parachutes");
                })
                .thenWaitUntil(() -> helper.assertTrue(faller[0].tickCount >= 60, "The creature must fall 60 ticks"))
                .thenExecute(() -> {
                    double pull = 0.08 * SpaceEnvironment.gravityFactor(CelestialBodies.TITAN_DIMENSION), fall = -faller[0].getDeltaMovement().y, free = faller[0].tickCount * pull;
                    double slowed = 49 * pull * (1 - Math.pow(0.98, faller[0].tickCount));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a fall on Titan after %d ticks: %.4f blocks a tick down (free fall %.4f, under the air %.4f)", faller[0].tickCount, fall, free, slowed));
                    takeAway(faller[0]);
                    level.setChunkForced(FALL_X >> 4, FALL_Z >> 4, false);
                    helper.assertTrue(Math.abs(fall / slowed - 1) < 0.1 && fall < 0.85 * free, "A fall on Titan must be slowed by its air as Minecraft's own air does: " + fall + ", slowed " + slowed + ", free " + free);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void a_boat_floats_on_titans_seas(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(CelestialBodies.TITAN_DIMENSION);
        BlockPos sea = find(71, TitanLandforms.west(302), Region.SEA, 1.0);
        Boat[] boat = new Boat[1];
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(sea != null, "Kraken Mare must be found");
                    level.getChunk(sea);
                    level.setChunkForced(sea.getX() >> 4, sea.getZ() >> 4, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(level.isPositionEntityTicking(sea), "The sea must be loaded and ticking"))
                .thenExecute(() -> {
                    Boat made = new Boat(level, sea.getX() + 0.5, TitanLandforms.SEA_LEVEL + 1, sea.getZ() + 0.5);
                    level.addFreshEntity(made);
                    MADE.add(made);
                    boat[0] = made;
                })
                .thenWaitUntil(() -> helper.assertTrue(boat[0].tickCount >= 40, "The boat must be ticked"))
                .thenExecute(() -> {
                    double y = boat[0].getY();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a boat on Kraken Mare after %d ticks rides at Y %.2f (the liquid's top Y %d)", boat[0].tickCount, y, TitanLandforms.SEA_LEVEL));
                    level.setChunkForced(sea.getX() >> 4, sea.getZ() >> 4, false);
                    takeAway(boat[0]);
                    helper.assertTrue(y > TitanLandforms.SEA_LEVEL - 1.2 && y < TitanLandforms.SEA_LEVEL + 0.8, "A boat must float on Titan's seas: at Y " + y);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void titan_is_a_world_to_land_in(GameTestHelper helper) {
        var titan = CelestialBodies.TITAN;
        List<CelestialBody> all = CelestialBodies.ALL;
        helper.assertTrue(all.indexOf(titan) == all.indexOf(CelestialBodies.CALLISTO) + 1
                        && all.subList(all.indexOf(titan) + 1, all.size()).equals(CelestialBodies.GARGANTUA_PLANETS),
                "Titan must be the last world of the Solar System to cross into, after Jupiter's moons, and only Gargantua's planets after it: " + all.stream().map(CelestialBody::id).toList());
        helper.assertTrue(!CelestialBodies.noWorldYet(titan) && CelestialBodies.moonWorld(titan) && !CelestialBodies.airlessMoonWorld(titan), "Titan must be a moon with a world of its own, not an airless one");
        helper.assertTrue(CelestialBodies.forSurface(CelestialBodies.TITAN_DIMENSION).orElse(null) == titan && !CelestialBodies.isCosmos(CelestialBodies.TITAN_DIMENSION), "Titan's world must be found by its dimension, and have air");
        helper.assertTrue(CelestialBodies.parent(titan) == CelestialBodies.SATURN && CelestialBodies.VISIBLE.contains(titan), "Titan must still stand in space as a moon of Saturn's");
        helper.assertTrue(helper.getLevel().getServer().getLevel(CelestialBodies.TITAN_DIMENSION) != null, "Titan's dimension must be there");
        for (CelestialBody world : CelestialBodies.BELT_WORLDS) helper.assertTrue(CelestialBodies.noWorldYet(world) && !all.contains(world), world.id() + " must still have no world of its own");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void up_from_titan_and_down_again_keeps_place_and_motion(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var body = CelestialBodies.TITAN;
        ServerLevel level = server.getLevel(body.surfaceDimension());
        Vec3 site = IcyMoonsGameTests.surfaceAt(body, -7, TitanLandforms.west(255));
        Entity entity = EntityType.ARMOR_STAND.create(level);
        entity.moveTo(site.x, body.exitAltitude(), site.z, 35, -20);
        entity.setNoGravity(true);
        level.addFreshEntity(entity);
        Entity current = entity;
        try {
            Vec3 motion = new Vec3(0.25, 0.5, -0.125);
            entity.setDeltaMovement(motion);
            current = SpaceTravel.launch(entity, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "The way up from Titan failed");
            long arrived = current.level().getGameTime();
            helper.assertTrue(SpaceFrame.at(current.position()).equals(SpaceFrame.of(body)), "Leaving Titan must come out in its own slot of space: " + SpaceFrame.at(current.position()).id());
            double over = body.distanceToSurface(SpaceFrame.toTrue(current.position(), arrived), arrived);
            helper.assertTrue(Math.abs(over - body.launchClearance()) < 0.01, "Leaving Titan must arrive just above it in space: " + over);
            current = SpaceTravel.land(current, body);
            helper.assertTrue(current != null && current.level().dimension().equals(body.surfaceDimension()), "The way down onto Titan failed");
            helper.assertTrue(Math.abs(current.getX() - site.x) < 1.0E-6 && Math.abs(current.getZ() - site.z) < 1.0E-6, "Up from Titan and down again changed place");
            helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 1.0E-6, "Coming down onto Titan must give back the motion it left with: " + current.getDeltaMovement());
        } finally { if (current != null) current.discard(); }
        helper.succeed();
    }

    private TitanGameTests() {}
}
