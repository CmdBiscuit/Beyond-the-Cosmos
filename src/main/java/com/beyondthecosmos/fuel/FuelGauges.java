package com.beyondthecosmos.fuel;

/** How much propellant a stage has left. */
public final class FuelGauges {
    private static final int SHARE = 0x3FF, LIQUID_TANKS = 1 << 10, MONO_SHIFT = 11, MONO_TANKS = 1 << 21;

    public static int pack(FuelSupply supply) {
        long hydrogen = supply.amount(Propellant.HYDROGEN), oxygen = supply.amount(Propellant.OXYGEN), mono = supply.amount(Propellant.MONOPROPELLANT);
        long hydrogenRoom = supply.capacity(Propellant.HYDROGEN), oxygenRoom = supply.capacity(Propellant.OXYGEN), monoRoom = supply.capacity(Propellant.MONOPROPELLANT);
        int packed = 0;
        if (hydrogenRoom > 0 || oxygenRoom > 0) {
            double burnable = Math.min(hydrogen / 2.0, oxygen), room = Math.min(hydrogenRoom / 2.0, oxygenRoom);
            packed |= LIQUID_TANKS | thousandths(burnable, room);
        }
        if (monoRoom > 0) packed |= MONO_TANKS | thousandths(mono, monoRoom) << MONO_SHIFT;
        return packed;
    }
    private static int thousandths(double held, double room) {
        return room <= 0 ? 0 : (int) Math.clamp(Math.round(held * 1000 / room), 0, 1000);
    }

    public static float liquid(int packed) { return (packed & LIQUID_TANKS) == 0 ? -1 : (packed & SHARE) / 1000f; }
    public static float mono(int packed) { return (packed & MONO_TANKS) == 0 ? -1 : (packed >> MONO_SHIFT & SHARE) / 1000f; }

    private FuelGauges() {}
}
