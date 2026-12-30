package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderOrbit;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PathfinderFlightHud {
    @SubscribeEvent public static void render(RenderGuiEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.screen != null || game.options.hideGui
                || !(game.player.getVehicle() instanceof PathfinderEntity craft)) return;
        var computer = craft.autopilot();
        var gui = event.getGuiGraphics(); int center = gui.guiWidth() / 2, y = gui.guiHeight() - 132;
        boolean pilot = craft.getControllingPassenger() == game.player;
        var key = PathfinderControls.AUTOMATIC_FLIGHT.getTranslatedKeyMessage();
        if (computer.active()) {
            var plan = computer.plan();
            gui.fill(center - 135, y - 8, center + 135, y + 42, 0xD010202B);
            gui.fill(center - 135, y - 8, center + 135, y - 6, 0xFF84CDBC);
            gui.drawCenteredString(game.font, Component.translatable("hud.beyondthecosmos.autoflight_title",
                    Component.translatable("body.beyondthecosmos." + plan.body().id())), center, y, 0xA9E7DA);
            gui.drawCenteredString(game.font, Component.translatable("hud.beyondthecosmos.autoflight_" + plan.phase().name().toLowerCase(Locale.ROOT)), center, y + 13, 0xFFFFFF);
            if (pilot) gui.drawCenteredString(game.font, Component.translatable("hud.beyondthecosmos.autoflight_cancel", key), center, y + 28, 0xA4B8C6);
        } else {
            if (pilot) gui.drawCenteredString(game.font, Component.translatable("hud.beyondthecosmos.autoflight_idle", key), center, y + 20, 0xA4B8C6);
            var orbit = craft.orbit();
            if (orbit != null) gui.drawCenteredString(game.font, orbitLine(orbit, craft), center, y + 6, 0x9FD8F0);
        }
    }

    public static Component orbitLine(PathfinderOrbit orbit, PathfinderEntity craft) {
        long time = craft.level().getGameTime();
        double height = PathfinderOrbit.height(orbit.body(), SpaceFrame.toTrue(craft.position(), time), time);
        double minutes = PathfinderOrbit.lap(orbit.body(), height) / 1200;
        Component up = height < 1000 ? Component.translatable("hud.beyondthecosmos.orbit_blocks", String.format(Locale.ROOT, "%,d", Math.round(height)))
                : Component.translatable("hud.beyondthecosmos.orbit_km", MapWorld.km(height));
        return Component.translatable("hud.beyondthecosmos.orbit", Component.translatable("body.beyondthecosmos." + orbit.body().id()), up,
                String.format(Locale.ROOT, minutes < 10 ? "%.1f" : "%.0f", minutes));
    }
    private PathfinderFlightHud() {}
}
