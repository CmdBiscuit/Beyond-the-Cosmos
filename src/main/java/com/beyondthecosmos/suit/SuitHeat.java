package com.beyondthecosmos.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Io's heat liner at work: someone wearing the whole suit. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SuitHeat {
    @SubscribeEvent static void hurt(LivingIncomingDamageEvent event) {
        var wearer = event.getEntity();
        if (!event.getSource().is(DamageTypeTags.IS_FIRE)) return;
        if (!Suit.sealed(wearer) || !Suit.lined(Suit.torso(wearer))) return;
        event.setAmount(event.getAmount() * Suit.HEAT_LINER_LETS_THROUGH);
    }

    private SuitHeat() {}
}
