package com.beyondthecosmos.fuel;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public enum Propellant implements StringRepresentable {
    HYDROGEN(0.25, 0xFFD6E6F5),
    OXYGEN(3.5, 0xFF8DB6EE),
    MONOPROPELLANT(3.2, 0xFFE3D27A);

    public static final Codec<Propellant> CODEC = StringRepresentable.fromEnum(Propellant::values);

    public final double fullMass;
    public final int colour;

    Propellant(double fullMass, int colour) {
        this.fullMass = fullMass;
        this.colour = colour;
    }

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

    public Fluid fluid() {
        return switch (this) {
            case HYDROGEN -> FuelContent.LIQUID_HYDROGEN.get();
            case OXYGEN -> FuelContent.LIQUID_OXYGEN.get();
            case MONOPROPELLANT -> FuelContent.MONOPROPELLANT.get();
        };
    }
    public FluidStack stack(int millibuckets) { return millibuckets <= 0 ? FluidStack.EMPTY : new FluidStack(fluid(), millibuckets); }
    public Component title() { return Component.translatable("fluid_type.beyondthecosmos." + fluidName()); }
    public String fluidName() {
        return switch (this) {
            case HYDROGEN -> "liquid_hydrogen";
            case OXYGEN -> "liquid_oxygen";
            case MONOPROPELLANT -> "monopropellant";
        };
    }
    public double massPerMillibucket() { return fullMass / RocketTankBlockEntity.CAPACITY; }

    public static @Nullable Propellant of(Fluid fluid) {
        for (Propellant each : values()) if (fluid.isSame(each.fluid())) return each;
        return null;
    }
    public static @Nullable Propellant of(FluidStack stack) { return stack.isEmpty() ? null : of(stack.getFluid()); }
}
