package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.spacecraft.HyperdriveEffects;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/** The hyperdrive's look, frame by frame. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class HyperdriveSmoke {
    private record Frame(long nanos, double clock, double widen, Vec3 camera, float state, boolean aboard, float drive, float flash, double[] streaks) {}
    private static final int STREAKS_WATCHED = 16;
    private static long clientTicks;
    private static final List<Frame> FRAMES = new ArrayList<>();
    private static boolean recording;
    private static double ownFov = 70, shownFov = 70;
    @Nullable private static String film;
    private static int filmFrame;
    private static long filmTick = -1;

    private static int step, ticks, jumpsBefore, jumpAt, holdAt, letGoAt;
    private static boolean shot;
    @Nullable private static UUID craftId;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void fovBefore(ViewportEvent.ComputeFov event) { if (event.usedConfiguredFov()) ownFov = event.getFOV(); }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void fovAfter(ViewportEvent.ComputeFov event) { if (event.usedConfiguredFov()) shownFov = event.getFOV(); }
    static double shownFov() { return shownFov; }

    @SubscribeEvent
    public static void countTicks(ClientTickEvent.Post event) { clientTicks++; }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) {
        if (!recording) return;
        var game = Minecraft.getInstance();
        var craft = craft(game);
        double[] streaks = new double[STREAKS_WATCHED];
        for (int i = 0; i < streaks.length; i++) streaks[i] = HyperdriveEffects.streakPhase(i);
        FRAMES.add(new Frame(System.nanoTime(), clientTicks + game.getTimer().getGameTimeDeltaPartialTick(false), shownFov / ownFov,
                game.gameRenderer.getMainCamera().getPosition(),
                craft == null ? 0 : craft.hyperState(), craft != null && game.player != null && game.player.getVehicle() == craft,
                HyperdriveEffects.drawnDrive(), HyperdriveEffects.drawnFlash(), streaks));
        if (film != null && game.level != null && game.level.getGameTime() != filmTick && game.level.getGameTime() % 2 == 0) {
            filmTick = game.level.getGameTime();
            String file = "film-hyperdrive-" + film + "-" + String.format("%03d", filmFrame++) + ".png";
            try (NativeImage full = Screenshot.takeScreenshot(game.getMainRenderTarget());
                 NativeImage half = new NativeImage(full.getWidth() / 2, full.getHeight() / 2, false)) {
                full.resizeSubRectTo(0, 0, full.getWidth(), full.getHeight(), half);
                var folder = game.gameDirectory.toPath().resolve("screenshots");
                Files.createDirectories(folder);
                half.writeToFile(folder.resolve(file));
            } catch (Exception e) {
                System.out.println("COSMOS_SMOKE: could not film " + file + ": " + e);
            }
        }
    }

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        var craft = craft(game);
        boolean aboard = craft != null && game.player.getVehicle() == craft;
        float state = craft == null ? 0 : craft.hyperState();
        var keys = game.options;
        switch (step) {
            case 0 -> {
                if (ticks == 40) CosmosClientSmoke.server(HyperdriveSmoke::board);
                if (ticks > 120 && aboard && CosmosClientSmoke.ready(CelestialBodies.SPACE)) next();
                CosmosClientSmoke.require(ticks < 1200, "The hyperdrive test never got aboard in space");
            }
            case 1 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.server(player -> aim(player, CelestialBodies.MOON));
                    jumpsBefore = PathfinderEntity.hyperdriveJumps; jumpAt = 0; shot = false;
                    record();
                }
                keys.keyJump.setDown(ticks > 10 && jumpAt == 0);
                if (!shot && state > 0.8f && state < 1) { shot = true; CosmosClientSmoke.captureWithGui("300-hyperdrive-charging.png"); }
                if (film == null && jumpAt == 0 && state >= 0.8f) { film = "moon"; filmFrame = 0; }
                if (jumpAt == 0 && PathfinderEntity.hyperdriveJumps > jumpsBefore && state > 1) { jumpAt = ticks; keys.keyJump.setDown(false); }
                if (jumpAt > 0 && ticks == jumpAt + 64) {
                    film = null;
                    finish("moon");
                    checkJump("The jump to the Moon", 1.22);
                    next();
                }
                CosmosClientSmoke.require(ticks < 700, "The hyperdrive never jumped to the Moon (state " + state + ")");
            }
            case 2 -> {
                if (ticks == 1) { holdAt = 0; letGoAt = 0; }
                if (holdAt == 0 && ticks > 20 && state == 0) {
                    holdAt = ticks;
                    CosmosClientSmoke.server(player -> aim(player, CelestialBodies.EARTH));
                }
                if (holdAt > 0 && ticks == holdAt + 10) record();
                keys.keyJump.setDown(holdAt > 0 && ticks > holdAt + 10 && letGoAt == 0);
                if (letGoAt == 0 && holdAt > 0 && state >= 0.8f) { letGoAt = ticks; keys.keyJump.setDown(false); }
                if (letGoAt > 0 && ticks == letGoAt + 50) {
                    finish("cancel");
                    CosmosClientSmoke.require(craft.hyperState() == 0 && PathfinderEntity.hyperdriveJumps == jumpsBefore + 1,
                            "Letting go of Space must cancel the countdown: state " + craft.hyperState());
                    checkLetGo("The countdown let go");
                    next();
                }
                CosmosClientSmoke.require(ticks < 700, "The hyperdrive never counted down to Earth to be let go (state " + state + ")");
            }
            case 3 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.server(player -> aim(player, CelestialBodies.EARTH));
                    jumpsBefore = PathfinderEntity.hyperdriveJumps; jumpAt = 0; shot = false;
                }
                if (ticks == 10) record();
                boolean hold = ticks > 10 && jumpAt == 0;
                keys.keyJump.setDown(hold); keys.keyUp.setDown(hold); keys.keySprint.setDown(hold);
                if (!shot && ticks > 80 && craft.turboLevel() > 0.5f) { shot = true; CosmosClientSmoke.captureWithGui("301-hyperdrive-with-turbo.png"); }
                if (jumpAt == 0 && PathfinderEntity.hyperdriveJumps > jumpsBefore && state > 1) {
                    jumpAt = ticks;
                    keys.keyJump.setDown(false); keys.keyUp.setDown(false); keys.keySprint.setDown(false);
                }
                if (jumpAt > 0 && ticks == jumpAt + 40) CosmosClientSmoke.capture("302-hyperdrive-earth.png");
                if (jumpAt > 0 && ticks == jumpAt + 64) {
                    finish("turbo");
                    checkJump("The jump back to Earth under turbo", 1.4);
                    next();
                }
                CosmosClientSmoke.require(ticks < 900, "The hyperdrive never jumped back to Earth under turbo (state " + state + ")");
            }
            default -> {
                if (CosmosClientSmoke.capturing()) return false;
                System.out.println("COSMOS_SMOKE: hyperdrive look: done");
                step = 0; ticks = 0; craftId = null;
                return true;
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: hyperdrive step " + step); }

    private static void board(ServerPlayer player) {
        player.stopRiding();
        var space = player.getServer().getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 out = CelestialBodies.EARTH.center(time).add(0, 0, CelestialBodies.EARTH.halfSize() + 1500);
        player.teleportTo(space, out.x, out.y + 1, out.z, 0, 0);
        CosmosClientSmoke.look(player, new Vec3(out.x, out.y + 1, out.z), CelestialBodies.MOON.center(time));
        var ship = SpacecraftContent.PATHFINDER.get().create(space);
        ship.moveTo(out, 0, 0);
        space.addFreshEntity(ship);
        craftId = ship.getUUID();
        CosmosClientSmoke.require(player.startRiding(ship, true), "The pilot could not board in space for the hyperdrive test");
        aim(player, CelestialBodies.MOON);
    }
    private static void aim(ServerPlayer player, CelestialBody body) {
        if (!(player.getVehicle() instanceof PathfinderEntity ship)) return;
        Vec3 look = body.center(player.level().getGameTime()).subtract(ship.position()).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        ship.setAttitude(PathfinderEntity.level(yaw).rotateX(Math.asin(Math.clamp(look.y, -1, 1))));
        ship.setDeltaMovement(Vec3.ZERO);
        CosmosClientSmoke.viewYaw = yaw;
        CosmosClientSmoke.viewPitch = (float) -Math.toDegrees(Math.asin(Math.clamp(look.y, -1, 1)));
    }
    @Nullable private static PathfinderEntity craft(Minecraft game) {
        if (game.player != null && game.player.getVehicle() instanceof PathfinderEntity craft) return craft;
        if (game.level == null || craftId == null) return null;
        for (var entity : game.level.entitiesForRendering())
            if (entity instanceof PathfinderEntity craft && craft.getUUID().equals(craftId)) return craft;
        return null;
    }

    private static void record() { FRAMES.clear(); recording = true; }
    private static void finish(String name) throws Exception {
        recording = false;
        var game = Minecraft.getInstance();
        var out = new StringBuilder("seconds,clock,widen,state,aboard,moved,drive,flash,streak0\n");
        Frame first = FRAMES.getFirst();
        for (Frame frame : FRAMES)
            out.append(String.format(Locale.ROOT, "%.4f,%.3f,%.5f,%.4f,%d,%.1f,%.4f,%.4f,%.4f%n", (frame.nanos() - first.nanos()) / 1e9, frame.clock() - first.clock(), frame.widen(), frame.state(),
                    frame.aboard() ? 1 : 0, frame.camera().distanceTo(first.camera()), frame.drive(), frame.flash(), frame.streaks()[0]));
        var file = game.gameDirectory.toPath().resolve("validation/hyperdrive-frames-" + name + ".csv");
        Files.createDirectories(file.getParent());
        Files.writeString(file, out);
        double seconds = (FRAMES.getLast().nanos() - first.nanos()) / 1e9;
        System.out.println("COSMOS_SMOKE: hyperdrive " + name + ": " + FRAMES.size() + " frames in " + String.format(Locale.ROOT, "%.1f", seconds)
                + " s (" + String.format(Locale.ROOT, "%.0f", FRAMES.size() / seconds) + " a second), written to " + file.getFileName());
    }

    private static void checkJump(String what, double wide) {
        int jump = firstFrame(0, frame -> frame.state() > 1);
        CosmosClientSmoke.require(jump > 0, what + ": no frame was drawn after the jump");
        double before = FRAMES.get(jump - 1).widen(), at = FRAMES.get(jump).widen();
        CosmosClientSmoke.require(before > wide, what + ": the view must be fully widened when the jump comes: " + fmt(before));
        CosmosClientSmoke.require(at > before - 0.02, what + ": the view must still be wide as the jump lands, not snap back: " + fmt(before) + " then " + fmt(at));
        int peak = jump;
        for (int i = jump; i < FRAMES.size() && FRAMES.get(i).nanos() - FRAMES.get(jump).nanos() < 150_000_000L; i++)
            if (FRAMES.get(i).widen() > FRAMES.get(peak).widen()) peak = i;
        double rise = 0;
        for (int i = peak + 1; i < FRAMES.size(); i++) rise = Math.max(rise, FRAMES.get(i).widen() - FRAMES.get(i - 1).widen());
        CosmosClientSmoke.require(rise < 0.002, what + ": after the jump the view must only narrow, but it widened again by " + fmt(rise));
        double back = settled(jump, 1.005);
        CosmosClientSmoke.require(back > 0.8 && back < 2.6, what + ": the view must ease back in over about two seconds, not " + fmt(back) + " s");
        double worst = checkSteps(what);
        System.out.println("COSMOS_SMOKE: " + what + ": widened to " + fmt(before) + ", " + fmt(at) + " as it landed, back to normal "
                + fmt(back) + " s later; largest step " + fmt(worst) + " over the allowance");
        checkCut(what);
        checkStreaks(what);
    }
    private static void checkCut(String what) {
        int first = -1, last = -1;
        for (int i = 1; i < FRAMES.size(); i++)
            if (FRAMES.get(i).camera().distanceTo(FRAMES.get(i - 1).camera()) > 64) { if (first < 0) first = i; last = i; }
        CosmosClientSmoke.require(first > 0, what + ": the camera never went to the far end");
        Vec3 here = FRAMES.get(first - 1).camera(), there = FRAMES.get(last).camera();
        int cuts = 0;
        for (int i = first; i <= last; i++) {
            Frame frame = FRAMES.get(i);
            if (frame.camera().distanceTo(FRAMES.get(i - 1).camera()) > 64) cuts++;
            CosmosClientSmoke.require(frame.camera().distanceTo(here) < 64 || frame.camera().distanceTo(there) < 64,
                    what + ": a frame was drawn between the two places, " + Math.round(frame.camera().distanceTo(here)) + " blocks along");
            CosmosClientSmoke.require(frame.flash() >= 0.9f, what + ": the flash must hide the jump, but a frame "
                    + fmt((frame.nanos() - FRAMES.get(first).nanos()) / 1e6) + " ms after the cut drew it at " + fmt(frame.flash()));
        }
        int gone = firstFrame(last, frame -> frame.flash() == 0);
        double fade = gone < 0 ? -1 : (FRAMES.get(gone).nanos() - FRAMES.get(first).nanos()) / 1e9;
        CosmosClientSmoke.require(fade > 0.8 && fade < 1.3, what + ": the flash must fade over about a second, not " + fmt(fade) + " s");
        System.out.println("COSMOS_SMOKE: " + what + ": " + Math.round(here.distanceTo(there)) + " blocks in " + cuts + " cut" + (cuts == 1 ? "" : "s")
                + " under the flash, the flash gone " + fmt(fade) + " s later");
    }
    private static void checkStreaks(String what) {
        double worst = -1;
        for (int i = 1; i < FRAMES.size(); i++) {
            Frame a = FRAMES.get(i - 1), b = FRAMES.get(i);
            if (a.drive() < 0.05f || b.drive() < 0.05f) continue;
            double seconds = Math.min(0.1, Math.max((b.clock() - a.clock()) / 20, (b.nanos() - a.nanos()) / 1e9) + 0.005);
            for (int s = 0; s < STREAKS_WATCHED; s++) {
                double moved = b.streaks()[s] - a.streaks()[s];
                moved -= Math.floor(moved);
                worst = Math.max(worst, moved - (3.9 * seconds + 0.01));
            }
        }
        CosmosClientSmoke.require(worst <= 0, what + ": a streak jumped along its path by " + fmt(worst) + " more than its pace allows");
    }
    private static void checkLetGo(String what) {
        int letGo = firstFrame(firstFrame(0, frame -> frame.state() > 0), frame -> frame.state() == 0);
        CosmosClientSmoke.require(letGo > 0, what + ": no frame was drawn after letting go");
        double before = FRAMES.get(letGo - 1).widen();
        CosmosClientSmoke.require(before > 1.1, what + ": the view must have widened by then: " + fmt(before));
        double back = settled(letGo, 1.005);
        CosmosClientSmoke.require(back > 0.3 && back < 1.5, what + ": the view must ease back in, not in " + fmt(back) + " s");
        double worst = checkSteps(what);
        System.out.println("COSMOS_SMOKE: " + what + ": from " + fmt(before) + ", back to normal " + fmt(back) + " s later; largest step " + fmt(worst) + " over the allowance");
        checkStreaks(what);
    }
    private static double checkSteps(String what) {
        double pace = 0, jolt = 0;
        int joltAt = -1;
        for (int i = 1; i < FRAMES.size(); i++) {
            Frame a = FRAMES.get(i - 1), b = FRAMES.get(i);
            double ticks = b.clock() - a.clock();
            if (ticks < 0.05) continue;
            double now = (b.widen() - a.widen()) / ticks;
            if (i > 1 && a.flash() < 0.9f && b.flash() < 0.9f && Math.abs(now - pace) > jolt) { jolt = Math.abs(now - pace); joltAt = i; }
            pace = now;
        }
        if (joltAt > 0) {
            Frame b = FRAMES.get(joltAt);
            CosmosClientSmoke.require(jolt <= 0.008, what + ": the view's pace stuttered, changing by " + String.format(Locale.ROOT, "%.4f", jolt)
                    + " a tick from one frame to the next (" + fmt((b.nanos() - FRAMES.getFirst().nanos()) / 1e9) + " s in, state " + b.state() + ")");
        }
        System.out.println("COSMOS_SMOKE: " + what + ": the view's pace changed by at most " + String.format(Locale.ROOT, "%.4f", jolt) + " a tick between frames");
        double worst = -1;
        int at = -1;
        for (int i = 1; i < FRAMES.size(); i++) {
            Frame a = FRAMES.get(i - 1), b = FRAMES.get(i);
            double excess = Math.abs(b.widen() - a.widen()) - (0.04 * Math.max(0, b.clock() - a.clock()) + 0.004);
            if (excess > worst) { worst = excess; at = i; }
        }
        if (at > 0) {
            Frame a = FRAMES.get(at - 1), b = FRAMES.get(at);
            CosmosClientSmoke.require(worst <= 0, what + ": the view jumped from " + fmt(a.widen()) + " to " + fmt(b.widen()) + " in one frame ("
                    + fmt(b.clock() - a.clock()) + " ticks, state " + a.state() + " then " + b.state() + ")");
        }
        return worst;
    }
    private static int firstFrame(int from, Predicate<Frame> test) {
        if (from < 0) return -1;
        for (int i = Math.max(1, from); i < FRAMES.size(); i++) if (test.test(FRAMES.get(i))) return i;
        return -1;
    }
    private static double settled(int from, double normal) {
        for (int i = from; i < FRAMES.size(); i++) {
            boolean stays = true;
            for (int j = i; j < FRAMES.size() && stays; j++) stays = FRAMES.get(j).widen() < normal;
            if (stays) return (FRAMES.get(i).nanos() - FRAMES.get(from).nanos()) / 1e9;
        }
        return -1;
    }
    private static String fmt(double value) { return String.format(Locale.ROOT, "%.3f", value); }

    private HyperdriveSmoke() {}
}
