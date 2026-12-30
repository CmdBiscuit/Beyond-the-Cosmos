package com.beyondthecosmos.client.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.suit.Oxygen;
import com.beyondthecosmos.suit.Suit;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SuitHud {
    private static final int WIDTH = 116, HEIGHT = 36, TUBE = 58, PLATE_WIDTH = 32, PLATE_HEIGHT = 13;
    private static final int PANEL = 0xFF1E1610, BRASS_DARK = 0xFF2B1A0C, BRASS_SHADE = 0xFF7C5222, BRASS = 0xFFB8822F, BRASS_LIGHT = 0xFFDDAE4E,
            BRASS_SHINE = 0xFFF7DB86, AMBER = 0xFFFFB43C, AMBER_DIM = 0xFF9A6A1E, GLASS = 0xFF0B0904, GREEN = 0xFF46E06A, RED = 0xFFE8463C,
            LAMP_OFF = 0xFF5A3A12, OXYGEN = 0xFF5FC8E8, OXYGEN_DIM = 0xFF2A6F8F;
    private static int ticks, warnedLow = -10_000;

    public static float scale() { return CosmosClientConfig.get(CosmosClientConfig.SUIT_HUD_SCALE).floatValue(); }
    public static int lowOxygen() { return CosmosClientConfig.get(CosmosClientConfig.LOW_OXYGEN_MINUTES) * 1_200; }

    public static int[] bounds() {
        var game = Minecraft.getInstance();
        if (game.player == null || game.options.hideGui || !Suit.pack(game.player) || game.player.isSpectator()) return null;
        int width = game.getWindow().getGuiScaledWidth(), height = game.getWindow().getGuiScaledHeight();
        boolean atControls = RocketControlClient.panel() != null;
        int wide = Math.round(WIDTH * scale()), high = Math.round(HEIGHT * scale());
        int x = atControls ? 2 : Math.max(2, width / 2 - 91 - 32 - wide);
        return new int[] {x, height - high - 2, wide, high};
    }

    public static int[] airBounds() {
        var game = Minecraft.getInstance();
        if (game.player == null || game.options.hideGui || Suit.pack(game.player) || game.player.isSpectator()
                || Rooms.clientState == Rooms.NONE) return null;
        int width = game.getWindow().getGuiScaledWidth(), height = game.getWindow().getGuiScaledHeight();
        boolean atControls = RocketControlClient.panel() != null;
        int wide = Math.round(PLATE_WIDTH * scale()), high = Math.round(PLATE_HEIGHT * scale());
        int x = atControls ? 2 : Math.max(2, width / 2 - 91 - 32 - wide);
        return new int[] {x, height - high - 2, wide, high};
    }
    private static boolean scaled(GuiGraphics gui, int x, int y) {
        float scale = scale();
        if (scale == 1) return false;
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(scale, scale, 1);
        gui.pose().translate(-x, -y, 0);
        return true;
    }
    public static int airLamp() {
        boolean blink = ticks % 10 < 5;
        return switch (Rooms.clientState) {
            case Rooms.AIR -> GREEN;
            case Rooms.LEAK -> blink ? RED : LAMP_OFF;
            case Rooms.THIN -> blink ? AMBER : LAMP_OFF;
            default -> LAMP_OFF;
        };
    }
    private static void board(GuiGraphics gui, int x, int y, int width, int height) {
        gui.fill(x, y, x + width, y + height, BRASS_DARK);
        gui.fill(x + 1, y + 1, x + width - 1, y + height - 1, BRASS);
        gui.fill(x + 1, y + 1, x + width - 1, y + 2, BRASS_SHINE);
        gui.fill(x + 1, y + 2, x + 2, y + height - 1, BRASS_LIGHT);
        gui.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, BRASS_SHADE);
        gui.fill(x + width - 2, y + 2, x + width - 1, y + height - 1, BRASS_SHADE);
        gui.fill(x + 3, y + 3, x + width - 3, y + height - 3, PANEL);
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        int[] at = bounds();
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null) return;
        if (at == null) {
            int[] plate = airBounds();
            if (plate == null) return;
            boolean scaled = scaled(gui, plate[0], plate[1]);
            board(gui, plate[0], plate[1], PLATE_WIDTH, PLATE_HEIGHT);
            lamp(gui, game.font, plate[0] + 6, plate[1] + 3, "AIR", airLamp(), true);
            if (scaled) gui.pose().popPose();
            return;
        }
        int x = at[0], y = at[1];
        boolean scaled = scaled(gui, x, y);
        gauges(gui, game, player, x, y);
        if (scaled) gui.pose().popPose();
    }
    private static void gauges(GuiGraphics gui, Minecraft game, LocalPlayer player, int x, int y) {
        var font = game.font;
        boolean blink = ticks % 10 < 5;
        board(gui, x, y, WIDTH, HEIGHT);
        int oxygen = Suit.oxygen(Suit.torso(player));
        boolean low = oxygen < lowOxygen();
        gui.drawString(font, "O2", x + 6, y + 5, AMBER, false);
        tube(gui, x + 21, y + 6, TUBE, oxygen / (double) Suit.oxygenFull(Suit.torso(player)), low && blink ? RED : OXYGEN, OXYGEN_DIM);
        String clock = Suit.clock(oxygen);
        gui.drawString(font, clock, x + WIDTH - 6 - font.width(clock), y + 5, low ? (blink ? RED : AMBER_DIM) : AMBER, false);
        boolean endless = player.isCreative() || !CosmosConfig.get(CosmosConfig.SUIT_PROPELLANT);
        int propellant = SuitFlight.propellant(player);
        gui.drawString(font, "N2", x + 6, y + 15, AMBER, false);
        int propellantFull = Suit.propellantFull(Suit.torso(player));
        tube(gui, x + 21, y + 16, TUBE, endless ? 1 : propellant / (double) propellantFull, AMBER, AMBER_DIM);
        String share = endless ? "--" : propellant * 100 / propellantFull + "%";
        gui.drawString(font, share, x + WIDTH - 6 - font.width(share), y + 15, AMBER, false);
        boolean sealed = Suit.sealed(player), needed = !Oxygen.breathableAt(player) && Oxygen.enabled() && !player.isCreative();
        lamp(gui, font, x + 6, y + 26, "SUIT", sealed ? GREEN : needed && blink ? RED : LAMP_OFF, sealed || needed);
        lamp(gui, font, x + 32, y + 26, "AIR", airLamp(), Rooms.clientState != Rooms.NONE);
        boolean pushing = (SuitFlight.pushing() & 63) != 0;
        lamp(gui, font, x + 53, y + 26, "PACK", !SuitFlight.packOn() ? LAMP_OFF : pushing ? AMBER : GREEN, SuitFlight.packOn());
        boolean braking = (SuitFlight.pushing() & 64) != 0;
        lamp(gui, font, x + 80, y + 26, "BRAKE", braking ? AMBER : SuitFlight.brakeIdle() && blink ? RED : LAMP_OFF, braking || SuitFlight.brakeIdle());
    }
    private static void tube(GuiGraphics gui, int x, int y, int width, double level, int colour, int dim) {
        gui.fill(x - 1, y - 1, x + width + 1, y + 6, BRASS_SHADE);
        gui.fill(x - 1, y - 1, x + width + 1, y, BRASS_LIGHT);
        gui.fill(x, y, x + width, y + 5, GLASS);
        int to = (int) Math.round(width * Math.clamp(level, 0, 1));
        if (to > 0) {
            gui.fill(x, y, x + to, y + 5, colour);
            gui.fill(x, y + 4, x + to, y + 5, dim);
        }
        for (int mark = 1; mark < 4; mark++) gui.fill(x + width * mark / 4, y + 3, x + width * mark / 4 + 1, y + 5, BRASS_SHADE);
    }
    private static void lamp(GuiGraphics gui, Font font, int x, int y, String name, int colour, boolean lit) {
        gui.fill(x, y + 2, x + 3, y + 5, colour);
        gui.pose().pushPose();
        gui.pose().translate(x + 5, y + 1, 0);
        gui.pose().scale(0.75f, 0.75f, 1);
        gui.drawString(font, name, 0, 0, lit ? AMBER : AMBER_DIM, false);
        gui.pose().popPose();
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || game.isPaused()) return;
        ticks++;
        if (Oxygen.airless(player)) {
            if (ticks % 60 == 0) player.displayClientMessage(Component.translatable(
                    Suit.sealed(player) ? "hud.beyondthecosmos.suit.empty" : "hud.beyondthecosmos.suit.no_air"), true);
        } else if (Oxygen.onTank(player)) {
            int oxygen = Suit.oxygen(Suit.torso(player));
            if (oxygen < lowOxygen() && ticks - warnedLow > 1_200) {
                warnedLow = ticks;
                player.displayClientMessage(Component.translatable("hud.beyondthecosmos.suit.low", Suit.clock(oxygen)), true);
            }
        }
    }

    private SuitHud() {}
}
