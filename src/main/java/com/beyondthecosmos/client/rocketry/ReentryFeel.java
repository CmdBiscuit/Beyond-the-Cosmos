package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.space.sable.SableCrew;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/** What coming in through a world's air feels like to whoever is aboard. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ReentryFeel {
    @Nullable private static Loop roar, crackle;
    private static float shake;
    public static float shake() { return shake; }

    @Nullable static UUID own(LocalPlayer player) {
        if (ModList.get().isLoaded("sable")) {
            UUID craft = SableCrew.craftAboard(player);
            if (craft != null) return craft;
        }
        return player.getUUID();
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null || game.isPaused()) {
            if (game.player == null) {
                roar = stop(roar);
                crackle = stop(crackle);
                shake = 0;
            }
            return;
        }
        UUID body = own(game.player);
        float plasma = body == null ? 0 : ReentryEffects.plasma(body), vapor = body == null ? 0 : ReentryEffects.vapor(body);
        float loud = Math.min(1, plasma * 0.8f + vapor * 0.45f), burning = Math.min(1, Math.max(0, plasma - 0.2f) * 0.8f);
        roar = keep(game, roar, SoundEvents.ELYTRA_FLYING, loud, 0.45f + 0.22f * Math.min(1.5f, plasma) + 0.1f * vapor);
        crackle = keep(game, crackle, SoundEvents.BLAZE_BURN, burning * 0.7f, 0.6f + 0.15f * plasma);
        float wanted = Math.min(1, 0.55f * plasma * plasma + 0.3f * vapor);
        shake += (wanted - shake) * 0.25f;
    }

    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float degrees = degrees(shake);
        if (shake < 0.01f || degrees <= 0) return;
        double t = (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()) + event.getPartialTick();
        event.setYaw(event.getYaw() + degrees * wobble(t, 0.9));
        event.setPitch(event.getPitch() + degrees * wobble(t, 2.3));
        event.setRoll(event.getRoll() + 1.6f * degrees * wobble(t, 4.1));
    }
    public static float degrees(float shake) {
        float setting = CosmosClientConfig.get(CosmosClientConfig.CAMERA_SHAKE).floatValue();
        return setting <= 0 ? 0 : 0.9f * shake * setting;
    }
    private static float wobble(double t, double seed) {
        return (float) (0.5 * Math.sin(t * 2.1 + seed) + 0.3 * Math.sin(t * 3.7 + seed * 2.3) + 0.2 * Math.sin(t * 6.3 + seed * 5.1));
    }

    @Nullable private static Loop keep(Minecraft game, @Nullable Loop loop, SoundEvent sound, float volume, float pitch) {
        if (volume < 0.02f && (loop == null || loop.isStopped())) return null;
        if (loop == null || loop.isStopped()) {
            loop = new Loop(sound);
            game.getSoundManager().play(loop);
        }
        loop.wantedVolume = volume;
        loop.wantedPitch = pitch;
        return loop;
    }
    @Nullable private static Loop stop(@Nullable Loop loop) {
        if (loop != null) loop.end();
        return null;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        float wantedVolume, wantedPitch = 1;
        Loop(SoundEvent sound) {
            super(sound, SoundSource.AMBIENT, RandomSource.create());
            looping = true;
            delay = 0;
            volume = 0.01f;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
        }
        @Override public void tick() {
            volume = Mth.clamp(volume + (wantedVolume - volume) * 0.2f, 0, 1);
            pitch = Mth.clamp(pitch + (wantedPitch - pitch) * 0.2f, 0.5f, 2);
            if (wantedVolume < 0.02f && volume < 0.02f) stop();
        }
        void end() { stop(); }
    }

    private ReentryFeel() {}
}
