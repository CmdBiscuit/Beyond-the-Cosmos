package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.rocketry.sable.SableChuteView;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.client.rocketry.sable.SableStrutView;
import com.beyondthecosmos.fuel.FuelGauges;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.rocketry.Parachutes;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.TrueMotion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** The instruments at a rocket control panel's controls. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class RocketHud {
    private static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "textures/gui/rocket_hud.png");
    private static final int WIDTH = 466, HEIGHT = 85;
    private static final int BALL = 24;
    private static final int PANEL = 0xFF1E1610, BRASS_DARK = 0xFF2B1A0C, BRASS_SHADE = 0xFF7C5222, BRASS = 0xFFB8822F, BRASS_LIGHT = 0xFFDDAE4E,
            BRASS_SHINE = 0xFFF7DB86, AMBER = 0xFFFFB43C, AMBER_DIM = 0xFF9A6A1E, SCREEN = 0xFF0B0904, GREEN = 0xFF46E06A;
    private static final int KEYS_TICKS = 160;
    private static final int BOTTOM = 4;
    private static final int LIFT = BOTTOM + HEIGHT + 3 + 2 - 30;
    private static float scale = 1;
    private static int anchorX, anchorY;
    private static float scale(GuiGraphics gui) { return scaleFor(gui.guiWidth()); }
    public static int width() { return WIDTH; }
    public static float scaleFor(int guiWidth) {
        float wanted = CosmosClientConfig.get(CosmosClientConfig.ROCKET_HUD_SCALE).floatValue();
        float room = (guiWidth - 4) / (float) WIDTH, whole = (guiWidth - 6) / (float) WIDTH;
        return wanted > 1 && room >= 1 ? Math.min(wanted, room) : Math.min(wanted, whole);
    }
    private static int lift() { return scale == 1 ? LIFT : BOTTOM + Math.round(HEIGHT * scale) + 3 + 2 - 30; }
    public static boolean keyHints() { return CosmosClientConfig.get(CosmosClientConfig.KEY_HINTS); }
    private static final Set<ResourceLocation> HIDDEN = Set.of(VanillaGuiLayers.HOTBAR,
            VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL,
            VanillaGuiLayers.JUMP_METER, VanillaGuiLayers.SELECTED_ITEM_NAME);
    private static final Set<ResourceLocation> LIFTED = Set.of(VanillaGuiLayers.PLAYER_HEALTH,
            VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.FOOD_LEVEL,
            VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.VEHICLE_HEALTH,
            VanillaGuiLayers.OVERLAY_MESSAGE);
    private static final int[] HOLD_GRID = {ControlPanelBlockEntity.HOLD_STEADY, ControlPanelBlockEntity.HOLD_MANEUVER,
            ControlPanelBlockEntity.HOLD_PROGRADE, ControlPanelBlockEntity.HOLD_RETROGRADE, ControlPanelBlockEntity.HOLD_NORMAL,
            ControlPanelBlockEntity.HOLD_ANTI_NORMAL, ControlPanelBlockEntity.HOLD_RADIAL_OUT, ControlPanelBlockEntity.HOLD_RADIAL_IN};
    private static boolean lifting;

    @Nullable private static Vec3 last;
    @Nullable private static ResourceKey<Level> lastWorld;
    private static Vec3 velocity = Vec3.ZERO;
    private static double climb, speed, altitude;
    private static double apoapsis = Double.NaN, periapsis = Double.NaN, clear = Double.NaN;
    private static double heat, shield = Double.NaN;
    private static NavBall.Sky sky = new NavBall.Sky(new Vector3d(0, 1, 0), new Vector3d(0, 0, -1), null, null, null, 0);
    @Nullable private static NavTarget.Seen targetSeen;
    @Nullable private static int[][] chutes;
    private static final double[] chuteStrain = new double[ParachuteBlock.Kind.values().length];
    static { Arrays.fill(chuteStrain, Double.NaN); }
    private static List<LandingStrutBlockEntity> gear = List.of();
    private static int ticks;
    private static int rcsTicks = KEYS_TICKS;

    public static double[] readings() { return new double[] {altitude, climb, speed, heat, shield, apoapsis, periapsis}; }
    public static NavBall.Sky sky() { return sky; }
    public static String[] chuteWords() {
        return new String[] {chuteWord(ParachuteBlock.Kind.DROGUE).getString(), chuteWord(ParachuteBlock.Kind.MAIN).getString()};
    }
    static void reset() {
        gear = List.of();
        last = null;
        velocity = Vec3.ZERO;
        climb = speed = 0;
        apoapsis = periapsis = clear = Double.NaN;
        ticks = 0;
        rcsTicks = KEYS_TICKS;
    }
    static void rcsSwitched(boolean on) { rcsTicks = on ? 0 : KEYS_TICKS; }
    static void tick(Level level, BlockPos panel) {
        ticks++;
        rcsTicks++;
        boolean sable = ModList.get().isLoaded("sable");
        Vec3 now = sable ? SableCraftView.position(level, panel) : Vec3.atCenterOf(panel);
        if (level.dimension() != lastWorld) {
            last = null;
            velocity = Vec3.ZERO;
            lastWorld = level.dimension();
        }
        var player = Minecraft.getInstance().player;
        Vec3 aboard = sable && player != null ? SableCraftView.velocity(player) : null;
        if (aboard != null) velocity = velocity.add(aboard.subtract(velocity).scale(0.5));
        else if (last != null && now.distanceToSqr(last) < 400 * 400) velocity = velocity.add(now.subtract(last).scale(20).subtract(velocity).scale(0.3));
        last = now;
        double time = level.getGameTime();
        sky = NavBall.sky(level, now, velocity, time);
        speed = sky.speed();
        targetSeen = null;
        if (level.dimension() == CelestialBodies.SPACE) {
            Vec3 at = SpaceFrame.toTrue(now, time);
            targetSeen = NavTarget.from(at, SpaceFrame.at(now).trueVelocity(velocity, time), time);
            var ruler = Gravity.ruler(at, time);
            altitude = ruler.body() == null ? Double.NaN : ruler.body().distanceToSurface(at, time);
            climb = sky.prograde() == null ? 0 : sky.speed() * sky.prograde().dot(sky.up());
        } else {
            altitude = now.y - level.getSeaLevel();
            climb = velocity.y;
        }
        var motion = TrueMotion.of(level.dimension(), now, velocity, time);
        if (motion == null) apoapsis = periapsis = clear = Double.NaN;
        else {
            var round = motion.around(time);
            apoapsis = round.highest();
            periapsis = round.lowest();
            var body = round.ruler().body();
            var air = body == null ? null : Atmosphere.kindOf(body);
            clear = body == null ? Double.NaN : air == null ? 0 : Atmosphere.top(air);
        }
        if (sable) {
            var craft = SableCraftView.craft(panel);
            heat = craft == null ? 0 : ReentryHeat.hottestShare(craft, level);
            if (ticks % 10 == 1) {
                double[] shields = SableCraftView.shields(level, panel);
                shield = shields == null ? Double.NaN : shields[1];
                chutes = SableChuteView.chutes(level, panel);
                var legs = SableStrutView.legs(level, panel);
                gear = legs == null ? List.of() : legs;
            }
        }
        var air = Atmosphere.at(level.dimension(), now, time);
        for (var kind : ParachuteBlock.Kind.values()) {
            double against = air == null ? 0 : velocity.subtract(air.wind()).length();
            chuteStrain[kind.ordinal()] = air == null || air.density() < Parachutes.MIN_DENSITY ? Double.NaN
                    : Parachutes.strain(kind, air, against);
        }
    }

    @Nullable private static ControlPanelBlockEntity shown() {
        var game = Minecraft.getInstance();
        BlockPos panel = RocketControlClient.panel();
        if (panel == null || game.level == null || game.options.hideGui) return null;
        return game.level.getBlockEntity(panel) instanceof ControlPanelBlockEntity entity ? entity : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void beforeLayer(RenderGuiLayerEvent.Pre event) {
        lifting = false;
        if (shown() == null) return;
        if (HIDDEN.contains(event.getName())) { event.setCanceled(true); return; }
        if (!LIFTED.contains(event.getName())) return;
        event.getGuiGraphics().pose().pushPose();
        event.getGuiGraphics().pose().translate(0, -lift(), 0);
        lifting = true;
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void afterLayer(RenderGuiLayerEvent.Post event) {
        if (!lifting) return;
        lifting = false;
        event.getGuiGraphics().pose().popPose();
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        var game = Minecraft.getInstance();
        var entity = shown();
        if (entity == null) return;
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        var font = game.font;
        float throttle = RocketControlClient.throttle();
        boolean ignition = RocketControlClient.ignition();
        scale = scale(gui);
        int wide = scale == 1 ? WIDTH : Math.round(WIDTH * scale), high = scale == 1 ? HEIGHT : Math.round(HEIGHT * scale);
        int x = gui.guiWidth() / 2 - wide / 2, y = gui.guiHeight() - BOTTOM - high;
        anchorX = x;
        anchorY = y;
        if (scale != 1) {
            gui.pose().pushPose();
            gui.pose().translate(x, y, 0);
            gui.pose().scale(scale, scale, 1);
            gui.pose().translate(-x, -y, 0);
        }
        long time = game.level.getGameTime();
        boolean needed = entity.fuelMode() == ControlPanelBlockEntity.FUEL_NEEDED;
        int dry = needed ? entity.dryEngines() : 0;
        frame(gui, x, y);
        throttle(gui, x + 10, y + 8, throttle, ignition);
        lamps(gui, font, x + 26, y + 8, entity.thrusters(), dry, ignition && throttle > 0, time);
        attitude(gui, x + 76, y + 36, entity, partialTick);
        rcs(gui, font, x + 76, y + 64, RocketControlClient.rcs(), entity.rcsBlocks(), needed && entity.rcsDry(), time);
        holds(gui, font, x + 110, y + 5, RocketControlClient.rcs(), RocketControlClient.sas(), RocketControlClient.hold(), time);
        screen(gui, font, x + 154, y + 8, throttle, dry > 0, time);
        chutes(gui, font, x + 282, y + 5, time);
        gear(gui, font, x + 328, y + 5, (double) time + partialTick);
        stages(gui, font, x + 374, y + 5, entity.stages(), entity.fuelMode() == ControlPanelBlockEntity.FUEL_OFF ? new int[0] : entity.stageFuel(), ignition);
        fuel(gui, font, x + 420, y + 5, entity, time);
        if (scale != 1) gui.pose().popPose();
        int line = gui.guiHeight() - 72 - lift() - 14;
        if (!keyHints()) return;
        if (ticks < KEYS_TICKS) line = hint(gui, font, Component.translatable("hud.beyondthecosmos.rocket_keys"), line, ticks);
        if (RocketControlClient.rcs() && rcsTicks < KEYS_TICKS) {
            line = hint(gui, font, Component.translatable("hud.beyondthecosmos.rcs_keys"), line, rcsTicks);
            hint(gui, font, Component.translatable("hud.beyondthecosmos.sas_keys"), line, rcsTicks);
        }
    }
    private static int hint(GuiGraphics gui, Font font, Component keys, int y, int shownFor) {
        int alpha = Mth.clamp(Math.round(255 * (KEYS_TICKS - shownFor) / 20f), 4, 255);
        List<String> lines = hintLines(font, keys, gui.guiWidth());
        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i);
            gui.drawString(font, text, gui.guiWidth() / 2 - font.width(text) / 2, y - 12 * (lines.size() - 1 - i), alpha << 24 | 0xE8DCC4, true);
        }
        return y - 12 * lines.size();
    }
    public static List<String> hintLines(Font font, Component keys, int width) {
        String text = keys.getString();
        if (font.width(text) <= width - 8) return List.of(text);
        int best = -1, middle = text.length() / 2;
        for (int i = text.indexOf("  "); i >= 0; i = text.indexOf("  ", i + 2))
            if (best < 0 || Math.abs(i - middle) < Math.abs(best - middle)) best = i;
        return best < 0 ? List.of(text) : List.of(text.substring(0, best).strip(), text.substring(best).strip());
    }

    private static void rcs(GuiGraphics gui, Font font, int cx, int y, boolean on, int blocks, boolean dry, long time) {
        Component label = Component.translatable("hud.beyondthecosmos.rocket_rcs");
        int color = !on ? AMBER_DIM : blocks > 0 && !dry ? GREEN : (time / 10 & 1) == 0 ? 0xFFE0402A : 0xFF5A1A12;
        gui.drawString(font, label, cx - font.width(label) / 2 + 1, y, color, false);
    }

    private static void holds(GuiGraphics gui, Font font, int x, int y, boolean rcs, boolean sas, int hold, long time) {
        Component label = Component.translatable("hud.beyondthecosmos.rocket_sas");
        gui.drawString(font, label, x + 20 - font.width(label) / 2 + 1, y + 1, rcs && sas ? GREEN : AMBER_DIM, false);
        for (int k = 0; k < HOLD_GRID.length; k++) {
            int which = HOLD_GRID[k];
            int cellX = x + 2 + 19 * (k % 2), cellY = y + 12 + 13 * (k / 2);
            var mark = NavBall.Mark.values()[which];
            boolean chosen = which == hold && sas;
            if (chosen) {
                gui.fill(cellX - 1, cellY - 1, cellX + 18, cellY + 12, rcs ? BRASS_LIGHT : BRASS_SHADE);
                gui.fill(cellX, cellY, cellX + 17, cellY + 11, 0xFF120D08);
            } else gui.fill(cellX, cellY, cellX + 17, cellY + 11, 0xFF161009);
            int colour = mark.colour;
            if (!chosen || !rcs) colour = dim(colour, chosen ? 0.6f : 0.32f);
            NavBall.mark(gui, mark, cellX + 4, cellY + 1, colour, false);
        }
    }
    private static int dim(int colour, float kept) {
        int r = (colour >> 16 & 0xFF), g = (colour >> 8 & 0xFF), b = (colour & 0xFF);
        return 0xFF000000 | Math.round(0x1E + (r - 0x1E) * kept) << 16 | Math.round(0x16 + (g - 0x16) * kept) << 8 | Math.round(0x10 + (b - 0x10) * kept);
    }

    private static void frame(GuiGraphics gui, int x, int y) {
        gui.fill(x - 3, y - 3, x + WIDTH + 3, y + HEIGHT + 3, BRASS_DARK);
        gui.fill(x - 2, y - 2, x + WIDTH + 2, y + HEIGHT + 2, BRASS);
        gui.fill(x - 2, y - 2, x + WIDTH + 2, y - 1, BRASS_SHINE);
        gui.fill(x - 2, y - 1, x - 1, y + HEIGHT + 2, BRASS_LIGHT);
        gui.fill(x - 2, y + HEIGHT + 1, x + WIDTH + 2, y + HEIGHT + 2, BRASS_SHADE);
        gui.fill(x + WIDTH + 1, y - 1, x + WIDTH + 2, y + HEIGHT + 2, BRASS_SHADE);
        gui.fill(x, y, x + WIDTH, y + HEIGHT, BRASS_DARK);
        gui.fill(x + 1, y + 1, x + WIDTH, y + HEIGHT, PANEL);
        for (int[] corner : new int[][] {{x + 2, y + 2}, {x + WIDTH - 4, y + 2}, {x + 2, y + HEIGHT - 4}, {x + WIDTH - 4, y + HEIGHT - 4}}) {
            gui.fill(corner[0], corner[1], corner[0] + 2, corner[1] + 2, BRASS_SHADE);
            gui.fill(corner[0], corner[1], corner[0] + 1, corner[1] + 1, BRASS_SHINE);
        }
    }

    private static void throttle(GuiGraphics gui, int x, int y, float throttle, boolean ignition) {
        int bottom = y + 55, top = y + 1, travel = bottom - top;
        gui.fill(x, y, x + 10, y + 56, BRASS_DARK);
        gui.fill(x + 1, y + 1, x + 9, y + 55, 0xFF0C0805);
        int level = bottom - Math.round(travel * throttle);
        if (level < bottom) {
            if (ignition) gui.fillGradient(x + 2, level, x + 8, bottom, 0xFFFFD24A, 0xFFFF5A1A);
            else gui.fill(x + 2, level, x + 8, bottom, 0xFF5A4A34);
        }
        for (int quarter = 1; quarter <= 3; quarter++) {
            int at = bottom - travel * quarter / 4;
            gui.fill(x + 10, at, x + 13, at + 1, quarter == 2 ? BRASS_LIGHT : BRASS_SHADE);
        }
        gui.blit(ATLAS, x, level - 2, 84, 5, 9, 5, 128, 64);
    }

    private static void lamps(GuiGraphics gui, Font font, int x, int y, int thrusters, int dry, boolean firing, long time) {
        gui.blit(ATLAS, x, y, firing ? 70 : 56, 0, 14, 14, 128, 64);
        gui.drawString(font, Component.translatable("hud.beyondthecosmos.rocket_ignition"), x - 1, y + 16, firing ? AMBER : AMBER_DIM, false);
        if (thrusters == 0) {
            gui.blit(ATLAS, x + 4, y + 30, (time / 10 & 1) == 0 ? 94 : 84, 0, 5, 5, 128, 64);
            return;
        }
        for (int k = 0; k < Math.min(thrusters, 8); k++)
            gui.blit(ATLAS, x + 1 + 7 * (k % 2), y + 28 + 7 * (k / 2), k < dry ? (time / 8 & 1) == 0 ? 94 : 84 : firing ? 89 : 84, 0, 5, 5, 128, 64);
        if (thrusters > 8) gui.drawString(font, "+", x + 15, y + 49, AMBER_DIM, false);
    }

    private static void scissor(GuiGraphics gui, int x0, int y0, int x1, int y1) {
        if (scale == 1) {
            gui.enableScissor(x0, y0, x1, y1);
            return;
        }
        gui.enableScissor(Math.round(anchorX + (x0 - anchorX) * scale), Math.round(anchorY + (y0 - anchorY) * scale),
                Math.round(anchorX + (x1 - anchorX) * scale), Math.round(anchorY + (y1 - anchorY) * scale));
    }

    private static void attitude(GuiGraphics gui, int cx, int cy, ControlPanelBlockEntity panel, float partialTick) {
        Quaternionf turn = ModList.get().isLoaded("sable") ? SableCraftView.orientation(panel.getBlockPos(), partialTick) : null;
        scissor(gui, cx - BALL, cy - BALL, cx + BALL, cy + BALL);
        var seen = targetSeen;
        NavBall.draw(gui, cx, cy, BALL, panel, turn, sky, NavTargets.maneuver(), seen == null ? null : seen.direction());
        gui.disableScissor();
        if (seen != null) {
            var font = Minecraft.getInstance().font;
            Component line = Component.translatable("hud.beyondthecosmos.rocket_target",
                    MapWorld.of(seen.body()).displayName(), MapWorld.km(seen.distance()),
                    String.format(Locale.ROOT, "%+,.0f", seen.closing()));
            gui.drawString(font, line, cx - font.width(line) / 2, cy + BALL + 6, NavBall.Mark.TARGET.colour, true);
        }
        gui.blit(ATLAS, cx - 28, cy - 28, 0, 0, 56, 56, 128, 64);
        gui.fill(cx - 1, cy - BALL - 1, cx + 2, cy - BALL, 0xFFFFFFFF);
        int wing = 0xFFFF9A1E, edge = 0xFF1A1000;
        gui.fill(cx - 15, cy - 1, cx - 4, cy + 2, edge);
        gui.fill(cx - 14, cy, cx - 5, cy + 1, wing);
        gui.fill(cx + 5, cy - 1, cx + 16, cy + 2, edge);
        gui.fill(cx + 6, cy, cx + 15, cy + 1, wing);
        gui.fill(cx - 1, cy - 1, cx + 2, cy + 2, edge);
        gui.fill(cx, cy, cx + 1, cy + 1, wing);
    }

    private static void screen(GuiGraphics gui, Font font, int x, int y, float throttle, boolean noFuel, long time) {
        int width = 124, tall = 69;
        gui.fill(x, y, x + width, y + tall, BRASS_DARK);
        gui.fill(x + 1, y + 1, x + width, y + tall, BRASS_SHADE);
        gui.fill(x + 1, y + 1, x + width - 1, y + tall - 1, SCREEN);
        for (int line = y + 2; line < y + tall - 1; line += 2) gui.fill(x + 1, line, x + width - 1, line + 1, 0xFF110D06);
        String climbArrow = climb > 0.05 ? " ▲" : climb < -0.05 ? " ▼" : "  ";
        row(gui, font, x, y + 4, width, "hud.beyondthecosmos.rocket_altitude",
                Double.isNaN(altitude) ? Component.literal("—") : Component.translatable("hud.beyondthecosmos.rocket_metres", String.format(Locale.ROOT, "%,d", Math.round(altitude))));
        row(gui, font, x, y + 15, width, "hud.beyondthecosmos.rocket_climb",
                Component.translatable("hud.beyondthecosmos.rocket_speed_unit", String.format(Locale.ROOT, "%+.1f", climb)).append(climbArrow));
        row(gui, font, x, y + 26, width, "hud.beyondthecosmos.rocket_speed",
                Component.translatable("hud.beyondthecosmos.rocket_speed_unit", String.format(Locale.ROOT, "%.1f", speed)));
        orbit(gui, font, x, y + 37, width);
        if (noFuel) {
            gui.drawString(font, Component.translatable("hud.beyondthecosmos.rocket_throttle"), x + 6, y + 48, AMBER_DIM, false);
            Component out = Component.translatable("hud.beyondthecosmos.rocket_no_fuel");
            gui.drawString(font, out, x + width - 6 - font.width(out), y + 48, (time / 8 & 1) == 0 ? 0xFFFF3A2A : 0xFF7A1A12, false);
        } else row(gui, font, x, y + 48, width, "hud.beyondthecosmos.rocket_throttle",
                Component.literal(Math.round(throttle * 100) + " %"));
        Component heatLabel = Component.translatable("hud.beyondthecosmos.rocket_heat");
        gui.drawString(font, heatLabel, x + 6, y + 59, AMBER_DIM, false);
        int heatColour = heat >= 0.85 ? ((time / 5 & 1) == 0 ? 0xFFFF3A2A : 0xFF7A1A12) : heat >= 0.5 ? 0xFFFF7A1E : AMBER;
        gui.drawString(font, Math.round(heat * 100) + " %", x + 8 + font.width(heatLabel), y + 59, heatColour, false);
        Component shieldValue = Double.isNaN(shield) ? Component.literal("—") : Component.literal(Math.round(shield * 100) + " %");
        int shieldColour = Double.isNaN(shield) ? AMBER_DIM : shield < 0.25 ? 0xFFFF7A1E : AMBER;
        gui.drawString(font, shieldValue, x + width - 6 - font.width(shieldValue), y + 59, shieldColour, false);
        Component shieldLabel = Component.translatable("hud.beyondthecosmos.rocket_shield");
        gui.drawString(font, shieldLabel, x + width - 8 - font.width(shieldValue) - font.width(shieldLabel), y + 59, AMBER_DIM, false);
    }
    private static void orbit(GuiGraphics gui, Font font, int x, int y, int width) {
        Component highLabel = Component.translatable("hud.beyondthecosmos.rocket_apoapsis");
        gui.drawString(font, highLabel, x + 6, y, AMBER_DIM, false);
        Component high = Double.isNaN(apoapsis) ? Component.literal("—")
                : apoapsis == Double.POSITIVE_INFINITY ? Component.translatable("hud.beyondthecosmos.rocket_escape") : distance(apoapsis);
        gui.drawString(font, high, x + 8 + font.width(highLabel), y, AMBER, false);
        Component low = Double.isNaN(periapsis) ? Component.literal("—") : distance(periapsis);
        boolean round = periapsis > clear && apoapsis < Double.POSITIVE_INFINITY;
        gui.drawString(font, low, x + width - 6 - font.width(low), y, round ? GREEN : AMBER, false);
        Component lowLabel = Component.translatable("hud.beyondthecosmos.rocket_periapsis");
        gui.drawString(font, lowLabel, x + width - 8 - font.width(low) - font.width(lowLabel), y, AMBER_DIM, false);
    }
    static Component distance(double blocks) {
        double km = blocks / 1000, size = Math.abs(km);
        if (size >= 1.0E6) return Component.translatable("hud.beyondthecosmos.rocket_gm", String.format(Locale.ROOT, "%,.0f", km / 1.0E6));
        if (size >= 1.0E4) return Component.translatable("hud.beyondthecosmos.rocket_mm", String.format(Locale.ROOT, "%,.0f", km / 1000));
        return Component.translatable("hud.beyondthecosmos.rocket_km", String.format(Locale.ROOT, size >= 100 ? "%,.0f" : size >= 10 ? "%.1f" : "%.2f", km));
    }
    public static String orbitShown() {
        String high = Double.isNaN(apoapsis) ? "—" : apoapsis == Double.POSITIVE_INFINITY
                ? Component.translatable("hud.beyondthecosmos.rocket_escape").getString() : distance(apoapsis).getString();
        return Component.translatable("hud.beyondthecosmos.rocket_apoapsis").getString() + " " + high + " "
                + Component.translatable("hud.beyondthecosmos.rocket_periapsis").getString() + " " + (Double.isNaN(periapsis) ? "—" : distance(periapsis).getString());
    }
    private static void row(GuiGraphics gui, Font font, int x, int y, int width, String label, Component value) {
        gui.drawString(font, Component.translatable(label), x + 6, y, AMBER_DIM, false);
        gui.drawString(font, value, x + width - 6 - font.width(value), y, AMBER, false);
    }

    private static final int STAGE_ROWS = 5;
    private static final int STRIPE_YELLOW = 0xFFE8B21E, STRIPE_BLACK = 0xFF1A140E, STEEL = 0xFF8E969C, STEEL_DARK = 0xFF4A5056;

    public static int[] stagesShown() {
        var entity = shown();
        return entity == null ? new int[0] : entity.stages();
    }

    private static void stages(GuiGraphics gui, Font font, int x, int y, int[] stages, int[] fuel, boolean ignition) {
        Component label = Component.translatable("hud.beyondthecosmos.rocket_stage");
        gui.drawString(font, label, x + 22 - font.width(label) / 2 + 1, y + 1, stages.length > 0 && ignition ? AMBER : AMBER_DIM, false);
        if (stages.length == 0) {
            gui.drawString(font, "—", x + 22 - font.width("—") / 2 + 1, y + 37, AMBER_DIM, false);
            return;
        }
        for (int k = 0; k < Math.min(stages.length, STAGE_ROWS); k++) {
            int cellX = x + 2, cellY = y + 12 + 13 * k;
            boolean next = k == 0;
            if (next) {
                gui.fill(cellX - 1, cellY - 1, cellX + 41, cellY + 12, ignition ? BRASS_LIGHT : BRASS_SHADE);
                gui.fill(cellX, cellY, cellX + 40, cellY + 11, 0xFF120D08);
            } else gui.fill(cellX, cellY, cellX + 40, cellY + 11, 0xFF161009);
            int colour = next ? ignition ? AMBER : AMBER_DIM : dim(AMBER, 0.55f);
            if (k == STAGE_ROWS - 1 && stages.length > STAGE_ROWS) {
                String more = "+" + (stages.length - k);
                gui.drawString(font, more, cellX + 20 - font.width(more) / 2 + 1, cellY + 2, colour, false);
                continue;
            }
            int stack = stages[k] & 0xFFFF, radial = stages[k] >>> 16;
            gui.drawString(font, String.valueOf(k + 1), cellX + 3, cellY + 2, colour, false);
            decouplerMark(gui, cellX + 11, cellY + 3, stack == 0 && radial > 0, next || ignition);
            String many = "×" + (stack + radial);
            gui.drawString(font, many, cellX + 39 - font.width(many), cellY + 2, colour, false);
            float left = k < fuel.length ? FuelGauges.liquid(fuel[k]) : -1;
            if (left >= 0) {
                int full = Math.round(38 * left);
                int bar = left < 0.1f ? 0xFFE0402A : left < 0.25f ? AMBER : GREEN;
                gui.fill(cellX + 1, cellY + 10, cellX + 39, cellY + 11, 0xFF2A1E12);
                if (full > 0) gui.fill(cellX + 1, cellY + 10, cellX + 1 + full, cellY + 11, next || ignition ? bar : dim(bar, 0.55f));
            }
        }
    }

    private static void fuel(GuiGraphics gui, Font font, int x, int y, ControlPanelBlockEntity panel, long time) {
        int mode = panel.fuelMode();
        boolean out = mode == ControlPanelBlockEntity.FUEL_NEEDED && panel.dryEngines() > 0;
        Component label = Component.translatable(out ? "hud.beyondthecosmos.rocket_no_fuel" : "hud.beyondthecosmos.rocket_fuel");
        if (mode == ControlPanelBlockEntity.FUEL_ENDLESS) label = label.copy().append(" ∞");
        int labelColour = out ? (time / 8 & 1) == 0 ? 0xFFFF3A2A : 0xFF7A1A12 : mode == ControlPanelBlockEntity.FUEL_OFF ? AMBER_DIM : AMBER;
        gui.drawString(font, label, x + 22 - font.width(label) / 2 + 1, y + 1, labelColour, false);
        int[] gauges = panel.gauges();
        var kinds = Propellant.values();
        String[] letters = {"hud.beyondthecosmos.rocket_fuel_hydrogen", "hud.beyondthecosmos.rocket_fuel_oxygen", "hud.beyondthecosmos.rocket_fuel_mono"};
        int top = y + 13, tall = 52;
        for (int k = 0; k < 3; k++) {
            int gx = x + 5 + 13 * k;
            gui.fill(gx - 1, top - 1, gx + 9, top + tall + 1, BRASS_DARK);
            gui.fill(gx, top, gx + 8, top + tall, 0xFF0C0805);
            int held = gauges.length == 6 ? gauges[2 * k] : 0, room = gauges.length == 6 ? gauges[2 * k + 1] : 0;
            float share = mode == ControlPanelBlockEntity.FUEL_OFF || room <= 0 ? 0 : Math.min(1, held / (float) room);
            int level = Math.round((tall - 2) * share);
            int tint = kinds[k].colour;
            if (level > 0) gui.fillGradient(gx + 1, top + tall - 1 - level, gx + 7, top + tall - 1, tint, dim(tint, 0.7f));
            for (int quarter = 1; quarter <= 3; quarter++) {
                int at = top + tall - 1 - (tall - 2) * quarter / 4;
                gui.fill(gx, at, gx + 2, at + 1, quarter == 2 ? BRASS_LIGHT : BRASS_SHADE);
            }
            boolean low = mode == ControlPanelBlockEntity.FUEL_NEEDED && room > 0 && share < 0.1f;
            Component letter = Component.translatable(letters[k]);
            gui.drawString(font, letter, gx + 4 - font.width(letter) / 2 + 1, top + tall + 3,
                    low ? (time / 8 & 1) == 0 ? 0xFFFF3A2A : 0xFF7A1A12 : room > 0 ? AMBER : AMBER_DIM, false);
        }
        if (mode == ControlPanelBlockEntity.FUEL_OFF) {
            Component off = Component.translatable("hud.beyondthecosmos.rocket_fuel_off");
            int ox = x + 22 - font.width(off) / 2 + 1, oy = top + tall / 2 - 4;
            gui.fill(ox - 2, oy - 2, ox + font.width(off) + 1, oy + 9, PANEL);
            gui.drawString(font, off, ox, oy, AMBER_DIM, false);
        }
    }
    private static void decouplerMark(GuiGraphics gui, int x, int y, boolean radial, boolean bright) {
        float kept = bright ? 1 : 0.55f;
        int steel = dim(STEEL, kept), dark = dim(STEEL_DARK, kept), yellow = dim(STRIPE_YELLOW, kept), black = dim(STRIPE_BLACK, kept);
        if (!radial) {
            gui.fill(x, y, x + 9, y + 1, steel);
            for (int k = 0; k < 9; k++) gui.fill(x + k, y + 1, x + k + 1, y + 3, (k / 2 & 1) == 0 ? yellow : black);
            gui.fill(x, y + 3, x + 9, y + 4, steel);
            gui.fill(x, y + 4, x + 9, y + 5, dark);
            return;
        }
        gui.fill(x, y, x + 2, y + 5, dark);
        gui.fill(x + 2, y + 2, x + 6, y + 3, steel);
        for (int k = 0; k < 5; k++) gui.fill(x + 6, y + k, x + 8, y + k + 1, (k & 1) == 0 ? yellow : black);
    }

    public static String gearWord() { return gearWordNow(Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()).getString(); }
    private static Component gearWordNow(double time) {
        var legs = liveGear();
        if (legs.isEmpty()) return Component.literal("—");
        boolean down = false, up = false, moving = false;
        for (var leg : legs) {
            if (leg.deployed()) down = true;
            else up = true;
            if (leg.movingAt(time)) moving = true;
        }
        return Component.translatable(moving ? "hud.beyondthecosmos.gear_moving" : down && up ? "hud.beyondthecosmos.gear_mixed"
                : down ? "hud.beyondthecosmos.gear_down" : "hud.beyondthecosmos.gear_up");
    }
    private static List<LandingStrutBlockEntity> liveGear() {
        var legs = gear;
        boolean gone = false;
        for (var leg : legs) gone |= leg.isRemoved();
        if (!gone) return legs;
        var kept = new ArrayList<LandingStrutBlockEntity>();
        for (var leg : legs) if (!leg.isRemoved()) kept.add(leg);
        return gear = kept;
    }

    private static void gear(GuiGraphics gui, Font font, int x, int y, double time) {
        var legs = liveGear();
        boolean anyDown = false, anyGround = false;
        float most = 0;
        for (var leg : legs) {
            anyDown |= leg.deployed();
            if (leg.deployed() && leg.shownLoad > 0.001f) anyGround = true;
            if (leg.deployed()) most = Math.max(most, leg.shownLoad);
        }
        Component label = Component.translatable("hud.beyondthecosmos.rocket_gear");
        gui.drawString(font, label, x + 22 - font.width(label) / 2 + 1, y + 1, anyGround ? GREEN : anyDown ? AMBER : AMBER_DIM, false);
        int cellX = x + 2, cellY = y + 11;
        gui.fill(cellX - 1, cellY - 1, cellX + 41, cellY + 64, BRASS_DARK);
        gui.fill(cellX, cellY, cellX + 40, cellY + 63, 0xFF161009);
        if (legs.isEmpty()) {
            gui.drawString(font, "—", cellX + 20 - font.width("—") / 2 + 1, cellY + 26, AMBER_DIM, false);
            return;
        }
        double out = 0;
        int sides = 0;
        for (var leg : legs) {
            out += leg.shownDown(time);
            if (leg.side()) sides++;
        }
        int markColour = anyGround ? GREEN : anyDown ? AMBER : AMBER_DIM;
        if (2 * sides > legs.size()) sideLegMark(gui, cellX + 6, cellY + 3, (float) (out / legs.size()), markColour);
        else legMark(gui, cellX + 6, cellY + 3, (float) (out / legs.size()), markColour);
        String many = "×" + legs.size();
        gui.drawString(font, many, cellX + 39 - font.width(many), cellY + 5, AMBER_DIM, false);
        Component word = gearWordNow(time);
        gui.drawString(font, word, cellX + 20 - font.width(word) / 2 + 1, cellY + 21, anyGround ? GREEN : anyDown ? AMBER : AMBER_DIM, false);
        for (int k = 0; k < Math.min(legs.size(), 8); k++) {
            int lampX = cellX + 5 + 8 * (k % 4), lampY = cellY + 33 + 7 * (k / 4);
            if (k == 7 && legs.size() > 8) {
                gui.drawString(font, "+", lampX, lampY - 2, AMBER_DIM, false);
                break;
            }
            var leg = legs.get(k);
            int colour = !leg.deployed() ? 0xFF2E2216 : leg.shownLoad >= 1 ? UNSAFE_RED : leg.shownLoad > 0.8f ? RISKY_ORANGE
                    : leg.shownLoad > 0.001f ? GREEN : AMBER_DIM;
            gui.fill(lampX, lampY, lampX + 5, lampY + 5, 0xFF0C0805);
            gui.fill(lampX + 1, lampY + 1, lampX + 4, lampY + 4, colour);
        }
        int barX = cellX + 4, barY = cellY + 53, barW = 32;
        gui.fill(barX - 1, barY - 1, barX + barW + 1, barY + 5, BRASS_SHADE);
        gui.fill(barX, barY, barX + barW, barY + 4, 0xFF0C0805);
        int filled = Math.round(barW * Math.min(1, most));
        if (filled > 0) gui.fill(barX, barY, barX + filled, barY + 4, most >= 1 ? UNSAFE_RED : most > 0.8f ? RISKY_ORANGE : GREEN);
        int rated = barX + Math.round(barW * (float) LandingStrutBlock.RATED_IN);
        gui.fill(rated, barY - 1, rated + 1, barY + 5, BRASS_LIGHT);
    }
    private static void legMark(GuiGraphics gui, int x, int y, float out, int colour) {
        int legLength = Math.round(8 * Mth.clamp(out, 0, 1));
        gui.fill(x, y, x + 9, y + 1, STEEL);
        gui.fill(x + 2, y + 1, x + 7, y + 6, STEEL_DARK);
        gui.fill(x + 3, y + 1, x + 4, y + 6, STEEL);
        gui.fill(x + 4, y + 6, x + 5, y + 6 + legLength, 0xFFE8EAED);
        gui.fill(x + 1, y + 6 + legLength, x + 8, y + 8 + legLength, colour);
    }
    private static void sideLegMark(GuiGraphics gui, int x, int y, float down, int colour) {
        gui.fill(x, y, x + 1, y + 12, STEEL);
        gui.fill(x + 1, y + 6, x + 3, y + 11, STEEL_DARK);
        gui.fill(x + 2, y + 7, x + 4, y + 9, STEEL);
        double a = Math.toRadians(LandingStrutBlockEntity.UP_ANGLE - Mth.clamp(down, 0, 1)
                * (LandingStrutBlockEntity.UP_ANGLE - LandingStrutBlockEntity.DOWN_ANGLE));
        int footX = x + 3, footY = y + 8;
        for (int t = 1; t <= 7; t++) {
            footX = x + 3 + (int) Math.round(t * Math.sin(a));
            footY = y + 8 + (int) Math.round(t * Math.cos(a));
            gui.fill(footX, footY, footX + 1, footY + 1, 0xFFE8EAED);
        }
        int padY = Math.cos(a) >= 0 ? footY + 1 : footY - 2;
        gui.fill(footX - 2, padY, footX + 3, padY + 2, colour);
    }

    private static final int SAFE_GREEN = GREEN, RISKY_ORANGE = 0xFFFF9A1E, UNSAFE_RED = 0xFFFF3A2A, CHUTE_ORANGE = 0xFFE8641E, CHUTE_WHITE = 0xFFF2EEE4;

    private static void chutes(GuiGraphics gui, Font font, int x, int y, long time) {
        var kinds = ParachuteBlock.Kind.values();
        boolean anyOpen = false, anyArmed = false;
        if (chutes != null) for (var kind : kinds) {
            anyOpen |= count(kind, ParachuteBlock.Stage.OPEN) > 0;
            anyArmed |= count(kind, ParachuteBlock.Stage.ARMED) > 0;
        }
        Component label = Component.translatable("hud.beyondthecosmos.rocket_chute");
        gui.drawString(font, label, x + 22 - font.width(label) / 2 + 1, y + 1, anyOpen ? GREEN : anyArmed ? AMBER : AMBER_DIM, false);
        for (int row = 0; row < 2; row++) {
            var kind = row == 0 ? ParachuteBlock.Kind.DROGUE : ParachuteBlock.Kind.MAIN;
            int most = 0;
            for (var other : kinds) {
                if (other.main() != (row == 1) || chutes == null) continue;
                int n = 0;
                for (int count : chutes[other.ordinal()]) n += count;
                if (n > most) { most = n; kind = other; }
            }
            int cellX = x + 2, cellY = y + 11 + 33 * row;
            gui.fill(cellX - 1, cellY - 1, cellX + 41, cellY + 31, BRASS_DARK);
            gui.fill(cellX, cellY, cellX + 40, cellY + 30, 0xFF161009);
            Component name = Component.translatable("hud.beyondthecosmos.rocket_chute_" + kind.id);
            gui.drawString(font, name, cellX + 3, cellY + 2, AMBER_DIM, false);
            int total = 0;
            if (chutes != null) for (int count : chutes[kind.ordinal()]) total += count;
            if (total > 0) {
                String many = "×" + total;
                gui.drawString(font, many, cellX + 39 - font.width(many), cellY + 11, AMBER_DIM, false);
            }
            Component word = chuteWord(kind);
            gui.drawString(font, word, cellX + 20 - font.width(word) / 2 + 1, cellY + 21, wordColour(kind, time), false);
            canopy(gui, kind, cellX + 20, cellY + 12, total == 0 ? 0 : canopyColour(kind, time), dominant(kind) == ParachuteBlock.Stage.OPEN);
        }
    }
    private static int count(ParachuteBlock.Kind kind, ParachuteBlock.Stage stage) {
        return chutes == null ? 0 : chutes[kind.ordinal()][stage.ordinal()];
    }
    @Nullable private static ParachuteBlock.Stage dominant(ParachuteBlock.Kind kind) {
        for (var stage : new ParachuteBlock.Stage[] {ParachuteBlock.Stage.OPEN,
                ParachuteBlock.Stage.ARMED, ParachuteBlock.Stage.PACKED,
                ParachuteBlock.Stage.TORN, ParachuteBlock.Stage.CUT})
            if (count(kind, stage) > 0) return stage;
        return null;
    }
    private static Parachutes.Safety safety(ParachuteBlock.Kind kind) {
        double strain = chuteStrain[kind.ordinal()];
        return Double.isNaN(strain) ? null : Parachutes.safety(strain);
    }
    private static Component chuteWord(ParachuteBlock.Kind kind) {
        var stage = dominant(kind);
        if (stage == null) return Component.literal("—");
        return switch (stage) {
            case OPEN -> Component.translatable("hud.beyondthecosmos.chute_open");
            case ARMED -> Component.translatable("hud.beyondthecosmos.chute_armed");
            case TORN -> Component.translatable("hud.beyondthecosmos.chute_torn");
            case CUT -> Component.translatable("hud.beyondthecosmos.chute_cut");
            case PACKED -> {
                var safety = safety(kind);
                yield Component.translatable(safety == null ? "hud.beyondthecosmos.chute_no_air" : "hud.beyondthecosmos.chute_" + safety.name().toLowerCase(Locale.ROOT));
            }
        };
    }
    private static int safetyColour(ParachuteBlock.Kind kind) {
        var safety = safety(kind);
        return safety == null ? AMBER_DIM : switch (safety) { case SAFE -> SAFE_GREEN; case RISKY -> RISKY_ORANGE; case UNSAFE -> UNSAFE_RED; };
    }
    private static int wordColour(ParachuteBlock.Kind kind, long time) {
        var stage = dominant(kind);
        if (stage == null) return AMBER_DIM;
        return switch (stage) {
            case OPEN -> GREEN;
            case ARMED -> safety(kind) == Parachutes.Safety.UNSAFE && (time / 10 & 1) == 1 ? AMBER_DIM : AMBER;
            case TORN -> UNSAFE_RED;
            case CUT -> 0xFF8A3A2A;
            case PACKED -> safetyColour(kind);
        };
    }
    private static int canopyColour(ParachuteBlock.Kind kind, long time) {
        var stage = dominant(kind);
        if (stage == null) return 0;
        return switch (stage) {
            case OPEN -> CHUTE_ORANGE;
            case ARMED, PACKED -> stage == ParachuteBlock.Stage.PACKED ? dim(safetyColour(kind), 0.55f) : safetyColour(kind);
            case TORN, CUT -> 0xFF4A4038;
        };
    }
    private static void canopy(GuiGraphics gui, ParachuteBlock.Kind kind, int cx, int top, int colour, boolean open) {
        boolean main = kind.main();
        int half = main ? 6 : 4;
        int[] rowHalf = main ? new int[] {4, 5, 6} : new int[] {2, 3, 4};
        int faint = 0xFF2E2216;
        for (int row = 0; row < 3; row++) for (int dx = -rowHalf[row]; dx <= rowHalf[row]; dx++) {
            int c = colour == 0 ? (row == 2 || Math.abs(dx) == rowHalf[row] || row == 0 ? faint : 0)
                    : open ? (((dx + half) / 2 & 1) == 0 ? CHUTE_ORANGE : CHUTE_WHITE) : colour;
            if (c != 0) gui.fill(cx + dx, top + row, cx + dx + 1, top + row + 1, c);
        }
        int lines = colour == 0 ? faint : 0xFF8C826E;
        gui.fill(cx - half + 1, top + 3, cx - half + 2, top + 4, lines);
        gui.fill(cx + half - 1, top + 3, cx + half, top + 4, lines);
        gui.fill(cx - half / 2, top + 4, cx - half / 2 + 1, top + 5, lines);
        gui.fill(cx + half / 2, top + 4, cx + half / 2 + 1, top + 5, lines);
        gui.fill(cx, top + 3, cx + 1, top + 6, lines);
        gui.fill(cx - 1, top + 6, cx + 2, top + 7, colour == 0 ? faint : 0xFFB8822F);
    }

    private RocketHud() {}
}
