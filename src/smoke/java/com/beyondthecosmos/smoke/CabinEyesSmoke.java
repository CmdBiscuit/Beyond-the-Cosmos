package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaterniond;
import org.joml.Vector3d;

final class CabinEyesSmoke {
    private static final double LIMIT = 0.05;
    private static final double LEAN = 35;
    private static final ResourceLocation SEAT = ResourceLocation.parse("create:white_seat");
    private static final boolean TILT = System.getProperty("beyondthecosmos.smoke.cabineyes", "").startsWith("tilt"),
            SHAKEN = "tilt-moving".equals(System.getProperty("beyondthecosmos.smoke.cabineyes", ""));
    private enum Way { HANG, DOWN, UP }
    private record Leg(String name, Way way, boolean seated, double lean) {}
    private static final Leg FIRST = new Leg("brought there", Way.HANG, false, 0);
    private static final List<Leg> LEGS = TILT ? List.of(FIRST, new Leg("standing, down", Way.DOWN, false, 0)) : List.of(FIRST,
            new Leg("standing, in space", Way.HANG, false, 0), new Leg("standing, down", Way.DOWN, false, 0), new Leg("standing, up", Way.UP, false, 0),
            new Leg("seated, in space", Way.HANG, true, 0), new Leg("seated, down", Way.DOWN, true, 0), new Leg("seated, up", Way.UP, true, 0),
            new Leg("leaning, in space", Way.HANG, false, LEAN), new Leg("leaning, down", Way.DOWN, false, LEAN), new Leg("leaning, up", Way.UP, false, LEAN));

    private static int index, step, ticks, thereSince, crossedAt;
    private static BlockPos origin;
    private static volatile UUID craft;
    private static volatile BlockPos seat;
    private static volatile String failure;
    private static volatile Vector3d spot;
    private static Vec3 seatedEye;
    private static volatile double drive = Double.NaN;
    private static double driven;
    private static volatile boolean watching;
    private static boolean listening;
    private static final List<String> PROBLEMS = new ArrayList<>(), REPORT = new ArrayList<>();
    private static PrintWriter trace;
    private static long began;

    private static int frames, unseen, badPose, serverTicks;
    private static double worst, worstAim, worstJump, worstLate;
    private static volatile double worstServer;
    private static String worstAt = "", worstJumpAt = "", worstAimAt = "";
    private static volatile String worstServerAt = "";
    private static Vec3 lastEye;
    private static long lastFrame;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            began = System.nanoTime();
            NeoForge.EVENT_BUS.addListener(CabinEyesSmoke::frame);
            NeoForge.EVENT_BUS.addListener(CabinEyesSmoke::drive);
            NeoForge.EVENT_BUS.addListener(CabinEyesSmoke::serverTicked);
            CosmosClientSmoke.require(BuiltInRegistries.BLOCK.containsKey(SEAT), "The cabin eyes test needs Create's seat");
            try {
                trace = new PrintWriter(Files.newBufferedWriter(game.gameDirectory.toPath().resolve("cabineyes-trace.txt")), true);
            } catch (IOException e) { throw new AssertionError("COSMOS_SMOKE: no trace file", e); }
        }
        CosmosClientSmoke.require(failure == null, "The cabin eyes test: " + failure);
        if (step == 0) {
            if (!setUp()) return false;
            next();
        }
        if (step == 1) {
            if (index < LEGS.size()) {
                if (leg(game, LEGS.get(index))) { index++; ticks = 0; }
                return false;
            }
            next();
        }
        if (step == 2) {
            if (TILT && !tilt(game)) return false;
            next();
        }
        watching = false;
        drive = Double.NaN;
        REPORT.forEach(System.out::println);
        PROBLEMS.forEach(problem -> System.out.println("COSMOS_SMOKE: cabin eyes PROBLEM: " + problem));
        CosmosClientSmoke.require(PROBLEMS.isEmpty(), "The eye must be where the head is: " + String.join("; ", PROBLEMS));
        return true;
    }
    private static void next() { step++; ticks = 0; }

    private static boolean setUp() {
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            double out = Math.max(60_000, 1.7 * (CelestialBodies.EARTH.halfSize() + Atmosphere.top(Atmosphere.EARTH)));
            player.teleportTo(player.server.getLevel(CelestialBodies.SPACE), 7000.5, 1000.01, -out - 0.5, Set.of(), 0, 0);
            player.setDeltaMovement(Vec3.ZERO);
        });
        if (thereSince == 0 && ticks > 10 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) thereSince = ticks;
        CosmosClientSmoke.require(ticks < 900, "The player never got out to space");
        if (thereSince == 0) return false;
        if (ticks == thereSince + 40) CosmosClientSmoke.server(CabinEyesSmoke::build);
        if (ticks == thereSince + 50) CosmosClientSmoke.server(CabinEyesSmoke::find);
        return ticks > thereSince + 55;
    }

    private static boolean leg(Minecraft game, Leg leg) {
        boolean space = game.level != null && game.level.dimension().equals(CelestialBodies.SPACE);
        if (ticks == 1) {
            crossedAt = 0;
            frames = unseen = badPose = serverTicks = 0;
            worst = worstAim = worstJump = worstLate = worstServer = 0;
            worstAt = worstJumpAt = worstAimAt = worstServerAt = "";
            lastEye = null;
            line("==== " + leg);
            CosmosClientSmoke.require(space == (leg.way() != Way.UP), "Leg \"" + leg.name() + "\" began in the wrong world");
        }
        int aboard = leg.way() == Way.UP ? 1 : 60;
        if (leg.way() != Way.UP) {
            if (ticks == 1) CosmosClientSmoke.server(player -> put(player, leg));
            if (ticks == 4 && leg.lean() != 0) CosmosClientSmoke.server(player -> lean(player, leg));
            if (ticks == 10 && !leg.seated()) CosmosClientSmoke.server(CabinEyesSmoke::board);
            if (ticks == 10 && leg.seated() && !game.player.isPassenger()) CosmosClientSmoke.server(CabinEyesSmoke::sitDown);
            if (ticks < aboard) return false;
            if (ticks == aboard) {
                CosmosClientSmoke.require(leg.seated() == game.player.isPassenger(), "The player must be " + (leg.seated() ? "seated" : "standing") + " aboard (" + SableCrew.why + ")");
                if (leg.seated() && seatedEye == null) {
                    seatedEye = seatedEye(game);
                    CosmosClientSmoke.require(Math.abs(seatedEye.x - seat.getX() - 0.5) < 0.02 && Math.abs(seatedEye.z - seat.getZ() - 0.5) < 0.02 && seatedEye.y > seat.getY() + 1
                            && seatedEye.y < seat.getY() + 2.5, "The seated player's eye must be over the seat: " + fmt(seatedEye) + ", the seat " + seat);
                }
            }
        }
        watching = true;
        tickSeen(game, leg);
        if (leg.way() == Way.HANG) {
            if (ticks == aboard + 30) CosmosClientSmoke.capture("cabineyes-" + leg.name().replace(", ", "-").replace(' ', '-') + ".png");
            if (ticks < aboard + (leg == FIRST ? 160 : 80)) return false;
        } else {
            drive = leg.way() == Way.UP ? 60 : crossedAt == 0 ? -20 : -5;
            if (crossedAt == 0 && game.level != null && space == (leg.way() == Way.UP)) {
                crossedAt = ticks;
                line("---- across");
            }
            CosmosClientSmoke.require(crossedAt > 0 || ticks < 1200, "The cabin never crossed (" + leg.name() + ")");
            if (crossedAt == 0 || ticks < crossedAt + 100) return false;
        }
        watching = false;
        drive = 0;
        judge(leg);
        return true;
    }

    private static void judge(Leg leg) {
        if (leg == FIRST) return;
        String told = String.format(Locale.ROOT, "COSMOS_SMOKE: cabin eyes %s: the camera at most %.3f from the eye (%s)%s; from frame to frame at most %.3f (%s); the aim %.3f (%s); the server %.3f (%s); %d frames, %d without the craft, %d ticks not standing or sitting upright",
                leg.name(), worst, worstAt, leg.lean() == 0 ? "" : String.format(Locale.ROOT, ", %.3f once settled", worstLate), worstJump, worstJumpAt, worstAim, worstAimAt, worstServer, worstServerAt, frames, unseen, badPose);
        REPORT.add(told);
        System.out.println(told);
        String at = leg.name() + ": ";
        boolean leans = leg.lean() != 0;
        double off = leans ? leg.way() == Way.DOWN ? 0 : leg.way() == Way.HANG ? worst : worstLate : worst;
        if (frames < 60) PROBLEMS.add(at + "only " + frames + " frames seen");
        if (off > LIMIT) PROBLEMS.add(at + String.format(Locale.ROOT, "the camera %.2f from the player's eye in the cabin (%s)", off, worstAt));
        if (!leans && worstAim > LIMIT) PROBLEMS.add(at + String.format(Locale.ROOT, "the eye they aim by %.2f from it (%s)", worstAim, worstAimAt));
        if (!leans && worstServer > LIMIT) PROBLEMS.add(at + String.format(Locale.ROOT, "the eye the server has %.2f from it (%s)", worstServer, worstServerAt));
        if (worstJump > 0) PROBLEMS.add(at + String.format(Locale.ROOT, "the view jumped %.2f in the cabin from one frame to the next (%s)", worstJump, worstJumpAt));
        if (badPose > 0) PROBLEMS.add(at + badPose + " ticks not standing");
    }

    private static ClientSubLevel clientCraft(Minecraft game) {
        var container = craft == null || game.level == null ? null : SubLevelContainer.getContainer(game.level);
        return container != null && container.getSubLevel(craft) instanceof ClientSubLevel sub && !sub.isRemoved() ? sub : null;
    }
    private static Vec3 seatedEye(Minecraft game) {
        Vec3 eye = game.player.getEyePosition(), over = Vec3.atBottomCenterOf(seat).add(0, 1.7, 0);
        if (SableCompanion.INSTANCE.getContaining(game.level, eye) != null) return eye;
        var sub = clientCraft(game);
        Vec3 now = in(sub.logicalPose(), eye), last = in(sub.lastPose(), eye);
        return now.distanceTo(over) < last.distanceTo(over) ? now : last;
    }
    private static Vec3 eye(Minecraft game, Leg leg) {
        if (leg.lean() != 0 && !leg.seated() && SableCrew.heldSpot() != null) return SableCrew.heldSpot().add(0, 1.62, 0);
        return leg.seated() ? seatedEye : new Vec3(spot.x, spot.y + 1.62, spot.z);
    }
    private static Vec3 in(Pose3dc pose, Vec3 v) { return pose.transformPositionInverse(v); }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "%.2f %.2f %.2f", v.x, v.y, v.z); }
    private static String when() { return crossedAt == 0 ? "tick " + ticks : (ticks - crossedAt) + " ticks after the crossing"; }

    private static void frame(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !watching || step != 1 || index >= LEGS.size()) return;
        var game = Minecraft.getInstance();
        var sub = clientCraft(game);
        long now = System.nanoTime();
        if (sub == null || game.player == null) { unseen++; return; }
        Leg leg = LEGS.get(index);
        frames++;
        Vec3 at = in(sub.renderPose(event.getPartialTick().getGameTimeDeltaPartialTick(true)), event.getCamera().getPosition());
        Vec3 off = at.subtract(eye(game, leg));
        if (off.length() > worst) { worst = off.length(); worstAt = when() + ", " + fmt(off); }
        if (crossedAt > 0 && ticks > crossedAt + 40) worstLate = Math.max(worstLate, off.length());
        if (lastEye != null) {
            double jump = at.distanceTo(lastEye), allowed = 0.05 + 6 * Math.min(1, (now - lastFrame) / 1.0E9);
            if (jump > allowed && jump > worstJump) { worstJump = jump; worstJumpAt = when() + ", " + fmt(at.subtract(lastEye)); }
        }
        if (off.length() > LIMIT) line("F " + when() + ": the camera off by " + fmt(off));
        lastEye = at;
        lastFrame = now;
    }

    private static void tickSeen(Minecraft game, Leg leg) {
        var sub = clientCraft(game);
        var player = game.player;
        if (player == null || sub == null) { line("C " + when() + ": the craft not in the game"); return; }
        Pose pose = player.getPose();
        if (pose != Pose.STANDING && pose != Pose.SITTING) badPose++;
        Vec3 eye = player.isPassenger() ? seatedEye(game) : in(sub.logicalPose(), player.getEyePosition());
        Vec3 off = eye.subtract(eye(game, leg));
        boolean starting = leg.seated() && leg.way() == Way.UP && ticks < 10;
        if (!starting && leg.seated() == player.isPassenger() && off.length() > worstAim) { worstAim = off.length(); worstAimAt = when() + ", " + fmt(off); }
        line(String.format(Locale.ROOT, "C %s in %s: the eye off by %s, %s, %s, the deck %s at %s, Y %.1f, up %s", when(), game.level.dimension().location().getPath(), fmt(off), pose,
                player.isPassenger() ? "seated" : "standing", SableCrew.why, SableCrew.heldSpot() == null ? "-" : fmt(SableCrew.heldSpot()), player.getY(), fmt(sub.logicalPose().transformNormal(new Vec3(0, 1, 0)))));
    }

    private static synchronized void line(String text) {
        if (trace != null) trace.println(String.format(Locale.ROOT, "%8.1f ", (System.nanoTime() - began) / 1e6) + text);
    }

    private static ServerSubLevel serverCraft(MinecraftServer server) {
        if (craft != null) for (var level : server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null && crafts.getSubLevel(craft) instanceof ServerSubLevel sub && !sub.isRemoved()) return sub;
        }
        return null;
    }
    private static void drive(ServerTickEvent.Pre event) {
        if (Double.isNaN(drive)) return;
        double up = driven += Math.clamp(drive - driven, -3, 3);
        var sub = serverCraft(event.getServer());
        if (sub == null) return;
        if (sub.getLevel().dimension().equals(CelestialBodies.SPACE)) { HomecomingSmoke.push(sub.getLevel(), craft, 0, -up); return; }
        var handle = RigidBodyHandle.of(sub);
        if (handle == null || !handle.isValid()) return;
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(-v.x, up - v.y, -v.z), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void serverTicked(ServerTickEvent.Post event) {
        var turned = serverCraft(event.getServer());
        if (turned != null && (step == 2 || step == 1 && index < LEGS.size() && LEGS.get(index).lean() != 0)) {
            var q = turned.logicalPose().orientation();
            var handle = RigidBodyHandle.of(turned);
            Vector3d spin = handle.getAngularVelocity(new Vector3d()), v = handle.getLinearVelocity(new Vector3d());
            line(String.format(Locale.ROOT, "S turn %.3f %.3f %.3f %.3f, spin %.3f %.3f %.3f, speed %.2f %.2f %.2f", q.x(), q.y(), q.z(), q.w(), spin.x, spin.y, spin.z, v.x, v.y, v.z));
        }
        if (!watching || step != 1 || index >= LEGS.size() || event.getServer().getPlayerList().getPlayers().isEmpty()) return;
        Leg leg = LEGS.get(index);
        var player = event.getServer().getPlayerList().getPlayers().getFirst();
        var sub = serverCraft(event.getServer());
        if (sub == null || leg.seated() || player.isPassenger() || player.level() != sub.getLevel() || serverTicks++ < 5 || crossedAt > 0 && ticks < crossedAt + 20) return;
        Vec3 wanted = eye(Minecraft.getInstance(), leg);
        Vec3 now = in(sub.logicalPose(), player.getEyePosition()).subtract(wanted), last = in(sub.lastPose(), player.getEyePosition()).subtract(wanted);
        Vec3 off = now.length() < last.length() ? now : last;
        if (off.length() > worstServer) { worstServer = off.length(); worstServerAt = when() + ", " + fmt(off); }
    }

    private static void build(ServerPlayer player) {
        origin = BlockPos.containing(player.position()).offset(-2, -1, -2);
        var level = player.serverLevel();
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            level.setBlockAndUpdate(origin.offset(x, 0, z), Blocks.IRON_BLOCK.defaultBlockState());
            for (int y = 1; y <= 3; y++) if (x == 0 || z == 0 || x == 4 || z == 4) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(x, 4, z), Blocks.IRON_BLOCK.defaultBlockState());
        }
        level.setBlockAndUpdate(origin.offset(3, 1, 3), BuiltInRegistries.BLOCK.get(SEAT).defaultBlockState());
        HomecomingSmoke.assemble(player, origin, origin.offset(4, 4, 4));
    }
    private static void find(ServerPlayer player) {
        var sub = HomecomingSmoke.near(player.serverLevel(), Vec3.atLowerCornerOf(origin).add(2.5, 2.5, 2.5));
        if (sub == null) { failure = "the cabin must have become a craft"; return; }
        var blocks = sub.getPlot().getBoundingBox();
        seat = new BlockPos(blocks.minX() + 3, blocks.minY() + 1, blocks.minZ() + 3);
        spot = new Vector3d(blocks.minX() + 2.5, blocks.minY() + 1.0, blocks.minZ() + 2.5);
        craft = sub.getUniqueId();
    }
    private static void put(ServerPlayer player, Leg leg) {
        var level = player.serverLevel();
        var sub = serverCraft(player.server);
        if (sub == null || sub.getLevel() != level) { failure = "the cabin must be over Earth"; return; }
        var spawn = player.server.overworld().getSharedSpawnPos();
        boolean seated = player.isPassenger();
        if (seated && !leg.seated()) { player.stopRiding(); seated = false; }
        CraftTracking.leaving(player, level, true);
        if (!seated) ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        var moved = HomecomingSmoke.put(sub, new Vec3(spawn.getX(), 0, spawn.getZ()), new Vec3(0, 120, 0), level.getGameTime());
        Vector3d up = moved.orientation().transform(new Vector3d(0, 1, 0));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cabin eyes: %s: the cabin's up %.2f %.2f %.2f in space, %.0f degrees over", leg.name(), up.x, up.y, up.z, Math.toDegrees(Math.acos(Math.clamp(up.y, -1, 1)))));
        drive = 0;
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        if (!seated) {
            Vector3d at = moved.transformPosition(new Vector3d(spot).add(0, 0.05, 0));
            player.connection.teleport(at.x, at.y, at.z, 0, 0);
            player.setDeltaMovement(Vec3.ZERO);
        }
        CraftTracking.send(player, sub);
    }
    private static void lean(ServerPlayer player, Leg leg) {
        var sub = serverCraft(player.server);
        if (sub == null) return;
        var pose = sub.logicalPose();
        RigidBodyHandle.of(sub).teleport(new Vector3d(pose.position()), new Quaterniond(pose.orientation()).rotateX(Math.toRadians(leg.lean())));
    }
    private static void board(ServerPlayer player) {
        var sub = serverCraft(player.server);
        if (sub == null || sub.getLevel() != player.serverLevel()) { failure = "the cabin must be over Earth"; return; }
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }
    private static void sitDown(ServerPlayer player) {
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class).invoke(null, player.serverLevel(), seat, player);
        } catch (ReflectiveOperationException e) { failure = "could not sit the player in the seat: " + e; }
    }

    private static final int TILT_STEP = 5, TILT_FOR = 40;
    private static volatile double tilted;
    private static boolean tilt(Minecraft game) {
        drive = !SHAKEN ? 0 : ticks / 40 % 2 == 0 ? -40 : 40;
        if (ticks < 60) return false;
        var sub = clientCraft(game);
        CosmosClientSmoke.require(sub != null, "The cabin must be over Earth");
        Vec3 feet = in(sub.logicalPose(), game.player.position()), off = feet.subtract(spot.x, spot.y, spot.z);
        Vec3 middle = in(sub.logicalPose(), game.player.position().add(0, 0.9, 0)).subtract(spot.x, spot.y, spot.z);
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(game.player);
        line(String.format(Locale.ROOT, "T %.0f degrees: feet %s, middle %s from the floor's middle, Sable on %s, %s", tilted, fmt(off), fmt(middle), on == null ? "nothing" : "it", game.player.onGround() ? "on ground" : "in the air"));
        boolean out = Math.abs(middle.x) > 2.5 || Math.abs(middle.z) > 2.5 || middle.y < -1.5 || middle.y > 4;
        if ((ticks - 60) % TILT_FOR == TILT_FOR - 1 || out) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cabin eyes: leaning %.0f degrees over Earth: the player %s, feet %s, middle %s, Sable has them on %s",
                tilted, out ? "OUT of the cabin" : "inside", fmt(off), fmt(middle), on == null ? "nothing" : "it"));
        if (out || tilted >= 180) return true;
        if ((ticks - 60) % TILT_FOR == 0 && ticks > 60) {
            tilted += TILT_STEP;
            CosmosClientSmoke.server(player -> {
                var there = serverCraft(player.server);
                if (there == null) return;
                var handle = RigidBodyHandle.of(there);
                var p = there.logicalPose();
                handle.teleport(new Vector3d(p.position()), new Quaterniond(p.orientation()).rotateX(Math.toRadians(TILT_STEP)));
            });
        }
        return false;
    }

    private CabinEyesSmoke() {}
}
