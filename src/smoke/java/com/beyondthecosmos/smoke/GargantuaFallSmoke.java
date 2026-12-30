package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.GargantuaFallView;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaFall;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.mojang.authlib.GameProfile;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

final class GargantuaFallSmoke {
    private static int step = -1, ticks, phase;
    private static int coursesBefore, ridesBefore, putOutBefore, spaghettifiedBefore, ghostsBefore;
    private static int tookUpAt, rideAt, deadAt, frozeAt, outAt;
    private static double windowAt = -1;
    private static boolean shotIn, shotWindow, shotStretch, checkedGhost, checkedRed;
    private static double[] ghostSeen;
    private static double ghostFirstRed = Double.NaN;
    private static volatile String deathKey, deathText;
    private static volatile boolean dead, outChecked;
    private static volatile double[] outFacts;
    private static FakePlayer frozen;
    private static Vec3 frozeAtTrue;
    private static boolean listening;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean walks() { return step == 0 && phase < 3 || step == 1 || step == 10 && phase < 3; }
    private static boolean clipOnly() { return System.getProperty("beyondthecosmos.smoke.only", "").startsWith("fallclip"); }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
                if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
                var message = event.getSource().getLocalizedDeathMessage(player);
                deathKey = message.getContents() instanceof TranslatableContents words ? words.getKey() : "?";
                deathText = message.getString();
                dead = true;
            });
        }
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) {
                    if (clipOnly()) step = 9;
                    next();
                }
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 10 -> clip(game);
            case 0 -> creativeFall(game);
            case 1 -> survivalFall(game);
            case 2 -> seenFrozen(game);
            case 3 -> {
                if (ticks == 1) command("cosmos tp earth");
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) return finish();
                CosmosClientSmoke.require(ticks < 900, "Home again: the player never got to Earth");
            }
            default -> { return finish(); }
        }
        return false;
    }

    private static void creativeFall(Minecraft game) {
        if (ticks == 1) {
            coursesBefore = SpaceCarry.courses;
            ridesBefore = GargantuaFallView.rides;
            putOutBefore = GargantuaFall.putOut;
            shotIn = shotWindow = shotStretch = false;
            outChecked = false;
            command("cosmos gargantua");
            return;
        }
        var player = game.player;
        long time = game.level.getGameTime();
        switch (phase) {
            case 0 -> {
                if (game.level.dimension().equals(CelestialBodies.SPACE) && SpaceCarry.courses > coursesBefore) {
                    tookUpAt = ticks;
                    Vec3 at = CosmosClientSmoke.truly(player.position(), time), out = at.subtract(Gargantua.ORIGIN).normalize();
                    Vec3 going = SpaceFrame.trueMotion(SpaceCarry.drift(), player.position(), time).scale(20);
                    double near = GargantuaFallView.near(), speed = going.length(), aim = going.normalize().dot(out.scale(-1));
                    say("falling in: %.4f of its radii from its middle (%.0f blocks over the horizon), %.1f blocks a second, %.6f of it straight in; %s; readout %s",
                            near, (near - 1) * Gargantua.HORIZON, speed, aim, player.getAbilities().flying ? "FLYING" : "falling free", GargantuaFallView.readoutShown());
                    if (!(Math.abs(near - CosmosCommand.FALL_RADII) < 0.003)) fail("/cosmos gargantua must put the player " + CosmosCommand.FALL_RADII + " of its radii out: " + near);
                    double wanted = CosmosCommand.fallSpeed(near);
                    if (!(Math.abs(speed - wanted) < 0.01 * wanted)) fail("/cosmos gargantua must send the player in at a fall's speed, " + wanted + ": " + speed);
                    if (!(aim > 0.9999)) fail("/cosmos gargantua must send the player straight in: " + aim);
                    if (player.getAbilities().flying) fail("/cosmos gargantua must leave the player falling free");
                    if (!GargantuaFallView.readoutShown()) fail("Near Gargantua the readout must show");
                    phase = 1;
                }
                CosmosClientSmoke.require(ticks < 900, "/cosmos gargantua: the player was never put on its course");
            }
            case 1 -> {
                if (ticks == tookUpAt + 90) {
                    Vec3 down = Gargantua.ORIGIN.subtract(CosmosClientSmoke.truly(player.position(), time)).normalize();
                    Vec3 side = down.cross(new Vec3(0, 1, 0)).normalize();
                    Vec3 look = down.scale(Math.cos(Math.toRadians(70))).add(side.scale(Math.sin(Math.toRadians(70))));
                    player.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
                    player.setXRot((float) Math.toDegrees(-Math.asin(Math.clamp(look.y, -1, 1))));
                }
                if (ticks == tookUpAt + 100) {
                    say("on the way in: %.4f radii, dilation %.2f, the disk's flow %.2f times as fast, the light %.2f shifted toward blue, tides %s g, rumble %s (sounding %s)",
                            GargantuaFallView.near(), GargantuaFallView.dilation(), GargantuaFallView.timeRate(), GargantuaFallView.blueshift(),
                            String.format(Locale.ROOT, "%.2e", GargantuaFallView.tidal()), GargantuaFallView.rumbling(), GargantuaFallView.rumbleSounding());
                    if (!(GargantuaFallView.blueshift() > 0.3)) fail("Near the horizon the light must be shifted toward blue: " + GargantuaFallView.blueshift());
                    if (!(GargantuaFallView.timeRate() > 2)) fail("Near the horizon the time outside must run faster: " + GargantuaFallView.timeRate());
                    if (!(GargantuaFallView.tidal() < 1.0E-4)) fail("At the horizon of a hole this size the tides must be tiny: " + GargantuaFallView.tidal());
                    if (!GargantuaFallView.rumbling()) fail("Near the horizon the rumble must be on");
                    CosmosClientSmoke.capture("fall-approach.png");
                }
                if (GargantuaFallView.rides > ridesBefore) {
                    rideAt = ticks;
                    double took = (rideAt - tookUpAt) / 20.0;
                    say("across the horizon %.2f s after the fall began (at %.6f radii)", took, GargantuaFallView.near());
                    if (!(took > 7 && took < 14)) fail("From " + CosmosCommand.FALL_RADII + " radii (100,000 blocks over it) the horizon must come some ten seconds on: " + took);
                    phase = 2;
                }
                CosmosClientSmoke.require(ticks < tookUpAt + 20 * 30, "The player never crossed Gargantua's horizon: at " + GargantuaFallView.near() + " radii");
            }
            case 2 -> {
                int t = ticks - rideAt;
                if (t == 36) {
                    double facing = player.getLookAngle().dot(GargantuaFallView.outward());
                    say("on the ride, 1.8 s in: looking %.4f along the way out; the way out %.2f degrees wide each way, the eye %.6f radii out",
                            facing, Math.toDegrees(GargantuaFallView.windowAngle()), GargantuaFallView.rideEye());
                    if (!(facing > 0.995)) fail("On the ride the camera must be turned to face the way out: " + facing);
                }
                if (t == 40) { windowAt = GargantuaFallView.windowAngle(); CosmosClientSmoke.capture("fall-window.png"); }
                if (t > 40 && !shotWindow && !CosmosClientSmoke.capturing()) {
                    BufferedImage image = JupiterSmoke.shot(game, "fall-window.png");
                    if (image != null) { shotWindow = true; window(image); }
                }
                if (t == 140) {
                    say("on the ride, 7 s in: stretching %.2f, tides %s g, the flash %.2f", GargantuaFallView.stretch(), GargantuaFallView.tidal() < 1 ? String.format(Locale.ROOT, "%.2e", GargantuaFallView.tidal()) : String.format(Locale.ROOT, "%,.0f", GargantuaFallView.tidal()), GargantuaFallView.flash());
                    if (!(GargantuaFallView.stretch() > 0.35)) fail("In the ride's last seconds the stretching must take the view: " + GargantuaFallView.stretch());
                    if (!(GargantuaFallView.tidal() > 100)) fail("In the ride's last seconds the tides must climb past a hundred g: " + GargantuaFallView.tidal());
                    CosmosClientSmoke.capture("fall-stretch.png");
                }
                if (t == 158) {
                    say("at the middle: the flash %.2f", GargantuaFallView.flash());
                    if (!(GargantuaFallView.flash() > 0.6)) fail("At the middle the flash must come: " + GargantuaFallView.flash());
                }
                if (t > GargantuaFall.RIDE_TICKS + 40 && !CosmosClientSmoke.capturing()) {
                    CosmosClientSmoke.server(GargantuaFallSmoke::outFacts);
                    outAt = ticks;
                    phase = 3;
                }
            }
            case 3 -> {
                if (outChecked && ticks == outAt + 20) CosmosClientSmoke.capture("fall-out.png");
                if (outChecked && ticks > outAt + 20 && !CosmosClientSmoke.capturing()) {
                    double[] f = outFacts;
                    say("after the ride: put out %d time(s), %.0f blocks from where it was to be (%.0f from the far mouth's middle), hovering %s, looking %.4f toward Gargantua",
                            (int) f[0], f[1], f[2], f[3] > 0 ? "yes" : "no", f[4]);
                    if (f[0] != 1) fail("At the end of the ride the player in creative must be put out once: " + f[0]);
                    if (!(f[1] < 200)) fail("The player in creative must be put out beside the far mouth: " + f[1] + " blocks off");
                    if (f[3] == 0) fail("Put out, the player in creative must hover");
                    if (!(f[4] > 0.99)) fail("Put out, the player in creative must look back at Gargantua: " + f[4]);
                    next();
                }
                CosmosClientSmoke.require(ticks < outAt + 400, "The player in creative was never seen put out");
            }
            default -> { }
        }
    }
    private static void window(BufferedImage image) {
        double fov = HyperdriveSmoke.shownFov();
        double radius = image.getHeight() / 2.0 * Math.tan(windowAt) / Math.tan(Math.toRadians(fov) / 2);
        double cx = image.getWidth() / 2.0, cy = image.getHeight() / 2.0;
        double ring = 0, count = 0;
        for (int i = 0; i < 360; i += 3) {
            double a = Math.toRadians(i), best = 0;
            for (double k = 0.85; k <= 1.35; k += 0.02)
                best = Math.max(best, JupiterSmoke.mean(image, new double[] {cx + Math.cos(a) * radius * k, cy + Math.sin(a) * radius * k}, 1.5));
            ring += best;
            count++;
        }
        ring /= count;
        double left = JupiterSmoke.mean(image, new double[] {image.getWidth() * 0.06, cy}, 8), right = JupiterSmoke.mean(image, new double[] {image.getWidth() * 0.94, cy}, 8);
        say("fall-window.png: the way out %.1f degrees wide each way (%.0f px), the ring %.1f bright (of 255), the hole's dark beside it %.1f and %.1f", Math.toDegrees(windowAt), radius, ring, left, right);
        if (!(ring > 70)) fail("On the ride the way out must be ringed bright: " + ring);
        if (!(left < 30 && right < 30)) fail("On the ride the hole must be dark round the way out: " + left + ", " + right);
    }
    private static void outFacts(ServerPlayer player) {
        long now = player.level().getGameTime();
        Vec3 at = SpaceFrame.toTrue(player.position(), now);
        double off = at.distanceTo(GargantuaFall.outPlace(now)), mouth = at.distanceTo(CelestialBodies.FAR_WORMHOLE.center(now));
        double facing = player.getLookAngle().dot(Gargantua.ORIGIN.subtract(at).normalize());
        outFacts = new double[] {GargantuaFall.putOut - putOutBefore, off, mouth, player.getAbilities().flying ? 1 : 0, facing};
        outChecked = true;
    }

    private static void clip(Minecraft game) {
        if (ticks == 1) {
            coursesBefore = SpaceCarry.courses;
            ridesBefore = GargantuaFallView.rides;
            command(String.format(Locale.ROOT, "cosmos gargantua %.6f", 1 + 50_000 / Gargantua.HORIZON));
            return;
        }
        var player = game.player;
        long time = game.level.getGameTime();
        switch (phase) {
            case 0 -> {
                if (game.level.dimension().equals(CelestialBodies.SPACE) && SpaceCarry.courses > coursesBefore) {
                    tookUpAt = ticks;
                    game.options.hideGui = true;
                    Vec3 down = Gargantua.ORIGIN.subtract(CosmosClientSmoke.truly(player.position(), time)).normalize();
                    Vec3 side = down.cross(new Vec3(0, 1, 0)).normalize();
                    Vec3 look = down.scale(Math.cos(Math.toRadians(70))).add(side.scale(Math.sin(Math.toRadians(70))));
                    player.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
                    player.setXRot((float) Math.toDegrees(-Math.asin(Math.clamp(look.y, -1, 1))));
                    FrameGrabber.start(game, PlanetShape.round() ? "fall-round" : "fall-cube", 1280);
                    phase = 1;
                }
                CosmosClientSmoke.require(ticks < 900, "The clip: the player was never put on the course");
            }
            case 1 -> {
                if (GargantuaFallView.rides > ridesBefore) { rideAt = ticks; phase = 2; }
                CosmosClientSmoke.require(ticks < tookUpAt + 20 * 30, "The clip: the player never crossed Gargantua's horizon");
            }
            case 2 -> {
                if (ticks > rideAt + GargantuaFall.RIDE_TICKS + 40) {
                    int frames = FrameGrabber.stop();
                    game.options.hideGui = false;
                    say("the clip: %d frames", frames);
                    if (frames < 200) fail("The clip took too few frames: " + frames);
                    step = 2;
                    next();
                }
            }
            default -> { }
        }
    }

    private static void survivalFall(Minecraft game) {
        if (ticks == 1) {
            coursesBefore = SpaceCarry.courses;
            ridesBefore = GargantuaFallView.rides;
            spaghettifiedBefore = GargantuaFall.spaghettified;
            dead = false;
            deathKey = deathText = null;
            CosmosClientSmoke.server(player -> {
                player.setGameMode(GameType.SURVIVAL);
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), "cosmos gargantua 1.01");
            });
            return;
        }
        switch (phase) {
            case 0 -> {
                if (game.level.dimension().equals(CelestialBodies.SPACE) && SpaceCarry.courses > coursesBefore) phase = 1;
                CosmosClientSmoke.require(ticks < 900, "/cosmos gargantua 1.01: the player was never put on its course");
            }
            case 1 -> {
                if (GargantuaFallView.rides > ridesBefore) { rideAt = ticks; phase = 2; }
                CosmosClientSmoke.require(ticks < 900, "In survival the player never crossed Gargantua's horizon");
            }
            case 2 -> {
                if (dead && deadAt == 0) {
                    deadAt = ticks;
                    double after = (deadAt - rideAt) / 20.0;
                    say("in survival: dead %.2f s after crossing: %s (%s); spaghettified %d", after, deathText, deathKey, GargantuaFall.spaghettified - spaghettifiedBefore);
                    if (!"death.attack.beyondthecosmos.spaghettified".equals(deathKey)) fail("In survival the ride must end spaghettified: " + deathKey + " (" + deathText + ")");
                    if (!(Math.abs(after - GargantuaFall.RIDE_SECONDS) < 1.5)) fail("In survival the player must die at the end of the ride, " + GargantuaFall.RIDE_SECONDS + " s on: " + after);
                    phase = 3;
                }
                CosmosClientSmoke.require(ticks < rideAt + 20 * 20, "In survival the player was never spaghettified");
            }
            case 3 -> {
                if (game.screen instanceof DeathScreen && ticks > deadAt + 30) {
                    game.player.respawn();
                    game.setScreen(null);
                }
                if (ticks > deadAt + 40 && game.player.isAlive() && !(game.screen instanceof DeathScreen) && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    CosmosClientSmoke.server(player -> player.setGameMode(GameType.CREATIVE));
                    say("respawned on Earth");
                    deadAt = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < deadAt + 900, "After being spaghettified the player never respawned");
            }
            default -> { }
        }
    }

    private static void seenFrozen(Minecraft game) {
        if (ticks == 1) {
            ghostsBefore = GargantuaFallView.ghostsSeen;
            checkedGhost = checkedRed = false;
            ghostSeen = null;
            CosmosClientSmoke.server(player -> {
                long now = player.level().getGameTime();
                Vec3 way = CosmosCommand.fallWay(now);
                frozeAtTrue = Gargantua.ORIGIN.add(way.scale(Gargantua.HORIZON));
                Vec3 eye = frozeAtTrue.add(way.scale(30));
                CosmosClientSmoke.lookTrue(player, eye, frozeAtTrue.add(0, 0.9, 0));
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
            return;
        }
        if (ticks == 80) CosmosClientSmoke.server(player -> {
            var space = player.server.getLevel(CelestialBodies.SPACE);
            long now = space.getGameTime();
            frozen = FakePlayerFactory.get(space, new GameProfile(UUID.randomUUID(), "Frozen"));
            Vec3 local = SpaceFrame.toLocal(frozeAtTrue, player.position(), now);
            frozen.absMoveTo(local.x, local.y, local.z, player.getYRot() + 180, 0);
            GargantuaFall.crossed(frozen, frozeAtTrue, now);
        });
        if (frozeAt == 0 && GargantuaFallView.ghostsSeen > ghostsBefore) {
            frozeAt = ticks;
            say("another player froze at the horizon %.1f blocks below: %d figure(s) seen", 30.0, GargantuaFallView.ghosts());
            if (GargantuaFallView.ghosts() != 1) fail("Another player crossing near must be seen frozen there: " + GargantuaFallView.ghosts());
        }
        if (frozeAt > 0) {
            int t = ticks - frozeAt;
            if (t == 20) CosmosClientSmoke.capture("fall-ghost.png");
            if (t > 20 && !checkedGhost && !CosmosClientSmoke.capturing()) {
                BufferedImage image = JupiterSmoke.shot(game, "fall-ghost.png");
                if (image != null) {
                    checkedGhost = true;
                    ghostSeen = JupiterSmoke.onScreen(game, frozeAtTrue.add(0, 0.9, 0), 0.9);
                    int[] rgb = colour(image, ghostSeen);
                    ghostFirstRed = rgb[0];
                    say("fall-ghost.png: the frozen figure at %.0f, %.0f (%.0f px tall), there %d %d %d", ghostSeen[0], ghostSeen[1], ghostSeen[2] * 2, rgb[0], rgb[1], rgb[2]);
                    if (!(rgb[0] + rgb[1] + rgb[2] > 120)) fail("The frozen figure must be seen where it crossed: " + rgb[0] + " " + rgb[1] + " " + rgb[2]);
                }
            }
            if (t == 120) CosmosClientSmoke.capture("fall-ghost-red.png");
            if (t > 120 && !checkedRed && !CosmosClientSmoke.capturing()) {
                BufferedImage image = JupiterSmoke.shot(game, "fall-ghost-red.png");
                if (image != null && ghostSeen != null) {
                    checkedRed = true;
                    int[] rgb = colour(image, JupiterSmoke.onScreen(game, frozeAtTrue.add(0, 0.9, 0), 0.9));
                    say("fall-ghost-red.png: six seconds on, the figure %d %d %d", rgb[0], rgb[1], rgb[2]);
                    if (!(rgb[0] > 1.6 * Math.max(rgb[1], rgb[2]) && rgb[0] > 25)) fail("Frozen at the horizon, the figure's light must redden (and the shift toward blue must leave it be): " + rgb[0] + " " + rgb[1] + " " + rgb[2]);
                }
            }
            if (t == 20 * (int) GargantuaFallView.GHOST_SECONDS + 40) {
                say("after %.0f s: %d figure(s) seen", GargantuaFallView.GHOST_SECONDS + 2, GargantuaFallView.ghosts());
                if (GargantuaFallView.ghosts() != 0) fail("A frozen figure must be gone after " + GargantuaFallView.GHOST_SECONDS + " s: " + GargantuaFallView.ghosts());
                CosmosClientSmoke.server(player -> { if (frozen != null) GargantuaFall.tick(frozen); });
                frozeAt = 0;
                next();
            }
        }
        CosmosClientSmoke.require(ticks < 1400, "Another player crossing near was never seen frozen");
    }
    private static int[] colour(BufferedImage image, double[] at) {
        long r = 0, g = 0, b = 0;
        int count = 0, half = (int) Math.max(3, Math.min(12, at[2] * 0.6));
        for (int y = (int) at[1] - half; y <= at[1] + half; y++) for (int x = (int) at[0] - half / 3; x <= at[0] + half / 3; x++) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) continue;
            int rgb = image.getRGB(x, y);
            int pr = (rgb >> 16) & 255, pg = (rgb >> 8) & 255, pb = rgb & 255;
            if (pr + pg + pb < 30) continue;
            r += pr; g += pg; b += pb; count++;
        }
        return count == 0 ? new int[] {0, 0, 0} : new int[] {(int) (r / count), (int) (g / count), (int) (b / count)};
    }

    private static void command(String command) {
        CosmosClientSmoke.server(player -> player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command));
    }
    private static boolean finish() {
        System.out.println("COSMOS_SMOKE: gargantuafall: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Falling into Gargantua: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0;
        System.out.println("COSMOS_SMOKE: gargantuafall step " + step);
    }
    private static void say(String format, Object... args) { System.out.println("COSMOS_SMOKE: gargantuafall: " + String.format(Locale.ROOT, format, args)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: gargantuafall FAILURE: " + what);
    }

    private GargantuaFallSmoke() {}
}
