package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** A Kepler orbit round one body, from a place and velocity against it. */
public record Orbit(double mu, Vec3 periapsis, Vec3 normal, double eccentricity, double semiLatus, double anomaly) {
    public static Orbit of(double mu, Vec3 r, Vec3 v) {
        Vec3 h = r.cross(v);
        double distance = r.length();
        Vec3 normal = h.lengthSqr() > 1.0E-12 ? h.normalize() : perpendicular(r);
        Vec3 e = v.cross(h).scale(1 / mu).subtract(r.scale(1 / Math.max(1.0E-9, distance)));
        double eccentricity = e.length();
        Vec3 periapsis = eccentricity > 1.0E-9 ? e.scale(1 / eccentricity) : r.normalize();
        Vec3 sideways = normal.cross(periapsis);
        double anomaly = Math.atan2(r.dot(sideways), r.dot(periapsis));
        return new Orbit(mu, periapsis, normal, eccentricity, h.lengthSqr() / mu, anomaly);
    }
    private static Vec3 perpendicular(Vec3 r) {
        Vec3 side = r.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-9) side = r.cross(new Vec3(1, 0, 0));
        return side.normalize();
    }

    public boolean closed() { return eccentricity < 1; }
    public double lowest() { return semiLatus / (1 + eccentricity); }
    public double highest() { return closed() ? semiLatus / (1 - eccentricity) : Double.POSITIVE_INFINITY; }
    public double semiMajorAxis() { return semiLatus / (1 - eccentricity * eccentricity); }
    public double period() {
        double a = semiMajorAxis();
        return closed() ? 2 * Math.PI * Math.sqrt(a * a * a / mu) : Double.POSITIVE_INFINITY;
    }
    public Vec3 sideways() { return normal.cross(periapsis); }

    public Vec3 at(double anomaly) {
        double r = semiLatus / (1 + eccentricity * Math.cos(anomaly));
        return periapsis.scale(r * Math.cos(anomaly)).add(sideways().scale(r * Math.sin(anomaly)));
    }
    public Vec3 velocityAt(double anomaly) {
        double speed = Math.sqrt(mu / Math.max(1.0E-9, semiLatus));
        return periapsis.scale(-speed * Math.sin(anomaly)).add(sideways().scale(speed * (eccentricity + Math.cos(anomaly))));
    }
    public double eccentric(double anomaly) {
        return 2 * Math.atan2(Math.sqrt(1 - eccentricity) * Math.sin(anomaly / 2), Math.sqrt(1 + eccentricity) * Math.cos(anomaly / 2));
    }
    public double fromEccentric(double eccentric) {
        return 2 * Math.atan2(Math.sqrt(1 + eccentricity) * Math.sin(eccentric / 2), Math.sqrt(1 - eccentricity) * Math.cos(eccentric / 2));
    }
    public Vec3 atEccentric(double eccentric) {
        double a = semiMajorAxis(), b = Math.sqrt(a * semiLatus);
        return periapsis.scale(a * (Math.cos(eccentric) - eccentricity)).add(sideways().scale(b * Math.sin(eccentric)));
    }

    public double reach() { return closed() ? Math.PI : Math.acos(-1 / eccentricity); }

    public double mean(double anomaly) {
        if (closed()) {
            double E = 2 * Math.atan(Math.sqrt((1 - eccentricity) / (1 + eccentricity)) * Math.tan(anomaly / 2));
            return E - eccentricity * Math.sin(E);
        }
        double F = 2 * atanh(Math.sqrt((eccentricity - 1) / (eccentricity + 1)) * Math.tan(anomaly / 2));
        return eccentricity * Math.sinh(F) - F;
    }
    public double motion() {
        double a = Math.abs(semiMajorAxis());
        return Math.sqrt(mu / (a * a * a));
    }
    public double timeTo(double anomaly) {
        if (!closed() && Math.abs(anomaly) >= reach()) return Double.POSITIVE_INFINITY;
        double from = mean(this.anomaly), to = mean(anomaly);
        if (closed()) {
            double ahead = (to - from) % (2 * Math.PI);
            return (ahead < 0 ? ahead + 2 * Math.PI : ahead) / motion();
        }
        return to >= from ? (to - from) / motion() : Double.POSITIVE_INFINITY;
    }
    public double timeToLowest() { return timeTo(0); }
    public double timeToHighest() { return closed() ? timeTo(Math.PI) : Double.POSITIVE_INFINITY; }

    public Orbit after(double seconds) {
        double mean = mean(anomaly) + motion() * seconds;
        double next;
        if (closed()) {
            mean = Math.IEEEremainder(mean, 2 * Math.PI);
            double E = mean;
            for (int i = 0; i < 30; i++) {
                double step = (E - eccentricity * Math.sin(E) - mean) / (1 - eccentricity * Math.cos(E));
                E -= step;
                if (Math.abs(step) < 1.0E-12) break;
            }
            next = 2 * Math.atan2(Math.sqrt(1 + eccentricity) * Math.sin(E / 2), Math.sqrt(1 - eccentricity) * Math.cos(E / 2));
        } else {
            double F = Math.log(2 * Math.abs(mean) / eccentricity + 1.8) * Math.signum(mean);
            for (int i = 0; i < 60; i++) {
                double step = (eccentricity * Math.sinh(F) - F - mean) / (eccentricity * Math.cosh(F) - 1);
                F -= step;
                if (Math.abs(step) < 1.0E-12) break;
            }
            next = 2 * Math.atan(Math.sqrt((eccentricity + 1) / (eccentricity - 1)) * Math.tanh(F / 2));
        }
        return new Orbit(mu, periapsis, normal, eccentricity, semiLatus, next);
    }

    private static double atanh(double x) { return 0.5 * Math.log((1 + x) / (1 - x)); }
}
