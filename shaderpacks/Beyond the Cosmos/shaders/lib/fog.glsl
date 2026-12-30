#ifndef BTC_FOG
#define BTC_FOG

#include "/lib/frame.glsl"

vec3 AirColour(vec3 dir) {
	vec3 away = Frame(F_FOG).rgb;
	vec4 toward = Frame(F_FOG_SUN);
	vec3 sun = Frame(F_SUN_DIR).xyz;
	vec2 a = normalize(dir.xz + vec2(1.0e-4, 0.0)), b = normalize(sun.xz + vec2(1.0e-4, 0.0));
	float s = dot(a, b) * 0.5 + 0.5;
	vec3 c = mix(away, toward.rgb, s * s);
	float mu = max(dot(dir, sun), 0.0);
	c += toward.rgb * toward.a * 0.15 * mu * mu * Frame(F_MISC).y;
	return c;
}

float AirAmount(float dist, float worldY) {
	float density = Frame(F_FOG).a;
	float amount = 0.0;
#if defined WORLD_EARTH
	float lowAir = exp(-max(0.5 * (worldY + cameraPosition.y) - 63.0, 0.0) / 90.0);
	amount = 1.0 - exp(-dist * density * (0.35 + 0.65 * lowAir));
#elif defined WORLD_VENUS
	float reach = 70.0 * mix(1.0, 0.3, Frame(F_WORLD).a);
	amount = 1.0 - exp(-Sq(dist / reach));
#elif defined WORLD_JUPITER
	float deck = Frame(F_WORLD).a;
	float reach = min(far, mix(mix(420.0, far, Frame(F_SUN_DIR).a), 110.0, deck));
	float from = reach * 0.3 * (1.0 - deck);
	amount = clamp((dist - from) / max(reach - from, 1.0), 0.0, 1.0);
#elif defined HAS_AIR || defined WORLD_NETHER || defined WORLD_END
	amount = 1.0 - exp(-dist * density);
#endif
#ifndef AIRLESS
	amount = max(amount, Sq(smoothstep(far * 0.55, far * 0.98, dist)));
#endif
	return clamp(amount, 0.0, 1.0);
}

#endif
