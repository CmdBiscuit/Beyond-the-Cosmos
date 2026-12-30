package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableGravity;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.gravity.GravityContent;
import com.beyondthecosmos.gravity.GravityGeneratorBlock;
import com.beyondthecosmos.gravity.GravityGeneratorBlockEntity;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.suit.SuitContent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Standing on every side of a ship. */
final class WallsSmoke {
    private static final Direction[] ALL = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN};
    private static final String ONLY = System.getProperty("beyondthecosmos.smoke.walls", "");
    private static final Direction[] SIDES = ONLY.isEmpty() ? ALL : Arrays.stream(ALL).filter(up -> List.of(ONLY.split(",")).contains(up.getName())).toArray(Direction[]::new);
    private static final boolean LOW = Boolean.getBoolean("beyondthecosmos.smoke.walls.low");
    private static final int R = 4;
    private static final String[] KEYS = {"W", "S", "A", "D"};
    private static int step, ticks, arrivedAt, side, marked;
    private static boolean askew;
    static volatile UUID craft;
    static volatile String serverFailure;
    static final Map<Direction, BlockPos> GENERATORS = new ConcurrentHashMap<>();
    private static final List<String> FAILURES = new ArrayList<>();
    private static Vec3 from, wantWay, lookWas;
    private static double highest, leapt;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var player = game.player;
        if (serverFailure != null) { FAILURES.add(serverFailure); serverFailure = null; go(9); }
        Direction up = SIDES[Math.min(side, SIDES.length - 1)];
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(WallsSmoke::goOut);
                if (arrivedAt == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) arrivedAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (arrivedAt == 0) return false;
                if (ticks == arrivedAt + 40) CosmosClientSmoke.server(WallsSmoke::build);
                if (ticks == arrivedAt + 50) CosmosClientSmoke.server(WallsSmoke::find);
                if (ticks > arrivedAt + 60 && craftHere(game) != null) go(1);
                CosmosClientSmoke.require(ticks < arrivedAt + 300, "The cabin never became a craft");
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> switchTo(p, up));
                if (ticks == 4) SableGravity.forget();
                if (!LOW) {
                    player.getAbilities().flying = ticks < 20;
                    if (ticks < 20) {
                        player.setPos(CabinEyes.place(player, craftHere(game).logicalPose(), middle().subtract(0, 0.9, 0)));
                        player.setDeltaMovement(Vec3.ZERO);
                        return false;
                    }
                }
                if (marked == 0 && SableGravity.grounded() && SableCrew.heldFace() == up) marked = ticks;
                if (marked > 0 && ticks == marked + 30) {
                    SuitFlight.turn(player, -SuitFlight.deckYaw(), -SuitFlight.deckPitch());
                }
                if (marked > 0 && ticks == marked + 34) { stands(game, up, "pulled onto it"); go(2); }
                if (marked == 0 && ticks > 160) { fail(up, "its generator never stood them on it: on face " + SableCrew.heldFace() + ", " + SableCrew.why); nextSide(); }
            }
            case 2, 5 -> {
                int key = (ticks - 1) / 16, at = (ticks - 1) % 16;
                if (key < KEYS.length) {
                    var pressed = new KeyMapping[] {game.options.keyUp, game.options.keyDown, game.options.keyLeft, game.options.keyRight}[key];
                    if (at == 0) {
                        from = SableCrew.heldSpot();
                        Vector3d way = SuitFlight.shown().transform(new Vector3d(key == 2 ? -1 : key == 3 ? 1 : 0, 0, key == 0 ? -1 : key == 1 ? 1 : 0));
                        wantWay = inCraft(game, way);
                    }
                    pressed.setDown(at < 8);
                    if (at == 15) {
                        Vec3 to = SableCrew.heldSpot(), went = from == null || to == null ? Vec3.ZERO : to.subtract(from);
                        double off = went.length() < 0.01 || wantWay == null ? 180 : degrees(went, wantWay);
                        String said = String.format(Locale.ROOT, "%s in the %s: went %s, the view's way %s, %.2f degrees off", KEYS[key], step == 2 ? "pull" : "boots", fmt(went), wantWay == null ? "none" : fmt(wantWay), off);
                        say(up, said);
                        if (went.length() < (LOW ? 0.5 : 0.7) || off > 1) fail(up, said);
                    }
                } else if (step == 2) go(3);
                else go(6);
            }
            case 3 -> {
                if (ticks == 1) { from = SableCrew.heldSpot(); highest = 0; }
                game.options.keyJump.setDown(ticks >= 2 && ticks < 4);
                Vec3 now = SableCrew.heldSpot();
                if (from != null && now != null) highest = Math.max(highest, now.subtract(from).dot(normal(up)));
                if (ticks == 35) {
                    say(up, String.format(Locale.ROOT, "a jump: %.3f blocks off it, standing again %s", highest, SableGravity.grounded()));
                    if (highest < 1.1 || highest > 1.35 || !SableGravity.grounded() || SableCrew.heldFace() != up) fail(up, "a jump " + highest + " blocks off it, standing again " + SableGravity.grounded());
                    if (up.getAxis() == Direction.Axis.Z) CosmosClientSmoke.capture("walls-" + up.getName() + (askew ? "-askew" : "") + ".png");
                }
                if (ticks == 37) game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (ticks == 42 && up.getAxis() == Direction.Axis.Z) CosmosClientSmoke.capture("walls-" + up.getName() + (askew ? "-askew" : "") + "-from-behind.png");
                if (ticks == 44) game.options.setCameraType(CameraType.FIRST_PERSON);
                if (ticks == 50) go(4);
            }
            case 4 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> switchTo(p, null));
                if (ticks == 4) SableGravity.forget();
                if (ticks == 30) {
                    if (SableGravity.pulled() || SableCrew.heldFace() != up) {
                        fail(up, "with its generator off the boots must hold them on it: pulled " + SableGravity.pulled() + ", on face " + SableCrew.heldFace() + ", " + SableCrew.why);
                        nextSide();
                        return false;
                    }
                    stands(game, up, "held by the boots");
                    go(5);
                }
            }
            case 6 -> {
                game.options.keyJump.setDown(ticks >= 2 && ticks < 4);
                game.options.keyShift.setDown(ticks >= 10 && ticks < 26);
                Vec3 look = inCraft(game, SuitFlight.shown().transform(new Vector3d(0, 0, -1)));
                if (ticks > 1 && lookWas != null && look != null) leapt = Math.max(leapt, degrees(look, lookWas));
                if (ticks == 1) leapt = 0;
                lookWas = look;
                if (ticks % 10 == 9 && marked == 0) {
                    var on = craftHere(game);
                    Vec3 eye = on == null ? null : on.logicalPose().transformPositionInverse(player.getEyePosition());
                    say(up, "off it " + ticks + " ticks: the eye " + (eye == null ? "nowhere" : fmt(eye.subtract(middle()))) + " from the middle of the room (its walls 3.5 off), " + SableCrew.why);
                }
                if (ticks == 9 && SableCrew.onDeck()) fail(up, "a jump must let go of it: " + SableCrew.why);
                if (ticks > 26 && marked == 0 && SableCrew.heldFace() == up) marked = ticks;
                if (marked > 0 && ticks == marked + 25) {
                    say(up, String.format(Locale.ROOT, "taken again by the boots %d ticks after the jump; the look turned at most %.2f degrees in a tick", marked, leapt));
                    if (leapt > 2) fail(up, String.format(Locale.ROOT, "the look leapt %.1f degrees as they left it and came back", leapt));
                    stands(game, up, "taken again by the boots");
                    nextSide();
                } else if (marked == 0 && ticks > 200) { fail(up, "the boots never took them again: on face " + SableCrew.heldFace() + ", " + SableCrew.why); nextSide(); }
            }
            case 7 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> spin(p, 36));
                if (ticks == 51) CosmosClientSmoke.server(p -> spin(p, 0));
                if (ticks == 70) {
                    var on = craftHere(game);
                    Vec3 top = on == null ? Vec3.ZERO : on.logicalPose().transformNormal(new Vec3(0, 1, 0));
                    System.out.println("COSMOS_SMOKE: walls: the craft turned askew, its up now " + fmt(top));
                    if (top.y > 0.9) FAILURES.add("the craft must be turned for the second round: its up " + fmt(top));
                    askew = true;
                    side = 0;
                    go(1);
                }
            }
            case 9 -> {
                for (var key : new KeyMapping[] {game.options.keyUp, game.options.keyDown, game.options.keyLeft, game.options.keyRight, game.options.keyJump, game.options.keyShift}) key.setDown(false);
                if (ticks == 1) CosmosClientSmoke.server(WallsSmoke::cleanUp);
                if (ticks > 10) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    CosmosClientSmoke.require(FAILURES.isEmpty(), FAILURES.size() + " wrong on a ship's sides: " + String.join("; ", FAILURES));
                    return true;
                }
            }
        }
        return false;
    }

    private static void go(int to) { step = to; ticks = 0; marked = 0; lookWas = null; }
    private static void nextSide() {
        var options = Minecraft.getInstance().options;
        options.keyJump.setDown(false);
        options.keyShift.setDown(false);
        side++;
        go(side < SIDES.length ? 1 : askew || !ONLY.isEmpty() ? 9 : 7);
    }
    private static String at(Direction up) { return (askew ? "askew, " : "") + "the side whose up is " + up.getName() + ": "; }
    private static void say(Direction up, String what) { System.out.println("COSMOS_SMOKE: walls: " + at(up) + what); }
    private static void fail(Direction up, String what) { FAILURES.add(at(up) + what); }

    private static void stands(Minecraft game, Direction up, String how) {
        var on = craftHere(game);
        Vec3 spot = SableCrew.heldSpot();
        if (on == null || spot == null) { fail(up, how + ": held by nothing"); return; }
        var camera = game.gameRenderer.getMainCamera();
        Vec3 out = on.logicalPose().transformNormal(normal(up));
        double body = degrees(vec(SuitFlight.body().transform(new Vector3d(0, 1, 0))), out);
        double view = degrees(new Vec3(camera.getUpVector()), out);
        Vec3 eye = on.logicalPose().transformPosition(spot.add(normal(up).scale(game.player.getEyeHeight())));
        double off = eye.distanceTo(camera.getPosition());
        Vec3 wall = Vec3.atCenterOf(GENERATORS.get(up)).add(normal(up).scale(0.5));
        double over = spot.subtract(wall).dot(normal(up));
        String said = String.format(Locale.ROOT, "%s: on face %s, feet %.3f over it, the body %.2f degrees off upright, the view %.2f, the camera %.3f from the eye, %s", how, SableCrew.heldFace(), over, body, view, off, SuitFlight.mode());
        say(up, said);
        if (SableCrew.heldFace() != up || Math.abs(over) > 0.04 || body > 0.5 || view > 0.5 || off > 0.05 || SuitFlight.mode() != SuitFlight.Mode.DECK) fail(up, said);
    }
    @Nullable static Vec3 inCraft(Minecraft game, Vector3d way) {
        var on = craftHere(game);
        return on == null ? null : on.logicalPose().transformNormalInverse(vec(way));
    }
    @Nullable static ClientSubLevel craftHere(Minecraft game) {
        var crafts = SubLevelContainer.getContainer(game.level);
        return crafts != null && craft != null && crafts.getSubLevel(craft) instanceof ClientSubLevel on && !on.isRemoved() ? on : null;
    }

    static void goOut(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
        }
        double x = 1_500_000.5 + (System.nanoTime() % 60_000L + 60_000L) % 60_000L, z = -60_000.5;
        long time = player.level().getGameTime();
        for (int tries = 0; tries < 40 && nearAWorld(new Vec3(x, 101, z), time); tries++) x += 100_000;
        player.teleportTo(player.server.getLevel(CelestialBodies.SPACE), x, 101, z, Set.of(), 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }
    private static boolean nearAWorld(Vec3 at, long time) {
        for (var body : CelestialBodies.ALL) if (body.center(time).distanceTo(at) < 2 * body.halfSize() + 5_000) return true;
        return CelestialBodies.sunPosition(time).distanceTo(at) < 30_000;
    }
    static void build(ServerPlayer player) {
        var level = player.serverLevel();
        CosmosClientSmoke.require(level.dimension().equals(CelestialBodies.SPACE), "The cabin must be built in space, not in " + level.dimension().location());
        BlockPos base = BlockPos.containing(player.position());
        for (int x = -R; x <= R; x++) for (int y = -R; y <= R; y++) for (int z = -R; z <= R; z++) {
            int walls = (Math.abs(x) == R ? 1 : 0) + (Math.abs(y) == R ? 1 : 0) + (Math.abs(z) == R ? 1 : 0);
            boolean lamp = walls == 1 && Math.abs(x) + Math.abs(y) + Math.abs(z) == R + 4 && (Math.abs(x) == 2 || Math.abs(y) == 2);
            level.setBlockAndUpdate(base.offset(x, y, z), (walls == 0 ? Blocks.AIR : lamp ? Blocks.SEA_LANTERN : y == -R ? Blocks.IRON_BLOCK : Blocks.GLASS).defaultBlockState());
        }
        for (Direction up : ALL) {
            BlockPos at = base.relative(up, -R), behind = base.relative(up, -R - 1);
            level.setBlockAndUpdate(at, GravityContent.GRAVITY_GENERATOR.get().defaultBlockState().setValue(GravityGeneratorBlock.FACING, up));
            ((GravityGeneratorBlockEntity) level.getBlockEntity(at)).toggle();
            level.setBlockAndUpdate(behind, PowerContent.BATTERY.get().defaultBlockState());
            ((BatteryBlockEntity) level.getBlockEntity(behind)).set(400_000);
        }
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        int r = R + 1;
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                base.getX() - r, base.getY() - r, base.getZ() - r, base.getX() + r, base.getY() + r, base.getZ() + r));
    }
    static void find(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || crafts.getAllSubLevels().size() != 1) { serverFailure = "The cabin must have become one craft"; return; }
        var sub = (ServerSubLevel) crafts.getAllSubLevels().getFirst();
        CraftGravity.exempt(sub, true);
        var blocks = sub.getPlot().getBoundingBox();
        for (BlockPos at : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ())) {
            BlockState state = sub.getLevel().getBlockState(at);
            if (state.getBlock() instanceof GravityGeneratorBlock) GENERATORS.put(state.getValue(GravityGeneratorBlock.FACING), at.immutable());
        }
        if (GENERATORS.size() != ALL.length) { serverFailure = "Every side must have its generator: " + GENERATORS; return; }
        craft = sub.getUniqueId();
        spin(player, 0);
        player.setGameMode(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.MAGNETIC_BOOTS.get()));
    }
    @Nullable static ServerSubLevel craft(MinecraftServer server) {
        var crafts = SubLevelContainer.getContainer(server.getLevel(CelestialBodies.SPACE));
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }
    static void switchTo(ServerPlayer player, @Nullable Direction up) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to switch its generators"; return; }
        player.setHealth(player.getMaxHealth());
        for (var at : GENERATORS.entrySet()) {
            if (!(sub.getLevel().getBlockEntity(at.getValue()) instanceof GravityGeneratorBlockEntity it)) { serverFailure = "Every generator must be on the craft still"; return; }
            if (it.switchedOn() != (at.getKey() == up)) it.toggle();
        }
    }
    static void spin(ServerPlayer player, double degrees) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to turn"; return; }
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d w = handle.getAngularVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate(), new Vector3d(1, 0.4, 0.7).normalize(Math.toRadians(degrees)).sub(w));
    }
    static void cleanUp(ServerPlayer player) {
        player.setGameMode(GameType.CREATIVE);
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
        var sub = craft(player.server);
        if (sub != null) SubLevelContainer.getContainer(sub.getLevel()).removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
    }

    private static Vec3 middle() { return Vec3.atCenterOf(GENERATORS.get(Direction.UP)).add(0, R, 0); }
    static Vec3 normal(Direction up) { return Vec3.atLowerCornerOf(up.getNormal()); }
    private static double degrees(Vec3 a, Vec3 b) { return Math.toDegrees(Math.acos(Math.clamp(a.normalize().dot(b.normalize()), -1, 1))); }
    private static Vec3 vec(Vector3d v) { return new Vec3(v.x, v.y, v.z); }
    static String fmt(Vec3 v) { return String.format(Locale.ROOT, "%.3f, %.3f, %.3f", v.x, v.y, v.z); }

    private WallsSmoke() {}
}