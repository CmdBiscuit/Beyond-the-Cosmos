package com.beyondthecosmos.client.fuel;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.PropellantCanisterItem;
import com.beyondthecosmos.fuel.RocketTankBlock;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.fluids.FluidType;

/** How rocket fuel looks: the propellants as Minecraft's own water tinted their colours. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FuelClient {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still"),
            FLOWING = ResourceLocation.withDefaultNamespace("block/water_flow"), OVERLAY = ResourceLocation.withDefaultNamespace("block/water_overlay");
    private static final int EMPTY_BAND = 0xFF5A5F66;

    @SubscribeEvent
    public static void extensions(RegisterClientExtensionsEvent event) {
        for (Propellant each : Propellant.values()) {
            int tint = each.colour;
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return STILL; }
                @Override public ResourceLocation getFlowingTexture() { return FLOWING; }
                @Override public ResourceLocation getOverlayTexture() { return OVERLAY; }
                @Override public int getTintColor() { return tint; }
            }, type(each));
        }
    }
    private static FluidType type(Propellant propellant) {
        return switch (propellant) {
            case HYDROGEN -> FuelContent.LIQUID_HYDROGEN_TYPE.get();
            case OXYGEN -> FuelContent.LIQUID_OXYGEN_TYPE.get();
            case MONOPROPELLANT -> FuelContent.MONOPROPELLANT_TYPE.get();
        };
    }

    @SubscribeEvent
    public static void blockColours(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint == 0 && state.getBlock() instanceof RocketTankBlock tank ? tank.propellant.colour : -1,
                FuelContent.FUEL_TANK.get(), FuelContent.OXIDIZER_TANK.get(), FuelContent.MONOPROPELLANT_TANK.get());
    }
    @SubscribeEvent
    public static void itemColours(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> {
            if (tint != 1) return -1;
            Propellant held = Propellant.of(PropellantCanisterItem.held(stack));
            return held == null ? EMPTY_BAND : held.colour;
        }, FuelContent.CANISTER.get());
    }
    private FuelClient() {}
}
