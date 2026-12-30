package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.power.BatteryBlock;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.CableBlock;
import com.beyondthecosmos.power.ElectrolyserBlock;
import com.beyondthecosmos.power.ElectrolyserBlockEntity;
import com.beyondthecosmos.power.FusionReactorBlock;
import com.beyondthecosmos.power.FusionReactorBlockEntity;
import com.beyondthecosmos.power.Grid;
import com.beyondthecosmos.power.PanelBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.power.PowerGrids;
import com.beyondthecosmos.power.SolarPanelBlock;
import com.beyondthecosmos.power.SolarPanelBlockEntity;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.rooms.Airtight;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Power on the server: sunlight by distance from the Sun. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PowerGameTests {
    private static final String BATCH = "power";

    private static ServerLevel world(GameTestHelper helper, ResourceKey<Level> key) { return helper.getLevel().getServer().getLevel(key); }
    static BlockPos place(ServerLevel level, int k, int tall) {
        int x = 8000 + 96 * k, z = 8000;
        for (int cx = (x - 4) >> 4; cx <= (x + 14) >> 4; cx++) for (int cz = (z - 4) >> 4; cz <= (z + 14) >> 4; cz++) {
            level.setChunkForced(cx, cz, true);
            level.getChunk(cx, cz);
        }
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return new BlockPos(x, Math.min(ground + 24, level.getMaxBuildHeight() - tall - 4), z);
    }
    static void letGo(ServerLevel level, BlockPos at) {
        for (int cx = (at.getX() - 4) >> 4; cx <= (at.getX() + 14) >> 4; cx++) for (int cz = (at.getZ() - 4) >> 4; cz <= (at.getZ() + 14) >> 4; cz++) level.setChunkForced(cx, cz, false);
    }
    static <T> T at(ServerLevel level, BlockPos pos, Class<T> type) { return type.cast(level.getBlockEntity(pos)); }
    static BatteryBlockEntity battery(ServerLevel level, BlockPos at, int energy) {
        level.setBlockAndUpdate(at, PowerContent.BATTERY.get().defaultBlockState());
        var battery = at(level, at, BatteryBlockEntity.class);
        battery.set(energy);
        return battery;
    }
    static void panel(ServerLevel level, BlockPos at, Direction facing) {
        level.setBlockAndUpdate(at, PowerContent.SOLAR_PANEL.get().defaultBlockState().setValue(SolarPanelBlock.FACING, facing));
    }
    static ElectrolyserBlockEntity electrolyser(ServerLevel level, BlockPos at, int water) {
        level.setBlockAndUpdate(at, PowerContent.ELECTROLYSER.get().defaultBlockState());
        var it = at(level, at, ElectrolyserBlockEntity.class);
        it.setWater(water);
        return it;
    }
    static void cable(ServerLevel level, BlockPos at) { level.setBlockAndUpdate(at, PowerContent.POWER_CABLE.get().defaultBlockState()); }
    static boolean near(double a, double b, double share) { return Math.abs(a - b) <= share * Math.max(Math.abs(b), 1.0E-9); }

    static double moonShift(ServerLevel moon, Vec3 place, boolean noon) {
        long month = CelestialBodies.moonMonth();
        double best = 0, bestUp = noon ? -2 : 2;
        for (int pass = 0; pass < 2; pass++) {
            double from = pass == 0 ? 0 : best - month / 120.0, step = pass == 0 ? month / 240.0 : month / 2400.0;
            for (int i = 0; i <= 240; i++) {
                double shift = from + i * step;
                double up = CelestialBodies.atMoonShift(shift, () -> Sunlight.at(moon, place).toSun().y);
                if (noon ? up > bestUp : up < bestUp) { bestUp = up; best = shift; }
            }
        }
        return best;
    }
    static Sunlight.Light highest(ServerLevel level, CelestialBody body, double y) { return highestColumn(level, body, y).light(); }
    record Column(Sunlight.Light light, CelestialBody before, double hides) {}
    static Column highestColumn(ServerLevel level, CelestialBody body, double y) {
        double width = 2 * body.halfSize() * body.surfaceScale(), time = level.getGameTime();
        Column best = null, bestClear = null;
        for (int j = 0; j < 24; j++) {
            Vec3 place = new Vec3(j * width / 4, y, 0);
            var light = CelestialBodies.atDayTime(time, 6000, () -> Sunlight.at(level, place));
            var column = new Column(light, CelestialBodies.atDayTime(time, 6000, () -> before(body, place, time)),
                    CelestialBodies.atDayTime(time, 6000, () -> hides(body, place, time)));
            if (best == null || light.toSun().y > best.light().toSun().y) best = column;
            if (column.before() == null && (bestClear == null || light.toSun().y > bestClear.light().toSun().y)) bestClear = column;
        }
        return bestClear != null ? bestClear : best;
    }
    static String columns(ServerLevel level, CelestialBody body, double y) {
        double width = 2 * body.halfSize() * body.surfaceScale(), time = level.getGameTime();
        StringBuilder out = new StringBuilder();
        for (int j = 0; j < 24; j++) {
            Vec3 place = new Vec3(j * width / 4, y, 0);
            var light = CelestialBodies.atDayTime(time, 6000, () -> Sunlight.at(level, place));
            var before = CelestialBodies.atDayTime(time, 6000, () -> before(body, place, time));
            out.append(String.format(Locale.ROOT, "%d: %.1f deg, %.4f %s%s; ", j, Math.toDegrees(Math.asin(Math.clamp(light.toSun().y, -1, 1))), light.strength(),
                    light.why(), before == null ? "" : " before " + before.id()));
        }
        return out.toString();
    }
    static CelestialBody before(CelestialBody body, Vec3 place, double time) {
        Vec3 observer = body.spacePosition(place, time);
        Vec3 way = StarSystem.of(body.center(time)).star(time).subtract(observer);
        double sunAway = way.length();
        Vec3 toSun = way.scale(1 / sunAway);
        double sunWide = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunAway));
        for (CelestialBody other : CelestialBodies.ALL) {
            if (other == body) continue;
            Vec3 to = other.center(time).subtract(observer);
            double away = to.length();
            if (away < 1.0E-6 || away >= sunAway) continue;
            double apart = Math.acos(Math.clamp(to.scale(1 / away).dot(toSun), -1, 1));
            if (apart < Math.asin(Math.min(1, other.halfSize() / away)) + sunWide) return other;
        }
        return null;
    }
    static double hides(CelestialBody body, Vec3 place, double time) {
        Vec3 observer = body.spacePosition(place, time);
        Vec3 way = StarSystem.of(body.center(time)).star(time).subtract(observer);
        double sunAway = way.length();
        Vec3 toSun = way.scale(1 / sunAway);
        double sunWide = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunAway)), most = 0;
        for (CelestialBody other : CelestialBodies.ALL) {
            if (other == body) continue;
            Vec3 to = other.center(time).subtract(observer);
            double away = to.length();
            if (away < 1.0E-6 || away >= sunAway) continue;
            double apart = Math.acos(Math.clamp(to.scale(1 / away).dot(toSun), -1, 1)), wide = Math.asin(Math.min(1, other.halfSize() / away));
            if (apart < wide + sunWide) most = Math.max(most, wide >= sunWide ? 1 : (wide / sunWide) * (wide / sunWide));
        }
        return most;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void sunlight_falls_with_the_square_of_the_distance(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        double t = helper.getLevel().getGameTime(), au = CelestialBodies.sunDistance();
        long month = CelestialBodies.moonMonth();
        double nearest = 0, farthest = 0, least = Double.MAX_VALUE, most = 0;
        for (int i = 0; i < 720; i++) {
            double shift = i * month / 720.0;
            double away = CelestialBodies.atMoonShift(shift, () -> CelestialBodies.sunPosition(t).distanceTo(CelestialBodies.MOON.center(t)));
            if (away < least) { least = away; nearest = shift; }
            if (away > most) { most = away; farthest = shift; }
        }
        StringBuilder said = new StringBuilder();
        record Case(String name, ResourceKey<Level> key, CelestialBody body, double y, double distance, double moonAt) {}
        var cases = new ArrayList<Case>();
        cases.add(new Case("Moon", CelestialBodies.MOON_DIMENSION, CelestialBodies.MOON, 200, least, nearest));
        cases.add(new Case("Mercury", CelestialBodies.MERCURY_DIMENSION, CelestialBodies.MERCURY, 200, CelestialBodies.mercurySunDistance(t), farthest));
        cases.add(new Case("Jupiter, over its clouds", CelestialBodies.JUPITER.surfaceDimension(), CelestialBodies.JUPITER, 400, CelestialBodies.jupiterSunDistance(t), farthest));
        cases.add(new Case("Rhea", CelestialBodies.RHEA.surfaceDimension(), CelestialBodies.RHEA, 200, CelestialBodies.saturnSunDistance(t), farthest));
        cases.add(new Case("Mars", CelestialBodies.MARS.surfaceDimension(), CelestialBodies.MARS, 120, CelestialBodies.marsSunDistance(t), farthest));
        cases.add(new Case("Earth", Level.OVERWORLD, CelestialBodies.EARTH, 70, au, farthest));
        record Seen(Sunlight.Light light, CelestialBody before, double hides, Sunlight.Air air) {}
        for (Case each : cases) {
            ServerLevel level = server.getLevel(each.key());
            helper.assertTrue(level != null, each.name() + "'s world must be there");
            Seen seen = CelestialBodies.atMoonShift(each.moonAt(), () -> {
                var found = highestColumn(level, each.body(), each.y());
                return new Seen(found.light(), found.before(), found.hides(),
                        CelestialBodies.atDayTime(t, 6000, () -> Sunlight.air(level, each.body(), each.y(), found.light().toSun().y)));
            });
            var light = seen.light();
            var air = seen.air();
            helper.assertTrue(light.toSun().y > 0.2, each.name() + ": the Sun must be up over some column at noon: " + light.toSun().y);
            double reach = (au / each.distance()) * (au / each.distance());
            double expected = Sunlight.ABOVE_AIR * reach * air.through();
            said.append(String.format(Locale.ROOT, "%s %.4f (Sun %.0f deg up, %.2f AU, air %.3f%s); ", each.name(), light.strength(),
                    Math.toDegrees(Math.asin(light.toSun().y)), each.distance() / au, air.through(),
                    seen.before() == null ? "" : String.format(Locale.ROOT, ", %s before the Sun from every column, which may hide %.4f of it", seen.before().id(), seen.hides())));
            if ("eclipse".equals(light.why())) { helper.assertTrue(light.strength() == 0, each.name() + ": in its planet's shadow there must be no light"); continue; }
            if (seen.before() != null) {
                double lowest = expected * (1 - seen.hides());
                helper.assertTrue(light.strength() <= expected * 1.02 && light.strength() >= lowest * 0.98 - 1.0E-9, each.name() + ": with " + seen.before().id()
                        + " before the Sun, which may hide " + seen.hides() + " of it, the light must be between " + lowest + " and " + expected + ": " + light.strength());
                continue;
            }
            if (!near(light.strength(), expected, 0.02))
                System.out.println("COSMOS_TEST: power: " + each.name() + "'s columns: " + CelestialBodies.atMoonShift(each.moonAt(), () -> columns(level, each.body(), each.y())));
            helper.assertTrue(near(light.strength(), expected, 0.02), each.name() + ": sunlight must be " + expected + ", by the square of the distance and the air: " + light.strength());
        }
        System.out.println("COSMOS_TEST: power: sunlight at noon: " + said);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1400)
    public static void panels_charge_a_bank_by_day_and_it_gives_at_night(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        BlockPos p = place(moon, 0, 8);
        Vec3 over = Vec3.atCenterOf(p.above());
        double noon = moonShift(moon, over, true), midnight = moonShift(moon, over, false);
        double before = CelestialBodies.moonClockShift;
        long[] bank = new long[2];
        BlockPos[] shadeAt = new BlockPos[1];
        new TestSteps(helper, 1380, () -> { CelestialBodies.moonClockShift = before; letGo(moon, p); })
                .then("built at the Moon's noon", 1, () -> {
                    CelestialBodies.moonClockShift = noon;
                    battery(moon, p, 100_000);
                    battery(moon, p.east(), 100_000);
                    panel(moon, p.above(), Direction.UP);
                    panel(moon, p.east().above(), Direction.UP);
                    panel(moon, p.north().above(), Direction.UP);
                    panel(moon, p.east().north().above(), Direction.UP);
                    cable(moon, p.north());
                    cable(moon, p.east().north());
                })
                .then("the panels lit", 25, () -> at(moon, p.above(), PanelBlockEntity.class).rate() > 0, () -> {
                    var one = at(moon, p.above(), PanelBlockEntity.class);
                    var light = Sunlight.at(moon, Vec3.atCenterOf(p.above()));
                    double expected = SolarPanelBlockEntity.RATING * light.strength() * light.toSun().y;
                    Grid grid = PowerGrids.of(moon, p);
                    System.out.println("COSMOS_TEST: power: a panel at the Moon's noon makes " + one.rate() + " FE/t (" + expected + " by the light " + light.strength()
                            + ", the Sun " + Math.round(Math.toDegrees(Math.asin(light.toSun().y))) + " deg up); grid " + grid.nodeCount() + " nodes, " + grid.panelCount() + " panels, "
                            + grid.batteryCount() + " batteries");
                    helper.assertTrue(near(one.rate(), expected, 0.03), "A panel facing up must make its rating times the light times the Sun's height: " + one.rate() + " against " + expected);
                    helper.assertTrue(grid.nodeCount() == 8 && grid.panelCount() == 4 && grid.batteryCount() == 2, "Panels, cables and batteries touching must be one grid: "
                            + grid.nodeCount() + " nodes, " + grid.panelCount() + " panels, " + grid.batteryCount() + " batteries");
                    bank[0] = grid.stored();
                })
                .then("the bank charged for 40 ticks", 40, () -> {
                    Grid grid = PowerGrids.of(moon, p);
                    double rate = 0;
                    for (BlockPos each : new BlockPos[] {p.above(), p.east().above(), p.north().above(), p.east().north().above()}) rate += at(moon, each, PanelBlockEntity.class).rate();
                    long gained = grid.stored() - bank[0];
                    System.out.println("COSMOS_TEST: power: the bank gained " + gained + " FE in 40 ticks from four panels making " + rate + " FE/t");
                    helper.assertTrue(near(gained, 40 * rate, 0.06), "The bank must take all four panels make: " + gained + " against " + 40 * rate);
                    Vec3 cells = Vec3.atCenterOf(p.above()).add(0, 3.0 / 16 - 0.5, 0);
                    shadeAt[0] = BlockPos.containing(cells.add(Sunlight.at(moon, cells).toSun().scale(3)));
                    moon.setBlockAndUpdate(shadeAt[0], Blocks.STONE.defaultBlockState());
                })
                .then("the panel shaded", 25, () -> at(moon, p.above(), PanelBlockEntity.class).rate() == 0, () -> {
                    var shaded = at(moon, p.above(), PanelBlockEntity.class);
                    helper.assertTrue("shaded".equals(shaded.why()) && shaded.shade() == 0, "With a block between it and the Sun a panel must be shaded: " + shaded.why());
                    moon.setBlockAndUpdate(shadeAt[0], Blocks.AIR.defaultBlockState());
                    CelestialBodies.moonClockShift = midnight;
                    electrolyser(moon, p.west(), 1000);
                    RoomsGameTests.supply(moon, p.west(2), 0);
                })
                .then("night", 25, () -> at(moon, p.east().above(), PanelBlockEntity.class).rate() == 0 && PowerGrids.of(moon, p).usedNow() > 0
                        && at(moon, p.west(), ElectrolyserBlockEntity.class).energyStored() >= ElectrolyserBlockEntity.ENERGY_MOST - ElectrolyserBlockEntity.ENERGY_IN, () -> {
                    var dark = at(moon, p.east().above(), PanelBlockEntity.class);
                    helper.assertTrue("night".equals(dark.why()), "At the Moon's midnight a panel must see no Sun: " + dark.why());
                    bank[1] = PowerGrids.of(moon, p).stored();
                })
                .then("the bank drawn on for 40 ticks", 40, () -> {
                    Grid grid = PowerGrids.of(moon, p);
                    long lost = bank[1] - grid.stored();
                    var it = at(moon, p.west(), ElectrolyserBlockEntity.class);
                    StringBuilder panels = new StringBuilder();
                    for (BlockPos each : new BlockPos[] {p.above(), p.east().above(), p.north().above(), p.east().north().above()}) {
                        var panel = at(moon, each, PanelBlockEntity.class);
                        panels.append(String.format(Locale.ROOT, "%.2f %s; ", panel.rate(), panel.why()));
                    }
                    System.out.println("COSMOS_TEST: power: at night the bank gave " + lost + " FE in 40 ticks to an electrolyser making oxygen for " + it.madeNow()
                            + String.format(Locale.ROOT, " (its store %d FE); the grid a tick over the last second: made %.1f, used %.1f, charged %.1f, drawn %.1f; panels %s",
                            it.energyStored(), grid.madeEach(), grid.usedEach(), grid.chargedEach(), grid.drawnEach(), panels));
                    helper.assertTrue(it.madeNow() == ElectrolyserBlockEntity.MOST_EACH, "The electrolyser must run on the bank at night");
                    helper.assertTrue(near(lost, 40.0 * ElectrolyserBlockEntity.MOST_EACH * ElectrolyserBlockEntity.FE_PER_BREATH, 0.1), "The bank must give what the electrolyser uses: " + lost);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void a_panel_in_a_worlds_shadow_sees_no_sun(GameTestHelper helper) {
        ServerLevel space = world(helper, CelestialBodies.SPACE);
        double t = space.getGameTime();
        var earth = CelestialBodies.EARTH;
        Vec3 centre = earth.center(t), toSun = CelestialBodies.sunPosition(t).subtract(centre).normalize();
        Vec3 sideways = toSun.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 behind = centre.subtract(toSun.scale(2 * earth.halfSize())), beside = centre.add(sideways.scale(2 * earth.halfSize()));
        BlockPos dark = BlockPos.containing(SpaceFrame.forTrue(behind, t).toLocal(behind, t)), lit = BlockPos.containing(SpaceFrame.forTrue(beside, t).toLocal(beside, t));
        for (BlockPos each : new BlockPos[] {dark, lit}) { space.setChunkForced(each.getX() >> 4, each.getZ() >> 4, true); space.getChunk(each.getX() >> 4, each.getZ() >> 4); }
        Direction facing = Direction.getNearest(toSun.x, toSun.y, toSun.z);
        new TestSteps(helper, 380, () -> { for (BlockPos each : new BlockPos[] {dark, lit}) space.setChunkForced(each.getX() >> 4, each.getZ() >> 4, false); })
                .then("two panels in space", 1, () -> {
                    for (BlockPos each : new BlockPos[] {dark, lit}) { battery(space, each, 0); panel(space, each.relative(facing), facing); }
                })
                .then("their light seen", 25, () -> at(space, lit.relative(facing), PanelBlockEntity.class).rate() > 0, () -> {
                    var inShadow = at(space, dark.relative(facing), PanelBlockEntity.class);
                    var inSun = at(space, lit.relative(facing), PanelBlockEntity.class);
                    var light = Sunlight.at(space, Vec3.atCenterOf(lit.relative(facing)));
                    System.out.println("COSMOS_TEST: power: in Earth's shadow a panel makes " + inShadow.rate() + " (" + inShadow.why() + "); beside Earth " + inSun.rate()
                            + " FE/t in light " + light.strength());
                    helper.assertTrue(inShadow.rate() == 0 && "eclipse".equals(inShadow.why()), "In Earth's shadow a panel must see no Sun: " + inShadow.why());
                    helper.assertTrue(near(light.strength(), Sunlight.ABOVE_AIR, 0.03), "Beside Earth, at its distance from the Sun, the light must be a third more than on its ground: " + light.strength());
                    double expected = SolarPanelBlockEntity.RATING * light.strength() * Math.max(0, light.toSun().dot(Vec3.atLowerCornerOf(facing.getNormal())));
                    helper.assertTrue(near(inSun.rate(), expected, 0.03), "Beside Earth a panel must make its rating times the light times its angle: " + inSun.rate() + " against " + expected);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void cables_join_a_grid_and_a_cut_parts_it(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        BlockPos p = place(moon, 1, 4);
        new TestSteps(helper, 580, () -> letGo(moon, p))
                .then("built", 1, () -> {
                    battery(moon, p, BatteryBlockEntity.CAPACITY);
                    for (int i = 1; i <= 3; i++) cable(moon, p.east(i));
                    electrolyser(moon, p.east(4), 4000);
                    RoomsGameTests.supply(moon, p.east(5), 0);
                })
                .then("the supply filling", 5, () -> at(moon, p.east(5), OxygenSupplyBlockEntity.class).oxygen() > 100, () -> {
                    Grid grid = PowerGrids.of(moon, p);
                    helper.assertTrue(grid != null && grid.nodeCount() == 4 && grid.machineCount() == 1, "The battery and three cables must be one grid with one machine: "
                            + (grid == null ? "none" : grid.nodeCount() + " nodes, " + grid.machineCount() + " machines"));
                    helper.assertTrue(moon.getBlockState(p.east(1)).getValue(CableBlock.WEST) && moon.getBlockState(p.east(3)).getValue(CableBlock.EAST),
                            "The cables must show themselves joined to the battery and the electrolyser");
                    moon.setBlockAndUpdate(p.east(2), Blocks.AIR.defaultBlockState());
                    at(moon, p.east(4), ElectrolyserBlockEntity.class).setEnergy(0);
                })
                .then("parted", 10, () -> {
                    var it = at(moon, p.east(4), ElectrolyserBlockEntity.class);
                    helper.assertTrue(PowerGrids.of(moon, p) != PowerGrids.of(moon, p.east(3)), "A cable out, the two sides must be two grids");
                    helper.assertTrue(it.madeNow() == 0 && it.energyStored() == 0, "Cut off from the battery, the electrolyser must stop: " + it.madeNow());
                    moon.setBlockAndUpdate(p.east(2), PowerContent.SEALED_POWER_CABLE.get().defaultBlockState());
                })
                .then("joined again by a sealed cable", 10, () -> at(moon, p.east(4), ElectrolyserBlockEntity.class).madeNow() > 0, () -> {
                    helper.assertTrue(PowerGrids.of(moon, p) == PowerGrids.of(moon, p.east(3)), "A sealed cable must join the two sides again");
                    var sealed = PowerContent.SEALED_POWER_CABLE.get().defaultBlockState();
                    var thin = PowerContent.POWER_CABLE.get().defaultBlockState();
                    for (Direction face : Direction.values())
                        helper.assertTrue(Airtight.closes(sealed, face) && !Airtight.closes(thin, face), "A sealed cable must hold air on every side, a cable on none: " + face);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void a_grid_found_anew_counts_its_machines_at_once(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        BlockPos p = place(moon, 5, 4);
        Grid[] first = new Grid[1];
        new TestSteps(helper, 180, () -> letGo(moon, p))
                .then("built", 1, () -> {
                    battery(moon, p, BatteryBlockEntity.CAPACITY);
                    cable(moon, p.east());
                    electrolyser(moon, p.east(2), 0);
                    cable(moon, p.east(6));
                })
                .then("found", 2, () -> {
                    first[0] = PowerGrids.of(moon, p);
                    return first[0] != null && first[0].nodeCount() == 2 && PowerGrids.of(moon, p.east(6)) != null;
                }, () -> {
                    moon.setBlockAndUpdate(p.east(6), Blocks.AIR.defaultBlockState());
                    Grid grid = PowerGrids.of(moon, p);
                    System.out.println("COSMOS_TEST: power: a cable taken away apart from it, the grid asked for in that tick: "
                            + (grid == null ? "none" : grid.nodeCount() + " nodes, " + grid.batteryCount() + " battery, " + grid.machineCount() + " machines")
                            + (grid == first[0] ? " (the same grid, not found anew)" : " (found anew)"));
                    helper.assertTrue(grid != null && grid != first[0], "A node taken away must have the grids found anew, or this test looks at nothing");
                    helper.assertTrue(grid.nodeCount() == 2 && grid.batteryCount() == 1 && grid.machineCount() == 1,
                            "Found anew, before its first tick, the grid must count the electrolyser beside it: " + grid.machineCount() + " machines");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void the_electrolyser_makes_air_from_water_and_power(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        BlockPos p = place(moon, 2, 4);
        long[] before = new long[3];
        new TestSteps(helper, 580, () -> letGo(moon, p))
                .then("built with no water", 1, () -> {
                    battery(moon, p, BatteryBlockEntity.CAPACITY);
                    electrolyser(moon, p.east(), 0);
                    RoomsGameTests.supply(moon, p.east(2), 0);
                })
                .then("dry", 15, () -> {
                    var it = at(moon, p.east(), ElectrolyserBlockEntity.class);
                    helper.assertTrue(it.lamp() == ElectrolyserBlock.Lamp.DRY && moon.getBlockState(p.east()).getValue(ElectrolyserBlock.LAMP) == ElectrolyserBlock.Lamp.DRY,
                            "With no water its lamp must be blue: " + it.lamp());
                    helper.assertTrue(at(moon, p.east(2), OxygenSupplyBlockEntity.class).oxygen() == 0, "With no water it must make no oxygen");
                    var inlet = moon.getCapability(Capabilities.ItemHandler.BLOCK, p.east(), Direction.UP);
                    ItemStack left = inlet.insertItem(0, new ItemStack(Items.ICE, 3), false);
                    helper.assertTrue(left.getCount() == 0 && it.water() == 3000, "Three blocks of ice must melt to three buckets: " + it.water() + ", " + left.getCount() + " left");
                })
                .then("running", 2, () -> at(moon, p.east(), ElectrolyserBlockEntity.class).madeNow() > 0
                        && at(moon, p.east(), ElectrolyserBlockEntity.class).energyStored() >= ElectrolyserBlockEntity.ENERGY_MOST - ElectrolyserBlockEntity.ENERGY_IN, () -> {
                    var it = at(moon, p.east(), ElectrolyserBlockEntity.class);
                    before[0] = at(moon, p, BatteryBlockEntity.class).energy();
                    before[1] = at(moon, p.east(2), OxygenSupplyBlockEntity.class).oxygen();
                    before[2] = it.water();
                })
                .then("100 ticks of it", 100, () -> {
                    var it = at(moon, p.east(), ElectrolyserBlockEntity.class);
                    long used = before[0] - at(moon, p, BatteryBlockEntity.class).energy();
                    long made = at(moon, p.east(2), OxygenSupplyBlockEntity.class).oxygen() - before[1];
                    long drunk = before[2] - it.water();
                    System.out.println("COSMOS_TEST: power: in 100 ticks the electrolyser made " + made + " ticks of breathing for " + used + " FE and " + drunk + " mB of water; lamp " + it.lamp());
                    helper.assertTrue(near(made, 200, 0.03), "Two people's breathing a tick must go into the supply: " + made);
                    helper.assertTrue(near(used, made * ElectrolyserBlockEntity.FE_PER_BREATH, 0.05), ElectrolyserBlockEntity.FE_PER_BREATH + " FE a tick of breathing: " + used + " for " + made);
                    helper.assertTrue(Math.abs(drunk - made * 1000.0 / ElectrolyserBlockEntity.BREATH_PER_BUCKET) <= 1.5, "A bucket a suit tank's worth: " + drunk + " mB for " + made);
                    helper.assertTrue(it.lamp() == ElectrolyserBlock.Lamp.RUN, "Running, its lamp must be green: " + it.lamp());
                    moon.setBlockAndUpdate(p.east(2), Blocks.AIR.defaultBlockState());
                })
                .then("its own store filling", 40, () -> at(moon, p.east(), ElectrolyserBlockEntity.class).oxygen() >= 60, () -> {
                    var it = at(moon, p.east(), ElectrolyserBlockEntity.class);
                    var tank = new ItemStack(SuitContent.OXYGEN_TANK.get());
                    Suit.oxygen(tank, 0);
                    int had = it.oxygen(), moved = it.fill(tank);
                    helper.assertTrue(moved == had && Suit.oxygen(tank) == had && it.oxygen() == 0, "A tank must be filled from its own store: " + moved + " of " + had);
                    moon.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    it.setEnergy(0);
                })
                .then("no power", 25, () -> {
                    var it = at(moon, p.east(), ElectrolyserBlockEntity.class);
                    helper.assertTrue(it.madeNow() == 0 && it.lamp() == ElectrolyserBlock.Lamp.OFF, "With no power it must stop, its lamp dark: " + it.lamp());
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void the_fusion_reactor_burns_its_fuel_into_power(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        BlockPos p = place(moon, 3, 4);
        long[] mark = new long[2];
        new TestSteps(helper, 580, () -> letGo(moon, p))
                .then("built", 1, () -> {
                    moon.setBlockAndUpdate(p, PowerContent.FUSION_REACTOR.get().defaultBlockState());
                    battery(moon, p.east(), 0);
                })
                .then("no fuel", 10, () -> {
                    var it = at(moon, p, FusionReactorBlockEntity.class);
                    helper.assertTrue(it.lamp() == FusionReactorBlock.Lamp.OFF && at(moon, p.east(), BatteryBlockEntity.class).energy() == 0, "With no fuel it must make nothing");
                    helper.assertTrue(it.feed(new ItemStack(OresContent.HELIUM3.get()), 1) == 1 && it.feed(new ItemStack(OresContent.DEUTERIUM.get()), 1) == 1, "It must take one of each fuel");
                    helper.assertTrue(it.feed(new ItemStack(Items.COAL), 1) == 0, "It must take nothing else");
                })
                .then("burning", 1, () -> at(moon, p, FusionReactorBlockEntity.class).burning() > 0, () -> {
                    mark[0] = at(moon, p.east(), BatteryBlockEntity.class).energy();
                    mark[1] = at(moon, p, FusionReactorBlockEntity.class).burning();
                })
                .then("50 ticks of it", 50, () -> {
                    var it = at(moon, p, FusionReactorBlockEntity.class);
                    long gained = at(moon, p.east(), BatteryBlockEntity.class).energy() - mark[0], burnt = mark[1] - it.burning();
                    System.out.println("COSMOS_TEST: power: the reactor burnt " + burnt + " ticks of its pair, the battery gained " + gained + " FE; lamp " + it.lamp() + "; fuel left "
                            + it.helium() + "/" + it.deuterium());
                    helper.assertTrue(it.helium() == 0 && it.deuterium() == 0 && it.lamp() == FusionReactorBlock.Lamp.RUN, "Burning, its fuel taken in and its lamp green");
                    helper.assertTrue(near(gained, burnt * (double) FusionReactorBlockEntity.OUTPUT, 0.05), "The battery must take its " + FusionReactorBlockEntity.OUTPUT + " FE a tick: " + gained + " for " + burnt);
                    at(moon, p.east(), BatteryBlockEntity.class).set(BatteryBlockEntity.CAPACITY);
                })
                .then("full", 1, () -> at(moon, p, FusionReactorBlockEntity.class).lamp() == FusionReactorBlock.Lamp.IDLE, () -> mark[1] = at(moon, p, FusionReactorBlockEntity.class).burning())
                .then("waiting", 20, () -> {
                    var it = at(moon, p, FusionReactorBlockEntity.class);
                    helper.assertTrue(it.burning() == mark[1] && it.energyStored() == FusionReactorBlockEntity.ENERGY_MOST, "With nowhere to send its power it must wait, its fuel with it: "
                            + it.burning() + " against " + mark[1]);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void power_blocks_are_registered_and_their_blueprints_found(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        var server = moon.getServer();
        for (String id : new String[] {"solar_panel", "tracking_solar_panel", "power_cable", "sealed_power_cable", "battery", "electrolyser", "fusion_reactor"}) {
            var key = CelestialBodies.id(id);
            helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(key) && BuiltInRegistries.ITEM.containsKey(key), id + " must be registered");
            helper.assertTrue(server.getRecipeManager().byKey(key).isPresent(), id + " must have a recipe");
            helper.assertTrue(server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, CelestialBodies.id("blocks/" + id))) != LootTable.EMPTY,
                    id + " must drop itself");
        }
        String[][] chests = {{"scorched_observatory", "blueprint_tracking_solar_panel"}, {"valhalla_base", "blueprint_fusion_reactor"}};
        for (String[] chest : chests) {
            var table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, CelestialBodies.id("chests/" + chest[0])));
            var params = new LootParams.Builder(moon).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
            for (int roll = 0; roll < 4; roll++) {
                boolean found = false;
                for (ItemStack stack : table.getRandomItems(params)) found |= BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals(chest[1]);
                helper.assertTrue(found, chest[0] + "'s chest must hold " + chest[1]);
            }
        }
        BlockPos p = place(moon, 4, 2);
        var battery = battery(moon, p, 123_456);
        helper.assertTrue(battery.collectComponents().getOrDefault(PowerContent.ENERGY.get(), 0) == 123_456, "A battery's item must carry its charge");
        helper.assertTrue(BatteryBlock.level(0) == 0 && BatteryBlock.level(1) == 1
                && BatteryBlock.level(BatteryBlockEntity.CAPACITY) == 4, "Its gauge must show a light for each quarter begun");
        helper.assertTrue(moon.getCapability(Capabilities.EnergyStorage.BLOCK, p, Direction.UP) != null, "A battery must have Forge Energy");
        letGo(moon, p);
        helper.succeed();
    }

    private PowerGameTests() {}
}
