package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The small panel at the top left on a world's ground: its name and pull. */
public final class SpaceNavigationHud {
    private static int panelRight, panelBottom;
    public static int panelRight() { return panelRight; }
    public static int panelBottom() { return panelBottom; }
    private static void panel(GuiGraphics gui, int right, int bottom, int colour) {
        gui.fill(10, 10, right, bottom, colour);
        panelRight = right; panelBottom = bottom;
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        panelRight = panelBottom = 0;
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null) return;
        if (!CosmosClientConfig.get(CosmosClientConfig.WORLD_INFO_PANEL)) return;
        if (!game.options.hideGui && game.screen == null) {
            if (game.level.dimension().equals(CelestialBodies.MOON_DIMENSION)) {
                panel(gui, 132, 43, 0x99101A28);
                gui.drawString(game.font, "THE MOON", 18, 17, 0xE3ECF4);
                gui.drawString(game.font, "Gravity: 1/6 g", 18, 30, 0xAECFE6);
            } else if (game.level.dimension().equals(CelestialBodies.MARS_DIMENSION)) {
                boolean storm = MarsDimensionEffects.storm(game.level, delta.getGameTimeDeltaPartialTick(false)) > 0.05f;
                panel(gui, 132, storm ? 56 : 43, 0x99281A10);
                gui.drawString(game.font, "MARS", 18, 17, 0xF0D2B8);
                gui.drawString(game.font, "Gravity: 0.38 g", 18, 30, 0xE6B994);
                if (storm) gui.drawString(game.font, Component.translatable("hud.beyondthecosmos.dust_storm"), 18, 43, 0xFF9A5A);
            } else if (game.level.dimension().equals(CelestialBodies.VENUS_DIMENSION)) {
                panel(gui, 150, 56, 0x99302008);
                gui.drawString(game.font, "VENUS", 18, 17, 0xF6E2B4);
                gui.drawString(game.font, "Gravity: 0.90 g", 18, 30, 0xEBC98A);
                gui.drawString(game.font, Component.translatable("hud.beyondthecosmos.venus_surface"), 18, 43, 0xC9A26A);
            } else if (game.level.dimension().equals(CelestialBodies.MERCURY_DIMENSION)) {
                float partial = delta.getGameTimeDeltaPartialTick(false);
                long ground = Math.round(MercuryDimensionEffects.groundTemperature(game.level, partial));
                String sun = String.format(Locale.ROOT, "%.1f", MercuryDimensionEffects.sunSize(game.level, partial));
                panel(gui, 222, 69, 0x99201C18);
                gui.drawString(game.font, "MERCURY", 18, 17, 0xE6E0D8);
                gui.drawString(game.font, "Gravity: 0.38 g", 18, 30, 0xC8BFB4);
                gui.drawString(game.font, Component.translatable("hud.beyondthecosmos.mercury_ground", ground), 18, 43, 0xB8AC9E);
                gui.drawString(game.font, Component.translatable("hud.beyondthecosmos.mercury_sun", sun), 18, 56, 0xA89C8E);
            } else if (CelestialBodies.airlessMoonOf(game.level.dimension()) != null) {
                var moon = CelestialBodies.airlessMoonOf(game.level.dimension());
                panel(gui, 132, 43, 0x99101A28);
                gui.drawString(game.font, moon.id().toUpperCase(Locale.ROOT), 18, 17, 0xE3ECF4);
                gui.drawString(game.font, String.format(Locale.ROOT, "Gravity: %.3f g", CelestialBodies.moonGravity(moon)), 18, 30, 0xAECFE6);
            } else if (GiantWorld.is(game.level.dimension())) {
                var giant = GiantWorld.of(game.level.dimension());
                boolean saturn = giant == CelestialBodies.SATURN;
                double height = game.player.getY(), bar = GiantWorld.pressure(giant, height);
                String bars = String.format(Locale.ROOT, bar < 0.095 ? "%.2f" : "%.1f", bar);
                long celsius = Math.round(GiantWorld.celsius(giant, height));
                panel(gui, 170, 56, 0x99281E14);
                gui.drawString(game.font, saturn ? "SATURN" : "JUPITER", 18, 17, 0xF0DCC0);
                gui.drawString(game.font, saturn ? "Gravity: 1.06 g" : "Gravity: 0.80 g", 18, 30, 0xE0C49C);
                gui.drawString(game.font, Component.translatable("hud.beyondthecosmos.jupiter_air", bars, celsius), 18, 43, 0xC4A882);
            }
        }
    }
    private SpaceNavigationHud() {}
}
