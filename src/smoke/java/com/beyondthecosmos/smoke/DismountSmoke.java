package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.StaleCraftTracking;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.LivingEntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Getting out of a seat on a craft going fast. */
final class DismountSmoke {
    private static final String MODE = System.getProperty("beyondthecosmos.smoke.only", "");
    private static final boolean CABIN = MODE.equals("dismount-cabin"), SUIT = MODE.equals("dismount-suit"), AIR = MODE.equals("dismount-air");
    private static final boolean TURN_FIRST = MODE.equals("dismount-turned");
    private static final double[] SPEEDS = AIR ? new double[] {300, -300} : CABIN || TURN_FIRST ? new double[] {500, 5000} : SUIT ? new double[] {500, 1700, 5000}
            : new double[] {100, 500, 1700, 5000};
    private static final int BEFORE = 60, WATCH = 100, PUSHED_WATCH = 80;
    private static final double MOST_OFF = 3, MOST_PUSHED_OFF = 64;
    private static int step, ticks, phase, arrivedAt, seatedFor, offAt;
    private static volatile UUID craft;
    private static volatile BlockPos seat;
    private static BlockPos deck;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static double furthest, lastOff;
    private static int missing, notAboard;
    private static boolean aboardAtEnd;
    private static String worst = "";
    private static volatile boolean watching, serverGone;
    private static volatile double serverFurthest, serverLast;
    private static volatile Vec3 serverOut;
    private static volatile Vector3d kept;
    private static final double TURN = 34;
    private static volatile boolean trackedBefore, taken, takenDone;
    private static volatile int trackedAfter, takenTicks, letGoBefore, letGoAfter;
    private static volatile double takenFurthest;
    private static volatile Vec3 takenTo;
    private static int lentBefore;
    private static final List<Long> FORCED = new ArrayList<>();

    private static ResourceKey<Level> where() { return AIR ? CelestialBodies.EARTH.surfaceDimension() : CelestialBodies.SPACE; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) {
            FAILURES.add(serverFailure);
            serverFailure = null;
            step = 3;
            ticks = 0;
        }
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(DismountSmoke::goOut);
                if (arrivedAt == 0 && ticks > 1 && CosmosClientSmoke.ready(where())) arrivedAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got to " + where().location());
                if (arrivedAt == 0) return false;
                if (ticks == arrivedAt + 40) CosmosClientSmoke.server(DismountSmoke::build);
                if (ticks == arrivedAt + 50) CosmosClientSmoke.server(DismountSmoke::sit);
                if (TURN_FIRST && ticks == arrivedAt + 52) CosmosClientSmoke.server(DismountSmoke::turn);
                if (TURN_FIRST && ticks == arrivedAt + 58) CosmosClientSmoke.server(player -> send(player, 0));
                if (ticks == arrivedAt + 70) CosmosClientSmoke.server(DismountSmoke::stillSeated);
                seatedFor = seated(game) ? seatedFor + 1 : 0;
                if (seatedFor > 20) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    step = 1;
                    ticks = 0;
                }
                if (ticks >= arrivedAt + 400) {
                    var crafts = SubLevelContainer.getContainer(game.level);
                    var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
                    CosmosClientSmoke.require(false, "The deck never became a craft with the player sat on it: craft " + craft + "; in their game in "
                            + game.level.dimension().location() + " at " + game.player.position() + ", seated " + game.player.isPassenger() + " on "
                            + game.player.getVehicle() + ", its craft " + (on == null ? "none" : on.getUniqueId()) + "; crafts there "
                            + (crafts == null ? "none" : crafts.getAllSubLevels().size() + ", ours " + (craft != null && crafts.getSubLevel(craft) != null)));
                }
            }
            case 1 -> {
                double speed = SPEEDS[phase];
                if (ticks == 1) {
                    offAt = 0;
                    clear();
                    seatedGaps = 0;
                    seatedWatch = true;
                    CosmosClientSmoke.server(player -> send(player, speed));
                }
                if (ticks < BEFORE && !game.player.isPassenger()) seatedGaps++;
                game.options.keyShift.setDown(ticks >= BEFORE && ticks < BEFORE + 3);
                if (ticks >= BEFORE && offAt == 0 && !game.player.isPassenger()) {
                    offAt = ticks;
                    seatedWatch = false;
                    System.out.println("COSMOS_SMOKE: dismount: out of the seat at " + speed + " b/s, in the suit " + Suit.pack(game.player)
                            + "; seated, out of it in their game " + seatedGaps + " ticks before");
                    CosmosClientSmoke.server(DismountSmoke::watch);
                }
                if (offAt == 0) {
                    if (ticks == BEFORE + 60) {
                        seatedWatch = false;
                        FAILURES.add(String.format(Locale.ROOT, "at %.0f b/s the player never got out of the seat", speed));
                        step = 2;
                        ticks = 0;
                    }
                    return false;
                }
                int since = ticks - offAt;
                watchGame(game, since, "out");
                if (since == 40) CosmosClientSmoke.capture(String.format(Locale.ROOT, "%s-%d-%04d.png", MODE, phase + 1, (int) Math.abs(speed)));
                if (since >= WATCH || lastOff > 2_000) {
                    aboardAtEnd = SableCrew.aboard(game.player);
                    watching = false;
                    judge(speed);
                    step = AIR || lastOff > MOST_OFF ? 2 : 4;
                    ticks = 0;
                }
            }
            case 4 -> {
                double speed = SPEEDS[phase];
                if (ticks == 1) {
                    clear();
                    CosmosClientSmoke.server(DismountSmoke::watch);
                }
                if (SUIT) game.options.keyJump.setDown(ticks >= 2 && ticks < 4);
                else game.options.keyUp.setDown(ticks >= 2 && ticks < 42);
                if (ticks < 2) return false;
                int since = ticks - 2;
                watchGame(game, since, SUIT ? "pushed off" : "walking off");
                if (since == 50) CosmosClientSmoke.capture(String.format(Locale.ROOT, "%s-%d-off-%04d.png", MODE, phase + 1, (int) Math.abs(speed)));
                if (since >= PUSHED_WATCH || lastOff > 2_000) {
                    game.options.keyUp.setDown(false);
                    watching = false;
                    String figures = String.format(Locale.ROOT, "%s at %.0f b/s, %s its deck: at most %.2f blocks from the seat's top (%.2f at the end), aboard at the end %s,"
                                    + " the craft missing %d ticks; the server had them at most %.1f off (%.1f at the end)%s; worst: %s",
                            MODE, speed, SUIT ? "pushed off" : "walked off", furthest, lastOff, SableCrew.aboard(game.player), missing, serverFurthest, serverLast,
                            serverGone ? ", the craft gone there" : "", worst);
                    System.out.println("COSMOS_SMOKE: dismount " + figures);
                    if (furthest > MOST_PUSHED_OFF || missing > 0 || serverGone || Math.abs(serverLast - lastOff) > 8) FAILURES.add(figures);
                    step = SUIT ? 5 : 2;
                    ticks = 0;
                }
            }
            case 5 -> {
                double speed = SPEEDS[phase];
                boolean across = phase + 1 == SPEEDS.length;
                if (ticks == 1) CosmosClientSmoke.server(DismountSmoke::turn);
                if (ticks == 20) {
                    takenDone = false;
                    CosmosClientSmoke.server(player -> takeAway(player, across));
                }
                if (ticks == 26) lentBefore = SableEva.lent + SableEva.heldSent;
                if (ticks > 600 && !takenDone) {
                    FAILURES.add(String.format(Locale.ROOT, "at %.0f b/s the server never watched the player 20 ticks after taking them away", speed));
                    step = 2;
                    ticks = 0;
                }
                if (ticks >= 50 && takenDone) {
                    int lentAfter = SableEva.lent + SableEva.heldSent - lentBefore;
                    String figures = String.format(Locale.ROOT, "%s at %.0f b/s, taken %s while floating by the craft turning %.0f degrees a second: the server tracked"
                                    + " them by it before %s, by a craft %d ticks after, let go of %d; at most %.1f blocks (sideways) from where they were put;"
                                    + " sent in its blocks %d times after",
                            MODE, speed, across ? "to Earth" : "3,000 blocks off", TURN, trackedBefore, trackedAfter, letGoAfter - letGoBefore, takenFurthest, lentAfter);
                    System.out.println("COSMOS_SMOKE: dismount " + figures);
                    if (!trackedBefore || trackedAfter > 0 || lentAfter > 0 || across && (takenFurthest > 8 || letGoAfter == letGoBefore)) FAILURES.add(figures);
                    step = 2;
                    ticks = 0;
                }
            }
            case 2 -> {
                if (ticks == 1) {
                    game.options.keyJump.setDown(false);
                    game.options.keyUp.setDown(false);
                    if (phase + 1 == SPEEDS.length) { step = 3; ticks = 0; return false; }
                    CosmosClientSmoke.server(DismountSmoke::sitBack);
                }
                seatedFor = ticks > 1 && seated(game) ? seatedFor + 1 : 0;
                if (seatedFor > 20) {
                    phase++;
                    step = 1;
                    ticks = 0;
                }
                if (ticks > 300) {
                    FAILURES.add(String.format(Locale.ROOT, "the player was never sat back down after %.0f b/s", SPEEDS[phase]));
                    step = 3;
                    ticks = 0;
                }
            }
            case 3 -> {
                if (ticks == 1) CosmosClientSmoke.server(DismountSmoke::removeCraft);
                if (ticks > 10) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Getting out of a seat on a craft going fast (" + MODE + "): " + String.join("; ", FAILURES));
                    return true;
                }
            }
        }
        return false;
    }

    private static void clear() {
        furthest = 0;
        lastOff = 0;
        missing = 0;
        notAboard = 0;
        aboardAtEnd = false;
        worst = "";
    }

    private static void watchGame(Minecraft game, int since, String after) {
        var crafts = SubLevelContainer.getContainer(game.level);
        if (crafts == null || seat == null || !(crafts.getSubLevel(craft) instanceof ClientSubLevel on)) { missing++; return; }
        var player = game.player;
        Vec3 spot = CabinEyes.feet(player, on.logicalPose(), player.position());
        Vec3 top = Vec3.atBottomCenterOf(seat).add(0, 0.5, 0);
        double off = spot.distanceTo(top);
        lastOff = off;
        boolean aboard = SableCrew.aboard(player);
        if (!aboard) notAboard++;
        var tracking = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        String line = String.format(Locale.ROOT, "%d ticks %s: %.2f blocks from the seat's top (%s), aboard %s (%s), Sable holding them %s, seated %s, flying %s,"
                        + " kept floating by it %s, their motion here %.1f b/s (the craft %.1f), Sable's carry %.1f b/s, Sable tracking %s; the server has them %.1f off%s"
                        + " (sent in its blocks while floating %d times, held %d; %.1f off as its tick began, tracking them by %s then and by %s at its end; let go of %d so far)",
                since, after, off, fmt(spot.subtract(top)), aboard, SableCrew.why, ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null,
                player.isPassenger(), player.getAbilities().flying, SableEva.keptBy(player) != null,
                SpaceCarry.drift().length() * 20, Math.abs(SPEEDS[phase]),
                ((LivingEntityMovementExtension) player).sable$getInheritedVelocity().length() * 20,
                tracking == null ? "none" : tracking.getUniqueId().equals(craft) ? "its craft" : "another", serverLast, serverGone ? " (the craft gone there)" : "",
                SableEva.lent, SableEva.heldSent, serverBefore, serverTracksBefore, serverTracks,
                StaleCraftTracking.letGo);
        if (off > furthest) {
            furthest = off;
            worst = line;
        }
        String state = aboard + "/" + SableCrew.why + "/" + (tracking == null ? "none" : tracking.getUniqueId().equals(craft) ? "its craft" : "another");
        if (since == 0) lastState = state;
        if (!state.equals(lastState)) changedAt = since;
        lastState = state;
        if (since <= 4 || since % 10 == 0 || since - changedAt <= 3) System.out.println("COSMOS_SMOKE: dismount: " + line);
    }
    private static String lastState = "";
    private static int changedAt = -100;

    private static void judge(double speed) {
        String figures = String.format(Locale.ROOT, "%s at %.0f b/s, out at tick %d: at most %.2f blocks from the seat's top (%.2f at the end), not aboard %d ticks,"
                        + " aboard at the end %s, the craft missing %d ticks; the server put them out at %s from it, then at most %.1f off (%.1f at the end);"
                        + " seated, out of the seat in their game %d ticks before; taken by the seat's top so far %d times; worst: %s",
                MODE, speed, offAt, furthest, lastOff, notAboard, aboardAtEnd, missing, serverOut == null ? "?" : fmt(serverOut), serverFurthest, serverLast,
                seatedGaps, SableCrew.byTheSeat, worst);
        System.out.println("COSMOS_SMOKE: dismount " + figures);
        if (furthest > MOST_OFF || !aboardAtEnd || missing > 0 || seatedGaps > 0 || Math.abs(serverLast - lastOff) > 8) FAILURES.add(figures);
    }

    private static void goOut(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
        }
        if (AIR) {
            ServerLevel earth = player.server.getLevel(where());
            System.out.println("COSMOS_SMOKE: dismount: in Earth's air at 0.5 252 0.5");
            player.teleportTo(earth, 0.5, 252, 0.5, Set.of(), -90, 10);
            player.setDeltaMovement(Vec3.ZERO);
            player.getAbilities().flying = player.getAbilities().mayfly;
            player.onUpdateAbilities();
            return;
        }
        double x = 1_500_000.5 + (System.nanoTime() % 60_000L + 60_000L) % 60_000L, z = 60_000.5;
        long time = player.level().getGameTime();
        for (int tries = 0; tries < 40 && nearAWorld(x, z, time); tries++) x += 100_000;
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: dismount: flying from %.1f 101 %.1f, near a world %s", x, z, nearAWorld(x, z, time)));
        player.teleportTo(space, x, 101, z, Set.of(), -90, 10);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static boolean nearAWorld(double x, double z, long time) {
        double length = 0;
        for (double speed : SPEEDS) length += Math.abs(speed) * (BEFORE + WATCH + PUSHED_WATCH) / 20.0;
        Vec3 from = new Vec3(x, 101, z), to = new Vec3(x + length, 101, z);
        for (var body : CelestialBodies.ALL)
            if (apart(body.center(time), from, to) < 2 * body.halfSize() + 5_000) return true;
        return apart(CelestialBodies.sunPosition(time), from, to) < 30_000;
    }
    private static double apart(Vec3 point, Vec3 from, Vec3 to) {
        Vec3 line = to.subtract(from);
        double along = Math.clamp(point.subtract(from).dot(line) / line.lengthSqr(), 0, 1);
        return point.distanceTo(from.add(line.scale(along)));
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        CosmosClientSmoke.require(level.dimension().equals(where()), "The deck must be built in " + where().location() + ", but the player is in "
                + level.dimension().location() + " at " + player.position());
        deck = AIR ? new BlockPos(0, 250, 0) : BlockPos.containing(player.position()).below();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
            if (!CABIN) continue;
            if (Math.abs(dx) == 2 || Math.abs(dz) == 2) for (int up = 1; up <= 2; up++) level.setBlockAndUpdate(deck.offset(dx, up, dz), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(deck.offset(dx, 3, dz), Blocks.OAK_PLANKS.defaultBlockState());
        }
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:white_seat"));
        CosmosClientSmoke.require(block != Blocks.AIR, "Getting out of a seat needs Create's seat");
        level.setBlockAndUpdate(deck.above(), block.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY() + (CABIN ? 3 : 1), deck.getZ() + 2));
    }

    private static void sit(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || crafts.getAllSubLevels().size() != 1) {
            serverFailure = "The deck must have become one craft: " + (crafts == null ? "no crafts there" : crafts.getAllSubLevels().size() + " crafts");
            return;
        }
        var sub = (ServerSubLevel) crafts.getAllSubLevels().getFirst();
        craft = sub.getUniqueId();
        if (!AIR) CraftGravity.exempt(sub, true);
        send(player, 0);
        var blocks = sub.getPlot().getBoundingBox();
        for (BlockPos at : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
            if (BuiltInRegistries.BLOCK.getKey(sub.getLevel().getBlockState(at).getBlock()).getPath().endsWith("_seat")) seat = at.immutable();
        if (seat == null) { serverFailure = "The seat is not among the craft's blocks"; return; }
        if (SUIT) {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
        }
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        sitDown(player);
        System.out.println("COSMOS_SMOKE: dismount: a craft in " + where().location() + " at " + deck + ", " + craft + ", its seat at " + seat
                + ", the player seated " + player.isPassenger());
    }

    private static void stillSeated(ServerPlayer player) {
        var vehicle = player.getVehicle();
        System.out.println("COSMOS_SMOKE: dismount: a second on, the player seated " + player.isPassenger() + " on " + vehicle
                + (vehicle == null ? "" : ", at the block " + player.serverLevel().getBlockState(vehicle.blockPosition())));
    }

    private static void sitBack(ServerPlayer player) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft was gone after " + SPEEDS[phase] + " b/s"; return; }
        send(player, 0);
        Vector3d top = sub.logicalPose().transformPosition(new Vector3d(seat.getX() + 0.5, seat.getY() + 1.0, seat.getZ() + 0.5));
        player.teleportTo(sub.getLevel(), top.x, top.y, top.z, Set.of(), player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        sitDown(player);
        unforce(player.server);
    }

    private static void unforce(MinecraftServer server) {
        ServerLevel space = server.getLevel(CelestialBodies.SPACE);
        for (long chunk : FORCED) space.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false);
        FORCED.clear();
    }

    private static void sitDown(ServerPlayer player) {
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class)
                    .invoke(null, player.serverLevel(), seat, player);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("COSMOS_SMOKE: could not sit the player in the seat", e);
        }
    }

    private static boolean seated(Minecraft game) {
        if (craft == null || !game.player.isPassenger()) return false;
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
        return on != null && on.getUniqueId().equals(craft);
    }

    @Nullable
    private static ServerSubLevel craft(MinecraftServer server) {
        var crafts = SubLevelContainer.getContainer(server.getLevel(where()));
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }

    private static void send(ServerPlayer player, double speed) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to be sent along at " + speed; return; }
        Vector3d velocity = AIR ? new Vector3d(0, speed, 0) : new Vector3d(speed, 0, 0);
        set(sub, velocity);
        kept = AIR ? velocity : null;
    }
    private static void set(ServerSubLevel sub, Vector3d velocity) {
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(velocity).sub(v), handle.getAngularVelocity(new Vector3d()).negate());
    }

    private static void watch(ServerPlayer player) {
        var sub = craft(player.server);
        serverOut = sub == null ? null : sub.logicalPose().transformPositionInverse(player.position()).subtract(Vec3.atBottomCenterOf(seat).add(0, 0.5, 0));
        serverFurthest = 0;
        serverLast = 0;
        serverGone = false;
        watching = true;
    }

    private static void turn(ServerPlayer player) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to turn"; return; }
        RigidBodyHandle.of(sub).addLinearAndAngularVelocity(new Vector3d(), new Vector3d(0, Math.toRadians(TURN), 0));
    }

    private static void takeAway(ServerPlayer player, boolean across) {
        var tracked = ((EntityMovementExtension) player).sable$getTrackingSubLevel();
        trackedBefore = tracked != null && tracked.getUniqueId().equals(craft);
        letGoBefore = StaleCraftTracking.letGo;
        var sub = craft(player.server);
        if (!across && sub != null) {
            var handle = RigidBodyHandle.of(sub);
            Vector3d v = handle.getLinearVelocity(new Vector3d());
            handle.addLinearAndAngularVelocity(new Vector3d(v).negate(), new Vector3d());
            var box = sub.boundingBox();
            double ahead = 0.25;
            for (int cx = ((int) Math.floor(Math.min(box.minX(), box.minX() + v.x * ahead) - 32) >> 4); cx <= ((int) Math.floor(Math.max(box.maxX(), box.maxX() + v.x * ahead) + 32) >> 4); cx++)
                for (int cz = ((int) Math.floor(Math.min(box.minZ(), box.minZ() + v.z * ahead) - 32) >> 4); cz <= ((int) Math.floor(Math.max(box.maxZ(), box.maxZ() + v.z * ahead) + 32) >> 4); cz++) {
                    player.serverLevel().setChunkForced(cx, cz, true);
                    FORCED.add(ChunkPos.asLong(cx, cz));
                }
        }
        ServerLevel level = across ? player.server.getLevel(CelestialBodies.EARTH.surfaceDimension()) : player.serverLevel();
        Vec3 to = across ? new Vec3(0.5, 252, 0.5) : player.position().add(0, 0, 3_000);
        trackedAfter = 0;
        takenTicks = 0;
        takenFurthest = 0;
        takenTo = to;
        player.teleportTo(level, to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot());
        taken = true;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        @SubscribeEvent static void tick(ServerTickEvent.Post event) {
            if (taken) {
                var players = event.getServer().getPlayerList().getPlayers();
                if (!players.isEmpty()) {
                    var player = players.getFirst();
                    if (++takenTicks > 1 && ((EntityMovementExtension) player).sable$getTrackingSubLevel() != null) trackedAfter++;
                    takenFurthest = Math.max(takenFurthest, Math.hypot(player.getX() - takenTo.x, player.getZ() - takenTo.z));
                    if (takenTicks >= 20) {
                        letGoAfter = StaleCraftTracking.letGo;
                        taken = false;
                        takenDone = true;
                    }
                }
            }
            var sub = craft(event.getServer());
            if (sub == null) {
                if (watching) serverGone = true;
                return;
            }
            if (kept != null) set(sub, kept);
            if (seatedWatch && seat != null && !event.getServer().getPlayerList().getPlayers().isEmpty() && event.getServer().getTickCount() % 20 == 0) {
                var player = event.getServer().getPlayerList().getPlayers().getFirst();
                Vec3 off = sub.logicalPose().transformPositionInverse(player.position()).subtract(Vec3.atBottomCenterOf(seat).add(0, 0.5, 0));
                var velocity = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: dismount: seated, server tick %d: %.1f off the seat's top (%s), on %s, tracking %s; the craft %.0f b/s",
                        event.getServer().getTickCount(), off.length(), fmt(off), player.getVehicle() == null ? "nothing" : player.getVehicle().getType().toShortString(),
                        tracks(player), velocity.length()));
            }
            if (!watching) return;
            var players = event.getServer().getPlayerList().getPlayers();
            if (players.isEmpty() || seat == null) return;
            double off = CabinEyes.feet(players.getFirst(), sub.logicalPose(), players.getFirst().position()).distanceTo(Vec3.atBottomCenterOf(seat).add(0, 0.5, 0));
            serverLast = off;
            serverFurthest = Math.max(serverFurthest, off);
            serverTracks = tracks(players.getFirst());
        }

        @SubscribeEvent static void before(ServerTickEvent.Pre event) {
            if (!watching || seat == null) return;
            var sub = craft(event.getServer());
            var players = event.getServer().getPlayerList().getPlayers();
            if (sub == null || players.isEmpty()) return;
            serverBefore = CabinEyes.feet(players.getFirst(), sub.logicalPose(), players.getFirst().position()).distanceTo(Vec3.atBottomCenterOf(seat).add(0, 0.5, 0));
            serverTracksBefore = tracks(players.getFirst());
        }
        private static String tracks(ServerPlayer player) {
            var tracking = ((EntityMovementExtension) player).sable$getTrackingSubLevel();
            return tracking == null ? "none" : tracking.getUniqueId().equals(craft) ? "its craft" : "another";
        }
    }
    private static volatile double serverBefore;
    private static volatile String serverTracks = "?", serverTracksBefore = "?";
    private static volatile boolean seatedWatch;
    private static int seatedGaps;

    private static void removeCraft(ServerPlayer player) {
        kept = null;
        player.stopRiding();
        if (SUIT) for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) player.setItemSlot(slot, ItemStack.EMPTY);
        var sub = craft(player.server);
        if (sub != null) SubLevelContainer.getContainer(sub.getLevel()).removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
        unforce(player.server);
    }

    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "%.2f, %.2f, %.2f", v.x, v.y, v.z); }

    private DismountSmoke() {}
}
