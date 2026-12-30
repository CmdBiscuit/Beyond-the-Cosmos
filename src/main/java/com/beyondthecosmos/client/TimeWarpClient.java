package com.beyondthecosmos.client;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.ManeuverNodes;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.rocketry.NavTargets;
import com.beyondthecosmos.client.space.SpaceNavigationHud;
import com.beyondthecosmos.space.Rails;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.TimeWarp;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Time warp in the player's game. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class TimeWarpClient {
    private static final String CATEGORY = "key.categories.beyondthecosmos";
    public static final KeyMapping FASTER = key("warp_faster", GLFW.GLFW_KEY_PERIOD), SLOWER = key("warp_slower", GLFW.GLFW_KEY_COMMA),
            STOP = key("warp_stop", GLFW.GLFW_KEY_SEMICOLON), TO_NODE = key("warp_to_node", GLFW.GLFW_KEY_APOSTROPHE);
    public static final List<KeyMapping> KEYS = List.of(FASTER, SLOWER, STOP, TO_NODE);
    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.beyondthecosmos." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, CATEGORY);
    }

    private static volatile TimeWarp.State state = TimeWarp.State.NORMAL;
    private static long shownUntil;
    private static final long SHOWN_NANOS = 4_000_000_000L;

    public static int level() { return state.level(); }
    public static TimeWarp.State state() { return state; }

    public static void received(TimeWarp.State news) {
        if (!news.equals(state)) shownUntil = System.nanoTime() + SHOWN_NANOS;
        state = news;
        if (System.nanoTime() - askedAt > 1_000_000_000L) { asking = news.asked(); askingRails = news.askedRails(); }
    }

    public static float tickMillis() {
        if (state.level() <= 1) return 0;
        var level = Minecraft.getInstance().level;
        if (level == null || !level.tickRateManager().runsNormally()) return 0;
        float millis = level.tickRateManager().millisecondsPerTick();
        return millis < 50 ? millis : 0;
    }

    @SubscribeEvent public static void keyboard(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) return;
        var game = Minecraft.getInstance();
        if (game.player == null || game.screen != null && !(game.screen instanceof OrbitMapScreen)) return;
        var key = InputConstants.getKey(event.getKey(), event.getScanCode());
        boolean physics = !state.canRail() || (event.getModifiers() & GLFW.GLFW_MOD_ALT) != 0;
        int step = pressed(FASTER, key) ? 1 : pressed(SLOWER, key) ? -1 : 0;
        if (pressed(TO_NODE, key)) { warpToNode(); return; }
        if (pressed(STOP, key)) ask(1, 0);
        else if (step != 0 && physics) ask(asking + step, 0);
        else if (step != 0) ask(1, askingRails + step);
    }
    private static boolean pressed(KeyMapping ours, InputConstants.Key key) {
        var modifier = ours.getKeyModifier();
        return ours.getKey().equals(key) && (modifier == KeyModifier.NONE || modifier.isActive(ours.getKeyConflictContext()));
    }
    public static void ask(int level) { ask(level, 0); }
    public static void ask(int level, int rails) { ask(level, rails, Double.NaN); }
    private static void ask(int level, int rails, double until) {
        var game = Minecraft.getInstance();
        shownUntil = System.nanoTime() + SHOWN_NANOS;
        if (game.getConnection() == null || !game.getConnection().hasChannel(TimeWarp.Ask.TYPE)) return;
        asking = Math.clamp(level, 1, TimeWarp.mostPhysics());
        askingRails = Math.clamp(rails, 0, TimeWarp.mostRails());
        askedAt = System.nanoTime();
        toNode = false;
        PacketDistributor.sendToServer(new TimeWarp.Ask(asking, askingRails, until));
    }

    public static boolean warpTo(double gameTime) {
        var game = Minecraft.getInstance();
        if (game.player != null && TimeWarp.mostRails() == 0) {
            OrbitMapScreen.tell(Component.translatable("hud.beyondthecosmos.warp.rails_off"));
            return true;
        }
        if (game.level == null || gameTime - game.level.getGameTime() < 2 * TimeWarp.ARRIVE) return false;
        ask(1, TimeWarp.MOST_RAILS, SpaceTime.at(gameTime));
        return true;
    }
    private static final double NODE_SPARE = 20, NODE_UNKNOWN = 30;
    public static boolean warpToNode() {
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null) return false;
        var burn = ManeuverNodes.next();
        if (burn == null) {
            OrbitMapScreen.tell(Component.translatable("hud.beyondthecosmos.warp.no_node"));
            return false;
        }
        double push = NavTargets.fullThrottleAcceleration.getAsDouble();
        double before = Double.isFinite(push) && push > 0 ? burn.deltaV().length() / push / 2 + NODE_SPARE : NODE_UNKNOWN;
        double now = game.level.getGameTime() + (double) game.getTimer().getGameTimeDeltaPartialTick(false);
        if (!warpTo(now + (burn.secondsToNode() - before) * 20)) {
            OrbitMapScreen.tell(Component.translatable("hud.beyondthecosmos.warp.node_near"));
            return false;
        }
        toNode = true;
        return true;
    }
    private static boolean toNode;
    public static void nodeMoved() {
        if (!toNode || !Double.isFinite(state.until()) && System.nanoTime() - askedAt > 1_000_000_000L) return;
        var game = Minecraft.getInstance();
        var burn = ManeuverNodes.next();
        if (game.level == null || burn == null) return;
        double push = NavTargets.fullThrottleAcceleration.getAsDouble();
        double before = Double.isFinite(push) && push > 0 ? burn.deltaV().length() / push / 2 + NODE_SPARE : NODE_UNKNOWN;
        double now = game.level.getGameTime() + (double) game.getTimer().getGameTimeDeltaPartialTick(false);
        if (warpTo(now + (burn.secondsToNode() - before) * 20)) toNode = true;
        else ask(1, 0);
    }
    private static int askingRails;
    private static long askedAt;
    private static int asking = 1;

    @SubscribeEvent public static void in(ClientPlayerNetworkEvent.LoggingIn event) { state = TimeWarp.State.NORMAL; shownUntil = 0; asking = 1; askingRails = 0; }
    @SubscribeEvent public static void out(ClientPlayerNetworkEvent.LoggingOut event) { state = TimeWarp.State.NORMAL; shownUntil = 0; asking = 1; askingRails = 0; }

    private static final int PLATE = 0x99101A28, LIT = 0xFFF2B04A, ASKED = 0xFF8C6A34, UNLIT = 0xFF3C4654, TEXT = 0xFFF4E3C0, MUTED = 0xFFB8AC9E;
    public static void render(GuiGraphics gui, DeltaTracker delta) {
        var game = Minecraft.getInstance();
        if (game.options.hideGui || game.screen instanceof OrbitMapScreen) return;
        draw(gui, 6);
    }
    private static int[] lastPlate;
    public static int[] lastPlate() { return lastPlate; }
    public static void draw(GuiGraphics gui, int top) {
        var game = Minecraft.getInstance();
        lastPlate = null;
        if (game.player == null) return;
        var now = state;
        boolean rails = now.rails() > 0 || now.askedRails() > 0;
        if (now.level() <= 1 && now.asked() <= 1 && !rails && System.nanoTime() > shownUntil) return;
        Component title = now.rails() > 0 ? Component.translatable("hud.beyondthecosmos.warp.rails", String.format(Locale.ROOT, "%,d", TimeWarp.rails(now.rails())))
                : now.level() > 1 ? Component.translatable("hud.beyondthecosmos.warp.physics", now.level())
                : Component.translatable("hud.beyondthecosmos.warp.normal");
        Component why = rails ? switch (now.railsWhy()) {
            case TimeWarp.OTHERS -> Component.translatable("hud.beyondthecosmos.warp.rails_others");
            case Rails.WAIT -> Component.translatable("hud.beyondthecosmos.warp.rails_wait");
            case Rails.THRUST -> Component.translatable("hud.beyondthecosmos.warp.rails_thrust");
            case Rails.AIR -> now.craft().isEmpty() ? Component.translatable("hud.beyondthecosmos.warp.rails_air")
                    : Component.translatable("hud.beyondthecosmos.warp.rails_air_craft", now.craft());
            case Rails.HEIGHT -> Component.translatable("hud.beyondthecosmos.warp.rails_height", String.format(Locale.ROOT, "%,d", TimeWarp.rails(now.rails())));
            case Rails.LOW -> now.craft().isEmpty() ? Component.translatable("hud.beyondthecosmos.warp.rails_ahead")
                    : Component.translatable("hud.beyondthecosmos.warp.rails_ahead_craft", now.craft());
            case TimeWarp.EDGE -> Component.translatable("hud.beyondthecosmos.warp.rails_edge");
            case TimeWarp.TARGET -> Component.translatable("hud.beyondthecosmos.warp.rails_target");
            case TimeWarp.FROZEN -> Component.translatable("hud.beyondthecosmos.warp.frozen");
            default -> null;
        } : switch (now.why()) {
            case TimeWarp.OTHERS -> Component.translatable("hud.beyondthecosmos.warp.others", now.others(), now.asked());
            case TimeWarp.SPEED -> Component.translatable("hud.beyondthecosmos.warp.speed", now.level());
            case TimeWarp.BEHIND -> Component.translatable("hud.beyondthecosmos.warp.behind", now.level());
            case TimeWarp.FROZEN -> Component.translatable("hud.beyondthecosmos.warp.frozen");
            default -> null;
        };
        Component date = null;
        if (rails && game.level != null) {
            long day = game.level.getDayTime();
            date = Component.translatable("hud.beyondthecosmos.warp.date", day / 24_000 + 1, String.format(Locale.ROOT, "%02d:%02d",
                    (day % 24_000 / 1_000 + 6) % 24, day % 1_000 * 60 / 1_000));
        }
        Component to = null;
        if (rails && Double.isFinite(now.until()) && game.level != null) {
            double left = now.until() - SpaceTime.at(game.level.getGameTime() + (double) game.getTimer().getGameTimeDeltaPartialTick(false));
            to = Component.translatable("hud.beyondthecosmos.warp.to", OrbitMapScreen.clock(Math.max(0, left / 20)));
        }
        int count = Math.max(1, rails ? TimeWarp.mostRails() : TimeWarp.mostPhysics()), lit = rails ? now.rails() : now.level() - 1, wanted = rails ? now.askedRails() : now.asked() - 1;
        int arrows = count * 7 + 1, first = arrows + 6 + game.font.width(title);
        int wide = Math.max(Math.max(first, to == null ? 0 : game.font.width(to)), Math.max(why == null ? 0 : game.font.width(why), date == null ? 0 : game.font.width(date))) + 12;
        int high = 17 + (why == null ? 0 : 12) + (date == null ? 0 : 12) + (to == null ? 0 : 12);
        int left = (gui.guiWidth() - wide) / 2;
        int panelRight = SpaceNavigationHud.panelRight(), panelBottom = SpaceNavigationHud.panelBottom();
        if (panelRight > 0 && top < panelBottom && left < panelRight + 6) {
            int room = gui.guiWidth() - panelRight - 12;
            if (wide <= room) left = panelRight + 6 + (room - wide) / 2;
            else { left = 10; top = panelBottom + 6; }
        }
        gui.fill(left, top, left + wide, top + high, PLATE);
        lastPlate = new int[] {left, top, left + wide, top + high};
        int x = left + (wide - first) / 2, y = top + 5;
        if (!rails) { lit++; wanted++; }
        for (int i = 1; i <= count; i++) arrow(gui, x + (i - 1) * 7, y, i <= lit ? LIT : i <= wanted ? ASKED : UNLIT);
        gui.drawString(game.font, title, x + arrows + 6, y, TEXT);
        int line = y + 12;
        if (date != null) { gui.drawString(game.font, date, left + (wide - game.font.width(date)) / 2, line, TEXT); line += 12; }
        if (to != null) { gui.drawString(game.font, to, left + (wide - game.font.width(to)) / 2, line, TEXT); line += 12; }
        if (why != null) gui.drawString(game.font, why, left + (wide - game.font.width(why)) / 2, line, MUTED);
    }
    private static void arrow(GuiGraphics gui, int x, int y, int colour) {
        for (int column = 0; column < 4; column++) gui.fill(x + column, y + column, x + column + 1, y + 7 - column, colour);
    }

    private TimeWarpClient() {}
}
