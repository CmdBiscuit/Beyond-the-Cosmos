package com.beyondthecosmos.client.map;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.rocketry.NavTarget;
import com.beyondthecosmos.client.rocketry.NavTargets;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.BeltOrbit;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MapCrafts;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.MercuryOrbit;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.VenusOrbit;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

public final class OrbitMapScreen extends Screen {
    record Focus(@Nullable MapWorld world, @Nullable UUID craft, int rock) {
        static final Focus SELF = new Focus(null, null);
        Focus(@Nullable MapWorld world, @Nullable UUID craft) { this(world, craft, -1); }
        static Focus rock(int rock) { return new Focus(null, null, rock); }
        boolean self() { return world == null && craft == null && rock < 0; }
    }
    private static Focus focus;
    private static double yaw = 0.6, pitch = 0.45, distance = 60_000;
    private static double farthest() {
        if (shownSystem == StarSystem.GARGANTUA)
            return 1.35 * CelestialBodies.THELEME_ORBIT.farthest();
        return Math.max(Math.max(16_000_000, 8 * MarsOrbit.marsRadius() * (1 + MarsOrbit.MARS_ECCENTRICITY)),
                2 * SaturnOrbit.saturnRadius() * (1 + SaturnOrbit.SATURN_ECCENTRICITY));
    }
    private static Vec3 middle(@Nullable CelestialBody body, Vec3 at, double time) {
        return body == null ? StarSystem.of(at).star(time) : body.center(time);
    }
    private static double size(@Nullable CelestialBody body, Vec3 at) {
        return body == null ? StarSystem.of(at).starRadius() : body.halfSize();
    }
    private static StarSystem shownSystem = StarSystem.SOL;
    private static boolean shown(MapWorld world) {
        return world.body() == null ? shownSystem == StarSystem.SOL : shownSystem.has(world.body());
    }
    private final SystemView view = new SystemView();
    private boolean dragging;
    private final List<Picked> picks = new ArrayList<>();
    private record Picked(float x, float y, Focus focus) {}

    public OrbitMapScreen() { super(Component.translatable("map.beyondthecosmos.orbit.title")); }

    @Override protected void init() {
        PacketDistributor.sendToServer(new MapCrafts.Watch(true));
        if (focus == null) {
            var game = Minecraft.getInstance();
            var on = game.level == null ? null : CelestialBodies.forSurface(game.level.dimension()).orElse(null);
            if (on != null) {
                focus = new Focus(MapWorld.of(on), null);
                distance = on.halfSize() * 4;
            } else {
                focus = Focus.SELF;
                distance = 60_000;
            }
        }
    }
    @Override public void removed() { PacketDistributor.sendToServer(new MapCrafts.Watch(false)); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partial) {}

    private static double now(float partial) {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime() + (double) partial;
    }
    @Nullable private static MapCrafts.Craft ownCraft() {
        for (var craft : MapCrafts.latest().crafts()) if (craft.aboard()) return craft;
        return null;
    }
    @Nullable private static MapCrafts.Craft leftCraft() {
        for (var craft : MapCrafts.latest().crafts()) if (craft.yours() && !craft.aboard()) return craft;
        return null;
    }
    private static Component craftName(@Nullable MapCrafts.Craft craft) {
        if (craft == null) return Component.translatable("map.beyondthecosmos.orbit.craft");
        if (craft.yours() || craft.aboard()) return craft.name().isEmpty() ? Component.translatable("map.beyondthecosmos.orbit.your_craft")
                : Component.translatable("map.beyondthecosmos.orbit.your_craft_named", craft.name());
        return craft.name().isEmpty() ? Component.translatable("map.beyondthecosmos.orbit.craft") : Component.literal(craft.name());
    }
    private static Vec3 craftAt(MapCrafts.Craft craft, double time) {
        double then = MapCrafts.latest().time();
        if (Math.abs(time - then) < 1.0E-6) return craft.at();
        Vec3 on = ManeuverNodes.kepler(craft.at(), craft.velocity(), then, time).at();
        return Double.isFinite(on.x) && Double.isFinite(on.y) && Double.isFinite(on.z) ? on : craft.at().add(craft.velocity().scale((time - then) / 20));
    }
    private static Vec3 playerAt(double time) {
        var game = Minecraft.getInstance();
        Vec3 at = game.player.position();
        var on = CelestialBodies.forSurface(game.level.dimension());
        return on.isPresent() ? on.get().spacePosition(at, time) : SpaceFrame.toTrue(at, time);
    }
    @Nullable private static MapCrafts.Craft craft(UUID id) {
        for (var craft : MapCrafts.latest().crafts()) if (craft.id().equals(id)) return craft;
        return null;
    }
    private static Vec3 focusAt(Focus focus, double time) {
        if (focus.world() != null) return focus.world().spacePosition(time);
        if (focus.rock() >= 0) return Belt.center(focus.rock(), time);
        if (focus.craft() != null) {
            var craft = craft(focus.craft());
            if (craft != null) return craftAt(craft, time);
        }
        var own = ownCraft();
        if (own != null) {
            var orbiting = orbiting(time);
            return orbiting != null ? orbiting.at() : craftAt(own, time);
        }
        return playerAt(time);
    }
    @Nullable private static Orbiting orbiting(double time) {
        var state = state(time);
        return state == null ? null : orbitingFrom(state, time);
    }
    private static Orbiting orbitingFrom(State state, double time) {
        Vec3 at = state.at(), velocity = state.velocity();
        double then = state.then();
        var ruler = Gravity.ruler(at, then);
        Orbit orbit = Orbit.of(ruler.mu(), at.subtract(ruler.center()), velocity.subtract(ruler.velocity().scale(20))).after((time - then) / 20);
        var now = Gravity.again(ruler, time);
        double radius = ruler.radius();
        Vec3 from = orbit.at(orbit.anomaly());
        return new Orbiting(now, orbit, now.center().add(from), from.length() - radius, orbit.velocityAt(orbit.anomaly()).length(), radius);
    }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float frameTicks) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) { onClose(); return; }
        picks.clear();
        discs.clear();
        labels.clear();
        tags.clear();
        keepClear.clear();
        marks.clear();
        ts = textScale();
        gui.fill(0, 0, width, height, 0xFF02030A);
        float partial = game.getTimer().getGameTimeDeltaPartialTick(false);
        double time = now(partial);
        shownSystem = StarSystem.of(playerAt(time));
        if (focus.world() != null && !shown(focus.world())) focus = Focus.SELF;
        Vec3 center = focusAt(focus, time);
        view.yaw = yaw; view.pitch = pitch; view.distance = distance;
        view.focusX = center.x; view.focusY = center.y; view.focusZ = center.z;
        view.frame(0, 0, width, height, Math.max(distance * 40, farthest() * 2), false);
        Vec3 sun = shownSystem.star(time);
        Vec3 camera = center.add(view.back().scale(distance));
        sky(camera, time, partial);
        paths(gui, time, sun, camera);
        crafts(gui, time, mouseX, mouseY);
        wayPoints.clear();
        craftLines.clear();
        var own = orbiting(time);
        craftOrbits(gui, time, camera, own != null);
        Shown shown = ownOrbit(gui, time, camera, own);
        ManeuverNodes.way = ahead;
        if (pulling == null) {
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        } else pull(pulling, frameTicks / 20.0);
        nodes(gui, time, camera);
        if (recording) frame(shown);
        for (var world : MapWorld.values()) if (shown(world)) marker(gui, world, time);
        rocks(gui, time);
        float helpFoot = help(gui);
        warp(gui, helpFoot + 4 * ts);
        panel(gui, time, shown);
        said(gui);
        tags(gui);
        menu(gui, mouseX, mouseY);
        super.render(gui, mouseX, mouseY, frameTicks);
    }

    private float ts = 1;
    private static float textScale() {
        var window = Minecraft.getInstance().getWindow();
        double gui = window.getGuiScale();
        double crisp = Math.max(1, Math.floor(Math.min(window.getWidth() / 800.0, window.getHeight() / 450.0)));
        return (float) Math.min(1, Math.min(crisp, gui) / gui);
    }
    private record Tag(Component text, float x, float y, float clear, int argb, boolean under, int rank) {}
    private final List<Tag> tags = new ArrayList<>();
    private static final int RANK_YOU = 0, RANK_OWN = 1, RANK_PLANNED = 2, RANK_CRAFT_ORBIT = 3, RANK_WORLD = 4, RANK_CRAFT = 5, RANK_ROCK = 6, RANK_BELT = 7;
    private final List<float[]> keepClear = new ArrayList<>();
    private final List<float[]> marks = new ArrayList<>();
    private void tag(Component text, float x, float y, float clear, int argb, boolean under, int rank) {
        tags.add(new Tag(text, x, y, clear, argb, under, rank));
    }
    private void mark(float x, float y, float half) {
        float[] box = {x - half, y - half, x + half, y + half};
        keepClear.add(box);
        marks.add(box);
    }
    private void tags(GuiGraphics gui) {
        tags.sort(Comparator.comparingInt(Tag::rank));
        float pad = 2 * ts, high = (font.lineHeight - 1) * ts + 2 * pad;
        for (var tag : tags) {
            float wide = font.width(tag.text()) * ts + 2 * pad, gap = tag.clear() + 2 * ts, x = tag.x(), y = tag.y();
            for (float[] m : marks)
                if (x >= m[0] && x <= m[2] && y >= m[1] && y <= m[3])
                    gap = Math.max(gap, Math.max(Math.max(x - m[0], m[2] - x), Math.max(y - m[1], m[3] - y)) + 2 * ts);
            float[][] places = tag.under()
                    ? new float[][] {{x - wide / 2, y + gap}, {x - wide / 2, y - gap - high}, {x + gap, y - high / 2}, {x - gap - wide, y - high / 2}}
                    : new float[][] {{x + gap, y - high / 2}, {x - gap - wide, y - high / 2}, {x - wide / 2, y - gap - high}, {x - wide / 2, y + gap},
                                     {x + 0.7f * gap, y - 0.7f * gap - high}, {x + 0.7f * gap, y + 0.7f * gap}};
            for (float[] place : places) {
                float left = place[0], top = place[1], right = left + wide, bottom = top + high;
                if (left < 2 || top < 2 || right > width - 2 || bottom > height - 2 || covered(left, top, right, bottom)) continue;
                labels.add(new float[] {left - ts, top - ts, right + ts, bottom + ts});
                plate(gui, left, top, right, bottom, 0xB8060A12);
                text(gui, tag.text(), left + pad, top + pad, tag.argb());
                break;
            }
        }
    }
    private boolean covered(float left, float top, float right, float bottom) {
        for (float[] other : labels) if (left < other[2] && right > other[0] && top < other[3] && bottom > other[1]) return true;
        for (float[] other : keepClear) if (left < other[2] && right > other[0] && top < other[3] && bottom > other[1]) return true;
        return false;
    }
    private void text(GuiGraphics gui, FormattedCharSequence text, float x, float y, int argb) {
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        gui.pose().pushPose();
        gui.pose().translate((float) (Math.round(x * scale) / scale), (float) (Math.round(y * scale) / scale), 0);
        gui.pose().scale(ts, ts, 1);
        gui.drawString(font, text, 0, 0, argb, false);
        gui.pose().popPose();
    }
    private void text(GuiGraphics gui, Component text, float x, float y, int argb) { text(gui, text.getVisualOrderText(), x, y, argb); }
    private static void plate(GuiGraphics gui, float left, float top, float right, float bottom, int argb) {
        float p = MapDraw.pixel();
        MapDraw.rect(gui, left + p, top, right - p, bottom, argb);
        MapDraw.rect(gui, left, top + p, left + p, bottom - p, argb);
        MapDraw.rect(gui, right - p, top + p, right, bottom - p, argb);
    }
    private static void edge(GuiGraphics gui, float left, float top, float right, float bottom, int argb) {
        float p = MapDraw.pixel();
        MapDraw.rect(gui, left + p, top, right - p, top + p, argb);
        MapDraw.rect(gui, left + p, bottom - p, right - p, bottom, argb);
        MapDraw.rect(gui, left, top + p, left + p, bottom - p, argb);
        MapDraw.rect(gui, right - p, top + p, right, bottom - p, argb);
    }

    private static boolean helpOpen;
    private List<String> helpText = List.of();
    public static List<String> helpShown() { return Minecraft.getInstance().screen instanceof OrbitMapScreen map ? map.helpText : List.of(); }
    private float help(GuiGraphics gui) {
        if (!helpOpen && !CosmosClientConfig.get(CosmosClientConfig.KEY_HINTS)) {
            helpText = List.of();
            return 2 * ts;
        }
        List<Component> lines = helpOpen
                ? List.of(Component.translatable("map.beyondthecosmos.orbit.help_title"), Component.translatable("map.beyondthecosmos.orbit.help"),
                        Component.translatable("map.beyondthecosmos.orbit.help_nodes"), Component.translatable("map.beyondthecosmos.orbit.help_warp"),
                        Component.translatable("map.beyondthecosmos.orbit.help_plan"))
                : List.of(Component.translatable("map.beyondthecosmos.orbit.help_hint"));
        List<String> said = new ArrayList<>(lines.size());
        for (var each : lines) said.add(each.getString());
        helpText = said;
        float pad = 3 * ts, line = (font.lineHeight + 1) * ts, left = 6 * ts, top = 6 * ts, wide = 0;
        for (var each : lines) wide = Math.max(wide, font.width(each) * ts);
        float right = left + wide + 2 * pad, bottom = top + lines.size() * line - ts + 2 * pad;
        plate(gui, left, top, right, bottom, helpOpen ? 0xD0070B14 : 0x90070B14);
        if (helpOpen) edge(gui, left, top, right, bottom, 0x30FFFFFF);
        for (int i = 0; i < lines.size(); i++)
            text(gui, lines.get(i), left + pad, top + pad + i * line, i == 0 ? (helpOpen ? 0xFFFFFFFF : 0xFF9AA6B8) : 0xFFB8C4D8);
        keepClear.add(new float[] {left - 2 * ts, top - 2 * ts, right + 2 * ts, bottom + 2 * ts});
        return bottom;
    }
    private void warp(GuiGraphics gui, float top) {
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        float shift = (float) (Math.round(width / 2f * (1 - ts) * scale) / scale);
        gui.pose().pushPose();
        gui.pose().translate(shift, 0, 0);
        gui.pose().scale(ts, ts, 1);
        TimeWarpClient.draw(gui, (int) Math.ceil(top / ts));
        gui.pose().popPose();
        int[] plate = TimeWarpClient.lastPlate();
        if (plate != null)
            keepClear.add(new float[] {shift + (plate[0] - 2) * ts, (plate[1] - 2) * ts, shift + (plate[2] + 2) * ts, (plate[3] + 2) * ts});
    }

    private record Menu(int x, int y, @Nullable MapWorld world, int rock, @Nullable ManeuverNodes.Node node) {
        Menu(int x, int y, MapWorld world) { this(x, y, world, -1, null); }
    }
    @Nullable private Menu menu;
    private Component menuLine(Menu menu) {
        Component name = menu.rock() >= 0 ? Component.literal(Belt.designation(menu.rock())) : menu.world().calledName();
        return Component.translatable("map.beyondthecosmos.plan.menu", name);
    }
    @Nullable private Component targetLine(Menu menu) {
        if (menu.world() == null || menu.world().body() == null || menu.world() == MapWorld.GARGANTUA) return null;
        return Component.translatable(NavTarget.is(menu.world().body())
                ? "map.beyondthecosmos.plan.untarget" : "map.beyondthecosmos.plan.target", menu.world().calledName());
    }
    @Nullable private static Component removeLine(Menu menu) {
        return menu.node() == null ? null : Component.translatable("map.beyondthecosmos.plan.remove");
    }
    private List<Component> menuLines(Menu menu) {
        List<Component> lines = new ArrayList<>();
        lines.add(menuLine(menu));
        Component target = targetLine(menu), remove = removeLine(menu);
        if (target != null) lines.add(target);
        if (remove != null) lines.add(remove);
        return lines;
    }
    private float[] menuBox(Menu menu) {
        var lines = menuLines(menu);
        int widest = 0;
        for (var each : lines) widest = Math.max(widest, font.width(each));
        float wide = (widest + 12) * ts, line = (font.lineHeight + 7) * ts, high = line * lines.size();
        float left = Math.clamp(menu.x() + 6 * ts, 2, Math.max(2, width - wide - 2)), top = Math.clamp(menu.y() - line / 2, 2, Math.max(2, height - high - 2));
        return new float[] {left, top, left + wide, top + high, line};
    }
    @Nullable private static Component told, toldOver;
    private static long toldUntil;
    private static final long TOLD_NANOS = 5_000_000_000L;
    public static void tell(Component what) {
        var game = Minecraft.getInstance();
        if (game.player != null) game.player.displayClientMessage(what, true);
        told = what;
        toldOver = TransferPlanner.status();
        toldUntil = System.nanoTime() + TOLD_NANOS;
    }
    @Nullable public static String saidShown() { return Minecraft.getInstance().screen instanceof OrbitMapScreen map ? map.saidText : null; }
    @Nullable private String saidText;
    private void said(GuiGraphics gui) {
        var said = TransferPlanner.status();
        boolean telling = told != null && System.nanoTime() < toldUntil && (said == null || said == toldOver);
        if (telling) said = told;
        saidText = said == null ? null : said.getString();
        if (said == null) return;
        var lines = font.split(said, (int) (Math.clamp(width * 0.36f, 140, 320) / ts));
        float pad = 4 * ts, line = (font.lineHeight + 1) * ts, wide = 0;
        for (var each : lines) wide = Math.max(wide, font.width(each) * ts);
        float right = width - 6 * ts, bottom = height - 6 * ts, left = right - wide - 2 * pad, top = bottom - lines.size() * line + ts - 2 * pad;
        plate(gui, left, top, right, bottom, 0xD0070B14);
        int colour = telling || TransferPlanner.stage() == TransferPlanner.Stage.FAILED ? 0xFFFFB0A0 : TransferPlanner.stage() == TransferPlanner.Stage.WORKING ? 0xFFC8D0DC : 0xFFFFC890;
        edge(gui, left, top, right, bottom, (colour & 0xFFFFFF) | 0x50000000);
        for (int i = 0; i < lines.size(); i++) text(gui, lines.get(i), left + pad, top + pad + i * line, colour);
        keepClear.add(new float[] {left - 2 * ts, top - 2 * ts, right + 2 * ts, bottom + 2 * ts});
    }
    private void menu(GuiGraphics gui, int mouseX, int mouseY) {
        if (menu == null) return;
        float[] box = menuBox(menu);
        var lines = menuLines(menu);
        gui.flush();
        gui.pose().pushPose();
        gui.pose().translate(0, 0, 400);
        float p = MapDraw.pixel();
        MapDraw.rect(gui, box[0] - p, box[1] - p, box[2] + p, box[3] + p, 0xFF5A6678);
        for (int row = 0; row < lines.size(); row++) {
            float top = box[1] + row * box[4];
            boolean over = mouseX >= box[0] && mouseX < box[2] && mouseY >= top && mouseY < top + box[4];
            MapDraw.rect(gui, box[0], top, box[2], top + box[4], over ? 0xF0283448 : 0xF0101824);
            text(gui, lines.get(row), box[0] + 6 * ts, top + 4 * ts, over ? 0xFFFFFFFF : 0xFFC8D0DC);
        }
        gui.pose().popPose();
    }
    @Nullable private Picked pickNear(double x, double y) {
        Picked nearest = null;
        double best = 10 * 10;
        for (var pick : picks) {
            double dx = pick.x() - x, dy = pick.y() - y;
            if (dx * dx + dy * dy < best) { best = dx * dx + dy * dy; nearest = pick; }
        }
        return nearest;
    }
    private record Disc(float x, float y, float radius, MapWorld world) {}
    private final List<Disc> discs = new ArrayList<>();
    @Nullable private MapWorld worldNear(double x, double y, boolean face) {
        MapWorld nearest = null;
        double best = Double.MAX_VALUE;
        for (var disc : discs) {
            double apart = Math.hypot(disc.x() - x, disc.y() - y);
            if (disc.world().body() != null && apart < (face ? Math.max(10, disc.radius()) : 10) && apart < best) { best = apart; nearest = disc.world(); }
        }
        return nearest;
    }
    @Nullable public static float[] worldShown(MapWorld world) {
        if (Minecraft.getInstance().screen instanceof OrbitMapScreen map)
            for (var disc : map.discs) if (disc.world() == world) return new float[] {disc.x(), disc.y()};
        return null;
    }
    @Nullable public static float[] menuShown() { return menuShown(0); }
    @Nullable public static float[] menuShown(int row) {
        if (!(Minecraft.getInstance().screen instanceof OrbitMapScreen map) || map.menu == null) return null;
        float[] box = map.menuBox(map.menu);
        if (row < 0 || box[1] + row * box[4] >= box[3]) return null;
        return new float[] {(box[0] + box[2]) / 2f, box[1] + row * box[4] + box[4] / 2f};
    }

    private record WayPoint(float x, float y, double clock, boolean planned) {
        double time() { return SpaceTime.game(clock); }
    }
    private static WayPoint wayPoint(float x, float y, double time, boolean planned) {
        return new WayPoint(x, y, SpaceTime.at(time), planned);
    }
    private final List<WayPoint> wayPoints = new ArrayList<>();
    private record NodeMark(float x, float y, ManeuverNodes.Node node) {}
    private record Handle(float x, float y, float dx, float dy, ManeuverNodes.Node node, int axis) {}
    private final List<NodeMark> nodeMarks = new ArrayList<>();
    private final List<Handle> handles = new ArrayList<>();
    @Nullable private Handle pulling;
    private boolean movingNode;
    private double mouseX, mouseY;
    private static final float HANDLE_REACH = 30, MOST_PULL = 80;
    private static final double FASTEST = 300;
    private static final int[] HANDLE_COLOURS = {0xFFE8E040, 0xFF9C9630, 0xFFD070FF, 0xFF8848B0, 0xFF50D8FF, 0xFF2E8AB0};
    private static final int NODE_COLOUR = 0xFF5BC8FF, PLANNED = 0xFFFF9A3C;
    private static final int[] PLANNED_STRETCHES = {0xFFFF9A3C, 0xFFFF6CA0, 0xFFE070FF};

    private double pulled(Handle handle) {
        return Math.clamp((mouseX - handle.x()) * handle.dx() + (mouseY - handle.y()) * handle.dy(), -HANDLE_REACH + 6, MOST_PULL);
    }
    private void pull(Handle handle, double seconds) {
        double out = pulled(handle), rate = FASTEST * Math.signum(out) * Math.pow(Math.min(Math.abs(out), MOST_PULL) / MOST_PULL, 3);
        double by = rate * seconds * (handle.axis() % 2 == 0 ? 1 : -1);
        var node = handle.node();
        switch (handle.axis() / 2) {
            case 0 -> ManeuverNodes.set(node, node.prograde() + by, node.normal(), node.radial());
            case 1 -> ManeuverNodes.set(node, node.prograde(), node.normal() + by, node.radial());
            default -> ManeuverNodes.set(node, node.prograde(), node.normal(), node.radial() + by);
        }
    }

    private void nodes(GuiGraphics gui, double time, Vec3 camera) {
        nodeMarks.clear();
        handles.clear();
        for (var node : ManeuverNodes.nodes()) {
            var ruler = Gravity.ruler(node.at(), node.time());
            var rulerNow = Gravity.again(ruler, time);
            Vec3 drawn = node.at().subtract(ruler.center()).add(rulerNow.center());
            plannedWay(gui, time, camera, node, ruler, rulerNow);
            float[] p = view.project(drawn.x, drawn.y, drawn.z);
            if (p == null) continue;
            boolean shaping = node == ManeuverNodes.selected();
            nodeMark(gui, p[0], p[1], shaping);
            nodeMarks.add(new NodeMark(p[0], p[1], node));
            if (shaping) handles(gui, node, drawn, p, camera);
        }
    }
    private void nodeMark(GuiGraphics gui, float x, float y, boolean shaping) {
        float radius = (shaping ? 6.5f : 5f) * ts, wide = 1.6f * ts, p = MapDraw.pixel();
        MapDraw.ring(gui, x, y, radius, wide + 3 * p, 0xA0000000);
        MapDraw.ring(gui, x, y, radius, wide, NODE_COLOUR);
        MapDraw.disc(gui, x, y, 1.7f * ts + p, 0xA0000000);
        MapDraw.disc(gui, x, y, 1.7f * ts, NODE_COLOUR);
        mark(x, y, radius + 2 * ts);
    }
    private void handles(GuiGraphics gui, ManeuverNodes.Node node, Vec3 drawn, float[] p, Vec3 camera) {
        Vec3[] ways = {node.alongWay(), node.alongWay().scale(-1), node.up(), node.up().scale(-1), node.out(), node.out().scale(-1)};
        double reach = drawn.distanceTo(camera) * 0.05;
        for (int axis = 0; axis < 6; axis++) {
            Vec3 tip = drawn.add(ways[axis].scale(reach));
            float[] q = view.project(tip.x, tip.y, tip.z);
            double length = q == null ? 0 : Math.hypot(q[0] - p[0], q[1] - p[1]);
            float dx, dy;
            if (length < 2) { dx = (float) Math.cos(axis * Math.PI / 3); dy = (float) Math.sin(axis * Math.PI / 3); }
            else { dx = (float) ((q[0] - p[0]) / length); dy = (float) ((q[1] - p[1]) / length); }
            var handle = new Handle(p[0] + dx * HANDLE_REACH, p[1] + dy * HANDLE_REACH, dx, dy, node, axis);
            float out = pulling != null && pulling.node() == node && pulling.axis() == axis ? (float) pulled(pulling) : 0;
            float hx = handle.x() + dx * out, hy = handle.y() + dy * out;
            int colour = HANDLE_COLOURS[axis & ~1];
            MapDraw.segments(gui, new float[] {p[0], p[1], hx, hy}, 1, 1.2f * ts, (colour & 0xFFFFFF) | 0x90000000);
            handleMark(gui, hx, hy, colour, axis % 2 == 0);
            handles.add(handle);
        }
    }
    private void handleMark(GuiGraphics gui, float x, float y, int colour, boolean forward) {
        float radius = 3.4f * ts, p = MapDraw.pixel();
        MapDraw.disc(gui, x, y, radius + 1.5f * p, 0xC0000000);
        if (forward) MapDraw.disc(gui, x, y, radius, colour);
        else MapDraw.ring(gui, x, y, radius - 0.7f * ts, 1.4f * ts, colour);
        mark(x, y, radius + ts);
    }
    private void plannedWay(GuiGraphics gui, double time, Vec3 camera, ManeuverNodes.Node node, Gravity.Ruler ruler, Gravity.Ruler rulerNow) {
        Orbit orbit = Orbit.of(ruler.mu(), node.at().subtract(ruler.center()), node.after().subtract(ruler.velocity().scale(20)));
        double radius = ruler.radius();
        double toNode = (node.time() - time) / 20;
        if (!node.viaPath && orbit.closed() && ruler.alone(ruler.center().add(orbit.at(Math.PI)))) {
            node.path = null;
            double start = orbit.eccentric(orbit.anomaly());
            int steps = 240;
            float[] xyxy = new float[steps * 4];
            int count = 0;
            Vec3 last = null;
            boolean fallsIn = false;
            for (int k = 0; k <= steps; k++) {
                double step = start + 2 * Math.PI * k / steps, anomaly = orbit.fromEccentric(step);
                Vec3 from = orbit.atEccentric(step), point = rulerNow.center().add(from);
                if (from.length() < radius) { fallsIn = true; break; }
                if (last != null && !hidden(camera, last.add(point).scale(0.5), rulerNow.center(), radius)) {
                    float[] segment = view.projectSegment(last.x, last.y, last.z, point.x, point.y, point.z);
                    if (segment != null) { System.arraycopy(segment, 0, xyxy, 4 * count, 4); count++; }
                }
                float[] q = view.project(point.x, point.y, point.z);
                if (q != null) wayPoints.add(wayPoint(q[0], q[1], node.time() + 20 * orbit.timeTo(anomaly), true));
                last = point;
            }
            outlined(gui, xyxy, count, 1.6f * ts, PLANNED);
            if (orbit.lowest() > radius) apsis(gui, rulerNow.center().add(orbit.at(0)), "pe", orbit.lowest() - radius, toNode + orbit.timeToLowest(), PLANNED, RANK_PLANNED);
            if (!fallsIn) apsis(gui, rulerNow.center().add(orbit.at(Math.PI)), "ap", orbit.highest() - radius, toNode + orbit.timeToHighest(), PLANNED, RANK_PLANNED);
            return;
        }
        if (node.path == null) node.path = new PathAhead(node.at(), node.after(), node.time());
        var all = ManeuverNodes.nodes();
        int index = all.indexOf(node);
        double asFarAs = node.viaPath && index >= 0 && index + 1 < all.size() ? all.get(index + 1).time() : Double.POSITIVE_INFINITY;
        long until = System.nanoTime() + PATH_NANOS_A_FRAME;
        while (!node.path.done() && System.nanoTime() < until && node.path.points().get(node.path.points().size() - 1).time() <= asFarAs) node.path.advance(16);
        int stretch = 0;
        float[][] strips = new float[PLANNED_STRETCHES.length][];
        int[] counts = new int[PLANNED_STRETCHES.length];
        var points = node.path.points();
        for (int i = 0; i < strips.length; i++) strips[i] = new float[Math.max(4, points.size() * 4)];
        Vec3 last = null;
        CelestialBody lastBody = null;
        boolean first = true;
        for (var point : points) {
            if (point.time() > asFarAs) break;
            var body = point.body();
            if (!first && body != lastBody) { stretch = Math.min(stretch + 1, strips.length - 1); last = null; }
            first = false;
            Vec3 middleThen = middle(body, point.at(), point.time());
            Vec3 middleNow = middle(body, point.at(), time);
            Vec3 drawn = point.at().subtract(middleThen).add(middleNow);
            double size = size(body, point.at());
            if (last != null && !hidden(camera, last.add(drawn).scale(0.5), middleNow, size)) {
                float[] segment = view.projectSegment(last.x, last.y, last.z, drawn.x, drawn.y, drawn.z);
                if (segment != null) { System.arraycopy(segment, 0, strips[stretch], 4 * counts[stretch], 4); counts[stretch]++; }
            }
            float[] q = view.project(drawn.x, drawn.y, drawn.z);
            if (q != null) wayPoints.add(wayPoint(q[0], q[1], point.time(), true));
            last = drawn;
            lastBody = body;
        }
        for (int i = 0; i < strips.length; i++) outlined(gui, strips[i], counts[i], (i == 0 ? 1.6f : 1.4f) * ts, PLANNED_STRETCHES[i]);
    }
    @Nullable private NodeMark nodeNear(double x, double y) {
        NodeMark nearest = null;
        double best = 8 * 8;
        for (var mark : nodeMarks) {
            double d = (mark.x() - x) * (mark.x() - x) + (mark.y() - y) * (mark.y() - y);
            if (d < best) { best = d; nearest = mark; }
        }
        return nearest;
    }
    @Nullable private WayPoint wayNear(double x, double y, double within, boolean ownOnly) {
        WayPoint nearest = null;
        double best = within * within;
        for (var point : wayPoints) {
            if (ownOnly && point.planned()) continue;
            double d = (point.x() - x) * (point.x() - x) + (point.y() - y) * (point.y() - y);
            if (d < best) { best = d; nearest = point; }
        }
        return nearest;
    }

    private void sky(Vec3 observer, double time, float partial) {
        Matrix4f projection = new Matrix4f().setPerspective(SystemView.FOV, (float) width / height, 0.05f, 1000f);
        Matrix4f turn = new Matrix4f().rotateX((float) pitch).rotateY((float) yaw);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        try {
            SpaceSkyRenderer.renderFrom(observer, time, partial, turn, projection);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
        }
    }

    private void paths(GuiGraphics gui, double time, Vec3 sun, Vec3 camera) {
        if (shownSystem == StarSystem.SOL) belt(gui, time, sun);
        List<Front> fronts = new ArrayList<>();
        for (var world : MapWorld.values()) {
            if (!shown(world)) continue;
            Vec3 at = world.spacePosition(time);
            float[] p = view.project(at.x, at.y, at.z);
            if (p == null) continue;
            double across = world.halfSize() * view.pixelsPerUnit(p[2]);
            if (across > MapDraw.pixel()) fronts.add(new Front(at, world.halfSize(), p[0], p[1], (float) across));
        }
        for (var world : MapWorld.values()) {
            var body = world.body();
            if (body == null || !shown(world) || CelestialBodies.wormhole(body)) continue;
            long period = world.year();
            if (period <= 0) continue;
            CelestialBody parent = CelestialBodies.parent(body);
            boolean moon = parent != null;
            Vec3 around = moon ? parent.center(time) : sun;
            int steps = 160;
            float[] xyxy = new float[steps * 4];
            int count = 0;
            Vec3 last = null;
            for (int k = 0; k <= steps; k++) {
                double t = time + period * (double) k / steps;
                Vec3 from = moon ? body.center(t).subtract(parent.center(t)) : body.center(t).subtract(shownSystem.star(t));
                Vec3 point = around.add(from);
                float[] segment = last == null ? null : view.projectSegment(last.x, last.y, last.z, point.x, point.y, point.z);
                if (segment != null) {
                    int pieces = piecesOver(segment, fronts);
                    Vec3 from0 = last;
                    for (int j = 1; j <= pieces; j++) {
                        double f = (double) j / pieces;
                        Vec3 to = pieces == 1 ? point : new Vec3(last.x + (point.x - last.x) * f, last.y + (point.y - last.y) * f, last.z + (point.z - last.z) * f);
                        if (!behind(camera, from0.add(to).scale(0.5), fronts)) {
                            float[] piece = pieces == 1 ? segment : view.projectSegment(from0.x, from0.y, from0.z, to.x, to.y, to.z);
                            if (piece != null) {
                                if (xyxy.length < 4 * (count + 1)) xyxy = Arrays.copyOf(xyxy, xyxy.length * 2);
                                System.arraycopy(piece, 0, xyxy, 4 * count, 4);
                                count++;
                            }
                        }
                        from0 = to;
                    }
                }
                last = point;
            }
            MapDraw.segments(gui, xyxy, count, 1.1f * ts, 0x60000000 | world.colour());
        }
    }
    private record Front(Vec3 middle, double radius, float x, float y, float across) {}
    private static int piecesOver(float[] segment, List<Front> fronts) {
        double dx = segment[2] - segment[0], dy = segment[3] - segment[1], length = Math.hypot(dx, dy);
        int pieces = 1;
        for (var front : fronts) {
            double t = length < 1e-6 ? 0 : Math.clamp(((front.x() - segment[0]) * dx + (front.y() - segment[1]) * dy) / (length * length), 0, 1);
            double off = Math.hypot(segment[0] + dx * t - front.x(), segment[1] + dy * t - front.y());
            if (off < front.across() + 2 * MapDraw.pixel())
                pieces = Math.max(pieces, (int) Math.clamp(Math.ceil(length / Math.max(2, front.across() / 4)), 8, 256));
        }
        return pieces;
    }
    private static boolean behind(Vec3 camera, Vec3 point, List<Front> fronts) {
        for (var front : fronts) if (hidden(camera, point, front.middle(), front.radius())) return true;
        return false;
    }

    private void rocks(GuiGraphics gui, double time) {
        rockMarks.clear();
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        var world = focus.world() == null ? null : focus.world().body();
        Vec3 around = world != null && CelestialBodies.inBelt(world) ? world.center(time)
                : focus.rock() >= 0 ? Belt.center(focus.rock(), time) : playerAt(time);
        var tracked = BeltTracking.tracked(around, time);
        int named = 0;
        for (int rock : tracked) {
            Vec3 at = Belt.center(rock, time);
            float[] p = view.project(at.x, at.y, at.z);
            if (p == null) continue;
            double radius = Belt.size(rock) / 2 * view.pixelsPerUnit(p[2]);
            boolean followed = focus.rock() == rock;
            int colour = followed ? 0xFFE8E0C8 : 0xFFA8A49A;
            float size = (float) Math.max(2 * ts, Math.min(radius, 6 * ts));
            MapDraw.rect(gui, p[0] - size, p[1] - size, p[0] + size, p[1] + size, colour);
            picks.add(new Picked(p[0], p[1], Focus.rock(rock)));
            rockMarks.add(new float[] {p[0], p[1], rock});
            mark(p[0], p[1], size + ts);
            if (followed || named++ < BeltTracking.NAMED)
                tag(Component.literal(Belt.designation(rock)), p[0], p[1], size, colour, false, followed ? RANK_CRAFT_ORBIT : RANK_ROCK);
        }
    }
    private final List<float[]> rockMarks = new ArrayList<>();
    private int rockNear(double x, double y) {
        int best = -1;
        double nearest = 10;
        for (float[] mark : rockMarks) {
            double apart = Math.hypot(mark[0] - x, mark[1] - y);
            if (apart < nearest) { nearest = apart; best = (int) mark[2]; }
        }
        return best;
    }
    @Nullable public static float[] rockShown(int rock) {
        if (Minecraft.getInstance().screen instanceof OrbitMapScreen map)
            for (float[] mark : map.rockMarks) if ((int) mark[2] == rock) return new float[] {mark[0], mark[1]};
        return null;
    }

    private void belt(GuiGraphics gui, double time, Vec3 sun) {
        if (beltPoints == null || Math.abs(time - beltAt) > 200) {
            beltPoints = Belt.sample(time, 16);
            beltAt = time;
        }
        float[] points = beltPoints;
        float[] xyxy = new float[points.length];
        int count = 0;
        for (int k = 0; k + 3 < points.length; k += 4) {
            float[] p = view.project(sun.x + points[k], sun.y + points[k + 1], sun.z + points[k + 2]);
            if (p == null || p[0] < -2 || p[0] > width + 2 || p[1] < -2 || p[1] > height + 2) continue;
            xyxy[4 * count] = p[0];
            xyxy[4 * count + 1] = p[1];
            xyxy[4 * count + 2] = p[0] + 1;
            xyxy[4 * count + 3] = p[1] + 1;
            count++;
            if (4 * count + 3 >= xyxy.length) break;
        }
        MapDraw.segments(gui, xyxy, count, 1.0f * ts, 0x66B4A894);
        beltDrawn = count;
        double au = BeltOrbit.au() * 2.7;
        float[] lowest = null;
        for (int k = 0; k < 48; k++) {
            double angle = 2 * Math.PI * k / 48;
            float[] p = view.project(sun.x + au * Math.cos(angle), sun.y, sun.z + au * Math.sin(angle));
            if (p != null && p[0] > 40 && p[0] < width - 120 && (lowest == null || p[1] > lowest[1])) lowest = p;
        }
        if (lowest != null && lowest[1] < height - 20) tag(Component.translatable("map.beyondthecosmos.belt.name"), lowest[0], lowest[1], 3 * ts, 0xCCB4A894, true, RANK_BELT);
    }
    @Nullable private float[] beltPoints;
    private double beltAt = Double.NEGATIVE_INFINITY;
    public static volatile int beltDrawn;

    private void marker(GuiGraphics gui, MapWorld world, double time) {
        Vec3 at = world.spacePosition(time);
        float[] p = view.project(at.x, at.y, at.z);
        if (p == null) return;
        if (world.body() != null && CelestialBodies.planetMoon(world.body()) && (focus == null || focus.world() != world)) {
            Vec3 saturn = CelestialBodies.parent(world.body()).center(time);
            float[] q = view.project(saturn.x, saturn.y, saturn.z);
            if (q != null && Math.hypot(q[0] - p[0], q[1] - p[1]) < 14) return;
        }
        double radius = world.halfSize() * view.pixelsPerUnit(p[2]);
        double pixel = 1 / Minecraft.getInstance().getWindow().getGuiScale();
        if (radius < pixel)
            MapDraw.rect(gui, (float) (p[0] - pixel), (float) (p[1] - pixel), (float) (p[0] + pixel), (float) (p[1] + pixel), 0xFF000000 | world.colour());
        picks.add(new Picked(p[0], p[1], new Focus(world, null)));
        discs.add(new Disc(p[0], p[1], (float) Math.min(radius, 4096), world));
        if (p[0] < -50 || p[0] > width + 50 || p[1] < -20 || p[1] > height + 20) return;
        tag(world.displayName(), p[0], p[1], Math.max(2 * ts, (float) Math.min(radius, height)), 0xFF000000 | world.colour(), true, RANK_WORLD);
    }

    private void crafts(GuiGraphics gui, double time, int mouseX, int mouseY) {
        var game = Minecraft.getInstance();
        boolean inSpace = game.level.dimension().equals(CelestialBodies.SPACE);
        for (var craft : MapCrafts.latest().crafts()) {
            var orbiting = craft.aboard() ? orbiting(time) : null;
            Vec3 at = orbiting != null ? orbiting.at() : craftAt(craft, time);
            float[] p = view.project(at.x, at.y, at.z);
            if (p == null) continue;
            boolean mine = craft.aboard() || craft.yours();
            int colour = mine ? 0xFF6CFF8A : 0xFFD0D6E0;
            craftMark(gui, p[0], p[1], (mine ? 4 : 3) * ts, colour);
            picks.add(new Picked(p[0], p[1], craft.aboard() ? Focus.SELF : new Focus(null, craft.id())));
            boolean followed = focus.craft() != null && focus.craft().equals(craft.id());
            boolean under = Math.hypot(p[0] - mouseX, p[1] - mouseY) < 10;
            if (mine || followed || under) {
                Component name = craft.aboard() ? Component.translatable("map.beyondthecosmos.orbit.your_craft") : craftName(craft);
                tag(name, p[0], p[1], (mine ? 4 : 3) * ts, colour, false, mine ? RANK_YOU : followed || under ? RANK_CRAFT_ORBIT : RANK_CRAFT);
            }
            if (followed && craft.aboard()) focus = Focus.SELF;
        }
        if (ownCraft() == null) {
            Vec3 at = playerAt(time);
            float[] p = view.project(at.x, at.y, at.z);
            if (p != null) {
                craftMark(gui, p[0], p[1], 4 * ts, 0xFF6CFF8A);
                picks.add(new Picked(p[0], p[1], Focus.SELF));
                tag(Component.translatable("map.beyondthecosmos.orbit.you"), p[0], p[1], 4 * ts, 0xFF6CFF8A, false, RANK_YOU);
            }
        }
        if (!inSpace && focus.craft() != null && craft(focus.craft()) == null) focus = Focus.SELF;
    }
    private static void diamond(GuiGraphics gui, float x, float y, float size, int argb) {
        MapDraw.triangle(gui, x, y - size, x - size, y, x + size, y, argb);
        MapDraw.triangle(gui, x - size, y, x, y + size, x + size, y, argb);
    }
    private void craftMark(GuiGraphics gui, float x, float y, float size, int argb) {
        diamond(gui, x, y, size + 2.5f * MapDraw.pixel(), 0xC0000000);
        diamond(gui, x, y, size, argb);
        mark(x, y, size + ts);
    }

    private record Orbiting(Gravity.Ruler ruler, Orbit orbit, Vec3 at, double height, double speed, double radius) {}
    private record Shown(Orbiting orbiting, boolean escaping, boolean fallsIn, @Nullable PathAhead ahead) {}

    @Nullable private PathAhead ahead;

    private enum Look {
        OWN(0xFF6CFF8A, 1.8f, 360), LEFT(0xFF6CFF8A, 1.8f, 360), LEFT_DIM(0xA06CFF8A, 1.4f, 240),
        FOLLOWED(0xE8E4ECF6, 1.6f, 360), OTHER(0x90B0C0D4, 1.2f, 160);
        final int colour, steps;
        final float width;
        Look(int colour, float width, int steps) { this.colour = colour; this.width = width; this.steps = steps; }
        int apsis() { return this == FOLLOWED ? 0xFFE4ECF6 : 0xFFC8FFD6; }
        int rank() { return this == OWN ? RANK_OWN : RANK_CRAFT_ORBIT; }
    }
    private record CraftLine(float x, float y, UUID craft) {}
    private final List<CraftLine> craftLines = new ArrayList<>();
    @Nullable private Shown leftShown, followedShown;
    private int othersDrawn;
    @Nullable private PathAhead leftAhead;
    @Nullable private UUID leftAheadOf;

    private static boolean alone(Orbiting orbiting) {
        Orbit orbit = orbiting.orbit();
        return orbit.closed() && orbiting.ruler().alone(orbiting.ruler().center().add(orbit.at(Math.PI)));
    }

    private void craftOrbits(GuiGraphics gui, double time, Vec3 camera, boolean ownOrbit) {
        leftShown = followedShown = null;
        othersDrawn = 0;
        var news = MapCrafts.latest();
        boolean left = false;
        for (var craft : news.crafts()) {
            if (craft.aboard()) continue;
            boolean followed = focus.craft() != null && focus.craft().equals(craft.id());
            var state = new State(craft.at(), craft.velocity(), news.time());
            var orbiting = orbitingFrom(state, time);
            if (craft.yours()) {
                left = true;
                leftShown = leftOrbit(gui, time, camera, craft.id(), state, orbiting, ownOrbit && !followed ? Look.LEFT_DIM : Look.LEFT, followed || !ownOrbit);
                if (followed) followedShown = leftShown;
            } else if (followed) followedShown = conicShown(gui, time, camera, orbiting, Look.FOLLOWED, craft.id(), true);
            else if (conicShown(gui, time, camera, orbiting, Look.OTHER, craft.id(), false) != null) othersDrawn++;
        }
        if (!left) { leftAhead = null; leftAheadOf = null; }
    }
    private Shown leftOrbit(GuiGraphics gui, double time, Vec3 camera, UUID craft, State state, Orbiting orbiting, Look look, boolean apsides) {
        if (!alone(orbiting)) {
            var path = leftPath(craft, state);
            if (path != null) return pathShown(gui, time, camera, orbiting, path, look, craft, apsides);
        } else { leftAhead = null; leftAheadOf = null; }
        return conicShown(gui, time, camera, orbiting, look, craft, apsides);
    }
    @Nullable private PathAhead leftPath(UUID craft, State state) {
        boolean stale = leftAhead == null || !craft.equals(leftAheadOf) || state.then() < leftAhead.begun();
        if (!stale) {
            var expected = leftAhead.at(state.then());
            double slack = Math.clamp(SpaceTime.rate(), 1, 1_000);
            stale = expected == null || expected.at().distanceTo(state.at()) > 10 * slack || expected.velocity().distanceTo(state.velocity()) > 0.5 * Math.sqrt(slack);
        }
        if (stale) {
            leftAhead = new PathAhead(state.at(), state.velocity(), state.then());
            leftAheadOf = craft;
        }
        long until = System.nanoTime() + (stale ? PATH_NANOS_BEGUN : PATH_NANOS_A_FRAME);
        while (!leftAhead.done() && System.nanoTime() < until) leftAhead.advance(16);
        return leftAhead;
    }
    private boolean small(Orbiting orbiting) {
        Orbit orbit = orbiting.orbit();
        Vec3 middle = orbiting.ruler().center();
        Vec3 far = orbit.closed() ? middle.add(orbit.at(Math.PI)) : orbiting.at();
        float[] m = view.project(middle.x, middle.y, middle.z), f = view.project(far.x, far.y, far.z);
        return m != null && f != null && Math.hypot(f[0] - m[0], f[1] - m[1]) < 4;
    }
    @Nullable private UUID craftLineNear(double x, double y, double within) {
        CraftLine nearest = null;
        double best = within * within;
        for (var line : craftLines) {
            double d = (line.x() - x) * (line.x() - x) + (line.y() - y) * (line.y() - y);
            if (d < best) { best = d; nearest = line; }
        }
        return nearest == null ? null : nearest.craft();
    }

    @Nullable private PathAhead pathAhead(double time) {
        var state = state(time);
        if (state == null) { ahead = null; return null; }
        boolean stale = ahead == null || state.then() < ahead.begun();
        if (!stale) {
            var expected = ahead.at(state.then());
            double slack = Math.clamp(SpaceTime.rate(), 1, 1_000);
            stale = expected == null || expected.at().distanceTo(state.at()) > slack || expected.velocity().distanceTo(state.velocity()) > 0.1 * Math.sqrt(slack);
        }
        if (stale) {
            ahead = new PathAhead(state.at(), state.velocity(), state.then());
            pathsBegun++;
        }
        long until = System.nanoTime() + (stale ? PATH_NANOS_BEGUN : PATH_NANOS_A_FRAME);
        while (!ahead.done() && System.nanoTime() < until) ahead.advance(16);
        return ahead;
    }
    private static final long PATH_NANOS_A_FRAME = 3_000_000, PATH_NANOS_BEGUN = 8_000_000;
    private static int pathsBegun;

    record State(Vec3 at, Vec3 velocity, double then) {}
    private static final double FLYING = 1;
    @Nullable static State state(double time) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return null;
        boolean space = game.level.dimension().equals(CelestialBodies.SPACE);
        float partial = (float) Math.clamp(time - game.level.getGameTime(), 0, 1);
        Chord chord = null;
        if (space && sable()) {
            var on = SableCrew.chord(game.player);
            if (on != null) chord = new Chord(on.craft(), SpaceFrame.toTrue(on.from(), on.fromTick()),
                    SpaceFrame.toTrue(on.to(), on.toTick()), on.fromTick(), on.toTick(),
                    SpaceTime.at(on.fromTick()), SpaceTime.at(on.toTick()));
        }
        else if (!space && sable()) {
            var world = CelestialBodies.forSurface(game.level.dimension());
            var on = world.isPresent() ? SableCrew.chord(game.player) : null;
            if (on != null && on.toTick() > on.fromTick() && on.to().distanceTo(on.from()) * 20 / (on.toTick() - on.fromTick()) > FLYING) {
                var body = world.get();
                double ticks = on.toTick() - on.fromTick(), tick = (on.fromTick() + on.toTick()) / 2;
                Vec3 middle = on.from().lerp(on.to(), 0.5), at = body.spacePosition(middle, tick);
                Vec3 half = body.craftToSpace(on.to().subtract(on.from()).scale(20 / ticks), at, body.frameAt(middle.x, middle.z, tick), tick)
                        .scale((SpaceTime.at(on.toTick()) - SpaceTime.at(on.fromTick())) / 40);
                chord = new Chord(on.craft(), at.subtract(half), at.add(half),
                        on.fromTick(), on.toTick(), SpaceTime.at(on.fromTick()), SpaceTime.at(on.toTick()));
            }
        }
        var own = ownCraft();
        if (chord == null && own == null && space && SpaceCarry.falling()) {
            var player = game.player;
            long now = game.level.getGameTime();
            chord = new Chord(player.getUUID(), SpaceFrame.toTrue(new Vec3(player.xo, player.yo, player.zo), now - 1),
                    SpaceFrame.toTrue(player.position(), now), now - 1, now,
                    SpaceTime.at(now - 1), SpaceTime.at(now));
        }
        if (chord != null) {
            var moving = moving(chord, partial);
            if (moving != null) return moving;
        } else newer = older = null;
        if (own != null) return new State(own.at(), own.velocity(), MapCrafts.latest().time());
        return null;
    }
    private record Chord(UUID who, Vec3 from, Vec3 to, double fromTick, double toTick, double fromClock, double toClock) {}
    @Nullable private static Chord newer, older;
    @Nullable private static State moving(Chord chord, float partial) {
        if (newer != null && newer.who().equals(chord.who()) && newer.toTick() == chord.toTick()) newer = chord;
        else {
            boolean follows = newer != null && newer.who().equals(chord.who()) && Math.abs(newer.toTick() - chord.fromTick()) < 1.0E-6
                    && Math.abs(newer.toClock() - chord.fromClock()) < 1.0E-6;
            older = follows ? newer : null;
            newer = chord;
        }
        State now = middle(newer);
        State before = older == null ? null : middle(older);
        if (now == null || before == null) return now;
        double then = before.then() + partial * (now.then() - before.then());
        State a = carried(before, then), b = carried(now, then);
        return new State(a.at().lerp(b.at(), partial), a.velocity().lerp(b.velocity(), partial), then);
    }
    @Nullable private static State middle(Chord chord) {
        double ticks = chord.toClock() - chord.fromClock();
        if (ticks < 1.0E-3) return null;
        return new State(chord.from().lerp(chord.to(), 0.5), chord.to().subtract(chord.from()).scale(20 / ticks),
                SpaceTime.game((chord.fromClock() + chord.toClock()) / 2));
    }
    private static State carried(State state, double then) {
        double seconds = (then - state.then()) / 20;
        Vec3 pull = Gravity.at(state.at(), state.velocity(), state.then());
        return new State(state.at().add(state.velocity().scale(seconds)).add(pull.scale(seconds * seconds / 2)),
                state.velocity().add(pull.scale(seconds)), then);
    }
    private static Boolean sable;
    private static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }

    @Nullable private Shown ownOrbit(GuiGraphics gui, double time, Vec3 camera, @Nullable Orbiting orbiting) {
        if (orbiting == null) { ahead = null; return null; }
        if (!alone(orbiting)) {
            var path = pathAhead(time);
            if (path != null) return pathShown(gui, time, camera, orbiting, path, Look.OWN, null, true);
        } else ahead = null;
        return conicShown(gui, time, camera, orbiting, Look.OWN, null, true);
    }
    @Nullable private Shown conicShown(GuiGraphics gui, double time, Vec3 camera, Orbiting orbiting, Look look, @Nullable UUID craft, boolean apsides) {
        if (look == Look.OTHER && small(orbiting)) return null;
        var ruler = orbiting.ruler();
        Orbit orbit = orbiting.orbit();
        double radius = orbiting.radius();
        boolean closed = orbit.closed();
        double start = closed ? orbit.eccentric(orbit.anomaly()) : orbit.anomaly(), end = closed ? start + 2 * Math.PI : orbit.reach() * 0.999;
        int steps = look.steps;
        int every = look == Look.OTHER ? 8 : 4;
        float[] xyxy = new float[steps * 4];
        int count = 0;
        Vec3 last = null;
        boolean escaping = false, fallsIn = false;
        for (int k = 0; k <= steps; k++) {
            double step = start + (end - start) * k / steps, anomaly = closed ? orbit.fromEccentric(step) : step;
            Vec3 from = closed ? orbit.atEccentric(step) : orbit.at(anomaly), point = ruler.center().add(from);
            if (from.length() < radius) { fallsIn = true; break; }
            if (k % every == 0 && Gravity.ruler(point, time).body() != ruler.body()) { escaping = true; break; }
            if (last != null && !hidden(camera, last.add(point).scale(0.5), ruler.center(), radius)) {
                float[] segment = view.projectSegment(last.x, last.y, last.z, point.x, point.y, point.z);
                if (segment != null) { System.arraycopy(segment, 0, xyxy, 4 * count, 4); count++; }
            }
            float[] onScreen = view.project(point.x, point.y, point.z);
            if (onScreen != null) {
                if (look == Look.OWN) wayPoints.add(wayPoint(onScreen[0], onScreen[1], time + 20 * orbit.timeTo(anomaly), false));
                else if (craft != null && k % 3 == 0) craftLines.add(new CraftLine(onScreen[0], onScreen[1], craft));
            }
            last = point;
        }
        if (count == 0 && look == Look.OTHER) return null;
        if (look == Look.OTHER) MapDraw.segments(gui, xyxy, count, look.width * ts, look.colour);
        else outlined(gui, xyxy, count, look.width * ts, look.colour);
        if (apsides) {
            float[] low = view.project(ruler.center().add(orbit.at(0)).x, ruler.center().add(orbit.at(0)).y, ruler.center().add(orbit.at(0)).z);
            float[] middle = view.project(ruler.center().x, ruler.center().y, ruler.center().z);
            Vec3 top = closed ? ruler.center().add(orbit.at(Math.PI)) : null;
            float[] high = top == null ? null : view.project(top.x, top.y, top.z);
            boolean big = low == null || middle == null || Math.hypot(low[0] - middle[0], low[1] - middle[1]) > 24 * ts
                    || high != null && Math.hypot(high[0] - middle[0], high[1] - middle[1]) > 24 * ts;
            if (big && orbit.lowest() > radius && Double.isFinite(orbit.timeToLowest()))
                apsis(gui, ruler.center().add(orbit.at(0)), "pe", orbit.lowest() - radius, orbit.timeToLowest(), look.apsis(), look.rank());
            if (big && orbit.closed() && !escaping && orbit.highest() > radius)
                apsis(gui, ruler.center().add(orbit.at(Math.PI)), "ap", orbit.highest() - radius, orbit.timeToHighest(), look.apsis(), look.rank());
        }
        return new Shown(orbiting, escaping || !orbit.closed(), fallsIn || orbit.lowest() <= radius, null);
    }

    private static final int[] STRETCHES = {0xFF6CFF8A, 0xFF4FDCE0, 0xFF7C9CFF};
    private Shown pathShown(GuiGraphics gui, double time, Vec3 camera, Orbiting orbiting, PathAhead path, Look look, @Nullable UUID craft, boolean apsides) {
        var points = path.points();
        float[][] strips = new float[STRETCHES.length][];
        int[] counts = new int[STRETCHES.length];
        for (int i = 0; i < STRETCHES.length; i++) strips[i] = new float[Math.max(4, points.size() * 4)];
        int stretch = 0;
        Vec3 last = null;
        CelestialBody lastBody = null;
        boolean started = false;
        var here = path.at(time);
        if (here != null) { last = here.at(); lastBody = here.body(); started = true; }
        for (var point : points) {
            if (point.time() < time) { if (!started) lastBody = point.body(); continue; }
            var body = point.body();
            if (started && body != lastBody) { stretch = Math.min(stretch + 1, STRETCHES.length - 1); last = null; }
            started = true;
            Vec3 middleThen = middle(body, point.at(), point.time());
            Vec3 middleNow = middle(body, point.at(), time);
            Vec3 drawn = point.at().subtract(middleThen).add(middleNow);
            double size = size(body, point.at());
            if (last != null && !hidden(camera, last.add(drawn).scale(0.5), middleNow, size)) {
                float[] segment = view.projectSegment(last.x, last.y, last.z, drawn.x, drawn.y, drawn.z);
                if (segment != null) { System.arraycopy(segment, 0, strips[stretch], 4 * counts[stretch], 4); counts[stretch]++; }
            }
            float[] onScreen = view.project(drawn.x, drawn.y, drawn.z);
            if (onScreen != null) {
                if (look == Look.OWN) wayPoints.add(wayPoint(onScreen[0], onScreen[1], point.time(), false));
                else if (craft != null) craftLines.add(new CraftLine(onScreen[0], onScreen[1], craft));
            }
            last = drawn;
            lastBody = body;
        }
        for (int i = 0; i < STRETCHES.length; i++)
            outlined(gui, strips[i], counts[i], (i == 0 ? look.width : 1.4f) * ts, look == Look.LEFT_DIM ? (STRETCHES[i] & 0xFFFFFF) | 0xA0000000 : STRETCHES[i]);
        var ruler = orbiting.ruler();
        Orbit orbit = orbiting.orbit();
        double radius = orbiting.radius();
        Vec3 low = ruler.center().add(orbit.at(0));
        if (apsides && orbit.lowest() > radius && Double.isFinite(orbit.timeToLowest()) && ruler.alone(low) && orbit.timeToLowest() * 20 < path.points().get(path.points().size() - 1).time() - time)
            apsis(gui, low, "pe", orbit.lowest() - radius, orbit.timeToLowest(), look.apsis(), look.rank());
        var summary = path.summary();
        if (apsides && summary.passes() != null && summary.passTime() > time && path.ending() != PathAhead.Ending.GROUND) {
            var nearest = path.at(summary.passTime());
            if (nearest != null) {
                var body = summary.passes();
                Vec3 drawn = nearest.at().subtract(body.center(summary.passTime())).add(body.center(time));
                apsis(gui, drawn, "pe", summary.passHeight(), (summary.passTime() - time) / 20, look.apsis(), look.rank());
            }
        }
        boolean leaves = Double.isFinite(summary.leaving());
        boolean fallsIn = path.ending() == PathAhead.Ending.GROUND && path.landed() == ruler.body() && !leaves
                || path.ending() == PathAhead.Ending.SUN && ruler.body() == null;
        return new Shown(orbiting, leaves, fallsIn, path);
    }
    private static boolean hidden(Vec3 camera, Vec3 point, Vec3 middle, double radius) {
        if (point.distanceToSqr(middle) < radius * radius) return true;
        Vec3 toward = point.subtract(camera);
        double length = toward.length();
        if (length < 1) return false;
        Vec3 way = toward.scale(1 / length), toMiddle = middle.subtract(camera);
        double along = toMiddle.dot(way);
        if (along <= 0 || along >= length) return false;
        return toMiddle.lengthSqr() - along * along < radius * radius;
    }
    private void apsis(GuiGraphics gui, Vec3 at, String which, double height, double seconds, int colour, int rank) {
        float[] p = view.project(at.x, at.y, at.z);
        if (p == null) return;
        float half = 2.2f * ts, edge = half + 1.5f * MapDraw.pixel();
        MapDraw.rect(gui, p[0] - edge, p[1] - edge, p[0] + edge, p[1] + edge, 0xC0000000);
        MapDraw.rect(gui, p[0] - half, p[1] - half, p[0] + half, p[1] + half, colour);
        mark(p[0], p[1], half + ts);
        tag(apsisText(which, height, seconds), p[0], p[1], half, colour, false, rank);
    }
    private static Component apsisText(String which, double height, double seconds) {
        var text = Component.translatable("map.beyondthecosmos.orbit.mark_" + which, blocks(height));
        if (Double.isFinite(seconds)) text.append(Component.translatable("map.beyondthecosmos.orbit.mark_in", clock(seconds)).withStyle(s -> s.withColor(DIM & 0xFFFFFF)));
        return text;
    }
    private static Component apsisLine(String which, double height, double seconds) {
        return Double.isFinite(seconds) ? Component.translatable("map.beyondthecosmos.orbit." + which, blocks(height), clock(seconds))
                : Component.translatable("map.beyondthecosmos.orbit.mark_" + which, blocks(height));
    }
    private static void outlined(GuiGraphics gui, float[] xyxy, int count, float width, int argb) {
        if (count == 0) return;
        MapDraw.segments(gui, xyxy, count, width + 4 * MapDraw.pixel(), ((argb >>> 24) * 0x70 / 255) << 24);
        MapDraw.segments(gui, xyxy, count, width, argb);
    }
    private static final int DIM = 0xFF8C98AC, BRIGHT = 0xFFE8EEF6, PLAIN = 0xFFC8D0DC;

    private final List<float[]> labels = new ArrayList<>();

    private void panel(GuiGraphics gui, double time, @Nullable Shown shown) {
        List<Component> lines = new ArrayList<>();
        Shown told = shown;
        if (focus.world() != null) {
            lines.add(focus.world().displayName());
            lines.add(Component.translatable("map.beyondthecosmos.orbit.distance", blocks(focus.world().distanceFrom(playerAt(time), time))));
        } else if (focus.craft() != null) {
            lines.add(craftName(craft(focus.craft())));
            told = followedShown;
        } else if (focus.rock() >= 0) {
            int rock = focus.rock();
            lines.add(Component.literal(Belt.designation(rock)));
            lines.add(BeltTracking.described(rock));
            Vec3 at = Belt.center(rock, time);
            lines.add(Component.translatable("map.beyondthecosmos.orbit.distance", blocks(Math.max(0, at.distanceTo(playerAt(time)) - Belt.size(rock) / 2))));
            var own = state(time);
            if (own != null) lines.add(Component.translatable("map.beyondthecosmos.rock.speed",
                    speed(own.velocity().subtract(Belt.velocity(rock, time).scale(20)).length())));
        } else lines.add(Component.translatable(ownCraft() != null ? "map.beyondthecosmos.orbit.your_craft" : "map.beyondthecosmos.orbit.you"));
        int orbitFrom = lines.size();
        if (focus.craft() == null && told == null && leftShown != null) {
            lines.add(craftName(leftCraft()));
            told = leftShown;
        }
        if (told != null) orbitLines(lines, told, time);
        int nodeFrom = lines.size();
        nodeLines(lines, time);
        List<String> text = new ArrayList<>(lines.size());
        for (var line : lines) text.add(line.getString());
        panelText = text;
        int apsisColour = (told != null && told == followedShown && told != leftShown ? Look.FOLLOWED : Look.OWN).apsis();
        float pad = 4 * ts, line = (font.lineHeight + 1) * ts, gap = 5 * ts, wide = 0, p = MapDraw.pixel();
        for (var each : lines) wide = Math.max(wide, font.width(each) * ts);
        int breaks = (orbitFrom < nodeFrom ? 1 : 0) + (nodeFrom < lines.size() ? 1 : 0);
        float left = 6 * ts, bottom = height - 6 * ts, right = left + wide + 2 * pad;
        float top = bottom - (lines.size() * line - ts + breaks * gap + 2 * pad);
        plate(gui, left, top, right, bottom, 0xD0070B14);
        edge(gui, left, top, right, bottom, 0x28FFFFFF);
        float y = top + pad;
        for (int i = 0; i < lines.size(); i++) {
            if (i == orbitFrom && orbitFrom < nodeFrom || i == nodeFrom) {
                float middle = Math.round((y + (gap - 2 * ts) / 2) / p) * p;
                MapDraw.rect(gui, left + pad, middle, right - pad, middle + p, 0x30FFFFFF);
                y += gap;
            }
            text(gui, i == 0 ? lines.get(i) : styled(lines.get(i), apsisColour), left + pad, y, i == 0 ? 0xFFFFFFFF : PLAIN);
            y += line;
        }
        keepClear.add(new float[] {left - 2 * ts, top - 2 * ts, right + 2 * ts, bottom + 2 * ts});
    }
    private static Component styled(Component line, int apsisColour) {
        if (line.getStyle().getColor() != null) return line;
        String text = line.getString();
        int split = -1, nameColour = DIM;
        if (line.getContents() instanceof TranslatableContents words
                && words.getKey().matches("map\\.beyondthecosmos\\.orbit\\.(mark_)?(ap|pe)")) {
            split = text.indexOf(' ');
            nameColour = apsisColour;
        } else {
            int colon = text.indexOf(": ");
            if (colon > 0) split = colon + 1;
        }
        if (split <= 0) return line;
        int named = nameColour;
        return Component.literal(text.substring(0, split)).withStyle(s -> s.withColor(named & 0xFFFFFF))
                .append(Component.literal(text.substring(split)).withStyle(s -> s.withColor(BRIGHT & 0xFFFFFF)));
    }
    private List<String> panelText = List.of();
    private void orbitLines(List<Component> lines, Shown shown, double time) {
        var orbiting = shown.orbiting();
        var ruler = orbiting.ruler();
        Component name = MapWorld.of(ruler).calledName();
        lines.add(Component.translatable("map.beyondthecosmos.orbit.orbiting", name));
        lines.add(Component.translatable("map.beyondthecosmos.orbit.height", blocks(orbiting.height())));
        lines.add(Component.translatable("map.beyondthecosmos.orbit.speed", String.format(Locale.ROOT, "%,.0f", orbiting.speed())));
        var orbit = orbiting.orbit();
        double radius = orbiting.radius();
        if (orbit.closed() && !shown.escaping()) lines.add(apsisLine("ap", orbit.highest() - radius, orbit.timeToHighest()));
        if (shown.fallsIn()) lines.add(Component.translatable(ruler.body() != null ? "map.beyondthecosmos.orbit.impact"
                : ruler.system() == StarSystem.GARGANTUA ? "map.beyondthecosmos.orbit.impact_gargantua" : "map.beyondthecosmos.orbit.impact_sun"));
        else lines.add(apsisLine("pe", orbit.lowest() - radius, orbit.timeToLowest()));
        var ahead = shown.ahead();
        if (ahead != null) {
            var summary = ahead.summary();
            if (Double.isFinite(summary.leaving())) {
                lines.add(Component.translatable("map.beyondthecosmos.orbit.leaving", name, clock(Math.max(0, (summary.leaving() - time) / 20))));
                var next = summary.nextOrbit();
                Component nextName = summary.next() == null ? MapWorld.star(ruler.system()).calledName() : MapWorld.of(summary.next()).calledName();
                double nextRadius = summary.next() == null ? ruler.system().starRadius() : summary.next().halfSize();
                if (next != null && next.closed())
                    lines.add(Component.translatable("map.beyondthecosmos.orbit.then", nextName, blocks(next.lowest() - nextRadius), blocks(next.highest() - nextRadius)));
                else if (next != null && summary.next() == null)
                    lines.add(Component.translatable("map.beyondthecosmos.orbit.then_out"));
            }
            if (summary.passes() != null && summary.passes() != ruler.body() && summary.passTime() > time)
                lines.add(Component.translatable("map.beyondthecosmos.orbit.passes", MapWorld.of(summary.passes()).calledName(),
                        blocks(summary.passHeight()), clock((summary.passTime() - time) / 20)));
            if (ahead.ending() == PathAhead.Ending.SUN && ruler.body() != null)
                lines.add(Component.translatable(ruler.system() == StarSystem.GARGANTUA ? "map.beyondthecosmos.orbit.then_gargantua" : "map.beyondthecosmos.orbit.then_sun"));
            else if (ahead.ending() == PathAhead.Ending.GROUND && ahead.landed() != ruler.body() && ahead.landed() != null)
                lines.add(Component.translatable("map.beyondthecosmos.orbit.then_lands", MapWorld.of(ahead.landed()).calledName()));
            else if (ahead.ending() == PathAhead.Ending.THROUGH && ahead.landed() != null)
                lines.add(Component.translatable("map.beyondthecosmos.orbit.then_through", MapWorld.of(ahead.landed()).calledName()));
        } else if (shown.escaping()) lines.add(Component.translatable("map.beyondthecosmos.orbit.escaping", name));
        if (!shown.escaping() && !shown.fallsIn() && orbit.closed()) lines.add(Component.translatable("map.beyondthecosmos.orbit.lap", clock(orbit.period())));
    }
    private void nodeLines(List<Component> lines, double time) {
        var nodes = ManeuverNodes.nodes();
        var node = ManeuverNodes.selected() != null ? ManeuverNodes.selected() : nodes.isEmpty() ? null : nodes.get(0);
        if (node == null) return;
        boolean next = node == nodes.get(0);
        var burn = next ? ManeuverNodes.next() : null;
        double left = burn != null ? burn.deltaV().length() : node.deltaV(), toNode = (node.time() - time) / 20;
        lines.add(Component.translatable(toNode < -0.5 ? "map.beyondthecosmos.orbit.node_past" : "map.beyondthecosmos.orbit.node", clock(Math.abs(toNode)), speed(node.deltaV())).withStyle(s -> s.withColor(PLANNED & 0xFFFFFF)));
        lines.add(Component.translatable("map.beyondthecosmos.orbit.node_prograde", speed(node.prograde())).withStyle(s -> s.withColor(HANDLE_COLOURS[0] & 0xFFFFFF))
                .append(Component.literal("  "))
                .append(Component.translatable("map.beyondthecosmos.orbit.node_normal", speed(node.normal())).withStyle(s -> s.withColor(HANDLE_COLOURS[2] & 0xFFFFFF)))
                .append(Component.literal("  "))
                .append(Component.translatable("map.beyondthecosmos.orbit.node_radial", speed(node.radial())).withStyle(s -> s.withColor(HANDLE_COLOURS[4] & 0xFFFFFF))));
        if (burn != null) lines.add(Component.translatable("map.beyondthecosmos.orbit.node_left", speed(left)));
        double push = NavTargets.fullThrottleAcceleration.getAsDouble();
        if (Double.isFinite(push) && push > 0) {
            double seconds = left / push;
            lines.add(Component.translatable("map.beyondthecosmos.orbit.node_burn", clock(seconds), clock(Math.max(0, toNode - seconds / 2))));
        } else lines.add(Component.translatable("map.beyondthecosmos.orbit.node_burn_unknown"));
        var ruler = Gravity.ruler(node.at(), node.time());
        Orbit orbit = Orbit.of(ruler.mu(), node.at().subtract(ruler.center()), node.after().subtract(ruler.velocity().scale(20)));
        double radius = ruler.radius();
        Component name = MapWorld.of(ruler).calledName();
        if (orbit.lowest() <= radius) lines.add(Component.translatable("map.beyondthecosmos.orbit.node_down", name));
        else if (orbit.closed() && ruler.alone(ruler.center().add(orbit.at(Math.PI))))
            lines.add(Component.translatable("map.beyondthecosmos.orbit.node_after", blocks(orbit.highest() - radius), blocks(orbit.lowest() - radius)));
        else if (node.path != null && node.path.done() && node.path.ending() == PathAhead.Ending.GOING && !Double.isFinite(node.path.summary().leaving())) {
            double far = 0;
            for (var point : node.path.points())
                far = Math.max(far, point.at().distanceTo(middle(ruler.body(), point.at(), point.time())));
            lines.add(Component.translatable("map.beyondthecosmos.orbit.node_edge", name, blocks(far - radius), blocks(orbit.lowest() - radius)));
        } else lines.add(Component.translatable("map.beyondthecosmos.orbit.node_leaves", name));
    }
    private static String speed(double speed) { return String.format(Locale.ROOT, "%,.1f", speed); }

    static String blocks(double blocks) {
        if (!Double.isFinite(blocks)) return "-";
        return Math.abs(blocks) >= 10_000 ? String.format(Locale.ROOT, "%,.1fk", blocks / 1000) : String.format(Locale.ROOT, "%,.0f", blocks);
    }
    public static String clock(double seconds) {
        if (!Double.isFinite(seconds)) return "-";
        long s = Math.round(seconds);
        if (s >= 172_800) return String.format(Locale.ROOT, "%dd %d:%02d:%02d", s / 86_400, s / 3600 % 24, s / 60 % 60, s % 60);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        distance = Math.clamp(distance * Math.pow(0.85, scrollY), closest(), farthest());
        return true;
    }
    private static double closest() {
        if (focus != null && focus.rock() >= 0) return Math.max(40, Belt.size(focus.rock()) * 0.8);
        return focus != null && focus.world() != null ? focus.world().halfSize() * 1.3 : 40;
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (menu != null) {
            float[] box = menuBox(menu);
            var chosen = menu;
            menu = null;
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && mouseX >= box[0] && mouseX < box[2] && mouseY >= box[1] && mouseY < box[3]) {
                int row = (int) ((mouseY - box[1]) / box[4]);
                if (row > 0 && chosen.node() != null && row == menuLines(chosen).size() - 1) ManeuverNodes.delete(chosen.node());
                else if (row > 0 && chosen.world() != null && chosen.world().body() != null) {
                    var body = chosen.world().body();
                    NavTarget.set(NavTarget.is(body) ? null : body);
                } else if (chosen.rock() >= 0) TransferPlanner.plan(Belt.body(chosen.rock()));
                else if (chosen.world().body() != null) {
                    TransferPlanner.plan(chosen.world().body());
                    if (CelestialBodies.wormhole(chosen.world().body())) NavTarget.set(chosen.world().body());
                }
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            var mark = nodeNear(mouseX, mouseY);
            var world = worldNear(mouseX, mouseY, false);
            if (world != null) { menu = new Menu((int) mouseX, (int) mouseY, world, -1, mark == null ? null : mark.node()); return true; }
            if (mark != null) { ManeuverNodes.delete(mark.node()); return true; }
            int rock = rockNear(mouseX, mouseY);
            if (rock >= 0) { menu = new Menu((int) mouseX, (int) mouseY, null, rock, null); return true; }
            var on = wayNear(mouseX, mouseY, 7, false);
            if (on != null) {
                if (!TimeWarpClient.warpTo(on.time()))
                    tell(Component.translatable("hud.beyondthecosmos.warp.moment_near"));
                return true;
            }
            world = worldNear(mouseX, mouseY, true);
            if (world != null) { menu = new Menu((int) mouseX, (int) mouseY, world); return true; }
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (var handle : handles)
                if (Math.hypot(handle.x() - mouseX, handle.y() - mouseY) < 6) { pulling = handle; return true; }
            var mark = nodeNear(mouseX, mouseY);
            if (mark != null) { ManeuverNodes.selected = mark.node(); movingNode = true; return true; }
            Picked nearest = pickNear(mouseX, mouseY);
            if (nearest != null) { follow(nearest.focus()); dragging = false; return true; }
            var on = wayNear(mouseX, mouseY, 7, false);
            if (on != null) { ManeuverNodes.place(on.time()); return true; }
            ManeuverNodes.selected = null;
            pressedLine = craftLineNear(mouseX, mouseY, 5);
            pressedX = mouseX;
            pressedY = mouseY;
            pressedYaw = yaw;
            pressedPitch = pitch;
            dragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    @Nullable private UUID pressedLine;
    private double pressedX, pressedY, pressedYaw, pressedPitch;
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && pressedLine != null && Math.hypot(mouseX - pressedX, mouseY - pressedY) < 4) {
            yaw = pressedYaw;
            pitch = pressedPitch;
            follow(new Focus(null, pressedLine));
        }
        pressedLine = null;
        dragging = false;
        pulling = null;
        movingNode = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (pulling != null) return true;
        if (movingNode && ManeuverNodes.selected() != null) {
            var on = wayNear(mouseX, mouseY, 60, true);
            if (on != null) ManeuverNodes.move(ManeuverNodes.selected(), on.time());
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            yaw += dragX * 0.01;
            pitch = Math.clamp(pitch + dragY * 0.01, -1.55, 1.55);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SolarSystemMap.KEY.matches(keyCode, scanCode)) { onClose(); return true; }
        if (keyCode == GLFW.GLFW_KEY_TAB) { follow(next((modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1)); return true; }
        if (keyCode == GLFW.GLFW_KEY_H) { helpOpen = !helpOpen; return true; }
        if ((keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) && ManeuverNodes.selected() != null) {
            ManeuverNodes.delete(ManeuverNodes.selected());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    private static List<Focus> targets() {
        List<Focus> all = new ArrayList<>();
        all.add(Focus.SELF);
        for (var craft : MapCrafts.latest().crafts()) if (!craft.aboard() && craft.yours()) all.add(new Focus(null, craft.id()));
        for (var craft : MapCrafts.latest().crafts()) if (!craft.aboard() && !craft.yours()) all.add(new Focus(null, craft.id()));
        for (var world : MapWorld.values()) if (shown(world)) all.add(new Focus(world, null));
        for (int rock : BeltTracking.last()) all.add(Focus.rock(rock));
        return all;
    }
    private static Focus next(int step) {
        var all = targets();
        int at = all.indexOf(focus);
        return all.get(Math.floorMod((at < 0 ? 0 : at) + step, all.size()));
    }
    static void follow(Focus next) {
        focus = next;
        if (next.world() != null) distance = Math.clamp(next.world().halfSize() * 6, closest(), farthest());
        else if (next.rock() >= 0) distance = Math.clamp(Belt.size(next.rock()) * 8, closest(), farthest());
        else distance = Math.max(distance, 2000);
    }

    public static List<float[]> handlesShown() {
        List<float[]> all = new ArrayList<>();
        if (Minecraft.getInstance().screen instanceof OrbitMapScreen map) for (var handle : map.handles) all.add(new float[] {handle.x(), handle.y()});
        return all;
    }
    public static List<float[]> nodesShown() {
        List<float[]> all = new ArrayList<>();
        if (Minecraft.getInstance().screen instanceof OrbitMapScreen map) for (var mark : map.nodeMarks) all.add(new float[] {mark.x(), mark.y()});
        return all;
    }
    public static List<double[]> wayShown() {
        List<double[]> all = new ArrayList<>();
        if (Minecraft.getInstance().screen instanceof OrbitMapScreen map)
            for (var point : map.wayPoints) if (!point.planned()) all.add(new double[] {point.x(), point.y(), point.time()});
        return all;
    }

    public static String followed() {
        return focus == null ? "nothing" : focus.world() != null ? focus.world().id() : focus.craft() != null ? "craft"
                : focus.rock() >= 0 ? Belt.ID + focus.rock() : "self";
    }
    public static void viewRock(int rock, double newDistance, double newYaw, double newPitch) {
        focus = Focus.rock(rock);
        distance = newDistance; yaw = newYaw; pitch = newPitch;
    }
    public static void view(@Nullable MapWorld world, double newDistance, double newYaw, double newPitch) {
        focus = world == null ? Focus.SELF : new Focus(world, null);
        distance = newDistance; yaw = newYaw; pitch = newPitch;
    }
    public record PathShown(double leaving, String next, double lowest, double highest, boolean closed, String ending, int points, boolean done) {}
    public static String pathStretches() {
        return Minecraft.getInstance().screen instanceof OrbitMapScreen map && map.ahead != null ? map.ahead.stretches() : "none";
    }
    @Nullable public static PathShown pathShown() {
        var game = Minecraft.getInstance();
        if (!(game.screen instanceof OrbitMapScreen map) || map.ahead == null || game.level == null) return null;
        var summary = map.ahead.summary();
        var next = summary.nextOrbit();
        String nextName = !Double.isFinite(summary.leaving()) ? "none" : summary.next() == null ? "sun" : summary.next().id();
        return new PathShown((summary.leaving() - game.level.getGameTime()) / 20, nextName,
                next == null ? Double.NaN : next.lowest(), next == null ? Double.NaN : next.highest(), next != null && next.closed(),
                map.ahead.ending().name().toLowerCase(Locale.ROOT), map.ahead.points().size(), map.ahead.done());
    }
    public record Frame(long nanos, double lowest, double highest, double pathBegun, int pathPoints, boolean pathDone, int pathsBegun, double clock, @Nullable Vec3 at) {}
    private static final List<Frame> FRAMES = new ArrayList<>();
    private static boolean recording;
    public static void record(boolean on) { recording = on; FRAMES.clear(); }
    public static List<Frame> frames() { return List.copyOf(FRAMES); }
    private void frame(@Nullable Shown shown) {
        if (FRAMES.size() >= 50_000) return;
        double lowest = Double.NaN, highest = Double.NaN;
        if (shown != null) {
            Orbit orbit = shown.orbiting().orbit();
            lowest = orbit.lowest() - shown.orbiting().radius();
            highest = orbit.highest() - shown.orbiting().radius();
        }
        var path = shown == null ? null : shown.ahead();
        var game = Minecraft.getInstance();
        double clock = SpaceTime.at(now(game.getTimer().getGameTimeDeltaPartialTick(false)));
        FRAMES.add(new Frame(System.nanoTime(), lowest, highest, path == null ? Double.NaN : path.begun(),
                path == null ? 0 : path.points().size(), path != null && path.done(), pathsBegun, clock, shown == null ? null : shown.orbiting().at()));
    }
    @Nullable public static double[] plannedPathShown() {
        var nodes = ManeuverNodes.nodes();
        if (nodes.isEmpty() || nodes.get(0).path == null) return null;
        var path = nodes.get(0).path;
        var points = path.points();
        return new double[] {points.size(), points.get(points.size() - 1).clock() - points.get(0).clock(), path.done() ? 1 : 0};
    }
    @Nullable public static Vec3 craftShown(UUID id) {
        var level = Minecraft.getInstance().level;
        var craft = level == null ? null : craft(id);
        return craft == null ? null : craftAt(craft, level.getGameTime());
    }
    @Nullable public static double[] orbitShown() {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        var orbiting = orbiting(level.getGameTime());
        if (orbiting == null) return null;
        Orbit orbit = orbiting.orbit();
        return new double[] {orbiting.height(), orbit.lowest() - orbiting.radius(), orbit.highest() - orbiting.radius(), orbit.period()};
    }
    private static double[] numbers(Shown shown) {
        var orbiting = shown.orbiting();
        Orbit orbit = orbiting.orbit();
        var body = orbiting.ruler().body();
        return new double[] {orbiting.height(), orbit.lowest() - orbiting.radius(), orbit.highest() - orbiting.radius(), orbit.period(),
                body == CelestialBodies.EARTH ? 1 : body == CelestialBodies.MOON ? 2 : 0};
    }
    @Nullable public static double[] leftOrbitShown() {
        return Minecraft.getInstance().screen instanceof OrbitMapScreen map && map.leftShown != null ? numbers(map.leftShown) : null;
    }
    @Nullable public static double[] followedOrbitShown() {
        return Minecraft.getInstance().screen instanceof OrbitMapScreen map && map.followedShown != null ? numbers(map.followedShown) : null;
    }
    public static int othersShown() { return Minecraft.getInstance().screen instanceof OrbitMapScreen map ? map.othersDrawn : 0; }
    public static List<String> panelShown() { return Minecraft.getInstance().screen instanceof OrbitMapScreen map ? map.panelText : List.of(); }
    @Nullable public static UUID followedCraft() { return focus == null ? null : focus.craft(); }
    @Nullable public static float[] craftMarkShown(UUID id) {
        if (Minecraft.getInstance().screen instanceof OrbitMapScreen map)
            for (var pick : map.picks) if (id.equals(pick.focus().craft())) return new float[] {pick.x(), pick.y()};
        return null;
    }
    @Nullable public static float[] craftLineShown(UUID id) {
        if (!(Minecraft.getInstance().screen instanceof OrbitMapScreen map)) return null;
        float[] mark = craftMarkShown(id);
        for (var line : map.craftLines) {
            if (!line.craft().equals(id) || line.x() < 20 || line.y() < 20 || line.x() > map.width - 20 || line.y() > map.height - 20) continue;
            if (mark != null && Math.hypot(line.x() - mark[0], line.y() - mark[1]) < 30) continue;
            boolean clear = map.pickNear(line.x(), line.y()) == null && map.wayNear(line.x(), line.y(), 12, false) == null;
            for (var other : map.craftLines) if (!other.craft().equals(id) && Math.hypot(other.x() - line.x(), other.y() - line.y()) < 12) clear = false;
            if (clear) return new float[] {line.x(), line.y()};
        }
        return null;
    }
}
