#ifndef BTC_SKY
#define BTC_SKY

#include "/lib/frame.glsl"
#ifdef WORLD_EARTH
#include "/lib/atmosphere.glsl"
#endif

vec3 Stars(vec3 dir) {
#if defined WORLD_EARTH || defined WORLD_MARS || defined WORLD_END
	float a = sunAngle * 2.0 * PI;
	vec3 d = vec3(dir.x, dir.y * cos(a) + dir.z * sin(a), -dir.y * sin(a) + dir.z * cos(a));
	vec3 p = d * 240.0;
	vec3 cell = floor(p);
	float h = Hash13(cell);
	if (h < 0.982) return vec3(0.0);
	vec3 jitter = vec3(Hash13(cell + 17.0), Hash13(cell + 41.0), Hash13(cell + 73.0)) - 0.5;
	float r = length(fract(p) - 0.5 - jitter * 0.5);
	float bright = pow((h - 0.982) / 0.018, 3.0);
	float star = smoothstep(0.16, 0.0, r) * (0.02 + 0.6 * bright);
	float temperature = Hash13(cell + 5.0);
	vec3 colour = mix(vec3(1.0, 0.78, 0.55), vec3(0.7, 0.82, 1.0), temperature);
#ifdef WORLD_EARTH
	star *= 0.75 + 0.25 * sin(frameTimeCounter * 2.7 + h * 400.0);
#endif
	return colour * star;
#else
	return vec3(0.0);
#endif
}

#ifdef WORLD_EARTH
vec3 EarthSkyFull(vec3 dir, vec3 sun, out vec3 transmittance) {
	float heightKm = max(cameraPosition.y - 62.0, 0.0) / 1000.0;
	vec3 d = dir;
	float below = clamp(-d.y * 6.0, 0.0, 1.0);
	d.y = max(d.y, 0.0);
	d = normalize(d + vec3(0.0, 0.002, 0.0));
	vec3 sky = EarthSky(d, sun, heightKm, SKY_SUN, transmittance);
	vec3 moon = MoonDirection();
	if (moon.y > -0.1 && sun.y < 0.05) {
		float phase = 1.0 - abs(float(moonPhase) - 4.0) / 4.0;
		vec3 t;
		sky += EarthSky(d, moon, heightKm, SKY_SUN * 0.045 * mix(0.06, 1.0, 1.0 - phase), t);
	}
	sky += vec3(0.35, 0.45, 0.75) * 0.0012;
	float rain = rainStrength;
	if (rain > 0.0) {
		vec3 t;
		vec3 aside = normalize(vec3(-sun.z, 0.0, sun.x) + vec3(1.0e-4, 0.21, 0.0));
		vec3 grey = vec3(Luma(EarthSky(aside, sun, heightKm, SKY_SUN, t)) * 0.75) * mix(1.05, 0.85, d.y);
		sky = mix(sky, grey, rain);
		transmittance *= 1.0 - rain;
	}
	sky *= 1.0 - 0.55 * below;
	return sky;
}
#endif

vec3 SkyLight(vec3 dir, out vec3 transmittance) {
	transmittance = vec3(1.0);
#if defined WORLD_EARTH
	vec4 table = SkyTable(dir);
	transmittance = vec3(table.a);
	return table.rgb;
#elif defined WORLD_MARS
	vec3 dust = Frame(F_WORLD).rgb;
	vec3 sun = Frame(F_SUN_DIR).xyz;
	float up = max(dir.y, 0.0);
	vec3 sky = dust * mix(1.15, 0.72, sqrt(up));
	float mu = max(dot(dir, sun), 0.0);
	float low = 1.0 - smoothstep(0.0, 0.5, sun.y);
	sky += vec3(0.30, 0.45, 0.75) * Luma(dust) * 0.45 * pow(mu, 4.0) * mix(0.35, 1.0, low) * smoothstep(-0.1, 0.02, sun.y)
	       * (1.0 - Frame(F_WORLD).a);
	transmittance = vec3(1.0 - Frame(F_WORLD).a);
	return sky;
#elif defined WORLD_VENUS
	vec3 haze = Frame(F_WORLD).rgb;
	float up = max(dir.y, 0.0);
	transmittance = vec3(Frame(F_SUN_DIR).a);
	return haze * mix(1.08, 0.86, sqrt(up)) * (1.0 - 0.75 * Frame(F_SUN_DIR).a * up);
#elif defined WORLD_JUPITER
	return Frame(F_WORLD).rgb;
#elif defined WORLD_NETHER
	return Frame(F_FOG).rgb;
#elif defined WORLD_END
	return vec3(0.016, 0.012, 0.024) * (1.0 + 0.5 * max(dir.y, 0.0));
#else
	return vec3(0.0);
#endif
}

vec3 SkyQuick(vec3 dir) {
#if defined AIRLESS
	return vec3(0.0);
#elif defined WORLD_EARTH
	return SkyTable(dir).rgb;
#else
	float up = clamp(dir.y, 0.0, 1.0);
	vec3 c = mix(Frame(F_SKY_HORIZON).rgb, Frame(F_SKY_ZENITH).rgb, sqrt(up));
	vec3 sun = Frame(F_SUN_DIR).xyz;
	float mu = max(dot(dir, sun), 0.0);
	vec4 toward = Frame(F_FOG_SUN);
	c += toward.rgb * toward.a * 0.15 * mu * mu * Frame(F_MISC).y;
	return c;
#endif
}

#endif
