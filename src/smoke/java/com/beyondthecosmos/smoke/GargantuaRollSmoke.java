package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.PlanetShape;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

final class GargantuaRollSmoke {
    private static int step = -1, ticks;
    private static volatile float roll;
    private static boolean listening;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
                if (roll != 0) event.setRoll(event.getRoll() + roll);
            });
        }
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 0 -> {
                if (ticks == 1) { roll = 0; game.options.hideGui = true; place(true); }
                if (ticks == 120) CosmosClientSmoke.capture("roll-upright.png");
                if (ticks > 120 && !CosmosClientSmoke.capturing()) next();
            }
            case 1 -> {
                if (ticks == 1) roll = 180;
                if (ticks == 40) {
                    float seen = game.gameRenderer.getMainCamera().getRoll();
                    say("rolled: the camera's roll %.1f degrees", seen);
                    if (!(Math.abs(Math.abs(seen) - 180) < 0.5)) fail("The camera must carry the roll: " + seen);
                    CosmosClientSmoke.capture("roll-over.png");
                }
                if (ticks > 40 && !CosmosClientSmoke.capturing()) { roll = 0; next(); }
            }
            case 2 -> {
                if (ticks == 1) place(false);
                if (ticks == 120) CosmosClientSmoke.capture("roll-below.png");
                if (ticks > 120 && !CosmosClientSmoke.capturing()) next();
            }
            case 3 -> {
                if (ticks < 5) return false;
                game.options.hideGui = false;
                judge(game);
                System.out.println("COSMOS_SMOKE: gargantuaroll: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Gargantua seen upside down: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void place(boolean over) {
        CosmosClientSmoke.server(player -> {
            Vec3 side = new Vec3(0.6, 0, -0.8), up = GargantuaHazards.DISK_UP;
            side = side.subtract(up.scale(side.dot(up))).normalize();
            double far = 8 * Gargantua.HORIZON, tilt = Math.toRadians(over ? 9 : -9);
            Vec3 eye = Gargantua.ORIGIN.add(side.scale(far * Math.cos(tilt))).add(up.scale(far * Math.sin(tilt)));
            CosmosClientSmoke.lookTrue(player, eye, Gargantua.ORIGIN);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }

    private static void judge(Minecraft game) {
        BufferedImage upright = JupiterSmoke.shot(game, "roll-upright.png"), over = JupiterSmoke.shot(game, "roll-over.png"), below = JupiterSmoke.shot(game, "roll-below.png");
        if (upright == null || over == null || below == null) { fail("The three shots must be there"); return; }
        double[] a = arcs(upright), b = arcs(over), c = arcs(below);
        say("over and under the shadow (mean brightness of 255): upright %.1f / %.1f, rolled over %.1f / %.1f, from under the disk %.1f / %.1f", a[0], a[1], b[0], b[1], c[0], c[1]);
        boolean underBrighter = a[1] > a[0];
        if (!(Math.abs(a[0] - a[1]) > 0.25 * Math.max(a[0], a[1]))) fail("Upright, the shadow's two sides must differ (the disk's near side under it, its far side bent over it): " + a[0] + " over, " + a[1] + " under");
        if (!(Math.abs(b[0] - a[1]) < 0.15 * a[1] + 5 && Math.abs(b[1] - a[0]) < 0.15 * a[0] + 5))
            fail("Rolled over, the shadow's two sides must swap, the picture turned over: " + b[0] + " over, " + b[1] + " under (upright " + a[0] + ", " + a[1] + ")");
        if ((c[1] > c[0]) == underBrighter) fail("From under the disk, the shadow's two sides must swap, the picture mirrored: " + c[0] + " over, " + c[1] + " under");
        double turned = difference(over, upright, true), plain = difference(over, upright, false);
        say("the rolled shot against the upright one turned over: %.4f apart (block by block, of 1); against it as it is: %.4f", turned, plain);
        if (!(turned < 0.6 * plain && turned < 0.08)) fail("Rolled over, the picture must be the upright one turned over: " + turned + " apart, " + plain + " as it is");
    }
    private static double[] arcs(BufferedImage image) {
        double w = image.getWidth(), h = image.getHeight();
        double cx = w / 2, cy = h / 2;
        double over = 0, under = 0;
        int count = 0;
        for (double dy = 0.07; dy <= 0.2; dy += 0.0325) for (double dx = -0.08; dx <= 0.08; dx += 0.04) {
            over += JupiterSmoke.mean(image, new double[] {cx + dx * w, cy - dy * h}, 4);
            under += JupiterSmoke.mean(image, new double[] {cx + dx * w, cy + dy * h}, 4);
            count++;
        }
        return new double[] {over / count, under / count};
    }
    private static double difference(BufferedImage one, BufferedImage two, boolean turn) {
        int cols = 64, rows = 36;
        double sum = 0;
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            double first = block(one, i, j, cols, rows);
            double second = turn ? block(two, cols - 1 - i, rows - 1 - j, cols, rows) : block(two, i, j, cols, rows);
            sum += Math.abs(first - second);
        }
        return sum / (cols * rows) / 255.0;
    }
    private static double block(BufferedImage image, int i, int j, int cols, int rows) {
        int x0 = image.getWidth() * i / cols, x1 = image.getWidth() * (i + 1) / cols, y0 = image.getHeight() * j / rows, y1 = image.getHeight() * (j + 1) / rows;
        double sum = 0;
        int count = 0;
        for (int y = y0; y < y1; y += 2) for (int x = x0; x < x1; x += 2) {
            int rgb = image.getRGB(x, y);
            sum += (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }

    private static void next() {
        step++; ticks = 0;
        System.out.println("COSMOS_SMOKE: gargantuaroll step " + step);
    }
    private static void say(String format, Object... args) { System.out.println("COSMOS_SMOKE: gargantuaroll: " + String.format(Locale.ROOT, format, args)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: gargantuaroll FAILURE: " + what);
    }

    private GargantuaRollSmoke() {}
}
