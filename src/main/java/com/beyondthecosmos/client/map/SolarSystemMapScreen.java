package com.beyondthecosmos.client.map;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.MercuryOrbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.VenusOrbit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** The solar system map: the Sun. */
public final class SolarSystemMapScreen extends Screen {
    private static final MapWorld[] PLANETS = {MapWorld.MERCURY, MapWorld.VENUS, MapWorld.EARTH, MapWorld.MARS};
    private static final double MOON_RING = 0.62;
    private static final double EARTH_REACH = 30_000, PLANET_REACH = 8_000;
    private static final double RING_START = 1.6, RING_STEP = 0.9;
    private static final double TRUE_SCALE_FIT = MarsOrbit.marsRadius() * (1 + MarsOrbit.MARS_ECCENTRICITY), READABLE_FIT = RING_START + 3 * RING_STEP + 0.45;
    private static final double DEFAULT_PITCH = Math.toRadians(50);
    private static final Map<MapWorld, double[]> ORBITS = new EnumMap<>(MapWorld.class);
    private static final float[] STARS = stars();

    private static boolean trueScale;
    private static final SystemView VIEW = new SystemView();
    private static boolean viewSet;
    @Nullable private static MapWorld following = MapWorld.SUN;
    private static boolean followingYou;
    private static double goalDistance;
    @Nullable private static MapWorld selected;

    private int mapLeft, mapTop, mapRight, mapBottom, panelLeft, panelTop, panelRight, panelBottom;
    private Button modeButton, pointButton, backButton;
    private double gameTime;
    private long lastFrame;
    private final Map<MapWorld, double[]> at = new EnumMap<>(MapWorld.class);
    private final Map<MapWorld, float[]> drawn = new EnumMap<>(MapWorld.class);
    @Nullable private float[] playerAt;
    private final List<String> panelText = new ArrayList<>();
    private final List<int[]> rows = new ArrayList<>();
    private double panelScroll;
    private int panelContent, panelVisible;
    private double pressX, pressY;
    private int pressButton = -1;
    private boolean dragging;
    private long lastClick;
    @Nullable private MapWorld lastClicked;
    private final double[] knots = new double[4];

    public SolarSystemMapScreen() { super(Component.translatable("map.beyondthecosmos.title")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        ORBITS.clear();
        int panelWidth = Math.clamp(width * 32 / 100, 150, 220);
        panelRight = width - 6; panelLeft = panelRight - panelWidth; panelTop = 22; panelBottom = height - 6;
        mapLeft = 6; mapRight = panelLeft - 6; mapTop = 22; mapBottom = height - 30;
        if (!viewSet) defaultView();
        int y = height - 26;
        float share = Math.min(1, (mapRight - mapLeft) / 270f);
        int modeWidth = Math.round(108 * share), centreWidth = Math.round(86 * share), resetWidth = Math.round(70 * share);
        modeButton = addRenderableWidget(Button.builder(modeLabel(), button -> {
            trueScale = !trueScale;
            defaultView();
            button.setMessage(modeLabel());
        }).bounds(mapLeft, y, modeWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("map.beyondthecosmos.centre_me"), button -> {
            following = null; followingYou = true;
            goalDistance = trueScale ? 60_000 : 2.2;
        }).bounds(mapLeft + modeWidth + 3, y, centreWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("map.beyondthecosmos.reset"), button -> defaultView())
                .bounds(mapLeft + modeWidth + centreWidth + 6, y, resetWidth, 20).build());
        pointButton = addRenderableWidget(Button.builder(Component.empty(), button -> togglePointer())
                .bounds(panelLeft + 6, panelBottom - 48, panelWidth - 12, 20).build());
        backButton = addRenderableWidget(Button.builder(Component.translatable("map.beyondthecosmos.back"), button -> select(null))
                .bounds(panelLeft + 6, panelBottom - 26, panelWidth - 12, 20).build());
        updateButtons();
    }
    private static Component modeLabel() {
        return Component.translatable(trueScale ? "map.beyondthecosmos.mode.true" : "map.beyondthecosmos.mode.readable");
    }
    private static void defaultView() {
        VIEW.yaw = 0;
        VIEW.pitch = DEFAULT_PITCH;
        VIEW.distance = goalDistance = fitDistance();
        VIEW.focusX = VIEW.focusY = VIEW.focusZ = 0;
        following = MapWorld.SUN;
        followingYou = false;
        viewSet = true;
    }
    private static double fitDistance() {
        return (trueScale ? TRUE_SCALE_FIT : READABLE_FIT) * 0.98 / Math.tan(SystemView.FOV / 2);
    }
    private void updateButtons() {
        var target = WorldPointer.target();
        backButton.visible = selected != null;
        pointButton.visible = selected != null || target != null;
        pointButton.setMessage(selected == null || target == selected ? Component.translatable("map.beyondthecosmos.stop")
                : Component.translatable("map.beyondthecosmos.point", selected.calledName()));
    }
    private void togglePointer() {
        WorldPointer.point(selected == null || WorldPointer.target() == selected ? null : selected);
        updateButtons();
    }
    private void select(@Nullable MapWorld world) {
        selected = world;
        panelScroll = 0;
        updateButtons();
    }

    private record Place(@Nullable Vec3 space, @Nullable CelestialBody on, Vec3 heading) {}
    private Place place(float partialTick) {
        var player = minecraft.player;
        var dimension = minecraft.level.dimension();
        Vec3 feet = player.getPosition(partialTick), look = player.getViewVector(partialTick);
        if (dimension.equals(CelestialBodies.SPACE)) return new Place(SpaceFrame.toTrue(feet, gameTime), null, look);
        CelestialBody on = dimension.equals(Level.OVERWORLD) ? CelestialBodies.EARTH : CelestialBodies.forSurface(dimension).orElse(null);
        if (on == null) return new Place(null, null, look);
        return new Place(on.spacePosition(feet, gameTime), on, on.frameAt(feet.x, feet.z, gameTime).toSpace(look));
    }

    private double[] onMap(Vec3 fromSun) {
        return trueScale ? new double[] {fromSun.x, fromSun.y, fromSun.z} : readable(fromSun);
    }
    private double[] readable(Vec3 fromSun) {
        double r = Math.hypot(fromSun.x, fromSun.z), ring = ring(r), k0 = r < 1 ? 0 : ring / r;
        double[] far = {fromSun.x * k0, fromSun.y * k0, fromSun.z * k0};
        for (var world : PLANETS) {
            Vec3 at = world.fromSun(gameTime);
            double dx = fromSun.x - at.x, dy = fromSun.y - at.y, dz = fromSun.z - at.z, d = Math.hypot(dx, dz);
            double reach = world == MapWorld.EARTH ? EARTH_REACH : PLANET_REACH;
            if (d >= reach) continue;
            double k = world == MapWorld.EARTH ? MOON_RING / CelestialBodies.MOON_ORBIT_RADIUS : 0.3 / PLANET_REACH;
            double length = Math.hypot(at.x, at.z), home = ring(length) / length;
            double[] near = {at.x * home + dx * k, at.y * home + dy * k, at.z * home + dz * k};
            double blend = Math.clamp((d / reach - 0.6) / 0.4, 0, 1);
            blend = blend * blend * (3 - 2 * blend);
            return new double[] {near[0] + (far[0] - near[0]) * blend, near[1] + (far[1] - near[1]) * blend, near[2] + (far[2] - near[2]) * blend};
        }
        return far;
    }
    private double ring(double r) {
        double lastR = 0, lastRing = 0;
        for (int i = 0; i < 4; i++) {
            if (r <= knots[i]) return lastRing + (r - lastR) / (knots[i] - lastR) * (ringRadius(i) - lastRing);
            lastR = knots[i]; lastRing = ringRadius(i);
        }
        return ringRadius(3) + (r - knots[3]) / (knots[3] - knots[2]) * RING_STEP;
    }
    public static double ringRadius(int planet) { return RING_START + RING_STEP * planet; }
    private static double[] orbit(MapWorld world) {
        return ORBITS.computeIfAbsent(world, w -> {
            long year = switch (w) {
                case MERCURY -> MercuryOrbit.mercuryYear();
                case VENUS -> VenusOrbit.venusYear();
                case MARS -> MarsOrbit.marsYear();
                default -> MarsOrbit.earthYear();
            };
            int count = 360;
            double[] path = new double[3 * count];
            for (int i = 0; i < count; i++) {
                Vec3 point = w.fromSun((double) year * i / count);
                path[3 * i] = point.x; path[3 * i + 1] = point.y; path[3 * i + 2] = point.z;
            }
            return path;
        });
    }
    private static double readableHalf(MapWorld world) {
        return switch (world) {
            case SUN -> 0.5; case MERCURY -> 0.15; case VENUS -> 0.21; case EARTH -> 0.22; case MOON -> 0.11; default -> 0.18;
        };
    }
    private static float leastHalf(MapWorld world) { return world == MapWorld.SUN ? 5 : world == MapWorld.MOON ? 2.2f : 3; }

    @Override public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null || minecraft.player == null) return;
        gameTime = minecraft.level.getGameTime() + (double) partialTick;
        for (int i = 0; i < 4; i++) {
            Vec3 point = PLANETS[i].fromSun(gameTime);
            knots[i] = Math.hypot(point.x, point.z);
        }
        updateButtons();
        gui.fill(0, 0, width, height, 0xFF050911);
        var place = place(partialTick);
        header(gui);
        map(gui, mouseX, mouseY, place);
        panel(gui, mouseX, mouseY, place);
    }

    private void header(GuiGraphics gui) {
        Component title = Component.translatable("map.beyondthecosmos.title");
        gui.drawString(font, title, mapLeft + 2, 8, 0xAECFE6);
        long day = (long) Math.floor(gameTime / CelestialBodies.DAY_TICKS);
        long yearDays = Math.max(1, Math.round(MarsOrbit.earthYear() / (double) CelestialBodies.DAY_TICKS));
        Component date = Component.translatable("map.beyondthecosmos.date", day / yearDays + 1, day % yearDays + 1);
        int dateX = mapLeft + 2 + font.width(title) + 10;
        gui.drawString(font, date, dateX, 8, 0x8DABBE);
        Component hint = Component.translatable("map.beyondthecosmos.hint");
        int hintX = mapRight - font.width(hint);
        if (hintX > dateX + font.width(date) + 10) gui.drawString(font, hint, hintX, 8, 0x5F7787);
    }

    private void follow(@Nullable double[] you) {
        long now = Util.getNanos();
        double seconds = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        double ease = 1 - Math.exp(-seconds * 7);
        double[] goal = followingYou ? you : following != null ? at.get(following) : null;
        if (goal != null) {
            VIEW.focusX += (goal[0] - VIEW.focusX) * ease;
            VIEW.focusY += (goal[1] - VIEW.focusY) * ease;
            VIEW.focusZ += (goal[2] - VIEW.focusZ) * ease;
        }
        if (goalDistance > 0) VIEW.distance = Math.exp(Math.log(VIEW.distance) + (Math.log(goalDistance) - Math.log(VIEW.distance)) * ease);
    }

    private void map(GuiGraphics gui, int mouseX, int mouseY, Place place) {
        gui.fill(mapLeft - 1, mapTop - 1, mapRight + 1, mapBottom + 1, 0xFF1C2A3A);
        gui.fill(mapLeft, mapTop, mapRight, mapBottom, 0xFF03060D);
        gui.enableScissor(mapLeft, mapTop, mapRight, mapBottom);
        drawn.clear();
        playerAt = null;
        float pixel = MapDraw.pixel();
        for (var world : MapWorld.values()) at.put(world, onMap(world.fromSun(gameTime)));
        double[] you = place.space() == null ? null : onMap(place.space().subtract(CelestialBodies.sunPosition(gameTime)));
        follow(you);
        VIEW.frame(mapLeft, mapTop, mapRight - mapLeft, mapBottom - mapTop);
        stars(gui);
        if (trueScale) {
            for (var world : PLANETS) path(gui, orbit(world), 0, 0, 0, 0x88000000 | world.colour());
            double[] earth = at.get(MapWorld.EARTH);
            path(gui, moonOrbit(), earth[0], earth[1], earth[2], 0x78000000 | MapWorld.MOON.colour());
        } else {
            for (int i = 0; i < 4; i++) path(gui, circle(ringRadius(i)), 0, 0, 0, 0x88000000 | PLANETS[i].colour());
            double[] earth = at.get(MapWorld.EARTH);
            path(gui, circle(MOON_RING), earth[0], earth[1], earth[2], 0x78000000 | MapWorld.MOON.colour());
        }
        var halves = new EnumMap<MapWorld, Double>(MapWorld.class);
        for (var world : MapWorld.values()) {
            double[] p = at.get(world);
            float[] screen = VIEW.project(p[0], p[1], p[2]);
            if (screen == null) continue;
            double perUnit = VIEW.pixelsPerUnit(screen[2]);
            double half = Math.max(trueScale ? world.halfSize() : readableHalf(world), leastHalf(world) / perUnit);
            halves.put(world, half);
            drawn.put(world, new float[] {screen[0], screen[1], (float) (half * perUnit)});
        }
        float[] sun = drawn.get(MapWorld.SUN);
        if (sun != null) MapDraw.glow(gui, sun[0], sun[1], Math.max(sun[2] * 3.4f, 16), 0x90FFC860);
        VIEW.draw3d(() -> {
            for (var world : MapWorld.values()) {
                Double half = halves.get(world);
                if (half == null) continue;
                double[] p = at.get(world);
                var body = world.body();
                if (body == null && MapSun.draw(VIEW.view, p[0] - VIEW.focusX, p[1] - VIEW.focusY, p[2] - VIEW.focusZ, half, gameTime)) continue;
                Vec3 toSun = body == null ? null : (body == CelestialBodies.MERCURY ? CelestialBodies.mercurySunPosition(gameTime)
                        : CelestialBodies.sunPosition(gameTime)).subtract(body.center(gameTime)).normalize();
                SystemView.cube(VIEW.view, world, face -> body == null ? face.frame() : body.faceFrame(face, gameTime),
                        p[0] - VIEW.focusX, p[1] - VIEW.focusY, p[2] - VIEW.focusZ, half, toSun);
            }
        });
        float[] youShown = you == null ? null : VIEW.project(you[0], you[1], you[2]);
        var target = WorldPointer.target();
        if (youShown != null && target != null && (place.on() == null || target.body() != place.on()) && drawn.containsKey(target)) {
            float[] to = drawn.get(target);
            MapDraw.line(gui, youShown[0], youShown[1], to[0], to[1], 1.5f * pixel, 0x70000000 | target.colour());
        }
        MapWorld hover = insideMap(mouseX, mouseY) && pressButton < 0 ? worldAt(mouseX, mouseY) : null;
        if (selected != null && drawn.containsKey(selected)) {
            float[] d = drawn.get(selected);
            MapDraw.ring(gui, d[0], d[1], d[2] * 1.5f + 3, 2 * pixel, 0xFF000000 | selected.colour());
        }
        if (hover != null && hover != selected) {
            float[] d = drawn.get(hover);
            MapDraw.ring(gui, d[0], d[1], d[2] * 1.5f + 3, 1.5f * pixel, 0x90FFFFFF);
        }
        labels(gui);
        if (place.space() == null)
            gui.drawCenteredString(font, Component.translatable("map.beyondthecosmos.not_here"), Math.round((mapLeft + mapRight) / 2f), mapBottom - 14, 0x8DABBE);
        else if (youShown != null) you(gui, youShown, you, place);
        if (trueScale) scaleBar(gui);
        else gui.drawString(font, Component.translatable("map.beyondthecosmos.readable_note"), mapLeft + 5, mapBottom - 12, 0x5F7787);
        gui.disableScissor();
    }
    private static double[] circle(double radius) {
        int count = 120;
        double[] path = new double[3 * count];
        for (int i = 0; i < count; i++) {
            double a = i * 2 * Math.PI / count;
            path[3 * i] = radius * Math.cos(a); path[3 * i + 2] = radius * Math.sin(a);
        }
        return path;
    }
    private double[] moonOrbit() {
        int count = 120;
        double[] path = new double[3 * count];
        for (int i = 0; i < count; i++) {
            Vec3 point = CelestialBodies.MOON.center(gameTime + (double) CelestialBodies.moonMonth() * i / count).subtract(CelestialBodies.EARTH.center(gameTime));
            path[3 * i] = point.x; path[3 * i + 1] = point.y; path[3 * i + 2] = point.z;
        }
        return path;
    }
    private void path(GuiGraphics gui, double[] xyz, double x, double y, double z, int argb) {
        int count = xyz.length / 3;
        float[] segments = new float[4 * count];
        int drawn = 0;
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            float[] line = VIEW.projectSegment(xyz[3 * i] + x, xyz[3 * i + 1] + y, xyz[3 * i + 2] + z, xyz[3 * j] + x, xyz[3 * j + 1] + y, xyz[3 * j + 2] + z);
            if (line == null) continue;
            System.arraycopy(line, 0, segments, 4 * drawn++, 4);
        }
        MapDraw.segments(gui, segments, drawn, 1.5f * MapDraw.pixel(), argb);
    }
    private static float[] stars() {
        var random = new Random(20261027L);
        float[] stars = new float[4 * 900];
        for (int i = 0; i < 900; i++) {
            double x, y, z, length;
            do { x = random.nextDouble() * 2 - 1; y = random.nextDouble() * 2 - 1; z = random.nextDouble() * 2 - 1; length = Math.sqrt(x * x + y * y + z * z); }
            while (length > 1 || length < 0.1);
            stars[4 * i] = (float) (x / length); stars[4 * i + 1] = (float) (y / length); stars[4 * i + 2] = (float) (z / length);
            stars[4 * i + 3] = (float) Math.pow(random.nextDouble(), 2.2);
        }
        return stars;
    }
    private void stars(GuiGraphics gui) {
        float pixel = MapDraw.pixel();
        int count = STARS.length / 4;
        float[] xys = new float[3 * count];
        int[] colours = new int[count];
        int shown = 0;
        for (int i = 0; i < count; i++) {
            float[] p = VIEW.projectDirection(STARS[4 * i], STARS[4 * i + 1], STARS[4 * i + 2]);
            if (p == null) continue;
            float brightness = STARS[4 * i + 3];
            xys[3 * shown] = p[0]; xys[3 * shown + 1] = p[1]; xys[3 * shown + 2] = (brightness > 0.85f ? 2 : 1) * pixel;
            colours[shown++] = (30 + (int) (brightness * 150)) << 24 | 0xDDE6FF;
        }
        MapDraw.dots(gui, Arrays.copyOf(xys, 3 * shown), Arrays.copyOf(colours, shown));
    }
    private void labels(GuiGraphics gui) {
        var placed = new ArrayList<int[]>();
        for (var world : new MapWorld[] {MapWorld.SUN, MapWorld.EARTH, MapWorld.MARS, MapWorld.VENUS, MapWorld.MERCURY, MapWorld.MOON}) {
            float[] d = drawn.get(world);
            if (d == null) continue;
            Component name = world.displayName();
            int w = font.width(name), x = Math.round(d[0]), y = Math.round(d[1]), r = Math.round(d[2]) + 1;
            int[][] spots = {{x + r + 4, y - 4}, {x - r - 4 - w, y - 4}, {x - w / 2, y + r + 3}, {x - w / 2, y - r - 12}};
            for (int[] spot : spots) {
                int[] box = {spot[0] - 1, spot[1] - 1, spot[0] + w + 1, spot[1] + 9};
                boolean clear = true;
                for (int[] other : placed) clear &= box[2] <= other[0] || box[0] >= other[2] || box[3] <= other[1] || box[1] >= other[3];
                for (var entry : drawn.entrySet()) {
                    float[] o = entry.getValue();
                    clear &= box[2] <= o[0] - o[2] || box[0] >= o[0] + o[2] || box[3] <= o[1] - o[2] || box[1] >= o[1] + o[2];
                }
                if (!clear) continue;
                placed.add(box);
                gui.drawString(font, name, spot[0], spot[1], world == selected ? 0xFFFFFF : world.colour(), true);
                break;
            }
        }
    }
    private void you(GuiGraphics gui, float[] shown, double[] you, Place place) {
        Component label = Component.translatable("map.beyondthecosmos.you");
        if (place.on() != null && drawn.containsKey(MapWorld.of(place.on()))) {
            float[] d = drawn.get(MapWorld.of(place.on()));
            playerAt = new float[] {d[0], d[1]};
            float tip = d[1] - d[2] - 2.5f;
            MapDraw.triangle(gui, d[0], tip + 1.2f, d[0] - 5.2f, tip - 6.5f, d[0] + 5.2f, tip - 6.5f, 0xC0000000);
            MapDraw.triangle(gui, d[0], tip, d[0] - 3.8f, tip - 5.5f, d[0] + 3.8f, tip - 5.5f, 0xFFFFFFFF);
            gui.drawCenteredString(font, label, Math.round(d[0]), Math.round(tip - 16), 0xFFFFFF);
            return;
        }
        playerAt = new float[] {shown[0], shown[1]};
        double step = VIEW.distance * 0.05;
        float[] ahead = VIEW.project(you[0] + place.heading().x * step, you[1] + place.heading().y * step, you[2] + place.heading().z * step);
        float dx = ahead == null ? 0 : ahead[0] - shown[0], dy = ahead == null ? 0 : ahead[1] - shown[1], length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.5f) {
            MapDraw.ring(gui, shown[0], shown[1], 3, 2 * MapDraw.pixel(), 0xFFFFFFFF);
        } else {
            dx /= length; dy /= length;
            float nx = -dy, ny = dx, x = shown[0], y = shown[1];
            MapDraw.triangle(gui, x + dx * 7.5f, y + dy * 7.5f, x - dx * 5 + nx * 5.5f, y - dy * 5 + ny * 5.5f, x - dx * 5 - nx * 5.5f, y - dy * 5 - ny * 5.5f, 0xC0000000);
            MapDraw.triangle(gui, x + dx * 6, y + dy * 6, x - dx * 4 + nx * 4, y - dy * 4 + ny * 4, x - dx * 4 - nx * 4, y - dy * 4 - ny * 4, 0xFFFFFFFF);
        }
        gui.drawCenteredString(font, label, Math.round(shown[0]), Math.round(shown[1] + 8), 0xFFFFFF);
    }
    private void scaleBar(GuiGraphics gui) {
        double perPixel = VIEW.unitsPerPixel(), want = 70 * perPixel, magnitude = Math.pow(10, Math.floor(Math.log10(want)));
        double blocks = (want / magnitude >= 5 ? 5 : want / magnitude >= 2 ? 2 : 1) * magnitude;
        float length = (float) (blocks / perPixel), x = mapLeft + 8, y = mapBottom - 7, pixel = MapDraw.pixel();
        MapDraw.line(gui, x, y, x + length, y, 2 * pixel, 0xFF8DABBE);
        MapDraw.line(gui, x, y - 3, x, y + 1, 2 * pixel, 0xFF8DABBE);
        MapDraw.line(gui, x + length, y - 3, x + length, y + 1, 2 * pixel, 0xFF8DABBE);
        Component text = blocks >= 1000 ? Component.translatable("map.beyondthecosmos.km", MapWorld.km(blocks))
                : Component.translatable("map.beyondthecosmos.blocks", String.format(Locale.ROOT, "%,d", Math.round(blocks)));
        gui.drawString(font, text, Math.round(x), Math.round(y - 13), 0x8DABBE);
    }

    private void panel(GuiGraphics gui, int mouseX, int mouseY, Place place) {
        gui.fill(panelLeft, panelTop, panelRight, panelBottom, 0xE8101A28);
        gui.fill(panelLeft, panelTop, panelRight, panelTop + 1, 0xFF2E4660);
        panelText.clear();
        rows.clear();
        int bottom = (pointButton.visible ? pointButton.getY() : backButton.visible ? backButton.getY() : panelBottom) - 4;
        panelVisible = bottom - panelTop - 6;
        panelScroll = Math.clamp(panelScroll, 0, Math.max(0, panelContent - panelVisible));
        gui.enableScissor(panelLeft, panelTop + 1, panelRight, bottom);
        int top = panelTop + 6 - (int) panelScroll;
        int end = selected == null ? list(gui, top, mouseX, mouseY, place) : info(gui, top, selected, place);
        panelContent = end - top;
        gui.disableScissor();
        if (panelContent > panelVisible) {
            float pixel = MapDraw.pixel(), track = bottom - panelTop - 8;
            float barTop = panelTop + 4 + track * (float) (panelScroll / panelContent), barHeight = track * panelVisible / panelContent;
            MapDraw.rect(gui, panelRight - 3, barTop, panelRight - 3 + 2 * pixel, barTop + barHeight, 0x90AECFE6);
        }
    }
    private int list(GuiGraphics gui, int y, int mouseX, int mouseY, Place place) {
        int x = panelLeft + 7;
        Component title = Component.translatable("map.beyondthecosmos.worlds");
        gui.drawString(font, title, x, y, 0xAECFE6);
        panelText.add(title.getString());
        y += 12;
        Component where = place.space() == null ? Component.translatable("map.beyondthecosmos.not_here")
                : place.on() != null ? Component.translatable("map.beyondthecosmos.you_on", MapWorld.of(place.on()).calledName())
                : Component.translatable("map.beyondthecosmos.you_space");
        for (var line : font.split(where, panelRight - x - 6)) { gui.drawString(font, line, x, y, 0x8DABBE); y += 10; }
        panelText.add(where.getString());
        y += 4;
        var target = WorldPointer.target();
        float pixel = MapDraw.pixel();
        for (var world : MapWorld.values()) {
            boolean hover = mouseX >= panelLeft && mouseX < panelRight && mouseY >= y - 2 && mouseY < y + 12;
            if (hover) gui.fill(panelLeft + 2, y - 2, panelRight - 2, y + 12, 0x40AECFE6);
            float size = 32 * pixel;
            MapDraw.square(gui, MapTextures.front(world), x + 5 - size / 2, y + 4.5f - size / 2, x + 5 + size / 2, y + 4.5f + size / 2, new float[] {1, 1, 1, 1}, 1);
            Component name = world == target ? Component.translatable("map.beyondthecosmos.pointed", world.displayName()) : world.displayName();
            gui.drawString(font, name, x + 14, y, world.colour());
            String distance = distanceFrom(world, place);
            gui.drawString(font, distance, panelRight - 7 - font.width(distance), y, 0xE3ECF4);
            panelText.add(name.getString() + " " + distance);
            rows.add(new int[] {y - 2, y + 12, world.ordinal()});
            y += 14;
        }
        y += 4;
        for (var line : font.split(Component.translatable("map.beyondthecosmos.list_hint"), panelRight - x - 6)) {
            gui.drawString(font, line, x, y, 0x5F7787);
            y += 10;
        }
        return y;
    }
    private String distanceFrom(MapWorld world, Place place) {
        if (place.space() == null) return "-";
        if (world.body() != null && world.body() == place.on()) return Component.translatable("map.beyondthecosmos.here").getString();
        return Component.translatable("map.beyondthecosmos.km", MapWorld.km(world.distanceFrom(place.space(), gameTime))).getString();
    }
    private int info(GuiGraphics gui, int y, MapWorld world, Place place) {
        int x = panelLeft + 7, right = panelRight - 7;
        float size = Math.min(52, (right - x) * 0.38f);
        preview(gui, world, x, y, size);
        int textX = Math.round(x + size + 6);
        Component name = world.displayName().copy().withStyle(ChatFormatting.BOLD);
        gui.drawString(font, name, textX, y + 2, world.colour());
        panelText.add(world.displayName().getString());
        int typeY = y + 14;
        var facts = world.facts();
        for (var line : font.split(facts.getFirst().value(), right - textX)) { gui.drawString(font, line, textX, typeY, 0x8DABBE); typeY += 10; }
        panelText.add(facts.getFirst().value().getString());
        y = Math.max(Math.round(y + size), typeY) + 7;
        var lines = new ArrayList<MapWorld.Fact>();
        lines.add(new MapWorld.Fact(Component.translatable("map.beyondthecosmos.row.from_you"), Component.literal(distanceFrom(world, place))));
        if (world == MapWorld.MOON) {
            double fromEarth = world.spacePosition(gameTime).distanceTo(MapWorld.EARTH.spacePosition(gameTime));
            lines.add(new MapWorld.Fact(Component.translatable("map.beyondthecosmos.row.from_earth"),
                    Component.translatable("map.beyondthecosmos.km", MapWorld.km(fromEarth))));
        }
        if (world != MapWorld.SUN) {
            double fromSun = world.fromSun(gameTime).length();
            lines.add(new MapWorld.Fact(Component.translatable("map.beyondthecosmos.row.from_sun"), Component.translatable("map.beyondthecosmos.au",
                    MapWorld.km(fromSun), String.format(Locale.ROOT, "%.2f", fromSun / CelestialBodies.sunDistance()))));
        }
        lines.addAll(facts.subList(1, facts.size()));
        int labelWidth = 0;
        for (var fact : lines) labelWidth = Math.max(labelWidth, font.width(fact.label()));
        labelWidth = Math.min(labelWidth + 6, (right - x) * 45 / 100);
        for (var fact : lines) {
            gui.drawString(font, fact.label(), x, y, 0x8DABBE);
            int lineY = y;
            for (var line : font.split(fact.value(), right - x - labelWidth)) { gui.drawString(font, line, x + labelWidth, lineY, 0xE3ECF4); lineY += 10; }
            panelText.add(fact.label().getString() + ": " + fact.value().getString());
            y = Math.max(lineY, y + 10) + 3;
        }
        return y;
    }
    private void preview(GuiGraphics gui, MapWorld world, float x, float y, float size) {
        var preview = new SystemView();
        preview.yaw = Util.getMillis() % 30_000 / 30_000.0 * 2 * Math.PI;
        preview.pitch = Math.toRadians(22);
        preview.distance = world == MapWorld.SUN ? 4.6 : 4.3;
        preview.frame(x, y, size, size);
        Vec3 light = world == MapWorld.SUN ? null : preview.back().scale(0.75).add(preview.up().scale(0.45)).subtract(preview.right().scale(0.5)).normalize();
        var body = world.body();
        if (world == MapWorld.SUN) MapDraw.glow(gui, x + size / 2, y + size / 2, size * 0.75f, 0x60FFC860);
        preview.draw3d(() -> {
            if (body == null && MapSun.draw(preview.view, 0, 0, 0, 1, gameTime)) return;
            SystemView.cube(preview.view, world, face -> body == null ? face.frame() : body.faceFrame(face, gameTime), 0, 0, 0, 1, light);
        });
    }

    private boolean insideMap(double x, double y) { return x >= mapLeft && x < mapRight && y >= mapTop && y < mapBottom; }
    private boolean insidePanel(double x, double y) { return x >= panelLeft && x < panelRight && y >= panelTop && y < panelBottom; }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if ((button == 0 || button == 1) && insideMap(x, y)) { pressButton = button; dragging = false; pressX = x; pressY = y; return true; }
        if (button == 0 && selected == null && insidePanel(x, y))
            for (int[] row : rows) if (y >= row[0] && y < row[1]) { select(MapWorld.values()[row[2]]); return true; }
        return false;
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (pressButton >= 0 && button == pressButton) {
            if (!dragging && Math.hypot(x - pressX, y - pressY) > 3) dragging = true;
            if (dragging) {
                if (button == 0) {
                    VIEW.yaw += dx * 0.012;
                    VIEW.pitch = Math.clamp(VIEW.pitch + dy * 0.012, Math.toRadians(4), Math.PI / 2);
                } else {
                    following = null; followingYou = false;
                    double perPixel = VIEW.unitsPerPixel(), along = perPixel / Math.max(0.25, Math.sin(VIEW.pitch));
                    double cos = Math.cos(VIEW.yaw), sin = Math.sin(VIEW.yaw);
                    VIEW.focusX -= dx * perPixel * cos - dy * along * sin;
                    VIEW.focusZ -= dx * perPixel * sin + dy * along * cos;
                }
            }
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        if (pressButton >= 0 && button == pressButton) {
            pressButton = -1;
            if (!dragging && button == 0) {
                MapWorld hit = worldAt(x, y);
                long now = Util.getMillis();
                if (hit != null && hit == lastClicked && now - lastClick < 400) flyTo(hit);
                lastClicked = hit; lastClick = now;
                if (hit != null) select(hit);
            }
            dragging = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }
    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (insidePanel(x, y)) {
            panelScroll = Math.clamp(panelScroll - scrollY * 12, 0, Math.max(0, panelContent - panelVisible));
            return true;
        }
        if (insideMap(x, y)) { zoom(Math.pow(0.85, scrollY)); return true; }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }
    private void zoom(double factor) {
        double least = trueScale ? 2_000 : 0.6, most = fitDistance() * 3;
        goalDistance = Math.clamp((goalDistance > 0 ? goalDistance : VIEW.distance) * factor, least, most);
    }
    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (SolarSystemMap.KEY.matches(key, scanCode)) { onClose(); return true; }
        if (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) { zoom(0.8); return true; }
        if (key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) { zoom(1.25); return true; }
        return super.keyPressed(key, scanCode, modifiers);
    }
    private static void flyTo(MapWorld world) {
        following = world;
        followingYou = false;
        if (trueScale) goalDistance = world == MapWorld.EARTH ? 3.6 * CelestialBodies.MOON_ORBIT_RADIUS : 30 * world.halfSize();
        else goalDistance = world == MapWorld.SUN ? 4 : world == MapWorld.EARTH ? 2.4 : 1.6;
    }

    @Nullable public MapWorld worldAt(double x, double y) {
        MapWorld best = null;
        double bestDistance = Double.MAX_VALUE;
        for (var entry : drawn.entrySet()) {
            float[] d = entry.getValue();
            double distance = Math.hypot(x - d[0], y - d[1]);
            if (distance <= Math.max(d[2] * 1.3 + 2, 6) && distance < bestDistance) { best = entry.getKey(); bestDistance = distance; }
        }
        return best;
    }

    @Nullable public float[] drawnAt(MapWorld world) { float[] d = drawn.get(world); return d == null ? null : d.clone(); }
    @Nullable public float[] playerAt() { return playerAt == null ? null : playerAt.clone(); }
    @Nullable public static MapWorld selected() { return selected; }
    public List<String> panelText() { return List.copyOf(panelText); }
    public void click(double x, double y) { mouseClicked(x, y, 0); mouseReleased(x, y, 0); }
    public void drag(int button, double x, double y, double dx, double dy) {
        mouseClicked(x, y, button);
        for (int i = 1; i <= 4; i++) mouseDragged(x + dx * i / 4, y + dy * i / 4, button, dx / 4, dy / 4);
        mouseReleased(x + dx, y + dy, button);
    }
    public Button pointButton() { return pointButton; }
    public static boolean trueScale() { return trueScale; }
    public void showTrueScale(boolean on) { if (trueScale != on) modeButton.onPress(); }
    public static void topView(MapWorld on, double distanceScale) {
        defaultView();
        VIEW.pitch = Math.PI / 2;
        following = on;
        VIEW.distance = goalDistance = fitDistance() * distanceScale;
    }
    public static double[] viewAngles() { return new double[] {VIEW.yaw, VIEW.pitch, VIEW.distance}; }
    public static void resetView() { trueScale = false; defaultView(); selected = null; }
    public static boolean sunPlasma() { return MapSun.ready(); }
}
