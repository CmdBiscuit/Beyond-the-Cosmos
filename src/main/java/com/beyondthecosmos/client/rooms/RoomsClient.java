package com.beyondthecosmos.client.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.rooms.RoomsNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sealed rooms in a player's game. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class RoomsClient {
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private static long toldCell = SableHead.NONE;
    private static int toldAgo = 1000;
    private static byte stateBefore;
    public static long told() { return toldCell; }
    public static int tellings;

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || game.level == null) {
            Rooms.clientState = Rooms.NONE;
            Rooms.clientBreathable = false;
            stateBefore = Rooms.NONE;
            toldAgo = 1000;
            return;
        }
        if (game.isPaused()) return;
        long cell = SABLE ? SableHead.cell(player) : SableHead.NONE;
        toldAgo++;
        if (game.getConnection() != null && (cell != toldCell || toldAgo >= 20)) {
            toldCell = cell;
            toldAgo = 0;
            tellings++;
            PacketDistributor.sendToServer(new RoomsNetwork.Head(cell != SableHead.NONE, cell == SableHead.NONE ? 0 : cell));
        }
        byte state = Rooms.clientState;
        if (state != stateBefore) {
            if (state == Rooms.LEAK) player.displayClientMessage(Component.translatable("hud.beyondthecosmos.room.leak"), true);
            else if (state == Rooms.THIN && stateBefore == Rooms.NONE) player.displayClientMessage(Component.translatable("hud.beyondthecosmos.room.thin"), true);
            stateBefore = state;
        }
    }

    private RoomsClient() {}
}
