package com.beyondthecosmos.client.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rooms.Rooms;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** What an Oxygen Candle and a piece of Frozen Oxygen put into an Oxygen Supply. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class RoomsTooltips {
    @SubscribeEvent static void tooltip(ItemTooltipEvent event) {
        int worth = Rooms.worth(event.getItemStack());
        if (worth <= 0) return;
        String key = worth == Rooms.CANDLE ? "item.beyondthecosmos.oxygen_candle.supply" : "item.beyondthecosmos.frozen_oxygen.supply";
        event.getToolTip().add(Component.translatable(key, worth / 1200).withStyle(ChatFormatting.GRAY));
    }

    private RoomsTooltips() {}
}
