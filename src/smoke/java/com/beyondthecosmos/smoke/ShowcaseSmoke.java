package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.PlanetShapeScreen;
import com.beyondthecosmos.client.space.PlanetShowcase;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.VoxelPlanets;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.SpaceTravel;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** The choice of planets a new world asks for and the two Earths it shows. */
public final class ShowcaseSmoke {
    private static final boolean REALISTIC = "showcase-realistic".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final PlanetShape CHOSEN = REALISTIC ? PlanetShape.ROUND : PlanetShape.CUBE;
    private static final PlanetShape[] BOTH = {PlanetShape.ROUND, PlanetShape.CUBE};
    private static final int TURNS = Integer.getInteger("beyondthecosmos.smoke.showcaseTurns", 8);
    private record Size(int width, int height, int scale) {}
    private static final List<Size> SIZES = List.of(new Size(1600, 900, 2), new Size(1600, 900, 1), new Size(854, 480, 0), new Size(640, 480, 0),
            new Size(960, 960, 0));

    private static final List<String> problems = Collections.synchronizedList(new ArrayList<>());
    private static int step, ticks, turn, size;
    private static long changed;
    private static boolean answered, scaled;
    private static int launchedWidth, launchedHeight;
    private static @Nullable NativeImage gameEarth;
    private static final int[] nights = new int[2];

    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: showcase: " + String.format(Locale.ROOT, format, values)); }
    private static void expect(boolean right, String format, Object... values) {
        CosmosClientSmoke.CHECKS.incrementAndGet();
        if (right) return;
        String problem = String.format(Locale.ROOT, format, values);
        problems.add(problem);
        System.out.println("COSMOS_SMOKE: showcase: NOT RIGHT: " + problem);
    }
    private static void go(int next) { step = next; ticks = 0; changed = CosmosClientSmoke.framesDrawn(); }
    private static boolean drawn() { return ticks >= 4 && CosmosClientSmoke.framesDrawn() >= changed + 3; }
    private static NativeImage shot(Minecraft game, String name) {
        NativeImage image = Screenshot.takeScreenshot(game.getMainRenderTarget());
        try {
            Path folder = Files.createDirectories(game.gameDirectory.toPath().resolve("screenshots"));
            image.writeToFile(folder.resolve("showcase-" + name + ".png"));
        } catch (IOException failed) {
            throw new AssertionError("COSMOS_SMOKE: showcase: could not keep the picture " + name, failed);
        }
        CosmosClientSmoke.CAPTURES.incrementAndGet();
        return image;
    }

    static void choose(Minecraft game) {
        if (answered || !(game.screen instanceof PlanetShapeScreen screen)) return;
        ticks++;
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    changed = CosmosClientSmoke.framesDrawn();
                    launchedWidth = game.getWindow().getWidth();
                    launchedHeight = game.getWindow().getHeight();
                    game.options.guiScale().set(0);
                    game.resizeDisplay();
                }
                CosmosClientSmoke.require(ticks < 400, "showcase: the two Earths never came up");
                if (!screen.settled()) return;
                say("both Earths up %.1f s after the screen opened; maps in: %d", ticks / 20.0, RoundPlanets.mapsLoaded());
                expect(ticks < 160, "The two Earths must come up within moments of the screen opening: %.1f s", ticks / 20.0);
                expect(PlanetShowcase.ready(), "The round Earth's maps must be in by then");
                go(1);
            }
            case 1 -> {
                if (!drawn()) return;
                shot(game, "1-open").close();
                hold(0);
                go(2);
            }
            case 2 -> {
                if (!drawn()) return;
                try (NativeImage image = shot(game, "2-turn-" + turn)) {
                    for (var shape : BOTH) judge(image, new Seen(screen, shape, PlanetShowcase.held, game.getWindow().getGuiScale()), shape, "turn " + turn);
                    judgeScreen(game, screen, image);
                }
                if (++turn < TURNS) { hold(turn); go(2); return; }

                expect(nights[0] == TURNS && nights[1] > 0, "The night side must be in view: at %d stages of the round Earth's turn, %d of the cube's", nights[0], nights[1]);
                hold(0);
                everySize(game);
                go(3);
                scaled = false;
            }
            case 3 -> {
                Size now = size < SIZES.size() ? SIZES.get(size) : new Size(launchedWidth, launchedHeight, 0);
                var window = game.getWindow();
                if (ticks == 1 && !scaled) GLFW.glfwSetWindowSize(window.getWindow(), now.width, now.height);
                if (!scaled) {
                    if ((window.getWidth() != now.width || window.getHeight() != now.height) && ticks < 40) return;
                    game.options.guiScale().set(now.scale);
                    game.resizeDisplay();
                    scaled = true;
                    ticks = 1;
                    changed = CosmosClientSmoke.framesDrawn();
                }
                if (!drawn()) return;
                scaled = false;
                if (size < SIZES.size()) {
                    try (NativeImage image = shot(game, "3-" + window.getWidth() + "x" + window.getHeight() + "-gui" + window.getGuiScaledWidth() + "x" + window.getGuiScaledHeight())) {
                        for (var shape : BOTH) judge(image, new Seen(screen, shape, PlanetShowcase.held, window.getGuiScale()), shape,
                                window.getWidth() + " x " + window.getHeight());
                        judgeScreen(game, screen, image);
                    }
                    size++;
                    go(3);
                    return;
                }
                PlanetShowcase.held = null;
                answered = true;
                go(4);
                button(screen, CHOSEN).onPress();
                say("chose %s planets", CHOSEN.key());
            }
            default -> {}
        }
    }
    private static void hold(int turn) {
        PlanetShowcase.held = null;
        PlanetShowcase.held = PlanetShowcase.after(turn * PlanetShowcase.TURN / TURNS);
    }
    private static Button button(PlanetShapeScreen screen, PlanetShape shape) {
        String label = words("choose_" + shape.key()).getString();
        for (var child : screen.children()) if (child instanceof Button button && button.getMessage().getString().equals(label)) return button;
        throw new AssertionError("COSMOS_SMOKE: showcase: the screen has no button " + label);
    }
    private static Component words(String key) { return Component.translatable("screen.beyondthecosmos.planets." + key); }

    private static final class Seen {
        final int left, top, width, height;
        final Vec3 eye, right, up, forward, sun;
        final Vec3 @Nullable [] axes;

        Seen(PlanetShapeScreen screen, PlanetShape shape, PlanetShowcase.Moment moment, double scale) {
            var layout = screen.layout();
            left = (int) Math.round(layout.windowLeft(shape) * scale);
            top = (int) Math.round(layout.windowTop() * scale);
            width = (int) Math.round((layout.windowLeft(shape) + layout.windowWidth()) * scale) - left;
            height = (int) Math.round((layout.windowTop() + layout.windowHeight()) * scale) - top;
            Vec3[] sums = PlanetShape.as(shape, () -> SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(moment.gameTime(), moment.dayTime(), () -> {
                var earth = CelestialBodies.EARTH;
                Vec3 centre = earth.center(moment.gameTime());
                var face = earth.faceFrame(CubeFace.values()[0], moment.gameTime());
                var view = PlanetShowcase.view(shape, moment);
                return new Vec3[] {view.eye().subtract(centre).scale(1 / earth.halfSize()), view.target().subtract(view.eye()).normalize(),
                        CelestialBodies.sunPosition(moment.gameTime()).subtract(centre).normalize(), face.up(), face.east(), face.north()};
            })));
            eye = sums[0];
            forward = sums[1];
            sun = sums[2];
            right = forward.cross(new Vec3(0, 1, 0)).normalize();
            up = right.cross(forward);
            axes = shape == PlanetShape.ROUND ? null : new Vec3[] {sums[3], sums[4], sums[5]};
        }
        @Nullable Vec3 meets(double px, double py, double size) {
            double each = 2 * Math.tan(Math.toRadians(PlanetShowcase.FIELD / 2)) / height;
            Vec3 way = forward.add(right.scale((px + 0.5 - left - width / 2.0) * each)).subtract(up.scale((py + 0.5 - top - height / 2.0) * each)).normalize();
            if (axes == null) {
                double b = -eye.dot(way), rest = b * b - eye.lengthSqr() + size * size;
                return rest < 0 ? null : eye.add(way.scale(b - Math.sqrt(rest)));
            }
            double in = Double.NEGATIVE_INFINITY, out = Double.POSITIVE_INFINITY;
            for (Vec3 axis : axes) {
                double from = eye.dot(axis), by = way.dot(axis);
                if (Math.abs(by) < 1.0E-9) by = 1.0E-9;
                double a = (-size - from) / by, b = (size - from) / by;
                in = Math.max(in, Math.min(a, b));
                out = Math.min(out, Math.max(a, b));
            }
            return in > out ? null : eye.add(way.scale(in));
        }
        boolean throughNight(double px, double py) {
            Vec3 in = meets(px, py, 1.11);
            return in != null && in.normalize().dot(sun) < -0.06;
        }
    }
    private static final class Mean {
        double sum;
        int count;
        void add(double value) { sum += value; count++; }
        double get() { return count == 0 ? Double.NaN : sum / count; }
    }
    private static final class Middle {
        final int[] of = new int[256];
        int count;
        void add(double light) { of[(int) light]++; count++; }
        int get() {
            int light = 0;
            for (int under = of[0]; light < 255 && under * 2 < count; under += of[++light]) {}
            return light;
        }
    }

    private static void judge(NativeImage image, Seen seen, PlanetShape shape, String at) {
        Mean day = new Mean(), low = new Mean(), setting = new Mean(), night = new Mean(), litBlue = new Mean(), litRed = new Mean(),
                space = new Mean(), cloud = new Mean();
        Middle darkAir = new Middle();
        int whole = 0, outline = 0, airSeen = 0;
        for (int py = seen.top; py < seen.top + seen.height; py++) for (int px = seen.left; px < seen.left + seen.width; px++) {
            int p = image.getPixelRGBA(px, py), r = p & 255, g = p >> 8 & 255, b = p >> 16 & 255;
            double light = (r + g + b) / 3.0;
            Vec3 ground = seen.meets(px, py, 1);
            if (ground != null) {
                whole++;
                if (seen.meets(px - 1, py, 1) == null || seen.meets(px + 1, py, 1) == null || seen.meets(px, py - 1, 1) == null || seen.meets(px, py + 1, 1) == null) outline++;
                if (seen.meets(px, py, 0.985) == null) continue;
                double sun = ground.normalize().dot(seen.sun);
                if (sun > 0.7) {
                    day.add(light);
                    cloud.add(Math.min(r, Math.min(g, b)) >= 165 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 45 ? 1 : 0);
                } else if (sun > 0.15 && sun < 0.35) low.add(light);
                else if (sun > 0 && sun < 0.06) setting.add(light);
                else if (sun < -0.12 && seen.throughNight(px, py)) night.add(light);
                continue;
            }
            if (b >= 60 && b > r * 1.15 && seen.meets(px, py, 1.11) != null) airSeen++;
            if (seen.meets(px, py, 1.013) != null) continue;
            Vec3 air = seen.meets(px, py, 1.035);
            if (air != null) {
                double sun = air.normalize().dot(seen.sun);
                if (sun > 0.35) { litBlue.add(b); litRed.add(r); }
                else if (sun < -0.12 && seen.throughNight(px, py)) darkAir.add(light);
            } else if (seen.meets(px, py, 1.25) == null) space.add(light);
        }
        int enough = Math.max(15, whole / 400), which = shape == PlanetShape.ROUND ? 0 : 1;
        boolean nightSeen = night.count >= enough, darkAirSeen = darkAir.count >= enough;
        double wide = 100.0 * airSeen / Math.max(1, outline) / seen.height;
        String name = "the " + shape.key() + " Earth, " + at;
        say("%s: high Sun %.0f, low %.0f, setting %.0f, night %s; air by day blue %.0f, red %.0f, %.2f wide, by night %s; clouds %.0f%%; space %.2f", name, day.get(), low.get(), setting.get(),
                nightSeen ? String.format(Locale.ROOT, "%.1f", night.get()) : "not in view", litBlue.get(), litRed.get(), wide,
                darkAirSeen ? String.valueOf(darkAir.get()) : "not in view", cloud.get() * 100, space.get());
        if (nightSeen) nights[which]++;

        expect(day.count >= enough && day.get() >= 60, "%s: its day side must be bright: %.1f of 255", name, day.get());
        expect(low.count >= enough && low.get() >= 0.35 * day.get(), "%s: its light must fall away softly toward the night: %.1f under a low Sun, %.1f under a high one", name, low.get(), day.get());
        expect(setting.count >= enough && setting.get() <= 0.65 * day.get(), "%s: it must be dim where the Sun sets: %.1f, %.1f under a high Sun", name, setting.get(), day.get());
        expect(!nightSeen || night.get() <= 3, "%s: its night side must be black: %.1f", name, night.get());
        expect(litBlue.count >= enough && litBlue.get() >= 20 && litBlue.get() > litRed.get() * 1.2, "%s: its blue air must stand off its sunlit edge: blue %.1f, red %.1f", name, litBlue.get(), litRed.get());
        expect(wide >= 0.4, "%s: its air must be wide enough to see: %.2f hundredths of the window's height over its outline", name, wide);
        expect(!darkAirSeen || darkAir.get() <= 3, "%s: no air may shine off its dark edge: %d", name, darkAir.get());
        expect(cloud.get() >= 0.03, "%s: clouds must lie over it: %.1f%% white", name, cloud.get() * 100);
        expect(space.count >= enough && space.get() <= 2, "%s: space must be black round it: %.2f", name, space.get());
    }

    private static void judgeScreen(Minecraft game, PlanetShapeScreen screen, NativeImage image) {
        var layout = screen.layout();
        String at = game.getWindow().getGuiScaledWidth() + " x " + game.getWindow().getGuiScaledHeight();
        var wrong = wrongWith(game, layout, game.getWindow().getGuiScaledWidth(), game.getWindow().getGuiScaledHeight());
        expect(wrong.isEmpty(), "%s", wrong);
        double scale = game.getWindow().getGuiScale();
        for (var shape : BOTH) {
            Button button = button(screen, shape);
            expect(button.getY() == layout.buttonTop() && button.getX() == layout.windowLeft(shape), "%s: the %s button must stand where the layout has it", at, shape.key());
            Mean light = new Mean();
            for (int y = (int) ((button.getY() + 6) * scale); y < (button.getY() + 14) * scale; y++)
                for (int x = (int) ((button.getX() + 4) * scale); x < (button.getX() + 14) * scale; x++) {
                    int p = image.getPixelRGBA(x, y);
                    light.add(((p & 255) + (p >> 8 & 255) + (p >> 16 & 255)) / 3.0);
                }
            expect(light.get() >= 85, "%s: the %s button must not be dimmed: %.0f of 255", at, shape.key(), light.get());
        }
    }
    private static void everySize(Minecraft game) {
        int sizes = 0, smallest = Integer.MAX_VALUE;
        var wrong = new ArrayList<String>();
        for (int width = 320; width <= 2560; width += width < 700 ? 7 : 93)
            for (int height = 240; height <= 1440; height += height < 400 ? 5 : 61, sizes++) {
                var layout = PlanetShapeScreen.layoutFor(game.font, width, height);
                wrong.addAll(wrongWith(game, layout, width, height));
                smallest = Math.min(smallest, layout.windowHeight());
            }
        say("laid out at %d sizes, 320 x 240 and up; Earth's windows %d high or more", sizes, smallest);
        expect(wrong.isEmpty(), "Laid out wrong in %d ways at %d sizes, such as: %s", wrong.size(), sizes, wrong.stream().limit(3).toList());
        expect(PlanetShapeScreen.layoutFor(game.font, 1, 1).windowHeight() == 0, "A screen shut to nothing must still be laid out");
    }
    private static List<String> wrongWith(Minecraft game, PlanetShapeScreen.Layout layout, int width, int height) {
        var wrong = new ArrayList<String>();
        int line = 9, inner = layout.windowWidth();
        if (layout.title() < 0 || layout.title() + line >= layout.subtitle() || layout.subtitle() + line >= layout.cardTop()) wrong.add("the title, the line under it and the cards touch");
        if (layout.roundLeft() < 0 || layout.roundLeft() + layout.cardWidth() >= layout.cubeLeft() || layout.cubeLeft() + layout.cardWidth() > width) wrong.add("the two cards are not side by side on the screen");
        if (layout.cardTop() + 8 + line >= layout.windowTop() || layout.windowTop() + layout.windowHeight() >= layout.wordsTop()
                || layout.wordsTop() + layout.wordsHeight() >= layout.buttonTop() || layout.buttonTop() + 20 >= layout.cardTop() + layout.cardHeight())
            wrong.add("a card's name, window, words and button touch");
        if (layout.cardTop() + layout.cardHeight() >= layout.credit() || layout.credit() + line > height) wrong.add("the credit is not under the cards and on the screen");
        if (layout.windowHeight() < 40) wrong.add("Earth has no window to be seen in");
        for (var shape : BOTH) {
            int lines = game.font.split(words(shape.key() + "_about"), inner).size();
            if (lines * 10 > layout.wordsHeight()) wrong.add("the " + shape.key() + " card's words have no room, " + lines + " lines");
            if (game.font.width(words(shape.key())) > inner || game.font.width(words("choose_" + shape.key())) > inner - 8) wrong.add("the " + shape.key() + " card's name or button is too wide for it");
        }
        for (String key : new String[] {"title", "subtitle", "credit"}) if (game.font.width(words(key)) > width) wrong.add("the " + key + " is too wide for the screen");
        wrong.replaceAll(what -> width + " x " + height + ": " + what + " (" + layout + ")");
        return wrong;
    }
    static boolean glance(Minecraft game) {
        ticks++;
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    RoundPlanets.loadEarth();
                    game.setScreen(new PlanetShapeScreen());
                }
                CosmosClientSmoke.require(ticks < 400 && game.screen instanceof PlanetShapeScreen, "showcase: the choice of planets never came up whole");
                if (!((PlanetShapeScreen) game.screen).settled()) return false;
                hold(0);
                go(1);
            }
            case 1 -> {
                if (!drawn()) return false;
                var screen = (PlanetShapeScreen) game.screen;
                try (NativeImage image = shot(game, "0-whole-smoke")) {
                    for (var shape : BOTH) judge(image, new Seen(screen, shape, PlanetShowcase.held, game.getWindow().getGuiScale()), shape, "as the screen opens");
                    judgeScreen(game, screen, image);
                }
                everySize(game);
                PlanetShowcase.held = null;
                game.setScreen(null);
                RoundPlanets.letEarthGo();
                go(2);
            }
            default -> {
                CosmosClientSmoke.require(ticks < 400, "showcase: the round Earth's maps must be let go again: " + RoundPlanets.mapsLoaded() + " in");
                if (ticks < 5 || RoundPlanets.mapsLoaded() > 0 && PlanetShape.current() == PlanetShape.CUBE) return false;
                CosmosClientSmoke.require(problems.isEmpty(), "showcase: " + problems.size() + " not right: " + String.join("; ", problems));
                return true;
            }
        }
        return false;
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 4 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.require(answered, "showcase: a fresh world must have asked for its planets");
                    expect(PlanetShape.current() == CHOSEN, "The player's game must have the planets chosen: %s", PlanetShape.current());
                    CosmosClientSmoke.server(player -> expect(PlanetShape.current() == CHOSEN && !PlanetShape.pending(), "The server must have the planets chosen: %s", PlanetShape.current()));
                }
                boolean settled = REALISTIC ? RoundPlanets.mapsLoaded() == RoundPlanets.mapCount() : RoundPlanets.mapsLoaded() == 0 && !VoxelPlanets.ready(CelestialBodies.EARTH);
                CosmosClientSmoke.require(ticks < (REALISTIC ? 3600 : 400), REALISTIC ? "showcase: the realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded()
                        : "showcase: the round Earth's maps must be let go in a cube world: " + RoundPlanets.mapsLoaded() + " in, its blocks " + VoxelPlanets.ready(CelestialBodies.EARTH));
                if (!settled || ticks < 10) return false;
                say("%d maps in %.1f s after the choice", RoundPlanets.mapsLoaded(), ticks / 20.0);
                go(5);
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    player.teleportTo(player.getX(), CelestialBodies.EARTH.exitAltitude() + 1, player.getZ());
                    SpaceTravel.launch(player, CelestialBodies.EARTH);
                });
                CosmosClientSmoke.require(ticks < 1200, "showcase: never got into space");
                if (ticks < 20 || !CosmosClientSmoke.ready(CelestialBodies.SPACE)) return false;
                game.options.fov().set((int) PlanetShowcase.FIELD);
                game.options.fovEffectScale().set(0.0);
                game.options.hideGui = true;
                CosmosClientSmoke.server(player -> {
                    double time = player.level().getGameTime();
                    var moment = new PlanetShowcase.Moment(time, CelestialBodies.dayTime(time));
                    var view = PlanetShowcase.view(CHOSEN, moment);
                    CosmosClientSmoke.lookTrue(player, view.eye(), view.target());
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                go(6);
            }
            case 6 -> {
                if (ticks < 80 || !drawn() || !CosmosClientSmoke.worldChecked()) return false;
                double time = game.level.getGameTime();
                gameEarth = shot(game, "4-space-" + CHOSEN.key());
                PlanetShowcase.held = new PlanetShowcase.Moment(time, CelestialBodies.dayTime(time));
                say("the game's own Earth at %.0f, day %.0f, field of view %d", time, PlanetShowcase.held.dayTime(), game.options.fov().get());
                game.options.hideGui = false;
                RoundPlanets.loadEarth();
                go(7);
            }
            case 7 -> {
                if (ticks == 1) game.setScreen(new PlanetShapeScreen());
                CosmosClientSmoke.require(ticks < 400 && game.screen instanceof PlanetShapeScreen, "showcase: the screen never came up a second time");
                var screen = (PlanetShapeScreen) game.screen;
                if (!screen.settled()) { changed = CosmosClientSmoke.framesDrawn(); return false; }
                if (!drawn()) return false;
                try (NativeImage image = shot(game, "5-window-" + CHOSEN.key())) {
                    double[] same = apart(image, new Seen(screen, CHOSEN, PlanetShowcase.held, game.getWindow().getGuiScale()), gameEarth);
                    PlanetShape other = CHOSEN == PlanetShape.ROUND ? PlanetShape.CUBE : PlanetShape.ROUND;
                    double[] wrong = apart(image, new Seen(screen, other, PlanetShowcase.held, game.getWindow().getGuiScale()), gameEarth);
                    say("the window's Earth against the game's own: %.2f of 255 apart, the worst square %.1f (the other shape's window: %.2f)", same[0], same[1], wrong[0]);
                    if (!CosmosClientSmoke.shaderPackRun()) {
                        expect(same[0] <= 2 && same[1] <= 40, "The window's Earth must be the game's own from the same place: %.2f of 255 apart, the worst square %.1f", same[0], same[1]);
                        expect(wrong[0] >= 10 * same[0], "(The other shape's must be far from it, or this tells nothing: %.2f against %.2f)", wrong[0], same[0]);
                    }
                }
                gameEarth.close();
                game.setScreen(null);
                PlanetShowcase.held = null;
                if (!REALISTIC) RoundPlanets.letEarthGo();
                game.options.fov().set(75);
                game.options.fovEffectScale().set(1.0);
                go(8);
            }
            case 8 -> {
                CosmosClientSmoke.require(ticks < 400, "showcase: the round Earth's maps must be let go again: " + RoundPlanets.mapsLoaded() + " in");
                if (ticks < 10 || !REALISTIC && RoundPlanets.mapsLoaded() > 0) return false;
                CosmosClientSmoke.require(problems.isEmpty(), "showcase: " + problems.size() + " not right: " + String.join("; ", problems));
                return true;
            }
            default -> {}
        }
        return false;
    }

    private static double[] apart(NativeImage image, Seen seen, NativeImage game) {
        int cell = Math.max(4, seen.height / 28);
        double grown = game.getHeight() / (double) seen.height;
        Mean all = new Mean();
        double worst = 0;
        for (int y = seen.top; y + cell <= seen.top + seen.height; y += cell) for (int x = seen.left; x + cell <= seen.left + seen.width; x += cell) {
            if (seen.meets(x + cell / 2.0, y + cell / 2.0, 1.06) == null) continue;
            double[] window = colour(image, x, y, x + cell, y + cell);
            double fromX = game.getWidth() / 2.0 + (x - seen.left - seen.width / 2.0) * grown, fromY = game.getHeight() / 2.0 + (y - seen.top - seen.height / 2.0) * grown;
            double[] own = colour(game, fromX, fromY, fromX + cell * grown, fromY + cell * grown);
            double apart = (Math.abs(window[0] - own[0]) + Math.abs(window[1] - own[1]) + Math.abs(window[2] - own[2])) / 3;
            all.add(apart);
            worst = Math.max(worst, apart);
        }
        return new double[] {all.get(), worst};
    }
    private static double[] colour(NativeImage image, double fromX, double fromY, double toX, double toY) {
        double[] sum = new double[3];
        int count = 0;
        for (int y = Math.max(0, (int) Math.round(fromY)); y < Math.min(image.getHeight(), Math.round(toY)); y++)
            for (int x = Math.max(0, (int) Math.round(fromX)); x < Math.min(image.getWidth(), Math.round(toX)); x++, count++) {
                int p = image.getPixelRGBA(x, y);
                sum[0] += p & 255;
                sum[1] += p >> 8 & 255;
                sum[2] += p >> 16 & 255;
            }
        for (int c = 0; c < 3; c++) sum[c] /= Math.max(1, count);
        return sum;
    }

    private ShowcaseSmoke() {}
}
