package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.power.TrackingPanelRenderer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.ElectrolyserBlockEntity;
import com.beyondthecosmos.power.Grid;
import com.beyondthecosmos.power.PanelBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.power.PowerGrids;
import com.beyondthecosmos.power.SolarPanelBlock;
import com.beyondthecosmos.power.SolarPanelBlockEntity;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.power.TrackingPanelBlockEntity;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.RoomsContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

final class PowerSmoke {
    private static int step = -1, ticks, mark;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile BlockPos base, crafted;
    private static volatile double noon, midnight;
    private static volatile UUID craft;
    private static volatile String serverFailure;
    private static volatile double sPanel = -1, sPanelExpected = -1, sTracker = -1, sTrackerExpected = -1, sYaw, sPitch, sStrength, sStrengthExpected = -1;
    private static volatile String sPanelWhy = "?", sTrackerWhy = "?", sLamp = "?";
    private static volatile int sMade, sStore;
    private static volatile long sBank = -1;
    private static volatile double[] sSides = new double[4];
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
    private static long bankBefore;
    private static int storeBefore;
    private static double[] sidesBefore;

    private static void read(ServerPlayer player) {
        BlockPos at = base;
        ServerLevel level = player.serverLevel();
        if (at != null && level.dimension().equals(CelestialBodies.MOON_DIMENSION)) {
            if (level.getBlockEntity(at.above()) instanceof PanelBlockEntity panel) {
                sPanel = panel.rate();
                sPanelWhy = panel.why();
                var light = Sunlight.at(level, Vec3.atCenterOf(at.above()).add(0, 3.0 / 16 - 0.5, 0));
                sStrength = light.strength();
                double time = level.getGameTime(), away = CelestialBodies.sunDistance() / CelestialBodies.sunPosition(time).distanceTo(CelestialBodies.MOON.center(time));
                sStrengthExpected = Sunlight.ABOVE_AIR * away * away;
                sPanelExpected = SolarPanelBlockEntity.RATING * light.strength() * Math.max(0, light.toSun().y);
            }
            if (level.getBlockEntity(tracker(at)) instanceof TrackingPanelBlockEntity tracker) {
                sTracker = tracker.rate();
                sTrackerWhy = tracker.why();
                sYaw = tracker.yaw();
                sPitch = tracker.pitch();
                var light = Sunlight.at(level, Vec3.atCenterOf(tracker(at)).add(0, 12.5 / 16 - 0.5, 0));
                sTrackerExpected = TrackingPanelBlockEntity.RATING * light.strength() * (light.toSun().y >= 0 ? 1 : Math.sqrt(1 - light.toSun().y * light.toSun().y));
            }
            if (level.getBlockEntity(at.east(2)) instanceof ElectrolyserBlockEntity it) {
                sMade = it.madeNow();
                sLamp = it.lamp().getSerializedName();
            }
            if (level.getBlockEntity(at.east(3)) instanceof OxygenSupplyBlockEntity supply) sStore = supply.oxygen();
            Grid grid = PowerGrids.of(level, at);
            sBank = grid == null ? -1 : grid.stored();
        }
        BlockPos c = crafted;
        if (c != null && level.dimension().equals(CelestialBodies.SPACE)) {
            double[] sides = new double[4];
            for (int i = 0; i < 4; i++) sides[i] = level.getBlockEntity(c.relative(SIDES[i])) instanceof PanelBlockEntity panel ? panel.rate() : -1;
            sSides = sides;
        }
    }
    private static BlockPos tracker(BlockPos at) { return at.west(2); }
    private static boolean arrived(ResourceKey<Level> dimension, int from) {
        if (mark == 0 && ticks > from && CosmosClientSmoke.ready(dimension)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < from + 900, "power step " + step + ": the player never got to " + dimension.location());
        return mark > 0;
    }

    private static void build(ServerLevel level, BlockPos at) {
        for (int x = -3; x <= 4; x++) for (int z = -2; z <= 2; z++) {
            level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.IRON_BLOCK.defaultBlockState());
            for (int y = 0; y <= 4; y++) level.setBlockAndUpdate(at.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        level.setBlockAndUpdate(at, PowerContent.BATTERY.get().defaultBlockState());
        level.setBlockAndUpdate(at.east(), PowerContent.BATTERY.get().defaultBlockState());
        level.setBlockAndUpdate(at.north(), PowerContent.POWER_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(at.east().north(), PowerContent.POWER_CABLE.get().defaultBlockState());
        for (BlockPos each : new BlockPos[] {at.above(), at.east().above(), at.north().above(), at.east().north().above()})
            level.setBlockAndUpdate(each, PowerContent.SOLAR_PANEL.get().defaultBlockState().setValue(SolarPanelBlock.FACING, Direction.UP));
        level.setBlockAndUpdate(at.west(), PowerContent.POWER_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(tracker(at), PowerContent.TRACKING_SOLAR_PANEL.get().defaultBlockState().setValue(SolarPanelBlock.FACING, Direction.UP));
        level.setBlockAndUpdate(at.east(2), PowerContent.ELECTROLYSER.get().defaultBlockState());
        ((ElectrolyserBlockEntity) level.getBlockEntity(at.east(2))).setWater(16_000);
        level.setBlockAndUpdate(at.east(3), RoomsContent.OXYGEN_SUPPLY.get().defaultBlockState());
        ((BatteryBlockEntity) level.getBlockEntity(at)).set(300_000);
        ((BatteryBlockEntity) level.getBlockEntity(at.east())).set(300_000);
    }
    private static double shift(ServerLevel moon, Vec3 place, boolean high) { return PowerGameTests.moonShift(moon, place, high); }
    private static void view(ServerPlayer p, BlockPos at, double east, double up, double south) {
        Vec3 from = new Vec3(at.getX() + 0.5 + east, at.getY() + up, at.getZ() + 0.5 + south), to = new Vec3(at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5);
        Vec3 way = to.subtract(from.add(0, p.getEyeHeight(), 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z)));
        p.teleportTo(p.serverLevel(), from.x, from.y, from.z, Set.of(), yaw, pitch);
        p.setDeltaMovement(Vec3.ZERO);
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) { fail(serverFailure); serverFailure = null; }
        var player = game.player;
        if (player == null || game.level == null) return false;
        if (step >= 0 && ticks % 4 == 2) CosmosClientSmoke.server(PowerSmoke::read);
        int t = mark > 0 ? ticks - mark : -1;
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next("a base on the Moon at its noon");
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    p.setGameMode(GameType.CREATIVE);
                    ServerLevel moon = p.server.getLevel(CelestialBodies.MOON_DIMENSION);
                    int[][] places = {{8000, 8000}, {8000, -8000}, {-8000, 8000}, {20000, 0}, {-20000, 0}, {40000, 4000}, {-40000, 4000}};
                    int[] best = places[0];
                    double highest = -2;
                    for (int[] place : places) {
                        Vec3 at = new Vec3(place[0] + 0.5, 100, place[1] + 0.5);
                        double noonThere = shift(moon, at, true);
                        double up = CelestialBodies.atMoonShift(noonThere, () -> Sunlight.at(moon, at).toSun().y);
                        if (up > highest) { highest = up; best = place; }
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: power: the base's place on the Moon %d, %d: its Sun %.0f degrees up at its noon",
                            best[0], best[1], Math.toDegrees(Math.asin(highest))));
                    if (highest < 0.5) serverFailure = "No place tried on the Moon has its Sun 30 degrees up at noon: " + Math.toDegrees(Math.asin(highest));
                    p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp moon " + best[0] + " " + best[1]);
                });
                if (!arrived(CelestialBodies.MOON_DIMENSION, 5)) return false;
                if (t == 40) CosmosClientSmoke.server(p -> {
                    ServerLevel moon = p.serverLevel();
                    int x = (int) Math.floor(p.getX()) + 6, z = (int) Math.floor(p.getZ());
                    BlockPos at = new BlockPos(x, moon.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1, z);
                    base = at;
                    Vec3 over = Vec3.atCenterOf(at.above());
                    noon = shift(moon, over, true);
                    midnight = shift(moon, over, false);
                    CelestialBodies.moonClockShift = noon;
                    build(moon, at);
                    view(p, at, 6.5, 3.2, 7.5);
                    System.out.println("COSMOS_SMOKE: power: the base at " + at.toShortString() + "; the Moon moved on " + Math.round(noon) + " ticks for its noon there, " + Math.round(midnight) + " for its midnight");
                });
                if (t == 120) { bankBefore = sBank; storeBefore = sStore; }
                if (t == 200) {
                    double[] shown = shownTracker(game);
                    say("the Moon's noon, 160 ticks on: a panel %.2f FE/t (%.2f by its light %.3f) %s; the tracker %.2f FE/t (%.2f) %s, told yaw %.0f deg tip %.0f deg, drawn yaw %.0f tip %.0f; the electrolyser %s making %d; the supply %d (%d 80 ticks ago); the bank %d (%d)",
                            sPanel, sPanelExpected, sStrength, sPanelWhy, sTracker, sTrackerExpected, sTrackerWhy, Math.toDegrees(sYaw), Math.toDegrees(sPitch),
                            Math.toDegrees(shown[0]), Math.toDegrees(shown[1]), sLamp, sMade, sStore, storeBefore, sBank, bankBefore);
                    if (Math.abs(sStrength - sStrengthExpected) > 0.02 * sStrengthExpected)
                        fail("On the Moon the light must be a third more than on Earth's ground, by its distance from the Sun: " + sStrength + " against " + sStrengthExpected);
                    if (!(sPanel > 1) || Math.abs(sPanel - sPanelExpected) > 0.04 * sPanelExpected) fail("A panel at the Moon's noon must make its rating times the light times the Sun's height: " + sPanel + " against " + sPanelExpected);
                    if (!(sTracker > 1) || Math.abs(sTracker - sTrackerExpected) > 0.04 * sTrackerExpected) fail("The tracker must take all the light: " + sTracker + " against " + sTrackerExpected);
                    if (Math.abs(Math.IEEEremainder(shown[0] - sYaw, 2 * Math.PI)) * Math.sin(sPitch) > 0.06 || Math.abs(shown[1] - sPitch) > 0.06)
                        fail("The player's game must have turned the tracker's plate to where the server says: drawn " + shown[0] + ", " + shown[1] + " against " + sYaw + ", " + sPitch);
                    if (sMade != ElectrolyserBlockEntity.MOST_EACH || !sLamp.equals("run")) fail("The electrolyser must be making oxygen for two: " + sMade + ", lamp " + sLamp);
                    if (sStore - storeBefore < 150) fail("The supply must be filling: " + (sStore - storeBefore) + " in 80 ticks");
                    if (sBank <= bankBefore) fail("By day the bank must charge (four panels and the tracker against the electrolyser's 40 FE/t): " + sBank + " against " + bankBefore);
                    CosmosClientSmoke.capture("power-moon-noon.png");
                }
                if (t == 215) CosmosClientSmoke.server(p -> view(p, tracker(base), 2.2, 1.0, 2.6));
                if (t == 250) CosmosClientSmoke.capture("power-tracker.png");
                if (t == 265) next("the Moon's midnight: no light, the electrolyser on the bank");
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> { CelestialBodies.moonClockShift = midnight; view(p, base, 6.5, 3.2, 7.5); });
                if (ticks == 60) bankBefore = sBank;
                if (ticks == 140) {
                    double[] shown = shownTracker(game);
                    say("the Moon's midnight, 140 ticks on: a panel %.2f FE/t %s; the tracker %.2f %s, drawn tip %.0f deg; the electrolyser %s making %d; the bank %d (%d 80 ticks ago)",
                            sPanel, sPanelWhy, sTracker, sTrackerWhy, Math.toDegrees(shown[1]), sLamp, sMade, sBank, bankBefore);
                    if (sPanel != 0 || !sPanelWhy.equals("night")) fail("At the Moon's midnight a panel must make nothing: " + sPanel + " (" + sPanelWhy + ")");
                    if (sTracker != 0 || Math.abs(shown[1]) > 0.06) fail("At night the tracker must make nothing and lie flat: " + sTracker + ", tip " + shown[1]);
                    if (sMade != ElectrolyserBlockEntity.MOST_EACH) fail("At night the electrolyser must run on the bank: " + sMade);
                    long lost = bankBefore - sBank;
                    if (lost < 80 * 40 * 0.85 || lost > 80 * 40 * 1.15) fail("At night the bank must give the electrolyser's 40 FE a tick: " + lost + " in 80 ticks");
                    CosmosClientSmoke.capture("power-moon-midnight.png");
                }
                if (ticks == 160) next("a craft with panels on four sides in space, turned half round");
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    CelestialBodies.moonClockShift = 0;
                    long time = p.level().getGameTime();
                    Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
                    Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
                    CosmosClientSmoke.toSpace(p, new Vec3(middle.x + flat.x, 100, middle.z + flat.z), 90, 0);
                    p.setDeltaMovement(Vec3.ZERO);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
                if (ticks == 50) CosmosClientSmoke.server(p -> {
                    ServerLevel space = p.serverLevel();
                    BlockPos at = BlockPos.containing(p.position()).offset(4, 0, 0);
                    space.setBlockAndUpdate(at, PowerContent.BATTERY.get().defaultBlockState());
                    for (Direction side : SIDES) space.setBlockAndUpdate(at.relative(side), PowerContent.SOLAR_PANEL.get().defaultBlockState().setValue(SolarPanelBlock.FACING, side));
                    space.setBlockAndUpdate(at.above(), PowerContent.SOLAR_PANEL.get().defaultBlockState().setValue(SolarPanelBlock.FACING, Direction.UP));
                    var source = p.server.createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput();
                    p.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                            at.getX() - 1, at.getY(), at.getZ() - 1, at.getX() + 1, at.getY() + 1, at.getZ() + 1));
                    var crafts = SubLevelContainer.getContainer(space);
                    ServerSubLevel made = null;
                    if (crafts != null) for (var any : crafts.getAllSubLevels())
                        if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) < 3) made = found;
                    if (made == null) { serverFailure = "The panels and battery must become a craft in space"; return; }
                    craft = made.getUniqueId();
                    CraftGravity.exempt(made, true);
                    var blocks = made.getPlot().getBoundingBox();
                    for (BlockPos each : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
                        if (space.getBlockEntity(each) instanceof BatteryBlockEntity) crafted = each.immutable();
                    view(p, at, -3.2, 1.2, 3.8);
                });
                if (ticks == 110) {
                    sidesBefore = sSides.clone();
                    say("the craft's panels facing north, south, east, west: %.2f, %.2f, %.2f, %.2f FE/t", sSides[0], sSides[1], sSides[2], sSides[3]);
                    double lit = sSides[0] + sSides[1] + sSides[2] + sSides[3];
                    if (lit < 0.95 * SolarPanelBlockEntity.RATING * Sunlight.ABOVE_AIR) fail("The craft's four sides together must make at least one panel's worth facing the Sun: " + lit);
                    int dark = 0;
                    for (double side : sSides) if (side == 0) dark++;
                    if (dark < 1) fail("The sides facing away from the Sun must make nothing");
                    CosmosClientSmoke.capture("power-craft.png");
                    CosmosClientSmoke.server(p -> {
                        var crafts = SubLevelContainer.getContainer(p.serverLevel());
                        if (crafts == null || craft == null || !(crafts.getSubLevel(craft) instanceof ServerSubLevel sub)) { serverFailure = "The craft must still be there to be turned"; return; }
                        var handle = RigidBodyHandle.of(sub);
                        var where = sub.logicalPose().position();
                        handle.teleport(new Vector3d(where.x(), where.y(), where.z()), new Quaterniond(sub.logicalPose().orientation()).rotateY(Math.PI));
                    });
                }
                if (ticks == 170) {
                    say("turned half round: north, south, east, west %.2f, %.2f, %.2f, %.2f FE/t (before %.2f, %.2f, %.2f, %.2f)", sSides[0], sSides[1], sSides[2], sSides[3],
                            sidesBefore[0], sidesBefore[1], sidesBefore[2], sidesBefore[3]);
                    for (int i = 0; i < 4; i++) {
                        double was = sidesBefore[i ^ 1];
                        if (Math.abs(sSides[i] - was) > 0.05 * Math.max(was, 2)) fail("Turned half round, the panel facing " + SIDES[i] + " must make what the one facing " + SIDES[i ^ 1] + " did: " + sSides[i] + " against " + was);
                    }
                }
                if (ticks == 180) next("done");
            }
            default -> { return finish(game); }
        }
        return false;
    }
    private static double[] shownTracker(Minecraft game) {
        BlockPos at = base;
        if (at != null && game.level.getBlockEntity(tracker(at)) instanceof TrackingPanelBlockEntity tracker) return TrackingPanelRenderer.shown(tracker);
        fail("The player's game must have the tracking panel");
        return new double[] {0, 0, 0};
    }

    private static boolean finish(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(p -> {
            CelestialBodies.moonClockShift = 0;
            var crafts = SubLevelContainer.getContainer(p.serverLevel());
            if (crafts != null && craft != null && crafts.getSubLevel(craft) instanceof ServerSubLevel sub)
                crafts.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
            p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth");
        });
        if (ticks < 80) return false;
        System.out.println("COSMOS_SMOKE: power: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Power: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next(String what) {
        step++; ticks = 0; mark = 0;
        System.out.println("COSMOS_SMOKE: power step " + step + ": " + what);
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: power: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: power FAILURE: " + what);
    }

    private PowerSmoke() {}
}
