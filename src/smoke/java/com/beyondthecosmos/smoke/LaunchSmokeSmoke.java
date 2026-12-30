package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.LaunchSmoke;
import com.beyondthecosmos.client.rocketry.LaunchSmoke.Puff;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.RocketTankBlock;
import com.beyondthecosmos.fuel.RocketTankBlockEntity;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.world.CosmosContent;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

final class LaunchSmokeSmoke {
    private static int step, ticks, sub, mark, shots;
    private static ArmorStand camera;
    private static ParticleStatus particlesBefore;
    private static final long[] marked = new long[Puff.values().length];
    private static final long[][] row = new long[6][5];
    private static final String[] ROW_NAMES = {"basic thruster", "medium thruster", "heavy thruster", "fusion torch", "basic thruster 40 blocks up", "solid booster"};
    private static Vec3 liftedFrom;
    private static int fpsLeast = Integer.MAX_VALUE;

    private static volatile boolean built, filled;
    @Nullable private static volatile String serverFailure;
    private static volatile int ground;
    private static volatile BlockPos rowAt = BlockPos.ZERO, smallAt = BlockPos.ZERO, bigAt = BlockPos.ZERO, moonAt;
    private static final List<BlockPos> ENGINES = new ArrayList<>();
    private static final List<UUID> NETWORKS = new ArrayList<>();
    private static volatile BlockPos steamEngine = BlockPos.ZERO;
    @Nullable private static volatile UUID steamNetwork, smallNetwork, bigNetwork, moonNetwork, smallCraft, bigCraft;
    private static volatile Set<UUID> before = Set.of();

    private static final int ROW_X = 4176, ROW_Z = -1207;
    private static final int SPACING = 7;
    private static final int SPOOL = 20, COUNT = 60;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (game.player == null || game.level == null) return false;
        String failure = serverFailure;
        CosmosClientSmoke.require(failure == null, "Launch smoke: " + failure);
        if (step > 0 && step < 8) CosmosClientSmoke.require(LaunchSmoke.alive() <= LaunchSmoke.MOST,
                "No more than " + LaunchSmoke.MOST + " puffs may be alive: " + LaunchSmoke.alive());
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                if (ticks == 2) {
                    CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The launch smoke test needs Sable (its rockets are crafts)");
                    particlesBefore = game.options.particles().get();
                    game.options.particles().set(ParticleStatus.ALL);
                    CosmosClientSmoke.require(Math.abs(LaunchSmoke.amount() - 1) < 1e-6, "The test counts puffs as made: Particles All and launchSmoke 1 (" + LaunchSmoke.amount() + ")");
                }
                if (ticks == 10) CosmosClientSmoke.server(LaunchSmokeSmoke::build);
                if (built && !filled && ticks % 10 == 0) CosmosClientSmoke.server(LaunchSmokeSmoke::fill);
                if (built && filled && ticks > 60 && CosmosClientSmoke.ready(Level.OVERWORLD) && engineSeen(game, ENGINES.get(0))
                        && engineSeen(game, ENGINES.get(ENGINES.size() - 1)) && engineSeen(game, bigAt.offset(1, 3, 1)) && engineSeen(game, smallAt.offset(1, 2, 1))) {
                    say("every stand and both rockets built; Particles %s before the test, launchSmoke %.2f", particlesBefore, LaunchSmoke.amount());
                    next();
                }
                CosmosClientSmoke.require(ticks < 900, "The launch smoke test's stands were never built (built " + built + ", filled " + filled + ")");
            }
            case 1 -> {
                if (rocket(game, "small", smallAt, smallNetwork, 100, 1)) next();
            }
            case 2, 4 -> {
                if (cleared()) next();
            }
            case 3 -> {
                if (rocket(game, "big", bigAt, bigNetwork, 100, 4)) next();
            }
            case 5 -> {
                Vec3 engine = Vec3.atCenterOf(steamEngine);
                if (ticks == 1) {
                    fire(true, steamNetwork);
                    camera(game, engine.add(7, -2.5, 15), engine.add(0, -5, 0));
                }
                if (ticks == SPOOL) markCounts();
                if (ticks == SPOOL + COUNT - 10) picture(game, "launchsmoke-08-steam.png");
                if (ticks == SPOOL + COUNT) {
                    long steam = since(Puff.STEAM), clouds = since(Puff.BILLOW), sparks = since(Puff.SPARK);
                    say("a medium thruster over the sea, %d ticks: %d steam puffs, %d cloud puffs, %d sparks", COUNT, steam, clouds, sparks);
                    CosmosClientSmoke.require(steam > 0, "An engine firing down onto the sea must raise steam");
                    CosmosClientSmoke.require(clouds == 0, "... and no cloud off the ground: " + clouds);
                    fire(false, steamNetwork);
                }
                if (ticks > SPOOL + COUNT + 10 && !CosmosClientSmoke.capturing()) next();
            }
            case 6 -> {
                int k = sub;
                if (ticks == 1) {
                    if (k == 0) camera(game, Vec3.atCenterOf(rowAt).add(14, ground - rowAt.getY() + 16, 70), Vec3.atCenterOf(rowAt).add(14, ground - rowAt.getY() + 4, 0));
                    fire(true, NETWORKS.get(k));
                }
                if (ticks == SPOOL) markCounts();
                if (ticks == SPOOL + COUNT) {
                    for (Puff kind : new Puff[] {Puff.BILLOW, Puff.SPARK, Puff.TRAIL, Puff.DUST, Puff.STEAM}) row[k][index(kind)] = since(kind);
                    say("the %s alone, %d ticks: %d cloud puffs (%.2f a tick), %d sparks, %d trail, %d dust, %d steam; %d puffs alive",
                            ROW_NAMES[k], COUNT, row[k][0], row[k][0] / (double) COUNT, row[k][1], row[k][2], row[k][3], row[k][4], LaunchSmoke.alive());
                    if (k != 5) fire(false, NETWORKS.get(k));
                }
                if (ticks == SPOOL + COUNT + 25) {
                    sub++;
                    ticks = 0;
                    if (sub == ROW_NAMES.length) {
                        checkRow();
                        next();
                    }
                }
            }
            case 7 -> {
                if (ticks == 1) fire(true, NETWORKS.get(0), NETWORKS.get(1), NETWORKS.get(2), NETWORKS.get(3));
                if (ticks == SPOOL) markCounts();
                if (ticks == SPOOL + COUNT) {
                    double each = since(Puff.BILLOW) / (double) COUNT;
                    say("the five together: %.2f cloud puffs a tick (they ask for some 14; at most 14 are made a tick, every engine together)", each);
                    CosmosClientSmoke.require(each <= 14 * 1.15, "Every engine together may make at most some 14 cloud puffs a tick: " + each);
                    picture(game, "launchsmoke-09-every-engine.png");
                }
                if (ticks == SPOOL + COUNT + 10) {
                    fire(false, NETWORKS.get(0), NETWORKS.get(1), NETWORKS.get(2), NETWORKS.get(3));
                    BlockPos booster = ENGINES.get(5);
                    CosmosClientSmoke.server(player -> player.serverLevel().setBlockAndUpdate(booster, Blocks.AIR.defaultBlockState()));
                }
                if (ticks > SPOOL + COUNT + 20 && !CosmosClientSmoke.capturing()) next();
            }
            case 8 -> {
                if (ticks == 1) CosmosClientSmoke.server(LaunchSmokeSmoke::toMoon);
                BlockPos at = moonAt;
                if (sub == 0 && ticks > 20 && at != null && CosmosClientSmoke.ready(CelestialBodies.MOON_DIMENSION) && engineSeen(game, at.offset(0, 6, 0))) {
                    sub = 1;
                    mark = ticks;
                }
                if (sub == 1) {
                    Vec3 engine = Vec3.atCenterOf(at.offset(0, 6, 0));
                    if (ticks == mark + 30) fire(true, moonNetwork);
                    if (ticks == mark + 32) camera(game, engine.add(9, -4.5, 16), engine.add(0, -5.5, 0));
                    if (ticks == mark + 30 + SPOOL) markCounts();
                    if (ticks == mark + 30 + SPOOL + COUNT - 10) picture(game, "launchsmoke-10-moon-dust.png");
                    if (ticks == mark + 30 + SPOOL + COUNT) {
                        long dust = since(Puff.DUST), sparks = since(Puff.SPARK), clouds = since(Puff.BILLOW), steam = since(Puff.STEAM), trail = since(Puff.TRAIL);
                        say("a medium thruster on the Moon, %d ticks: %d dust, %d sparks, %d cloud puffs, %d steam, %d trail", COUNT, dust, sparks, clouds, steam, trail);
                        CosmosClientSmoke.require(dust > 0 && sparks > 0, "An engine firing down onto the Moon must throw up dust and sparks: " + dust + ", " + sparks);
                        CosmosClientSmoke.require(clouds == 0 && steam == 0 && trail == 0, "... and on an airless world no cloud, steam or trail: " + clouds + ", " + steam + ", " + trail);
                        fire(false, moonNetwork);
                    }
                    if (ticks > mark + 30 + SPOOL + COUNT + 10 && !CosmosClientSmoke.capturing()) next();
                }
                CosmosClientSmoke.require(ticks < 1200, "The Moon's stand was never reached");
            }
            case 9 -> {
                if (ticks == 1) {
                    game.setCameraEntity(game.player);
                    camera = null;
                    CosmosClientSmoke.server(LaunchSmokeSmoke::cleanUp);
                }
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    if (particlesBefore != null) game.options.particles().set(particlesBefore);
                    say("done: %d pictures; the fewest frames a second at a picture %d", shots, fpsLeast);
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> { return true; }
        }
        return false;
    }
    private static void next() {
        step++;
        ticks = 0;
        sub = 0;
        mark = 0;
        say("step %d", step);
    }

    private static boolean rocket(Minecraft game, String name, BlockPos at, @Nullable UUID network, int assembleAt, int first) {
        boolean big = "big".equals(name);
        Vec3 foot = new Vec3(at.getX() + 1.5, ground, at.getZ() + 1.5);
        if (ticks == 1) {
            fire(true, network);
            if (big) camera(game, foot.add(40, 14, 70), foot.add(0, 16, 0));
            else camera(game, foot.add(7, 3, 10), foot.add(0, 3, 0));
        }
        if (ticks == SPOOL) markCounts();
        if (big && ticks == SPOOL + 60) {
            double each = since(Puff.BILLOW) / 60.0;
            say("the big rocket's nine engines on the pad: %.2f cloud puffs a tick (they ask for some 31; at most 14 are made a tick, every engine together); %d alive",
                    each, LaunchSmoke.alive());
            CosmosClientSmoke.require(each <= 14 * 1.15, "Nine heavy engines together may make at most some 14 cloud puffs a tick: " + each);
            CosmosClientSmoke.require(each >= 14 * 0.6, "Nine heavy engines on the pad must make about as many cloud puffs as allowed, 14 a tick: " + each);
        }
        if (ticks == assembleAt - 35) picture(game, shot(first, name + "-on-the-pad"));
        if (big && ticks == assembleAt - 25) camera(game, foot.add(10, 3, 18), foot.add(0, 5, 0));
        if (big && ticks == assembleAt - 15) picture(game, shot(first + 1, "big-on-the-pad-close"));
        if (ticks == assembleAt) {
            long clouds = since(Puff.BILLOW), sparks = since(Puff.SPARK);
            say("the %s rocket fired on its pad as built: %d cloud puffs, %d sparks since its engines came up; %d alive", name, clouds, sparks, LaunchSmoke.alive());
            CosmosClientSmoke.require(clouds > 0 && sparks > 0, "The " + name + " rocket firing on its pad must raise clouds and sparks: " + clouds + ", " + sparks);
            CosmosClientSmoke.server(player -> assemble(player, big));
        }
        ClientSubLevel craft = craft(game, big ? bigCraft : smallCraft);
        if (ticks > assembleAt && mark == 0 && craft != null) {
            mark = ticks;
            liftedFrom = position(craft);
            say("the %s rocket is a craft in the player's game, at %s", name, liftedFrom);
        }
        if (mark > 0) {
            int since = ticks - mark;
            if (since == 5) {
                BlockPos engine = big ? at.offset(1, 3, 1) : at.offset(1, 2, 1);
                CosmosClientSmoke.require(game.level.getBlockState(engine).isAir(), "The " + name + " rocket's engine must have left the world for its craft: " + game.level.getBlockState(engine));
                markCounts();
            }
            if (craft != null) {
                Vec3 middle = position(craft);
                if (since < (big ? 60 : 45)) camera(game, big ? foot.add(40, 10, 70) : foot.add(12, 5, 20), middle);
                else camera(game, big ? foot.add(45, 20, 85) : foot.add(25, 10, 45), middle.add(0, big ? -30 : -10, 0));
            }
            if (since == (big ? 50 : 40)) picture(game, shot(first + (big ? 2 : 1), name + "-liftoff"));
            if (since == (big ? 40 : 35)) {
                long clouds = since(Puff.BILLOW);
                say("the %s rocket lifting off, %d ticks a craft: %d cloud puffs off the ground under it", name, since - 5, clouds);
                CosmosClientSmoke.require(clouds > 0, "The " + name + " rocket's engines on its craft must still raise clouds off the pad as it lifts off (read where the craft is in the world)");
            }
            if (since == (big ? 120 : 90)) picture(game, shot(first + (big ? 3 : 2), name + "-climbing"));
            if (since == (big ? 125 : 95)) {
                double risen = craft == null ? Double.NaN : position(craft).y - liftedFrom.y;
                long trail = since(Puff.TRAIL);
                say("the %s rocket climbing: %.1f blocks up %d ticks after it was made a craft; %d trail puffs; %d alive", name, risen, since, trail, LaunchSmoke.alive());
                CosmosClientSmoke.require(risen > 8, "The " + name + " rocket must have lifted off its pad: " + risen + " blocks");
                CosmosClientSmoke.require(trail > 0, "The " + name + " rocket must leave a trail as it climbs through the air");
                CosmosClientSmoke.server(player -> takeAway(player, network, big ? bigCraft : smallCraft));
            }
            if (since > (big ? 135 : 105) && !CosmosClientSmoke.capturing()) return true;
        }
        CosmosClientSmoke.require(ticks < assembleAt + 600, "The " + name + " rocket was never made a craft, or never lifted off");
        return false;
    }
    private static String shot(int number, String name) { return String.format(Locale.ROOT, "launchsmoke-%02d-%s.png", number, name); }

    private static boolean cleared() {
        if (ticks > 20 && LaunchSmoke.alive() == 0) {
            say("every puff gone %.1f seconds after the rocket was taken away", ticks / 20.0);
            return true;
        }
        CosmosClientSmoke.require(ticks < 800, "Every puff must be gone within 40 seconds (none lives past 28): " + LaunchSmoke.alive() + " still alive");
        return false;
    }

    private static void checkRow() {
        for (int k = 0; k < 6; k++) {
            CosmosClientSmoke.require(row[k][3] == 0 && row[k][4] == 0, "No dust or steam off Earth's stone: the " + ROW_NAMES[k] + " made " + row[k][3] + " dust and " + row[k][4] + " steam");
            if (k == 4) continue;
            CosmosClientSmoke.require(row[k][0] > 0 && row[k][1] > 0, "The " + ROW_NAMES[k] + " firing down onto stone must raise clouds and sparks: " + row[k][0] + ", " + row[k][1]);
        }
        for (int k = 1; k < 4; k++)
            CosmosClientSmoke.require(row[k][0] > row[k - 1][0] * 1.2, "The " + ROW_NAMES[k] + " pushes harder than the " + ROW_NAMES[k - 1] + ": it must raise more cloud: "
                    + row[k][0] + " against " + row[k - 1][0]);
        CosmosClientSmoke.require(row[5][0] > row[0][0] * 1.2, "A solid booster pushes five times the basic thruster: more cloud: " + row[5][0] + " against " + row[0][0]);
        CosmosClientSmoke.require(row[4][0] == 0 && row[4][1] == 0, "A basic thruster 40 blocks up is past its reach: no cloud or sparks: " + row[4][0] + ", " + row[4][1]);
        CosmosClientSmoke.require(row[4][2] > 0, "... but its trail in the air: " + row[4][2]);
        say("the row: clouds grow with the push (basic %d, medium %d, heavy %d, fusion torch %d, solid booster %d); none from 40 blocks up",
                row[0][0], row[1][0], row[2][0], row[3][0], row[5][0]);
    }

    private static boolean engineSeen(Minecraft game, BlockPos at) {
        return game.level.getBlockEntity(at) instanceof ThrusterBlockEntity;
    }
    private static void markCounts() { for (Puff kind : Puff.values()) marked[kind.ordinal()] = LaunchSmoke.made(kind); }
    private static long since(Puff kind) { return LaunchSmoke.made(kind) - marked[kind.ordinal()]; }
    private static int index(Puff kind) {
        return switch (kind) { case BILLOW -> 0; case SPARK -> 1; case TRAIL -> 2; case DUST -> 3; case STEAM -> 4; };
    }
    private static void picture(Minecraft game, String file) {
        int fps = game.getFps();
        fpsLeast = Math.min(fpsLeast, fps);
        shots++;
        say("picture %s: %d puffs alive, %d frames a second", file, LaunchSmoke.alive(), fps);
        CosmosClientSmoke.capture(file);
    }
    @Nullable private static ClientSubLevel craft(Minecraft game, @Nullable UUID id) {
        var crafts = id == null || game.level == null ? null : SubLevelContainer.getContainer(game.level);
        return crafts != null && crafts.getSubLevel(id) instanceof ClientSubLevel on && !on.isRemoved() ? on : null;
    }
    private static Vec3 position(ClientSubLevel craft) {
        var at = craft.logicalPose().position();
        return new Vec3(at.x(), at.y(), at.z());
    }
    private static void camera(Minecraft game, Vec3 eye, Vec3 target) {
        if (camera == null || camera.level() != game.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
        }
        Vec3 d = target.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(d.y, -1, 1)));
        camera.moveTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
        camera.xo = camera.xOld = camera.getX(); camera.yo = camera.yOld = camera.getY(); camera.zo = camera.zOld = camera.getZ();
        camera.yRotO = yaw; camera.xRotO = pitch; camera.setYHeadRot(yaw);
        game.setCameraEntity(camera);
    }
    private static void fire(boolean on, @Nullable UUID... networks) {
        CosmosClientSmoke.server(player -> {
            for (UUID network : networks) {
                ControlPanelBlockEntity panel = network == null ? null : RocketNetworks.panel(player.level(), network);
                if (panel == null) { serverFailure = "A test panel was not found (" + network + ")"; return; }
                panel.setControls(on ? 1 : 0, on);
            }
        });
    }
    private static void say(String format, Object... args) {
        System.out.println("COSMOS_SMOKE: launch smoke: " + String.format(Locale.ROOT, format, args));
    }

    private static void build(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        if (player.isPassenger()) player.stopRiding();
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        before = ids(player.server);
        int sea = level.getSeaLevel();
        ground = sea + 1;
        rowAt = new BlockPos(ROW_X, sea, ROW_Z);
        smallAt = new BlockPos(ROW_X - 1, ground, ROW_Z + 59);
        bigAt = new BlockPos(ROW_X + 59, ground, ROW_Z + 59);
        for (int cx = (ROW_X - 30) >> 4; cx <= (ROW_X + 100) >> 4; cx++) for (int cz = (ROW_Z - 20) >> 4; cz <= (ROW_Z + 100) >> 4; cz++) level.getChunk(cx, cz);
        StringBuilder grounds = new StringBuilder();
        platform(level, rowAt.getX() - 6, rowAt.getZ() - 8, rowAt.getX() + 38, rowAt.getZ() + 8, sea, 50, grounds);
        platform(level, smallAt.getX() + 1 - 10, smallAt.getZ() + 1 - 10, smallAt.getX() + 1 + 10, smallAt.getZ() + 1 + 10, sea, 20, grounds);
        platform(level, bigAt.getX() + 1 - 20, bigAt.getZ() + 1 - 20, bigAt.getX() + 1 + 20, bigAt.getZ() + 1 + 20, sea, 50, grounds);
        ENGINES.clear();
        NETWORKS.clear();
        Block[] kinds = {RocketryContent.BASIC_THRUSTER.get(), RocketryContent.MEDIUM_THRUSTER.get(), RocketryContent.HEAVY_THRUSTER.get(),
                RocketryContent.FUSION_TORCH.get(), RocketryContent.BASIC_THRUSTER.get(), RocketryContent.SOLID_ROCKET_BOOSTER.get()};
        int[] across = {0, 1, 2, 3, 5, 4};
        for (int k = 0; k < kinds.length; k++) {
            int x = rowAt.getX() + SPACING * across[k], z = rowAt.getZ(), high = k == 4 ? 40 : 8;
            for (int y = 0; y <= high + 1; y++) level.setBlockAndUpdate(new BlockPos(x, ground + y, z - 2), Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, ground + high + 1, z - 1), Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, ground + high + 1, z), Blocks.STONE_BRICKS.defaultBlockState());
            BlockPos engine = new BlockPos(x, ground + high, z);
            UUID network = panel(level, new BlockPos(x, ground, z - 4), Direction.NORTH);
            engine(level, engine, kinds[k], network);
            ENGINES.add(engine);
            NETWORKS.add(network);
        }
        int sx = rowAt.getX() - 6, sz = rowAt.getZ();
        for (int y = 0; y <= 7; y++) level.setBlockAndUpdate(new BlockPos(sx, ground + y, sz), Blocks.STONE_BRICKS.defaultBlockState());
        for (int x = sx - 1; x >= sx - 3; x--) level.setBlockAndUpdate(new BlockPos(x, ground + 7, sz), Blocks.STONE_BRICKS.defaultBlockState());
        steamEngine = new BlockPos(sx - 3, ground + 6, sz);
        steamNetwork = panel(level, new BlockPos(sx + 1, ground, sz - 3), Direction.NORTH);
        engine(level, steamEngine, RocketryContent.MEDIUM_THRUSTER.get(), steamNetwork);
        BlockPos r = smallAt;
        for (int[] at : new int[][] {{1, 0}, {1, 2}, {0, 1}, {2, 1}}) {
            for (int y = 0; y <= 1; y++) level.setBlockAndUpdate(r.offset(at[0], y, at[1]), Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(r.offset(at[0], 2, at[1]), Blocks.ORANGE_CONCRETE.defaultBlockState());
        }
        for (int y = 3; y <= 5; y++) level.setBlockAndUpdate(r.offset(1, y, 1), Blocks.WHITE_CONCRETE.defaultBlockState());
        smallNetwork = panel(level, r.offset(1, 6, 1), Direction.SOUTH);
        engine(level, r.offset(1, 2, 1), RocketryContent.BASIC_THRUSTER.get(), smallNetwork);
        BlockPos q = bigAt;
        bigNetwork = panel(level, q.offset(1, 37, 1), Direction.SOUTH);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            engine(level, q.offset(x, 3, z), RocketryContent.HEAVY_THRUSTER.get(), bigNetwork);
            var tank = FuelContent.tankFor(Propellant.OXYGEN).defaultBlockState();
            for (int y = 4; y < 4 + 32; y++) level.setBlock(q.offset(x, y, z), tank, Block.UPDATE_ALL);
            level.setBlockAndUpdate(q.offset(x, 36, z), Blocks.WHITE_CONCRETE.defaultBlockState());
        }
        for (int[] at : new int[][] {{1, -2}, {1, 4}, {-2, 1}, {4, 1}})
            for (int y = 0; y <= 8; y++) level.setBlockAndUpdate(q.offset(at[0], y, at[1]), Blocks.STONE_BRICKS.defaultBlockState());
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(level, rowAt.getX() + 30.5, ground + 40, rowAt.getZ() + 30.5, 180, 30);
        say("built on the sea at Y %d (platforms' ground: %s); the row from %s, the small rocket at %s, the big at %s", ground, grounds, rowAt.toShortString(),
                smallAt.toShortString(), bigAt.toShortString());
        built = true;
    }
    private static void platform(ServerLevel level, int x0, int z0, int x1, int z1, int y, int clear, StringBuilder grounds) {
        grounds.append(grounds.isEmpty() ? "" : ", ").append(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (x0 + x1) / 2, (z0 + z1) / 2));
        var at = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            level.setBlock(at.set(x, y, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int dy = 1; dy <= clear; dy++) if (!level.getBlockState(at.set(x, y + dy, z)).isAir()) level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }
    private static UUID panel(ServerLevel level, BlockPos at, Direction facing) {
        level.setBlockAndUpdate(at, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, facing));
        return ((ControlPanelBlockEntity) level.getBlockEntity(at)).network();
    }
    private static void engine(ServerLevel level, BlockPos at, Block kind, UUID network) {
        level.setBlockAndUpdate(at, kind.defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        ((ThrusterBlockEntity) level.getBlockEntity(at)).pair(network);
    }
    private static void fill(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        if (filled || !(level.getBlockEntity(bigAt.offset(0, 4, 0)) instanceof RocketTankBlockEntity block)) return;
        var tank = block.group();
        if (!tank.shape().equals("3×3×32")) return;
        tank.fill(tank.capacity(), true);
        BlockState top = level.getBlockState(bigAt.offset(2, 35, 2));
        if (!(top.getBlock() instanceof RocketTankBlock) || top.getValue(RocketTankBlock.FILL) != 8) {
            serverFailure = "The big rocket's tanks did not show themselves full: " + top;
            return;
        }
        say("the big rocket's oxygen: %s, %d of %d", tank.shape(), tank.amount(), tank.capacity());
        filled = true;
    }
    private static void assemble(ServerPlayer player, boolean big) {
        ServerLevel level = player.server.overworld();
        Set<UUID> was = ids(player.server);
        BlockPos from = big ? bigAt.offset(0, 3, 0) : smallAt.offset(0, 2, 0), to = big ? bigAt.offset(2, 37, 2) : smallAt.offset(2, 6, 2);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        for (var craft : crafts(level)) {
            if (was.contains(craft.getUniqueId())) continue;
            var tracker = craft.getMassTracker();
            double mass = tracker == null ? Double.NaN : tracker.getMass();
            double push = (big ? 9 * ((ThrusterBlock) RocketryContent.HEAVY_THRUSTER.get()).maxThrust() : ((ThrusterBlock) RocketryContent.BASIC_THRUSTER.get()).maxThrust())
                    * CosmosConfig.get(CosmosConfig.THRUSTER_POWER);
            say("the %s rocket made craft %s: mass %.1f, push %.0f, thrust to weight %.2f (Earth's pull 11)", big ? "big" : "small", craft.getUniqueId(), mass, push, push / (mass * 11));
            if (big) bigCraft = craft.getUniqueId();
            else smallCraft = craft.getUniqueId();
            return;
        }
        serverFailure = "The " + (big ? "big" : "small") + " rocket was not made a craft";
    }
    private static void takeAway(ServerPlayer player, @Nullable UUID network, @Nullable UUID craft) {
        for (ServerLevel level : List.of(player.server.overworld())) {
            var panel = network == null ? null : RocketNetworks.panel(level, network);
            if (panel != null) panel.setControls(0, false);
            var container = SubLevelContainer.getContainer(level);
            if (container != null && craft != null && container.getSubLevel(craft) instanceof ServerSubLevel sub && !sub.isRemoved())
                container.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
        }
    }
    private static void toMoon(ServerPlayer player) {
        ServerLevel moon = player.server.getLevel(CelestialBodies.MOON_DIMENSION);
        int x = (int) CelestialBodies.MOON_NEAR_SIDE_X - 360, z = 260;
        for (int cx = (x - 26) >> 4; cx <= (x + 26) >> 4; cx++) for (int cz = (z - 26) >> 4; cz <= (z + 26) >> 4; cz++) moon.getChunk(cx, cz);
        int floor = moon.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        var at = new BlockPos.MutableBlockPos();
        for (int dx = -18; dx <= 18; dx++) for (int dz = -18; dz <= 18; dz++) {
            moon.setBlock(at.set(x + dx, floor - 1, z + dz), CosmosContent.MARE_REGOLITH.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int dy = 0; dy <= 14; dy++) if (!moon.getBlockState(at.set(x + dx, floor + dy, z + dz)).isAir()) moon.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockPos base = new BlockPos(x, floor, z);
        for (int y = 0; y <= 7; y++) moon.setBlockAndUpdate(base.offset(0, y, -2), Blocks.STONE_BRICKS.defaultBlockState());
        moon.setBlockAndUpdate(base.offset(0, 7, -1), Blocks.STONE_BRICKS.defaultBlockState());
        moon.setBlockAndUpdate(base.offset(0, 7, 0), Blocks.STONE_BRICKS.defaultBlockState());
        moonNetwork = panel(moon, base.offset(0, 0, -4), Direction.NORTH);
        engine(moon, base.offset(0, 6, 0), RocketryContent.MEDIUM_THRUSTER.get(), moonNetwork);
        Vec3 site = Vec3.atBottomCenterOf(base);
        CelestialBodies.moonClockShift = 0;
        CelestialBodies.moonClockShift = CosmosClientSmoke.moonShiftFor(site, player.server.overworld().getGameTime() + 40, 0.6);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(moon, x + 8.5, floor + 8, z + 14.5, 160, 20);
        say("the Moon's stand at %s (its ground Y %d), the Moon's clock moved on %.0f ticks", base.toShortString(), floor, CelestialBodies.moonClockShift);
        moonAt = base;
    }
    private static void cleanUp(ServerPlayer player) {
        int removed = 0;
        for (ServerLevel level : List.of(player.server.overworld(), player.server.getLevel(CelestialBodies.MOON_DIMENSION))) {
            var container = SubLevelContainer.getContainer(level);
            for (var craft : crafts(level))
                if (!before.contains(craft.getUniqueId())) {
                    container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
                    removed++;
                }
        }
        CelestialBodies.moonClockShift = 0;
        ServerLevel earth = player.server.overworld();
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        int surface = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
        player.teleportTo(earth, 4200.5, surface + 50, -1300.5, 0, 0);
        say("cleaned up: %d crafts taken away", removed);
    }
    private static List<ServerSubLevel> crafts(ServerLevel level) {
        List<ServerSubLevel> all = new ArrayList<>();
        var container = level == null ? null : SubLevelContainer.getContainer(level);
        if (container != null) for (var sub : container.getAllSubLevels()) if (sub instanceof ServerSubLevel craft && !craft.isRemoved()) all.add(craft);
        return all;
    }
    private static Set<UUID> ids(MinecraftServer server) {
        Set<UUID> all = new HashSet<>();
        for (ServerLevel level : List.of(server.overworld(), server.getLevel(CelestialBodies.MOON_DIMENSION))) for (var craft : crafts(level)) all.add(craft.getUniqueId());
        return all;
    }

    private LaunchSmokeSmoke() {}
}
