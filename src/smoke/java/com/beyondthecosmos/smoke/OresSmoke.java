package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.ThrusterPlumeRenderer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.ores.LostMission;
import com.beyondthecosmos.ores.Missions;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.ores.SurveyScannerItem;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.JupiterMoonLandforms;
import com.beyondthecosmos.world.TitanGeography;
import com.beyondthecosmos.world.TitanLandforms;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

final class OresSmoke {
    private record Visit(String name, ResourceKey<Level> world, String tp, Supplier<Vec3> where, Missions.Kind mission) {}
    private static final List<Visit> VISITS = List.of(
            new Visit("moon", CelestialBodies.MOON_DIMENSION, "moon", () -> MoonGameTests.surfaceAt(29, -22), Missions.Kind.OLD_LANDER),
            new Visit("mars", CelestialBodies.MARS_DIMENSION, "mars", () -> MarsGameTests.surfaceAt(45, 60), Missions.Kind.BURIED_HABITAT),
            new Visit("venus", CelestialBodies.VENUS_DIMENSION, "venus", () -> VenusGameTests.surfaceAt(65.2, 4.2), Missions.Kind.CRUSHED_LANDER),
            new Visit("mercury", CelestialBodies.MERCURY_DIMENSION, "mercury", () -> MercuryGameTests.surfaceAt(24, 170), Missions.Kind.SCORCHED_OBSERVATORY),
            new Visit("rhea", CelestialBodies.RHEA_DIMENSION, "rhea", () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.RHEA, 10, IcyMoonLandforms.west(80)), Missions.Kind.FROZEN_LANDER),
            new Visit("dione", CelestialBodies.DIONE_DIMENSION, "dione", () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.DIONE, 0, IcyMoonLandforms.west(90)), Missions.Kind.FROZEN_LANDER),
            new Visit("iapetus", CelestialBodies.IAPETUS_DIMENSION, "iapetus", () -> IcyMoonsGameTests.surfaceAt(CelestialBodies.IAPETUS, 20, IcyMoonLandforms.west(90)), Missions.Kind.FROZEN_LANDER),
            new Visit("jupiter", CelestialBodies.JUPITER_DIMENSION, "jupiter", () -> new Vec3(1_600, 0, 1_600), Missions.Kind.CLOUD_STATION),
            new Visit("io", CelestialBodies.IO_DIMENSION, "io", () -> at("Pillan's caldera",
                    JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.IO, -12.3, JupiterMoonLandforms.west(242.3), JupiterMoonLandforms.Region.LAVA_FLOWS, 1.0)), Missions.Kind.VOLCANO_LANDER),
            new Visit("europa", CelestialBodies.EUROPA_DIMENSION, "europa", () -> at("Thera Macula",
                    JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.EUROPA, -46.7, JupiterMoonLandforms.west(181.2), JupiterMoonLandforms.Region.CHAOS, 1.5)), Missions.Kind.CRYOBOT_STATION),
            new Visit("ganymede", CelestialBodies.GANYMEDE_DIMENSION, "ganymede", () -> at("Galileo Regio",
                    JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.GANYMEDE, 35.6, JupiterMoonLandforms.west(137.6), JupiterMoonLandforms.Region.DARK_TERRAIN, 3.0)), Missions.Kind.FIELD_STATION),
            new Visit("callisto", CelestialBodies.CALLISTO_DIMENSION, "callisto", () -> at("Callisto's dark plains",
                    JupiterMoonWorldsGameTests.find(JupiterMoonLandforms.CALLISTO, 0, JupiterMoonLandforms.west(200), JupiterMoonLandforms.Region.DARK_PLAINS, 2.0)), Missions.Kind.VALHALLA_BASE),
            new Visit("titan", CelestialBodies.TITAN_DIMENSION, "titan", () -> at("Kraken Mare's west shore",
                    TitanGameTests.krakenShoreWest()), Missions.Kind.AIRBAG_LANDER),
            new Visit("earth", Level.OVERWORLD, "earth", () -> new Vec3(5_000.5, 0, 5_000.5), Missions.Kind.METEORITE_CRATER));
    private static Vec3 at(String what, BlockPos found) {
        CosmosClientSmoke.require(found != null, "ores: no place found for " + what);
        return new Vec3(found.getX() + 0.5, 0, found.getZ() + 0.5);
    }
    private static BlockPos missionSpot(ServerLevel level, BlockPos at, Missions.Kind kind) {
        if (kind == Missions.Kind.CLOUD_STATION) return at.offset(0, 0, -40);
        BlockPos[] ways = {at.offset(0, 0, -24), at.offset(24, 0, 0), at.offset(0, 0, 24), at.offset(-24, 0, 0)};
        if (kind != Missions.Kind.AIRBAG_LANDER) return ways[0];
        for (BlockPos way : ways) {
            var region = TitanGeography.at(way.getX(), way.getZ()).region();
            if (region != TitanLandforms.Region.SEA && region != TitanLandforms.Region.LAKE) return way;
        }
        return ways[0];
    }

    private static int step = -1, ticks, phase, ranAt;
    private static volatile boolean ran;
    private static volatile double[] facts;
    private static final List<String> FAILURES = new ArrayList<>();
    private static int plumesBefore;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (step < 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        if (step == VISITS.size()) return engines(game);
        if (step > VISITS.size()) return finish();
        Visit visit = VISITS.get(step);
        if (ticks == 1) {
            ran = false;
            facts = null;
            Vec3 where = visit.where().get();
            CosmosClientSmoke.server(player -> {
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2),
                        String.format(Locale.ROOT, "cosmos tp %s %.1f %.1f", visit.tp(), where.x, where.z));
                ran = true;
            });
            return false;
        }
        if (phase == 0) {
            if (ran && ranAt == 0) ranAt = ticks;
            if (ranAt > 0 && ticks > ranAt + 10 && CosmosClientSmoke.ready(visit.world())) { phase = 1; ticks = 100; }
            CosmosClientSmoke.require(ticks < 900, visit.name() + ": the player never got to " + visit.world().location());
            return false;
        }
        if (ticks == 160) CosmosClientSmoke.server(player -> facts = survey(player.serverLevel(), player, visit));
        if (ticks == 200 && facts != null) look(facts[6], facts[7], facts[8], facts);
        if (ticks == 240) CosmosClientSmoke.capture("ores-" + visit.name() + "-mission.png");
        if (ticks == 270 && facts != null && !Double.isNaN(facts[9])) lookDown(facts);
        if (ticks == 310 && facts != null && !Double.isNaN(facts[9])) CosmosClientSmoke.capture("ores-" + visit.name() + "-ore.png");
        if (ticks >= 340 && !CosmosClientSmoke.capturing()) {
            check(visit);
            next();
        }
        CosmosClientSmoke.require(ticks < 900, visit.name() + " was never checked");
        return false;
    }

    private static double[] survey(ServerLevel level, ServerPlayer player, Visit visit) {
        double[] found = new double[12];
        Arrays.fill(found, Double.NaN);
        BlockPos at = player.blockPosition();
        BlockPos missionAt = missionSpot(level, at, visit.mission());
        if (visit.mission() == Missions.Kind.CLOUD_STATION) {
            BlockPos c = at.offset(48, 0, 0);
            for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.getChunk((c.getX() >> 4) + cx, (c.getZ() >> 4) + cz);
            level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                    String.format(Locale.ROOT, "place structure beyondthecosmos:cluster_top %d %d %d", c.getX(), 0, c.getZ()));
            int mx = (c.getX() & ~15) + 8, mz = (c.getZ() & ~15) + 8;
            for (int y = 200; y >= 82 && Double.isNaN(found[9]); y--)
                for (int dx = -14; dx <= 14 && Double.isNaN(found[9]); dx++) for (int dz = -14; dz <= 14; dz++) {
                    BlockPos p = new BlockPos(mx + dx, y, mz + dz);
                    if (level.getBlockState(p).is(OresContent.AMMONIA_ICE.get())) { found[9] = p.getX(); found[10] = p.getY(); found[11] = p.getZ(); break; }
                }
        }
        for (int cx = -3; cx <= 3; cx++) for (int cz = -3; cz <= 3; cz++) level.getChunk((missionAt.getX() >> 4) + cx, (missionAt.getZ() >> 4) + cz);
        LostMission.anywhere = true;
        try {
            level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                    String.format(Locale.ROOT, "place structure beyondthecosmos:%s %d %d %d", visit.mission().id, missionAt.getX(), at.getY(), missionAt.getZ()));
        } finally {
            LostMission.anywhere = false;
        }
        int built = 0;
        double sx = 0, sy = 0, sz = 0;
        int mx = (missionAt.getX() & ~15) + 8, mz = (missionAt.getZ() & ~15) + 8;
        var pos = new BlockPos.MutableBlockPos();
        int yFrom = visit.mission() == Missions.Kind.CLOUD_STATION ? visit.mission().floatY - 2 : at.getY() - 24, yTo = visit.mission() == Missions.Kind.CLOUD_STATION ? visit.mission().floatY + 18 : at.getY() + 24;
        for (int x = mx - 12; x <= mx + 12; x++) for (int z = mz - 12; z <= mz + 12; z++) for (int y = yFrom; y <= yTo; y++) {
            var state = level.getBlockState(pos.set(x, y, z));
            if (state.is(Blocks.CHEST) || state.is(Blocks.IRON_BLOCK) || state.is(Blocks.WHITE_CONCRETE) || state.is(Blocks.YELLOW_CONCRETE) || state.is(Blocks.SMOOTH_STONE)
                    || state.is(Blocks.WHITE_WOOL) || state.is(Blocks.LIGHT_BLUE_CONCRETE) || state.is(Blocks.POLISHED_BLACKSTONE) || state.is(OresContent.METEORIC_IRON.get())
                    || state.is(Blocks.LIGHT_GRAY_CONCRETE) || state.is(Blocks.COPPER_BLOCK) || state.is(Blocks.EXPOSED_COPPER)) {
                built++; sx += x; sy += y; sz += z;
            }
        }
        found[0] = built;
        if (built > 0) { found[6] = sx / built + 0.5; found[7] = sy / built + 0.5; found[8] = sz / built + 0.5; }
        var lines = SurveyScannerItem.scan(level, at);
        found[2] = lines.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents t
                && t.getKey().equals("message.beyondthecosmos.scanner.mission")) ? 1 : 0;
        System.out.println("COSMOS_SMOKE: ores: " + visit.name() + ": scanner says " + lines.stream().map(line -> line.getString()).toList());
        int ores = 0;
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        if (visit.mission() != Missions.Kind.CLOUD_STATION) for (int dx = -16; dx <= 16; dx++) for (int dz = -16; dz <= 16; dz++) for (int dy = -20; dy <= 6; dy++) {
            BlockPos p = at.offset(dx, dy, dz);
            if (!level.getBlockState(p).is(SurveyScannerItem.WORLD_ORES)) continue;
            ores++;
            double d = dx * dx + dy * dy * 2 + dz * dz;
            if (d < best) { best = d; nearest = p; }
        }
        if (visit.mission() == Missions.Kind.METEORITE_CRATER) ores = built;
        if (visit.mission() == Missions.Kind.CLOUD_STATION && !Double.isNaN(found[9])) ores = 1;
        found[1] = ores;
        if (nearest != null) {
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, nearest.getX(), nearest.getZ());
            for (int y = nearest.getY() + 1; y < top; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos p = new BlockPos(nearest.getX() + dx, y, nearest.getZ() + dz);
                if (!level.getBlockState(p).is(SurveyScannerItem.WORLD_ORES)) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
            found[9] = nearest.getX(); found[10] = nearest.getY(); found[11] = nearest.getZ();
        }
        found[3] = player.getX(); found[4] = player.getY(); found[5] = player.getZ();
        return found;
    }
    private static void look(double x, double y, double z, double[] f) {
        if (Double.isNaN(x)) return;
        CosmosClientSmoke.server(player -> {
            double dx = x - player.getX(), dy = y - player.getEyeY(), dz = z - player.getZ();
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
        });
    }
    private static void lookDown(double[] f) {
        CosmosClientSmoke.server(player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(f[9] + 0.5, f[10] + 6, f[11] + 2.5, 180, 70);
        });
    }

    private static void check(Visit visit) {
        double[] f = facts;
        if (f == null) { fail(visit.name() + ": the server never said what it found"); return; }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: ores: %s: the %s built with %.0f of its blocks; %.0f ore blocks round the place%s; the scanner %s",
                visit.name(), visit.mission().id, f[0], f[1], Double.isNaN(f[9]) ? "" : String.format(Locale.ROOT, " (one dug open at %.0f %.0f %.0f)", f[9], f[10], f[11]),
                f[2] > 0 ? "pointed to a mission" : "found none"));
        if (f[0] < 8) fail(visit.name() + ": its " + visit.mission().id + " must be built: " + f[0] + " of its blocks");
        if (f[1] < 1) fail(visit.name() + ": its ore must lie round the place");
        boolean natural = Minecraft.getInstance().getSingleplayerServer() != null && Minecraft.getInstance().getSingleplayerServer().getWorldData().worldGenOptions().generateStructures();
        if (natural && f[2] < 1 && visit.mission() != Missions.Kind.CLOUD_STATION) fail(visit.name() + ": the scanner must point to a lost mission");
    }

    private static boolean engines(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            ServerLevel level = player.serverLevel();
            BlockPos base = player.blockPosition().offset(0, 6, -10);
            level.setBlockAndUpdate(base, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
            var panel = (ControlPanelBlockEntity) level.getBlockEntity(base);
            var kinds = List.of(RocketryContent.MEDIUM_THRUSTER.get(), RocketryContent.HEAVY_THRUSTER.get(), RocketryContent.FUSION_TORCH.get(), RocketryContent.SOLID_ROCKET_BOOSTER.get());
            for (int k = 0; k < kinds.size(); k++) {
                BlockPos at = base.offset(-6 + 4 * k, 0, 0);
                level.setBlockAndUpdate(at.above(), Blocks.IRON_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(at, kinds.get(k).defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
                if (level.getBlockEntity(at) instanceof ThrusterBlockEntity thruster) thruster.pair(panel.network());
            }
            panel.setControls(1, true);
            player.connection.teleport(base.getX() + 0.5, base.getY() - 4, base.getZ() + 14.5, 180, 8);
        });
        if (ticks == 20) plumesBefore = ThrusterPlumeRenderer.drawn();
        if (ticks == 60) CosmosClientSmoke.capture("ores-engines.png");
        if (ticks >= 90 && !CosmosClientSmoke.capturing()) {
            int drawn = ThrusterPlumeRenderer.drawn() - plumesBefore;
            System.out.println("COSMOS_SMOKE: ores: engines: " + drawn + " plumes drawn in 70 ticks on the stand");
            if (drawn < 4 * 30) fail("The new engines' plumes must be drawn: " + drawn + " in 70 ticks");
            CosmosClientSmoke.server(player -> {
                BlockPos base = player.blockPosition().offset(0, 4, -14);
                if (player.serverLevel().getBlockEntity(base) instanceof ControlPanelBlockEntity panel) panel.setControls(0, false);
            });
            next();
        }
        CosmosClientSmoke.require(ticks < 600, "The engines' stand was never checked");
        return false;
    }

    private static boolean finish() {
        System.out.println("COSMOS_SMOKE: ores: " + VISITS.size() + " worlds visited and the engines fired; " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Ores and lost missions: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0; ranAt = 0;
        System.out.println("COSMOS_SMOKE: ores step " + step + (step < VISITS.size() ? ": " + VISITS.get(step).name() : step == VISITS.size() ? ": the engines" : ""));
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: ores FAILURE: " + what);
    }

    private OresSmoke() {}
}
