package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.client.space.sable.SableGravity;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.gravity.GravityContent;
import com.beyondthecosmos.gravity.GravityGeneratorBlock;
import com.beyondthecosmos.gravity.GravityGeneratorBlockEntity;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CabinEyes;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Floating low in a ship in the space suit, one stays in it. */
final class HullSmoke {
    private record Case(Direction from, boolean floor, boolean pull, boolean askew) {
        @Override public String toString() {
            return (askew ? "askew, " : "") + "off the side whose up is " + from.getName() + (floor ? ", down onto the floor" : pull ? ", the floor's generator on" : "") + ": ";
        }
    }
    private static final List<Case> ALL = List.of(
            new Case(Direction.NORTH, false, false, false), new Case(Direction.EAST, false, false, false),
            new Case(Direction.SOUTH, false, false, false), new Case(Direction.WEST, false, false, false),
            new Case(Direction.DOWN, false, false, false), new Case(Direction.SOUTH, true, false, false),
            new Case(Direction.NORTH, false, true, false), new Case(Direction.WEST, false, true, false),
            new Case(Direction.NORTH, false, false, true), new Case(Direction.DOWN, false, false, true),
            new Case(Direction.EAST, true, false, true), new Case(Direction.SOUTH, false, true, true));
    private static final String ONLY = System.getProperty("beyondthecosmos.smoke.hull", "");
    private static final List<Case> CASES = ONLY.isEmpty() ? ALL : Arrays.stream(ONLY.split(",")).map(which -> ALL.get(Integer.parseInt(which.trim()))).toList();
    private static final int R = 4;
    private static final double HEAD = 0.15;
    private static final double THERE = 1.75;
    private static int step, ticks, arrivedAt, at, marked, push, pushTicks, leave, heldFor, sneaked;
    private static double nearest;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var player = game.player;
        if (WallsSmoke.serverFailure != null) { FAILURES.add(WallsSmoke.serverFailure); WallsSmoke.serverFailure = null; go(9); }
        Case now = CASES.get(Math.min(at, CASES.size() - 1));
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(WallsSmoke::goOut);
                if (arrivedAt == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) arrivedAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (arrivedAt == 0) return false;
                if (ticks == arrivedAt + 40) CosmosClientSmoke.server(HullSmoke::build);
                if (ticks == arrivedAt + 50) CosmosClientSmoke.server(WallsSmoke::find);
                if (ticks > arrivedAt + 60 && WallsSmoke.craftHere(game) != null) go(1);
                CosmosClientSmoke.require(ticks < arrivedAt + 300, "The cabin never became a craft");
            }
            case 1 -> {
                keys(game, null);
                if (ticks == 1) CosmosClientSmoke.server(p -> { drive(p, 0); WallsSmoke.switchTo(p, now.from); });
                if (ticks == 4) SableGravity.forget();
                player.getAbilities().flying = ticks < 20;
                if (ticks < 20) {
                    player.setPos(CabinEyes.place(player, WallsSmoke.craftHere(game).logicalPose(), corner().add(3.5, 0.1, 3.5)));
                    player.setDeltaMovement(Vec3.ZERO);
                    return false;
                }
                if (marked == 0 && SableGravity.grounded() && SableCrew.heldFace() == now.from) marked = ticks;
                if (marked > 0 && ticks == marked + 20) go(2);
                if (marked == 0 && ticks > 160) { fail(now + "its generator never stood them on it: on face " + SableCrew.heldFace() + ", " + SableCrew.why); next(); }
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> { drive(p, now.askew ? 0 : 40); WallsSmoke.switchTo(p, null); });
                if (ticks == 4) SableGravity.forget();
                if (ticks == 5) SuitFlight.turn(player, -SuitFlight.deckYaw(), -SuitFlight.deckPitch());
                if (ticks == 25) {
                    double low = eye(game) == null ? 9 : eye(game).y;
                    if (SableGravity.pulled() || SableCrew.heldFace() != now.from || low >= 1.5) {
                        fail(now + "the boots must hold them, low: pulled " + SableGravity.pulled() + ", on face " + SableCrew.heldFace() + ", the eye " + low + " over the floor");
                        next();
                        return false;
                    }
                    say(now + String.format(Locale.ROOT, "held by the boots, the eye %.2f over the floor", low));
                    nearest = 9;
                    go(3);
                }
            }
            case 3 -> {
                game.options.keyJump.setDown(ticks >= 2 && ticks < 4);
                if (!inside(game, now)) return false;
                if (ticks == 9 && SableCrew.onDeck()) fail(now + "a jump must let go of it: " + SableCrew.why);
                if (now.pull && ticks == 12) { go(5); return false; }
                if (ticks >= (now.floor ? 10 : 60)) {
                    say(now + "after " + ticks + " ticks afloat the eye " + WallsSmoke.fmt(eye(game)) + " from the room's corner, " + SableCrew.why);
                    push = 0; pushTicks = 0; leave = 0;
                    go(4);
                }
            }
            case 4 -> {
                if (!inside(game, now)) return false;
                Direction toward = Direction.values()[push];
                pushTicks++;
                boolean held = SableCrew.onDeck();
                heldFor = held ? heldFor + 1 : 0;
                if (heldFor == 25 && SableCrew.heldFace() == toward && off(eye(game), toward) > THERE) leave = 4;
                if (leave > 0) {
                    keys(game, null);
                    game.options.keyJump.setDown(leave > 2);
                    leave--;
                } else keys(game, held && (heldFor < 20 || off(eye(game), toward) <= THERE) ? null : toward);
                if (pushTicks >= 40 && off(eye(game), toward) <= THERE) {
                    say(now + "pushed toward the " + toward.getName() + " side: there after " + pushTicks + " ticks, the eye " + WallsSmoke.fmt(eye(game)) + ", " + SableCrew.why);
                    nextPush(game, now);
                } else if (pushTicks > 300) {
                    fail(now + "stuck: pushed toward the " + toward.getName() + " side for 300 ticks, the eye still " + WallsSmoke.fmt(eye(game)) + ", " + SableCrew.why);
                    nextPush(game, now);
                }
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> WallsSmoke.switchTo(p, Direction.UP));
                if (ticks == 4) SableGravity.forget();
                if (!inside(game, now)) return false;
                if (ticks == 60) {
                    double over = eye(game).y - player.getEyeHeight();
                    String said = String.format(Locale.ROOT, "in the floor's pull: on face %s, standing %s, feet %.3f over the floor", SableCrew.heldFace(), SableGravity.grounded(), over);
                    say(now + said);
                    if (SableCrew.heldFace() != Direction.UP || !SableGravity.grounded() || Math.abs(over) > 0.04) fail(now + said);
                    finish(now);
                }
            }
            case 7 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> WallsSmoke.spin(p, 36));
                if (ticks == 51) CosmosClientSmoke.server(p -> WallsSmoke.spin(p, 0));
                if (ticks == 70) go(1);
            }
            case 9 -> {
                keys(game, null);
                if (ticks == 1) CosmosClientSmoke.server(WallsSmoke::cleanUp);
                if (ticks > 10) {
                    CosmosClientSmoke.require(FAILURES.isEmpty(), FAILURES.size() + " wrong floating low in a ship: " + String.join("; ", FAILURES));
                    return true;
                }
            }
        }
        return false;
    }

    private static void go(int to) { step = to; ticks = 0; marked = 0; }
    private static void next() {
        keys(Minecraft.getInstance(), null);
        at++;
        go(at >= CASES.size() ? 9 : CASES.get(at).askew && !CASES.get(at - 1).askew ? 7 : 1);
    }
    private static void finish(Case now) {
        say(now + String.format(Locale.ROOT, "stayed in the cabin, the eye never nearer than %.3f to its blocks", nearest));
        next();
    }
    private static void nextPush(Minecraft game, Case now) {
        keys(game, null);
        pushTicks = 0;
        leave = 0;
        if (++push >= Direction.values().length) finish(now);
    }
    private static boolean inside(Minecraft game, Case now) {
        Vec3 eye = eye(game);
        double off = -9;
        if (eye != null) {
            off = 9;
            for (Direction side : Direction.values()) off = Math.min(off, off(eye, side));
        }
        if (!ONLY.isEmpty()) say(String.format(Locale.ROOT, "tick %d.%d.%d: the eye %s, on %s, stopped as %s, past %s, turned %s, leave %d, %s", step, step == 4 ? push : 0, step == 4 ? pushTicks : ticks, eye == null ? null : WallsSmoke.fmt(eye),
                SableCrew.heldFace(), SableEva.stoppedAs, SableEva.past() == null ? null : WallsSmoke.fmt(SableEva.past()),
                WallsSmoke.inCraft(game, SuitFlight.shown().transform(new Vector3d(0, 1, 0))), leave, SableCrew.why + ", taken up " + SableEva.takenUp));
        nearest = Math.min(nearest, off);
        sneaked = game.options.keyShift.isDown() ? 5 : Math.max(0, sneaked - 1);
        boolean crouches = game.player.getPose() == Pose.CROUCHING && sneaked > 0 && SableCrew.heldFace() != null;
        if (eye != null && !crouches && game.player.getPose() != Pose.STANDING) {
            fail(now + "put down " + game.player.getPose() + ", the eye " + WallsSmoke.fmt(eye) + " from the room's corner");
            next();
            return false;
        }
        if (off >= HEAD) return true;
        fail(now + (eye == null ? "the craft gone" : (off < 0 ? "OUT of the room" : "the head in the cabin's blocks") + ", the eye " + WallsSmoke.fmt(eye) + " from its corner (7 by 2 by 7)")
                + (step == 4 ? ", pushed toward the " + Direction.values()[push].getName() + " side" : step == 5 ? ", the floor's generator on" : ", afloat") + " " + ticks + " ticks, " + SableCrew.why);
        next();
        return false;
    }
    private static double off(Vec3 eye, Direction side) {
        return switch (side) {
            case DOWN -> eye.y;
            case UP -> 2 - eye.y;
            case NORTH -> eye.z;
            case SOUTH -> 7 - eye.z;
            case WEST -> eye.x;
            case EAST -> 7 - eye.x;
        };
    }
    @Nullable private static Vec3 eye(Minecraft game) {
        var on = WallsSmoke.craftHere(game);
        return on == null ? null : on.logicalPose().transformPositionInverse(game.player.getEyePosition()).subtract(corner());
    }
    private static Vec3 corner() { return Vec3.atLowerCornerOf(WallsSmoke.GENERATORS.get(Direction.UP)).add(1 - R, 1, 1 - R); }
    private static void keys(Minecraft game, @Nullable Direction toward) {
        var o = game.options;
        KeyMapping[] keys = {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift};
        Vector3d[] ways = {new Vector3d(0, 0, -1), new Vector3d(0, 0, 1), new Vector3d(-1, 0, 0), new Vector3d(1, 0, 0), new Vector3d(0, 1, 0), new Vector3d(0, -1, 0)};
        Direction on = SableCrew.heldFace();
        Vec3 out = on == null ? null : WallsSmoke.normal(on);
        Vec3 ahead = on == null ? null : LookDownSmoke.ahead(WallsSmoke.inCraft(game, SuitFlight.shown().transform(new Vector3d(0, 0, -1))), WallsSmoke.inCraft(game, SuitFlight.shown().transform(new Vector3d(0, 1, 0))), out);
        Vec3 left = ahead == null ? null : out.cross(ahead);
        int best = -1;
        double most = 0;
        for (int i = 0; toward != null && i < (ahead == null ? keys.length : 4); i++) {
            Vec3 way = ahead == null ? WallsSmoke.inCraft(game, SuitFlight.shown().transform(ways[i])) : (i < 2 ? ahead : left).scale(i == 1 || i == 3 ? -1 : 1);
            double along = way == null ? 0 : way.dot(WallsSmoke.normal(toward));
            if (along > most) { most = along; best = i; }
        }
        for (int i = 0; i < keys.length; i++) keys[i].setDown(i == best);
    }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: hull: " + what); }
    private static void fail(String what) { FAILURES.add(what); say("WRONG: " + what); }

    private static void drive(ServerPlayer player, double speed) {
        WallsSmoke.spin(player, 0);
        if (WallsSmoke.craft(player.server) instanceof ServerSubLevel sub)
            RigidBodyHandle.of(sub).addLinearAndAngularVelocity(new Vector3d(0, 0, speed), new Vector3d());
    }
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        CosmosClientSmoke.require(level.dimension().equals(CelestialBodies.SPACE), "The cabin must be built in space, not in " + level.dimension().location());
        BlockPos base = BlockPos.containing(player.position());
        for (int x = -R; x <= R; x++) for (int y = -1; y <= 2; y++) for (int z = -R; z <= R; z++) {
            boolean wall = Math.abs(x) == R || y == -1 || y == 2 || Math.abs(z) == R;
            boolean lamp = y == 2 && Math.abs(x) == 2 && Math.abs(z) == 2;
            level.setBlockAndUpdate(base.offset(x, y, z), (!wall ? Blocks.AIR : lamp ? Blocks.SEA_LANTERN : y == -1 ? Blocks.IRON_BLOCK : Blocks.GLASS).defaultBlockState());
        }
        for (Direction up : Direction.values()) {
            BlockPos at = up == Direction.UP ? base.below() : up == Direction.DOWN ? base.above(2) : base.relative(up, -R), behind = at.relative(up, -1);
            level.setBlockAndUpdate(at, GravityContent.GRAVITY_GENERATOR.get().defaultBlockState().setValue(GravityGeneratorBlock.FACING, up));
            ((GravityGeneratorBlockEntity) level.getBlockEntity(at)).toggle();
            level.setBlockAndUpdate(behind, PowerContent.BATTERY.get().defaultBlockState());
            ((BatteryBlockEntity) level.getBlockEntity(behind)).set(400_000);
        }
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        int r = R + 1;
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                base.getX() - r, base.getY() - 2, base.getZ() - r, base.getX() + r, base.getY() + 3, base.getZ() + r));
    }

    private HullSmoke() {}
}
