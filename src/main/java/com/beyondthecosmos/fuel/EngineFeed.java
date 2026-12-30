package com.beyondthecosmos.fuel;

import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import java.util.Locale;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** An engine's fuel, on the server. */
public final class EngineFeed {
    public static final double BASIC_EXHAUST = 450 * Fuel.STRETCH, MEDIUM_EXHAUST = 500 * Fuel.STRETCH, HEAVY_EXHAUST = 550 * Fuel.STRETCH;
    public static final int SPUTTER_TICKS = 40;
    private static final float COUGH_CHANCE = 0.25f;

    @Nullable private FuelSupply.Found found;
    private final double[] owed = new double[2];
    private boolean dry, waiting;
    private int cough;
    private float coughShare = 1;

    public boolean dry() { return dry; }
    public boolean waiting() { return waiting; }
    @Nullable public FuelSupply.Found found() { return found; }

    public static double exhaustSpeed(Block block) {
        if (block == RocketryContent.MEDIUM_THRUSTER.get()) return MEDIUM_EXHAUST;
        if (block == RocketryContent.HEAVY_THRUSTER.get()) return HEAVY_EXHAUST;
        return BASIC_EXHAUST;
    }
    public static double[] rates(ThrusterBlockEntity engine) {
        double mass = engine.maxThrust() / exhaustSpeed(engine.getBlockState().getBlock()) / 20 * Fuel.use();
        double mix = mass * 3 / (2 * Propellant.HYDROGEN.massPerMillibucket() + Propellant.OXYGEN.massPerMillibucket());
        return new double[] {mix * 2 / 3, mix / 3};
    }

    public float asked(ThrusterBlockEntity engine, float asked) {
        if (!Fuel.enabled()) {
            waiting = false;
            found = null;
            return asked;
        }
        FuelSupply.Found was = found;
        found = FuelSupply.find(engine, false, found);
        if (found != was) waiting = Coupling.waits(engine, found.own());
        return waiting ? 0 : asked;
    }

    public float burn(Level level, ThrusterBlockEntity engine, float power, boolean endless) {
        if (!Fuel.enabled() || endless || power <= 0.001f) {
            dry = false;
            cough = 0;
            return power;
        }
        FusionCharge fusion = engine.fusion();
        double share, left;
        double[] rate = null;
        FuelSupply supply = null;
        int hydrogen = 0, oxygen = 0;
        if (fusion != null) {
            double need = power * Fuel.use();
            left = fusion.ticksLeft() / need;
            share = Math.min(1, left);
        } else {
            if (found == null) found = FuelSupply.find(engine, false, null);
            supply = found.supply();
            rate = rates(engine);
            hydrogen = supply.amount(Propellant.HYDROGEN);
            oxygen = supply.amount(Propellant.OXYGEN);
            double forHydrogen = hydrogen / Math.max(1.0E-9, rate[0] * power), forOxygen = oxygen / Math.max(1.0E-9, rate[1] * power);
            left = Math.min(forHydrogen, forOxygen);
            share = Math.min(1, left);
        }
        if (share <= 0) {
            if (!dry) out(level, engine, true);
            dry = true;
            cough = 0;
            return 0;
        }
        dry = false;
        float fires = (float) (power * share);
        if (left < SPUTTER_TICKS) {
            if (cough > 0) cough--;
            else if (level.random.nextFloat() < COUGH_CHANCE) {
                cough = 2 + level.random.nextInt(4);
                coughShare = 0.1f + 0.4f * level.random.nextFloat();
                out(level, engine, false);
            }
            if (cough > 0) fires *= coughShare;
        } else cough = 0;
        if (fusion != null) fusion.burn(fires * Fuel.use());
        else {
            for (int k = 0; k < 2; k++) {
                double need = rate[k] * fires + owed[k];
                int take = (int) need;
                owed[k] = need - take;
                if (take > 0) supply.draw(k == 0 ? Propellant.HYDROGEN : Propellant.OXYGEN, take);
            }
        }
        return fires;
    }

    private static void out(Level level, ThrusterBlockEntity engine, boolean gone) {
        if (!(level instanceof ServerLevel server)) return;
        Direction exhaust = engine.exhaust();
        Vec3 nozzle = Vec3.atCenterOf(engine.getBlockPos()).add(Vec3.atLowerCornerOf(exhaust.getNormal()).scale(0.9));
        server.sendParticles(ParticleTypes.LARGE_SMOKE, nozzle.x, nozzle.y, nozzle.z, gone ? 10 : 4, 0.2, 0.2, 0.2, 0.02);
        level.playSound(null, engine.getBlockPos(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, gone ? 0.9f : 0.45f,
                gone ? 0.5f : 0.7f + 0.3f * level.random.nextFloat());
    }

    public static Component says(ThrusterBlockEntity engine) {
        if (!Fuel.enabled()) return Component.translatable("message.beyondthecosmos.engine_fuel.off");
        FusionCharge fusion = engine.fusion();
        if (fusion != null) return Component.translatable("message.beyondthecosmos.fusion_torch", fusion.helium(), fusion.deuterium(),
                clock(fusion.ticksLeft() / Fuel.use()));
        FuelSupply.Found found = FuelSupply.find(engine, false, null);
        FuelSupply supply = found.supply();
        if (supply.none()) return Component.translatable("message.beyondthecosmos.engine_fuel.none");
        double[] rate = rates(engine);
        int hydrogen = supply.amount(Propellant.HYDROGEN), oxygen = supply.amount(Propellant.OXYGEN);
        double left = Math.min(hydrogen / Math.max(1.0E-9, rate[0]), oxygen / Math.max(1.0E-9, rate[1]));
        Component says = Component.translatable("message.beyondthecosmos.engine_fuel",
                RocketTankBlock.buckets(hydrogen), RocketTankBlock.buckets(supply.capacity(Propellant.HYDROGEN)),
                RocketTankBlock.buckets(oxygen), RocketTankBlock.buckets(supply.capacity(Propellant.OXYGEN)), clock(left));
        if (Coupling.waits(engine, found.own())) says = says.copy().append(Component.translatable("message.beyondthecosmos.engine_fuel.waiting"));
        return says;
    }
    static String clock(double ticks) {
        if (!Double.isFinite(ticks)) return "∞";
        long seconds = Math.max(0, Math.round(ticks / 20));
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
