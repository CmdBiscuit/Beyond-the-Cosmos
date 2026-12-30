package com.beyondthecosmos.client.map;

import com.beyondthecosmos.client.spacecraft.PathfinderControls;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.MercuryOrbit;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.VenusOrbit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Everything the solar system map shows, from the Sun outward. */
public enum MapWorld {
    SUN(null, 0xFFE7A0),
    MERCURY(CelestialBodies.MERCURY, 0xC8B9A6),
    VENUS(CelestialBodies.VENUS, 0xF0D8A0),
    EARTH(CelestialBodies.EARTH, 0x86B8F2),
    MOON(CelestialBodies.MOON, 0xCFCFCF),
    MARS(CelestialBodies.MARS, 0xEC8C5E),
    JUPITER(CelestialBodies.JUPITER, 0xD9B38C),
    SATURN(CelestialBodies.SATURN, 0xE6CE8A),
    CERES(CelestialBodies.CERES, 0xB4AEA4),
    VESTA(CelestialBodies.VESTA, 0xD2C6B2),
    PALLAS(CelestialBodies.PALLAS, 0xA6ACB4),
    HYGIEA(CelestialBodies.HYGIEA, 0x8E8A82),
    DIONE(CelestialBodies.DIONE, 0xD4D6DA),
    RHEA(CelestialBodies.RHEA, 0xDCDAD4),
    TITAN(CelestialBodies.TITAN, 0xE0AC58),
    IAPETUS(CelestialBodies.IAPETUS, 0xA8957C),
    IO(CelestialBodies.IO, 0xE6C84E),
    EUROPA(CelestialBodies.EUROPA, 0xE4D8C4),
    GANYMEDE(CelestialBodies.GANYMEDE, 0xA89C8C),
    CALLISTO(CelestialBodies.CALLISTO, 0x7E7264),
    WORMHOLE(CelestialBodies.WORMHOLE, 0xB8D8FF),
    GARGANTUA(CelestialBodies.GARGANTUA, 0xFFB45A),
    PANTAGRUEL(CelestialBodies.PANTAGRUEL, 0x8FB4B8),
    PANURGE(CelestialBodies.PANURGE, 0xDCE8F2),
    THELEME(CelestialBodies.THELEME, 0xC8845A),
    FAR_WORMHOLE(CelestialBodies.FAR_WORMHOLE, 0xB8D8FF);

    @Nullable private final CelestialBody body;
    private final int colour;

    MapWorld(@Nullable CelestialBody body, int colour) { this.body = body; this.colour = colour; }

    @Nullable public CelestialBody body() { return body; }
    public int colour() { return colour; }
    public String id() { return body == null ? "sun" : body.id(); }
    public Component displayName() { return Component.translatable("map.beyondthecosmos." + id() + ".name"); }
    public Component calledName() { return Component.translatable("map.beyondthecosmos." + id() + ".called"); }
    public static MapWorld of(CelestialBody body) {
        for (var world : values()) if (world.body == body) return world;
        throw new IllegalArgumentException(body.id());
    }
    public static MapWorld star(StarSystem system) {
        return system == StarSystem.GARGANTUA ? GARGANTUA : SUN;
    }
    public static MapWorld of(Gravity.Ruler ruler) {
        return ruler.body() == null ? star(ruler.system()) : of(ruler.body());
    }

    public Vec3 spacePosition(double gameTime) {
        return body == null ? CelestialBodies.sunPosition(gameTime) : body.center(gameTime);
    }
    public Vec3 fromSun(double gameTime) {
        return spacePosition(gameTime).subtract(CelestialBodies.sunPosition(gameTime));
    }
    public double halfSize() { return body == null ? CelestialBodies.sunHalfSize() : body.halfSize(); }
    public ResourceLocation texture() { return body == null ? CelestialBodies.id("textures/environment/sun.png") : body.texture(); }
    public double distanceFrom(Vec3 spacePosition, double gameTime) {
        Vec3 offset = spacePosition.subtract(spacePosition(gameTime));
        if (PlanetShape.round()) return Math.max(0, offset.length() - halfSize());
        if (body != null) offset = body.toBodyDirection(offset, gameTime);
        double half = halfSize();
        double x = Math.max(0, Math.abs(offset.x) - half), y = Math.max(0, Math.abs(offset.y) - half), z = Math.max(0, Math.abs(offset.z) - half);
        return Math.sqrt(x * x + y * y + z * z);
    }

    public record Fact(Component label, Component value) {}

    public List<Fact> facts() {
        var facts = new ArrayList<Fact>();
        String key = "map.beyondthecosmos." + id();
        facts.add(fact("type", Component.translatable(key + ".type")));
        facts.add(fact("size", Component.translatable("map.beyondthecosmos.blocks_across", String.format(Locale.ROOT, "%,d", Math.round(2 * halfSize())))));
        if (body == null || this == GARGANTUA || this == WORMHOLE || this == FAR_WORMHOLE) {
            if (this == GARGANTUA) facts.add(fact("gravity", Component.literal(gravity(Gravity.surfaceGravity(body) / 11.0))));
            facts.add(fact("landing", Component.translatable(key + ".landing")));
            return facts;
        }
        boolean saturnMoon = CelestialBodies.planetMoon(body);
        facts.add(fact("gravity", Component.literal(gravity(CelestialBodies.inBelt(body) ? CelestialBodies.beltGravity(body)
                : saturnMoon ? CelestialBodies.moonGravity(body)
                : CelestialBodies.gargantuaPlanet(body) ? CelestialBodies.gargantuaPlanetGravity(body)
                : SpaceEnvironment.gravityFactor(body.surfaceDimension())))));
        facts.add(fact("day", switch (this) {
            case EARTH -> Component.translatable(key + ".day", duration(CelestialBodies.EARTH_ROTATION_TICKS));
            case MOON -> Component.translatable(key + ".day", duration(CelestialBodies.moonDay()));
            case MARS -> Component.translatable(key + ".day", duration(CelestialBodies.DAY_TICKS));
            case VENUS -> Component.translatable(key + ".day", duration(Math.round(CelestialBodies.VENUS_SOLAR_DAY / CelestialBodies.DAY_RATE)));
            case JUPITER -> Component.translatable(key + ".day", duration(CelestialBodies.JUPITER_DAY));
            case SATURN -> Component.translatable(key + ".day", duration(CelestialBodies.SATURN_DAY));
            case CERES, VESTA, PALLAS, HYGIEA, DIONE, RHEA, TITAN, IAPETUS, IO, EUROPA, GANYMEDE, CALLISTO, PANTAGRUEL, PANURGE, THELEME ->
                    Component.translatable(key + ".day", duration(Math.abs(body.rotationPeriodTicks())));
            default -> Component.translatable(key + ".day", duration(CelestialBodies.MERCURY_SOLAR_DAY),
                    String.format(Locale.ROOT, "%.1f", CelestialBodies.MERCURY_SOLAR_DAY / (double) CelestialBodies.DAY_TICKS));
        }));
        if (this == MOON) {
            facts.add(fact("orbit", Component.translatable(key + ".orbit", duration(CelestialBodies.moonMonth()), km(CelestialBodies.moonOrbitRadius()))));
        } else if (saturnMoon) {
            var orbit = CelestialBodies.moonOrbit(body.id());
            facts.add(fact("orbit", Component.translatable(key + ".orbit", duration(orbit.period()), km(orbit.radius()))));
        } else {
            long year = year();
            facts.add(fact("year", Component.translatable(key + ".year", duration(year), String.format(Locale.ROOT, "%.1f", year / (double) CelestialBodies.DAY_TICKS))));
        }
        facts.add(fact("air", Component.translatable(key + ".air")));
        facts.add(fact("landmarks", Component.translatable(key + ".landmarks")));
        facts.add(fact("landing", Component.translatable(key + ".landing",
                PathfinderControls.AUTOMATIC_FLIGHT.getTranslatedKeyMessage())));
        return facts;
    }
    public long year() {
        return switch (this) {
            case SUN -> 0;
            case EARTH -> MarsOrbit.earthYear();
            case MOON -> CelestialBodies.moonMonth();
            case MARS -> MarsOrbit.marsYear();
            case VENUS -> VenusOrbit.venusYear();
            case MERCURY -> MercuryOrbit.mercuryYear();
            case JUPITER -> JupiterOrbit.jupiterYear();
            case SATURN -> SaturnOrbit.saturnYear();
            case CERES, VESTA, PALLAS, HYGIEA -> CelestialBodies.beltOrbit(body.id()).period();
            case DIONE, RHEA, TITAN, IAPETUS, IO, EUROPA, GANYMEDE, CALLISTO -> CelestialBodies.moonOrbit(body.id()).period();
            case PANTAGRUEL, PANURGE, THELEME -> CelestialBodies.gargantuaOrbit(body.id()).period();
            case WORMHOLE -> SaturnOrbit.saturnYear();
            case GARGANTUA, FAR_WORMHOLE -> 0;
        };
    }
    private static Fact fact(String label, Component value) {
        return new Fact(Component.translatable("map.beyondthecosmos.row." + label), value);
    }
    static String gravity(double factor) {
        if (Math.abs(factor - 1.0 / 6) < 1.0E-9) return "1/6 g";
        if (factor == 1) return "1 g";
        return String.format(Locale.ROOT, factor < 0.1 ? "%.3f g" : "%.2f g", factor);
    }
    static String duration(long ticks) {
        long minutes = Math.round(ticks / 1200.0);
        if (minutes < 60) return String.format(Locale.ROOT, "%d min", minutes);
        if (minutes >= 2880) {
            long hours = Math.round(minutes / 60.0);
            return String.format(Locale.ROOT, "%d d %d h", hours / 24, hours % 24);
        }
        return minutes % 60 == 0 ? String.format(Locale.ROOT, "%d h", minutes / 60) : String.format(Locale.ROOT, "%d h %d min", minutes / 60, minutes % 60);
    }
    public static String km(double blocks) {
        double km = blocks / 1000;
        return String.format(Locale.ROOT, km >= 100 ? "%,.0f" : km >= 10 ? "%.1f" : "%.2f", km);
    }
}
