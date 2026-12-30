#ifndef BTC_WATER
#define BTC_WATER

float ValueNoise(vec2 p) {
	vec2 i = floor(p), f = fract(p);
	vec2 u = f * f * (3.0 - 2.0 * f);
	return mix(mix(Hash12(i), Hash12(i + vec2(1.0, 0.0)), u.x), mix(Hash12(i + vec2(0.0, 1.0)), Hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

#if WATER_WAVES >= 3
const int WAVE_OCTAVES = 6;
#elif WATER_WAVES == 2
const int WAVE_OCTAVES = 4;
#else
const int WAVE_OCTAVES = 2;
#endif

float WaveHeight(vec2 p, float t) {
	float h = 0.0, amplitude = 0.16, frequency = 0.22;
	vec2 heading = vec2(0.96, 0.28);
	for (int i = 0; i < WAVE_OCTAVES; i++) {
		h += amplitude * ValueNoise(p * frequency + heading * (t * (0.55 + 0.22 * float(i))));
		heading = vec2(heading.x * 0.54 - heading.y * 0.84, heading.x * 0.84 + heading.y * 0.54);
		amplitude *= 0.5;
		frequency *= 2.15;
	}
	return h;
}

vec3 WaterNormal(vec3 worldPos, vec3 surfaceNormal) {
#if WATER_WAVES == 0
	return surfaceNormal;
#else
	float t = frameTimeCounter;
	vec2 p = worldPos.xz;
	const float e = 0.06;
	float h = WaveHeight(p, t);
	float dx = (WaveHeight(p + vec2(e, 0.0), t) - h) / e;
	float dz = (WaveHeight(p + vec2(0.0, e), t) - h) / e;
	vec3 waves = normalize(vec3(-dx, 1.0, -dz));
	float top = smoothstep(0.7, 0.95, surfaceNormal.y);
	return normalize(mix(surfaceNormal, waves, top));
#endif
}

vec3 WaterAbsorption(vec3 tint) {
	return mix(vec3(0.30, 0.07, 0.045), (1.0 - tint) * 0.35 + 0.02, 0.45);
}

#endif
