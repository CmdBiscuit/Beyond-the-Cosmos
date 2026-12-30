package com.beyondthecosmos.fuel;

import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** An RCS block's monopropellant, on the server. */
public final class RcsFeed {
    public static final double EXHAUST = 300 * Fuel.STRETCH;

    @Nullable private FuelSupply.Found found;
    private double owed;
    private boolean dry;

    public boolean dry() { return dry; }
    @Nullable public FuelSupply.Found found() { return found; }

    public static double rate(RcsThrusterBlockEntity rcs) {
        return rcs.nozzleThrust() / EXHAUST / 20 * Fuel.use() / Propellant.MONOPROPELLANT.massPerMillibucket();
    }

    public boolean burn(Level level, RcsThrusterBlockEntity rcs, boolean on, double firing, boolean endless) {
        if (!Fuel.enabled()) {
            dry = false;
            found = null;
            return false;
        }
        if (!on && rcs.flownBy() == null) {
            dry = false;
            return false;
        }
        found = FuelSupply.find(rcs, true, found);
        if (!on || endless) {
            dry = false;
            return false;
        }
        FuelSupply supply = found.supply();
        if (supply.amount(Propellant.MONOPROPELLANT) <= 0) {
            if (!dry) level.playSound(null, rcs.getBlockPos(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3f, 1.4f);
            dry = true;
            return true;
        }
        dry = false;
        if (firing > 0) {
            double need = rate(rcs) * firing + owed;
            int take = (int) need;
            owed = need - take;
            if (take > 0) supply.draw(Propellant.MONOPROPELLANT, take);
        }
        return false;
    }
}
