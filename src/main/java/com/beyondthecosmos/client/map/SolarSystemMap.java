package com.beyondthecosmos.client.map;

import com.beyondthecosmos.BeyondTheCosmos;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

/** The map's key: it opens the map in any world, and closes it again. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SolarSystemMap {
    public static final KeyMapping KEY = new KeyMapping("key.beyondthecosmos.solar_system_map", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M, "key.categories.beyondthecosmos");

    @SubscribeEvent static void open(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        boolean pressed = false;
        while (KEY.consumeClick()) pressed = true;
        if (pressed && game.screen == null && game.player != null && game.level != null) game.setScreen(new OrbitMapScreen());
    }
    private SolarSystemMap() {}
}
