package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.SpaceShiftClient;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableShift;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
final class ShiftSmoke {
    private record Run(String name, double speed, SpaceFrame.Slot to) {
        boolean craft() { return speed > 0; }
    }
    private static final Run[] ALL_RUNS = {
            new Run("hover-out", 0, SpaceFrame.TEST),
            new Run("hover-back", 0, SpaceFrame.EARTH),
            new Run("craft-1000-out", 1000, SpaceFrame.TEST),
            new Run("craft-2500-back", 2500, SpaceFrame.EARTH),
    };
    private static final Run[] RUNS = "shift-hover-round".equals(System.getProperty("beyondthecosmos.smoke.only"))
            ? Arrays.copyOf(ALL_RUNS, 2) : "shift-fast-round".equals(System.getProperty("beyondthecosmos.smoke.only"))
            ? new Run[] {new Run("craft-5000-out", 5000, SpaceFrame.TEST)} : ALL_RUNS;
    private static final Vec3 START = new Vec3(-20_000.5, 1_000.5, -(CelestialBodies.EARTH.halfSize() + 150_000) - 0.5);
    private static final int BEFORE = 20, AFTER = 45;
    private static final double MOST_MORE = 0.01;
    private static final double LONGEST_FRAME_MS = 100, FARTHEST_CRAFT = 8;

    private static int step, ticks, run;
    private static long inSpaceAt = -1;
    private static UUID craft;
    private static BlockPos deck;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    SpaceFrame.openTest(true);
                    CosmosClientSmoke.server(ShiftSmoke::goOut);
                }
                if (inSpaceAt < 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceAt > 0 && ticks > inSpaceAt + 80) next(1);
            }
            case 1 -> {
                Run here = RUNS[run];
                if (here.craft() && craft == null) {
                    if (ticks == 1) CosmosClientSmoke.server(ShiftSmoke::build);
                    if (ticks == 10) CosmosClientSmoke.server(ShiftSmoke::board);
                    if (ticks > 10 && ticks % 10 == 0 && aboard(game) && frozen(game) == null && ticks > 50) { craft = boarded; ticks = 0; }
                    CosmosClientSmoke.require(ticks < 400, "The deck never became a craft with the player on it");
                    return false;
                }
                if (ticks == 1 && here.craft()) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    System.out.println("COSMOS_SMOKE: shift " + here.name() + ": in the game aboard " + aboard(game) + ", deck craft "
                            + SableCrew.craftAboard(game.player));
                    CosmosClientSmoke.server(player -> {
                        var sub = craft(player);
                        System.out.println("COSMOS_SMOKE: shift " + here.name() + ": on the server the player at " + player.position() + ", Sable has them on "
                                + SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) + ", the deck on "
                                + DeckSpot.craft(player) + ", the craft at " + (sub == null ? "none" : sub.logicalPose().position()));
                        send(player, here.speed());
                    });
                }
                if (here.craft() && ticks > 1 && ticks % 20 == 0 && !Film.on) {
                    var on = SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts ? crafts.getSubLevel(craft) : null;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: shift %s: tick %d, aboard %s, the craft in the game %s, the player at %s",
                            here.name(), ticks, aboard(game), on == null ? "gone" : on.logicalPose().position().toString(), game.player.position()));
                }
                int settle = here.craft() ? 60 : 20;
                if (ticks == settle) Film.start(here);
                if (Film.on && Film.frames.size() >= BEFORE && !Film.asked) {
                    Film.asked = true;
                    int before = SpaceShift.shifts;
                    CosmosClientSmoke.server(player -> SpaceShift.request(player, here.to()));
                    System.out.println("COSMOS_SMOKE: shift " + here.name() + ": asked for at frame " + Film.frames.size() + " (shifts so far " + before + ")");
                }
                if (here.craft() && Film.on && Film.shiftFrame >= 0 && !Film.toldAfter && Film.frames.size() >= Film.shiftFrame + 10) {
                    Film.toldAfter = true;
                    CosmosClientSmoke.server(player -> {
                        var sub = craft(player);
                        System.out.println("COSMOS_SMOKE: shift " + here.name() + ": just after, on the server the player at " + player.position() + ", Sable has them on "
                                + SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) + ", the deck on "
                                + DeckSpot.craft(player) + ", the craft at " + (sub == null ? "none" : sub.logicalPose().position()));
                    });
                }
                if (Film.on && Film.shiftFrame >= 0 && Film.frames.size() >= Film.shiftFrame + AFTER) {
                    Film.on = false;
                    judge(game, here);
                    next(2);
                }
                CosmosClientSmoke.require(ticks < settle + 400, "The " + here.name() + " move was never taken up in the player's game: asked " + Film.asked
                        + ", shifts on the server " + SpaceShift.shifts + ", in the game " + SpaceShiftClient.shifts);
            }
            case 2 -> {
                if (ticks < 20) return false;
                if (++run < RUNS.length) { next(1); return false; }
                next(3);
            }
            case 3 -> {
                if (ticks == 1) CosmosClientSmoke.server(ShiftSmoke::removeCraft);
                if (ticks > 10) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    SpaceFrame.openTest(false);
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Moves between slots of space: " + String.join("; ", FAILURES));
                    return true;
                }
            }
            default -> throw new AssertionError("COSMOS_SMOKE: shift: no step " + step);
        }
        return false;
    }
    private static void next(int to) { step = to; ticks = 0; }

    private static void goOut(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 at = SpaceFrame.EARTH.toLocal(START, time);
        Vec3 look = CelestialBodies.EARTH.center(time).subtract(START).normalize();
        player.teleportTo(space, at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.asin(look.y)));
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: shift: out at %s (true %s), %.0f blocks over Earth's ground", at, START,
                CelestialBodies.EARTH.distanceToSurface(START, time)));
    }

    private static UUID boarded;
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        deck = BlockPos.containing(player.position()).below(2);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY(), deck.getZ() + 2));
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) sub = found;
        CosmosClientSmoke.require(sub != null, "The deck must have become a craft in space");
        boarded = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        Vector3d at = new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5);
        long time = level.getGameTime();
        Vec3 look = CelestialBodies.EARTH.center(time).subtract(SpaceFrame.toTrue(new Vec3(at.x, at.y, at.z), time)).normalize();
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 10);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d spot = sub.logicalPose().transformPositionInverse(new Vector3d(at));
        ((PlayerFreezeExtension) player).sable$freezeTo(boarded, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(boarded, spot)));
        System.out.println("COSMOS_SMOKE: shift: a craft in space at " + deck + ", " + boarded);
    }
    private static boolean aboard(Minecraft game) { return SableCrew.aboard(game.player); }
    private static UUID frozen(Minecraft game) {
        return ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel();
    }
    @Nullable private static ServerSubLevel craft(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }
    private static void send(ServerPlayer player, double speed) {
        var sub = craft(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be sent along at " + speed);
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(speed - v.x, -v.y, -v.z), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void removeCraft(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        var sub = craft(player);
        if (crafts != null && sub != null) crafts.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
    }

    private record Frame(long nanos, double time, double[] change, Vec3 trueEye, Vec3 eye, boolean after, double craftGap) {}
    private static final class Film {
        static boolean on, asked, toldAfter;
        static Run run;
        static final List<Frame> frames = new ArrayList<>();
        static int shiftFrame = -1, shiftsBefore, shot, oddFrames;
        static int[] lastBrightness;
        static long ownTicks;
        static double clockAtStart = Double.NaN;
        static void start(Run here) {
            run = here;
            frames.clear();
            ownTicks = 0;
            clockAtStart = Double.NaN;
            shiftFrame = -1;
            asked = false;
            toldAfter = false;
            shiftsBefore = SpaceShiftClient.shifts;
            lastBrightness = null;
            shot = 0;
            oddFrames = 0;
            on = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void frame(RenderFrameEvent.Post event) {
        if (!Film.on) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        Vec3 eye = game.gameRenderer.getMainCamera().getPosition();
        boolean after = SpaceShiftClient.shifts > Film.shiftsBefore;
        if (after && Film.shiftFrame < 0) Film.shiftFrame = Film.frames.size();
        double gap = Double.NaN;
        if (Film.run.craft() && craft != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(craft) instanceof ClientSubLevel on) {
            var at = on.renderPose(partial).position();
            gap = game.player.getPosition(partial).distanceTo(new Vec3(at.x(), at.y(), at.z()));
        }
        var image = Screenshot.takeScreenshot(game.getMainRenderTarget());
        int[] brightness = CrossingSmoke.brightness(image);
        double[] change = Film.lastBrightness == null ? new double[3] : CrossingSmoke.changed(Film.lastBrightness, brightness);
        Film.lastBrightness = brightness;
        String file = String.format(Locale.ROOT, "film-shift-%s-%03d.png", Film.run.name(), Film.shot++);
        var saved = new File(new File(game.gameDirectory, "screenshots"), file);
        saved.getParentFile().mkdirs();
        Util.ioPool().execute(() -> {
            try { image.writeToFile(saved); } catch (Exception e) { System.out.println("COSMOS_SMOKE: could not save " + file + ": " + e); } finally { image.close(); }
        });
        double ticked = Film.ownTicks + (double) partial;
        if (Double.isNaN(Film.clockAtStart)) Film.clockAtStart = time - ticked;
        Vec3 trueEye = SpaceFrame.toTrue(eye, Film.clockAtStart + ticked);
        Film.frames.add(new Frame(System.nanoTime(), ticked, change, trueEye, eye, after, gap));
        if (Film.run.craft() && (!Double.isFinite(gap) || gap > FARTHEST_CRAFT) && Film.oddFrames++ < 6)
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: shift %s frame %d: the craft drawn %.2f blocks from the player (eye %s)",
                    Film.run.name(), Film.frames.size() - 1, gap, eye));
    }

    @SubscribeEvent public static void ownTick(ClientTickEvent.Post event) {
        if (Film.on && Minecraft.getInstance().level != null) Film.ownTicks++;
    }

    private static void judge(Minecraft game, Run here) {
        var frames = Film.frames;
        int at = Film.shiftFrame;
        int count = frames.size();
        double[] pace = new double[count], ms = new double[count];
        for (int i = 1; i < count; i++) {
            ms[i] = (frames.get(i).nanos() - frames.get(i - 1).nanos()) / 1e6;
            double ticks = frames.get(i).time() - frames.get(i - 1).time();
            pace[i] = ticks <= 1.0E-4 ? Double.NaN : frames.get(i).trueEye().distanceTo(frames.get(i - 1).trueEye()) / ticks * 20;
        }
        List<Double> paces = new ArrayList<>(), lengths = new ArrayList<>();
        double[] mostElse = new double[3];
        for (int i = 2; i < count; i++) {
            if (i >= at && i <= at + 5) continue;
            if (Double.isFinite(pace[i])) paces.add(pace[i]);
            lengths.add(ms[i]);
            for (int third = 0; third < 3; third++) mostElse[third] = Math.max(mostElse[third], frames.get(i).change()[third]);
        }
        double medianPace = median(paces), medianMs = median(lengths);
        double[] mostAt = new double[3];
        double longestAt = 0, slowest = Double.MAX_VALUE, fastest = 0, farthestGap = 0;
        for (int i = at; i <= Math.min(count - 1, at + 5); i++) {
            for (int third = 0; third < 3; third++) mostAt[third] = Math.max(mostAt[third], frames.get(i).change()[third]);
            longestAt = Math.max(longestAt, ms[i]);
            if (!Double.isFinite(pace[i])) continue;
            slowest = Math.min(slowest, pace[i]);
            fastest = Math.max(fastest, pace[i]);
        }
        for (var frame : frames) if (Double.isFinite(frame.craftGap())) farthestGap = Math.max(farthestGap, frame.craftGap());
        var last = frames.get(count - 1);
        SpaceFrame.Slot endedIn = SpaceFrame.at(last.eye());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: shift %s: taken up at frame %d of %d (asked at %d), moved %s; the server waited %d ticks and took %.2f ms, "
                        + "moving %d craft(s) and %d player(s); in the game %d crafts moved, %d late places moved, %d early places held in the old slot",
                here.name(), at, count, BEFORE, SpaceShiftClient.lastBy, SpaceShift.lastWaited, SpaceShift.lastNanos / 1e6, SpaceShift.lastCrafts, SpaceShift.lastPlayers,
                SableShift.moved, SableShift.lateMoved,
                SableShift.earlyHeld));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: shift %s: at the move and the 5 frames after at most %.1f%% / %.1f%% / %.1f%% of the top / middle / bottom third changed "
                        + "(any other frame at most %.1f%% / %.1f%% / %.1f%%); the longest of those frames %.0f ms (median %.0f); true pace there %.1f to %.1f blocks a second "
                        + "(median %.1f); the craft drawn at most %.2f blocks from the player; ended in the %s slot at %s",
                here.name(), mostAt[0] * 100, mostAt[1] * 100, mostAt[2] * 100, mostElse[0] * 100, mostElse[1] * 100, mostElse[2] * 100,
                longestAt, medianMs, slowest, fastest, medianPace, farthestGap, endedIn.id(), last.eye()));
        for (int i = Math.max(1, at - 3); i <= Math.min(count - 1, at + 6); i++) {
            var frame = frames.get(i);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: shift %s frame %d%s: %.0f ms, true eye (%.2f %.2f %.2f), eye (%.2f %.2f %.2f), pace %.1f, change %.1f%% %.1f%% %.1f%%, craft %.2f",
                    here.name(), i, i == at ? " (taken up)" : "", ms[i], frame.trueEye().x, frame.trueEye().y, frame.trueEye().z, frame.eye().x, frame.eye().y, frame.eye().z,
                    pace[i], frame.change()[0] * 100, frame.change()[1] * 100, frame.change()[2] * 100, frame.craftGap()));
        }
        String name = "the " + here.name() + " move";
        if (at < 0) { FAILURES.add(name + " was never taken up while filmed"); return; }
        if (endedIn != here.to()) FAILURES.add(name + " ended in the " + endedIn.id() + " slot, not " + here.to().id());
        for (int third = 0; third < 3; third++)
            if (mostAt[third] > mostElse[third] + MOST_MORE) FAILURES.add(String.format(Locale.ROOT, "%s changed %.1f%% of a third of the screen (any other frame %.1f%%)",
                    name, mostAt[third] * 100, mostElse[third] * 100));
        if (longestAt > LONGEST_FRAME_MS) FAILURES.add(String.format(Locale.ROOT, "%s held a frame %.0f ms", name, longestAt));
        if (here.craft() ? slowest < 0.5 * medianPace || fastest > 2 * medianPace : fastest > 30)
            FAILURES.add(String.format(Locale.ROOT, "%s jumped or stopped in true space: pace %.1f to %.1f blocks a second (median %.1f)", name, slowest, fastest, medianPace));
        if (here.craft() && farthestGap > FARTHEST_CRAFT) FAILURES.add(String.format(Locale.ROOT, "%s drew the craft %.1f blocks from the player", name, farthestGap));
        long gone = here.craft() ? frames.stream().filter(frame -> !Double.isFinite(frame.craftGap())).count() : 0;
        if (gone > 0) FAILURES.add(name + " had the craft gone from the player's game for " + gone + " of " + count + " frames");
    }
    private static double median(List<Double> values) {
        if (values.isEmpty()) return 0;
        var sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted.get(sorted.size() / 2);
    }

    private ShiftSmoke() {}
}
