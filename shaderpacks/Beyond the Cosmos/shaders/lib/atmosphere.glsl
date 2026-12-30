#ifndef BTC_ATMOSPHERE
#define BTC_ATMOSPHERE

const float EARTH_R = 6360.0, AIR_TOP = 6420.0;
const vec3 RAYLEIGH = vec3(5.80e-3, 13.56e-3, 33.10e-3);
const float RAYLEIGH_H = 8.0;
const float MIE_SCATTER = 3.996e-3, MIE_EXTINCT = 4.440e-3, MIE_H = 1.2, MIE_G = 0.4;
const vec3 OZONE = vec3(0.650e-3, 1.881e-3, 0.085e-3);
const float SKY_SUN = 11.0;

#if SKY_QUALITY >= 2
const int SKY_STEPS = 20, SUN_STEPS = 6;
#elif SKY_QUALITY == 1
const int SKY_STEPS = 10, SUN_STEPS = 4;
#else
const int SKY_STEPS = 6, SUN_STEPS = 0;
#endif

float PhaseRayleigh(float mu) { return 3.0 / (16.0 * PI) * (1.0 + mu * mu); }
float PhaseMie(float mu, float g) {
	float g2 = g * g;
	return 3.0 / (8.0 * PI) * (1.0 - g2) * (1.0 + mu * mu) / ((2.0 + g2) * pow(max(1.0 + g2 - 2.0 * g * mu, 1.0e-4), 1.5));
}

float SphereExit(vec3 o, vec3 d, float r) {
	float b = dot(o, d), c = dot(o, o) - r * r, h = b * b - c;
	return h < 0.0 ? -1.0 : -b + sqrt(h);
}
float SphereEntry(vec3 o, vec3 d, float r) {
	float b = dot(o, d), c = dot(o, o) - r * r, h = b * b - c;
	if (h < 0.0) return -1.0;
	return -b - sqrt(h);
}

vec3 AirDensity(float h) { return vec3(exp(-h / RAYLEIGH_H), exp(-h / MIE_H), max(1.0 - abs(h - 25.0) / 15.0, 0.0)); }
vec3 Extinction(vec3 depth) { return exp(-RAYLEIGH * depth.x - MIE_EXTINCT * depth.y - OZONE * depth.z); }

vec3 SunTransmittance(vec3 p, vec3 sun) {
	if (SphereEntry(p, sun, EARTH_R) > 0.0) return vec3(0.0);
	float h = max(length(p) - EARTH_R, 0.0);
#if SKY_QUALITY >= 1
	float len = SphereExit(p, sun, AIR_TOP), n = float(SUN_STEPS);
	vec3 depth = vec3(0.0);
	for (int i = 0; i < SUN_STEPS; i++) {
		float t0 = len * Sq(float(i) / n), t1 = len * Sq(float(i + 1) / n);
		depth += AirDensity(max(length(p + sun * (0.5 * (t0 + t1))) - EARTH_R, 0.0)) * (t1 - t0);
	}
	return Extinction(depth);
#else
	float mu = dot(normalize(p), sun);
	float zenith = degrees(acos(clamp(mu, -1.0, 1.0)));
	float mass = 1.0 / max(mu + 0.50572 * pow(max(96.07995 - zenith, 0.5), -1.6364), 0.026);
	return Extinction(vec3(RAYLEIGH_H * exp(-h / RAYLEIGH_H), MIE_H * exp(-h / MIE_H), 15.0) * vec3(mass, mass, min(mass, 12.0)));
#endif
}

vec3 SunlightThroughAir(vec3 sun, float heightKm) {
	return SunTransmittance(vec3(0.0, EARTH_R + heightKm, 0.0), sun);
}

vec3 EarthSky(vec3 dir, vec3 sun, float heightKm, float strength, out vec3 transmittance) {
	vec3 o = vec3(0.0, EARTH_R + max(heightKm, 0.001), 0.0);
	float len = SphereExit(o, dir, AIR_TOP);
	float ground = SphereEntry(o, dir, EARTH_R);
	if (ground > 0.0) len = ground;
	float mu = dot(dir, sun);
	vec3 rayleigh = vec3(0.0), mie = vec3(0.0);
	vec3 depth = vec3(0.0);
	float n = float(SKY_STEPS);
	for (int i = 0; i < SKY_STEPS; i++) {
		float t0 = len * Sq(float(i) / n), t1 = len * Sq(float(i + 1) / n), dt = t1 - t0;
		vec3 p = o + dir * (0.5 * (t0 + t1));
		vec3 density = AirDensity(max(length(p) - EARTH_R, 0.0));
		vec3 light = SunTransmittance(p, sun) * Extinction(depth + density * (0.5 * dt));
		rayleigh += light * density.x * dt;
		mie += light * density.y * dt;
		depth += density * dt;
	}
	transmittance = Extinction(depth);
	vec3 single = RAYLEIGH * rayleigh * PhaseRayleigh(mu) + MIE_SCATTER * mie * PhaseMie(mu, MIE_G);
	vec3 multiple = (RAYLEIGH * rayleigh + MIE_SCATTER * mie) * (0.15 / (4.0 * PI));
	return (single + multiple) * strength;
}

#endif
