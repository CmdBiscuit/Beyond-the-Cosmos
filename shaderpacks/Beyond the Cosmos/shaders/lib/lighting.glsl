#ifndef BTC_LIGHTING
#define BTC_LIGHTING

#include "/lib/frame.glsl"
#include "/lib/shadows.glsl"

uniform float screenBrightness;
uniform int heldBlockLightValue, heldBlockLightValue2;

vec3 BlockLight(float level) {
	float near_ = pow(level, 5.0), tail = level * level * 0.035;
	return vec3(1.0, 0.62, 0.34) * (1.7 * near_ + tail);
}
float HeldLight(float level, float dist) {
	float held = float(max(heldBlockLightValue, heldBlockLightValue2));
	return max(level, clamp((held - dist) / 15.0, 0.0, 1.0));
}

vec3 AmbientLight(vec3 n, float lmSky) {
	vec3 a = n.y >= 0.0 ? mix(Frame(F_AMBIENT_SIDE).rgb, Frame(F_AMBIENT_UP).rgb, n.y)
	                    : mix(Frame(F_AMBIENT_SIDE).rgb, Frame(F_AMBIENT_DOWN).rgb, -n.y);
	return a * (lmSky * lmSky);
}

float LightFloor() {
#if defined AIRLESS
	return 0.0;
#else
	return 0.0005 + 0.003 * screenBrightness;
#endif
}

vec3 DirectLight(vec3 playerPos, vec3 n, float lmSky, int material, float noise) {
	vec4 light = Frame(F_DIRECT);
	if (Max3(light.rgb) <= 0.0) return vec3(0.0);
	vec3 L = Frame(F_LIGHT_DIR).xyz;
	float NdotL = dot(n, L);
	bool thin = material == MAT_LEAVES || material == MAT_PLANT;
	float diffuse = thin ? (material == MAT_PLANT ? 0.55 + 0.25 * max(L.y, 0.0) : 0.25 + 0.6 * max(NdotL, 0.0) + 0.3 * max(-NdotL, 0.0))
	                     : max(NdotL, 0.0);
	if (diffuse <= 0.0) return vec3(0.0);
	float fade;
	vec3 shadow = ShadowLight(playerPos, n, L, Frame(F_SKY_ZENITH).a, noise, thin, fade);
#ifndef WORLD_SPACE
	float open = smoothstep(0.55, 0.9, lmSky);
	shadow = mix(shadow, vec3(open), fade) * smoothstep(0.0, 0.2, lmSky);
#endif
	return light.rgb * shadow * diffuse;
}

vec3 PlanetShine(vec3 n) {
	vec4 shine = Frame(F_SHINE);
	if (shine.a <= 0.0) return vec3(0.0);
	return shine.rgb * max(dot(n, Frame(F_SHINE_DIR).xyz), 0.0);
}

vec3 SurfaceLight(vec3 playerPos, vec3 n, vec2 lm, float ao, int material, float noise) {
	vec3 light = DirectLight(playerPos, n, lm.y, material, noise);
	light += (AmbientLight(n, lm.y) + PlanetShine(n) + BlockLight(HeldLight(lm.x, length(playerPos)))) * ao;
	light += LightFloor() * ao;
	return light;
}

#endif
