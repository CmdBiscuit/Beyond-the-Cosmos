package com.beyondthecosmos.space;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** The star systems of true space. */
public enum StarSystem {
    SOL("sun"),
    GARGANTUA("gargantua");

    private final String star;
    StarSystem(String star) { this.star = star; }

    public static StarSystem of(Vec3 truePlace) { return Gargantua.holds(truePlace) ? GARGANTUA : SOL; }

    public String starName() { return star; }
    public Vec3 star(double time) { return this == SOL ? CelestialBodies.sunPosition(time) : Gargantua.ORIGIN; }
    public Vec3 starVelocity(double time) {
        return this == SOL ? CelestialBodies.sunPosition(time + 0.5).subtract(CelestialBodies.sunPosition(time - 0.5)) : Vec3.ZERO;
    }
    public double mu() { return this == SOL ? Gravity.sunMu() : Gargantua.MU; }
    public double starRadius() { return this == SOL ? CelestialBodies.sunHalfSize() : Gargantua.HORIZON; }
    public List<CelestialBody> planets() { return this == SOL ? Gravity.PLANETS : CelestialBodies.GARGANTUA_PLANETS; }
    public boolean has(CelestialBody body) { return (body == CelestialBodies.GARGANTUA || CelestialBodies.inGargantuasSystem(body)) == (this == GARGANTUA); }
}
