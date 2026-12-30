#include "/lib/common.glsl"
#include "/lib/btc.glsl"
#include "/lib/tonemap.glsl"
#include "/lib/frame.glsl"
#ifdef WORLD_EARTH
#include "/lib/atmosphere.glsl"
#include "/lib/sky.glsl"
#endif

#ifdef VSH
out vec2 texcoord;
void main() {
	texcoord = gl_MultiTexCoord0.xy;
	gl_Position = ftransform();
}
#endif

#ifdef FSH
/* RENDERTARGETS: 8 */
layout(location = 0) out vec4 outFrame;

float SunUp(float height, float below, float above) {
	float t = clamp((height - below) / (above - below), 0.0, 1.0);
	return t * t * (3.0 - 2.0 * t);
}

void main() {
	ivec2 at = ivec2(gl_FragCoord.xy);
#ifdef WORLD_EARTH
	if (at.y >= SKY_TABLE_Y && at.y < SKY_TABLE_Y + SKY_TABLE_H && at.x < SKY_TABLE_W) {
		vec3 through;
		vec3 sky = EarthSkyFull(SkyTableDirection(vec2(at.x, at.y - SKY_TABLE_Y) + 0.5), SunDirection(), through);
		outFrame = vec4(sky, Luma(through));
		return;
	}
#endif
	int index = at.x;
	if (at.y > 0 || index >= F_COUNT) discard;

	vec3 sun = SunDirection(), lightDir = ShadowLightDirection();
	bool sunIsLight = dot(sun, lightDir) > 0.0;
	float eyeSky = clamp(float(eyeBrightnessSmooth.y) / 240.0, 0.0, 1.0);
	float stops = exp2(EXPOSURE);
	bool hasMod = BtcPresent();

	vec3 direct = vec3(0.0), up = vec3(0.0), side = vec3(0.0), down = vec3(0.0);
	vec3 fog = vec3(0.0), fogSun = vec3(0.0), zenith = vec3(0.0), horizon = vec3(0.0), worldColour = vec3(0.0);
	vec3 shine = vec3(0.0), shineDir = vec3(0.0, -1.0, 0.0);
	float fogDensity = 0.0, glow = 0.0, exposure = stops, day = 0.0, night = 0.0, cover = 1.0, sunRadius = 0.00465;
	float worldAmount = 0.0, open = 0.0, shineLevel = 0.0;

#if defined WORLD_EARTH
	float heightKm = max(cameraPosition.y - 62.0, 0.0) / 1000.0;
	day = SunUp(sun.y, -0.02, 0.06);
	night = 1.0 - SunUp(sun.y, -0.18, 0.02);
	cover = BtcCloudCover();
	vec3 sunlight = SunlightThroughAir(sun, heightKm) * SunUp(sun.y, -0.015, 0.03);
	vec3 moon = MoonDirection();
	float phase = 1.0 - abs(float(moonPhase) - 4.0) / 4.0;
	float moonShare = mix(0.06, 1.0, 1.0 - phase);
	vec3 moonlight = vec3(0.62, 0.74, 1.0) * 0.045 * moonShare * SunlightThroughAir(moon, heightKm) * SunUp(moon.y, -0.015, 0.03);
	direct = sunIsLight ? sunlight : moonlight;
	vec3 t;
	vec3 flatSun = normalize(vec3(sun.x, 0.0, sun.z) + vec3(1.0e-4, 0.0, 0.0));
	vec3 across = vec3(-flatSun.z, 0.0, flatSun.x);
	const float LIFT = 0.21;
	zenith = EarthSky(vec3(0.0, 1.0, 0.0), sun, heightKm, SKY_SUN, t);
	vec3 h0 = EarthSky(normalize(flatSun + vec3(0.0, LIFT, 0.0)), sun, heightKm, SKY_SUN, t);
	vec3 h1 = EarthSky(normalize(-flatSun + vec3(0.0, LIFT, 0.0)), sun, heightKm, SKY_SUN, t);
	vec3 h2 = EarthSky(normalize(across + vec3(0.0, LIFT, 0.0)), sun, heightKm, SKY_SUN, t);
	vec3 h3 = EarthSky(normalize(-across + vec3(0.0, LIFT, 0.0)), sun, heightKm, SKY_SUN, t);
	if (moon.y > -0.1) {
		float m = SKY_SUN * 0.045 * moonShare;
		zenith += EarthSky(vec3(0.0, 1.0, 0.0), moon, heightKm, m, t);
		h1 += EarthSky(normalize(-flatSun + vec3(0.0, LIFT, 0.0)), moon, heightKm, m, t);
	}
	vec3 starlight = vec3(0.35, 0.45, 0.75) * 0.0012;
	zenith += starlight; h0 += starlight; h1 += starlight; h2 += starlight; h3 += starlight;
	vec3 around = 0.25 * (h0 + h1 + h2 + h3);
	horizon = around;
	vec3 bounce = (sunIsLight ? sunlight * max(sun.y, 0.0) : moonlight * max(moon.y, 0.0)) * 0.18 * vec3(0.85, 1.0, 0.8);
	up = 0.5 * zenith + 0.5 * around;
	side = 0.2 * zenith + 0.55 * around + 0.25 * bounce;
	down = bounce + 0.15 * around;
	fog = h1; fogSun = h0;
	fogDensity = 0.0010;
	glow = 1.0;
	float rain = rainStrength;
	if (rain > 0.0) {
		float grey = Luma(around) * 0.75;
		up = mix(up, vec3(grey), rain); side = mix(side, vec3(grey * 0.85), rain); down = mix(down, vec3(grey * 0.3), rain);
		zenith = mix(zenith, vec3(grey * 0.9), rain); horizon = mix(horizon, vec3(grey * 1.05), rain);
		fog = mix(fog, vec3(grey), rain); fogSun = mix(fogSun, vec3(grey * 1.1), rain);
		direct *= 1.0 - 0.88 * rain;
		fogDensity += rain * 0.006;
		glow *= 1.0 - rain;
	}
	exposure = stops * mix(1.0, 3.2, night) * mix(1.7, 1.0, eyeSky);
#elif defined WORLD_MARS
	vec4 dustData = hasMod ? BtcTexel(1) : vec4(0.78, 0.55, 0.36, 1.0);
	float storm = hasMod ? BtcTexel(0).g : 0.0;
	day = SunUp(sun.y, -0.02, 0.06);
	night = 1.0 - SunUp(sun.y, -0.2, 0.02);
	exposure = stops * mix(1.1, 3.0, night) * mix(1.7, 1.0, eyeSky);
	vec3 dust = DisplayToScene(SRGBToLinear(dustData.rgb), exposure);
	worldColour = dust; worldAmount = storm;
	vec3 sunlight = vec3(1.0, 0.92, 0.8) * 0.9 * SunUp(sun.y, -0.015, 0.035) * (1.0 - 0.8 * storm);
	direct = sunIsLight ? sunlight : vec3(0.0);
	up = dust * 0.95; side = dust * 0.8;
	down = sunlight * max(sun.y, 0.0) * 0.2 * vec3(0.75, 0.45, 0.28) + dust * 0.15;
	zenith = dust * 0.8; horizon = dust * 1.1;
	fog = dust * 1.05; fogSun = dust * 1.25 + vec3(0.02, 0.04, 0.08) * day;
	fogDensity = 0.0022 + storm * 0.035;
	glow = 0.6 * (1.0 - storm);
	sunRadius = 0.00305;
#elif defined WORLD_VENUS
	vec4 hazeData = hasMod ? BtcTexel(1) : vec4(0.80, 0.62, 0.38, 0.55);
	float deck = hasMod ? BtcTexel(0).g : 0.0;
	open = hasMod ? BtcTexel(2).b : 0.0;
	day = SunUp(sun.y, -0.05, 0.1);
	night = 1.0 - clamp((hazeData.a - 0.025) / 0.2, 0.0, 1.0);
	exposure = stops * mix(1.0, 2.6, night) * mix(1.5, 1.0, eyeSky);
	vec3 haze = DisplayToScene(SRGBToLinear(hazeData.rgb), exposure);
	worldColour = haze; worldAmount = deck;
	vec3 sunlight = vec3(1.0, 0.97, 0.92) * 1.1 * open * SunUp(sun.y, -0.015, 0.035);
	direct = sunIsLight ? sunlight : vec3(0.0);
	up = haze * 1.25; side = haze * 1.05; down = haze * 0.4;
	zenith = haze * 0.9; horizon = haze * 1.05;
	fog = haze; fogSun = haze * 1.1;
	fogDensity = 1.0 / 70.0;
	glow = 0.3 * open;
	sunRadius = 0.0066;
#elif defined WORLD_JUPITER
	vec4 airData = hasMod ? BtcTexel(1) : vec4(0.74, 0.79, 0.83, 1.0);
	float deck = hasMod ? BtcTexel(0).g : 0.0;
	open = hasMod ? BtcTexel(2).b : 1.0;
	day = SunUp(sun.y, -0.05, 0.1);
	night = 1.0 - clamp((airData.a - 0.02) / 0.2, 0.0, 1.0);
	exposure = stops * mix(1.0, 2.6, night) * mix(1.5, 1.0, eyeSky);
	vec3 air = DisplayToScene(SRGBToLinear(airData.rgb), exposure);
	worldColour = air; worldAmount = deck;
	vec3 sunlight = vec3(1.0, 0.98, 0.95) * open * SunUp(sun.y, -0.01, 0.02);
	direct = sunIsLight ? sunlight : vec3(0.0);
	float shade = mix(1.5, 1.0, open);
	up = air * 1.2 * shade; side = air * shade;
	down = air * 0.8 * shade + sunlight * max(sun.y, 0.0) * 0.3 * vec3(0.94, 0.91, 0.84);
	zenith = air; horizon = air;
	fog = air; fogSun = air;
	fogDensity = 1.0 / 420.0;
	glow = 0.0;
	sunRadius = 0.0009;
#elif defined AIRLESS
#if defined WORLD_MERCURY
	day = SunUp(sun.y, -0.04, 0.08);
	vec3 sunlight = vec3(1.0, 0.985, 0.96) * 1.35 * day;
	sunRadius = 0.0117;
#else
	day = SunUp(sun.y, -0.03, 0.06);
	vec3 sunlight = vec3(1.0, 0.98, 0.95) * day;
#endif
#ifdef WORLD_SPACE
	day = 1.0;
	sunlight = vec3(1.0, 0.98, 0.95);
	direct = sunlight;
	if (hasMod && BtcLightPresent()) {
		vec4 way = BtcLightTexel(0), colour = BtcLightTexel(1);
		shineLevel = colour.a * colour.a;
		if (shineLevel > 0.0) {
			shineDir = normalize(way.rgb * 2.0 - 1.0);
			shine = colour.rgb * sunlight * shineLevel;
		}
	}
#else
	direct = sunIsLight ? sunlight : vec3(0.0);
	vec3 fill = sunlight * max(sun.y, 0.0) * 0.05;
	vec3 earthshine = vec3(0.0);
#ifdef WORLD_MOON
	if (hasMod) {
		float daylight = BtcTexel(0).b;
		float nightShare = day < 0.98 ? (daylight - day) / (1.0 - day) : 0.03;
		float earth = clamp((nightShare - 0.03) / 0.12, 0.0, 1.0);
		earthshine = vec3(0.66, 0.78, 1.0) * 0.05 * earth;
	}
#endif
	up = fill + earthshine;
	side = fill * 1.5 + earthshine * 0.6;
	down = fill * 1.5 + earthshine * 0.15;
	night = 1.0 - day;
	exposure = stops * mix(2.6, 1.0, day) * mix(1.5, 1.0, eyeSky);
#endif
	fogDensity = 0.0;
	glow = 0.0;
#elif defined WORLD_NETHER
	vec3 haze = SRGBToLinear(fogColor);
	up = haze * 0.55 + vec3(0.045, 0.022, 0.014); side = up; down = up * 1.3;
	fog = haze * 0.45; fogSun = fog; zenith = fog; horizon = fog;
	fogDensity = 0.012;
	exposure = stops * 1.35;
	day = 0.0; night = 1.0;
#elif defined WORLD_END
	up = vec3(0.055, 0.048, 0.075); side = up; down = up * 0.7;
	fog = vec3(0.020, 0.016, 0.030); fogSun = fog; zenith = fog; horizon = fog;
	fogDensity = 0.004;
	exposure = stops * 1.5;
	day = 0.0; night = 1.0;
#endif
	if (nightVision > 0.0) exposure *= 1.0 + 3.0 * nightVision;

	vec4 value = vec4(0.0);
	if (index == F_DIRECT) value = vec4(direct, sunIsLight ? 1.0 : 0.0);
	else if (index == F_AMBIENT_UP) value = vec4(up, 1.0);
	else if (index == F_AMBIENT_SIDE) value = vec4(side, 1.0);
	else if (index == F_AMBIENT_DOWN) value = vec4(down, 1.0);
	else if (index == F_FOG) value = vec4(fog, fogDensity);
	else if (index == F_FOG_SUN) value = vec4(fogSun, glow);
	else if (index == F_MISC) value = vec4(exposure, day, night, cover);
	else if (index == F_SKY_ZENITH) value = vec4(zenith, sunRadius);
	else if (index == F_SKY_HORIZON) value = vec4(horizon, 1.0);
	else if (index == F_WORLD) value = vec4(worldColour, worldAmount);
	else if (index == F_LIGHT_DIR) value = vec4(lightDir, sun.y);
	else if (index == F_SUN_DIR) value = vec4(sun, open);
	else if (index == F_SHINE_DIR) value = vec4(shineDir, 0.0);
	else if (index == F_SHINE) value = vec4(shine, shineLevel);
	outFrame = value;
}
#endif
