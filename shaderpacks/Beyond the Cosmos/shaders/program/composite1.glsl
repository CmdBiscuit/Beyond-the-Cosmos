#include "/lib/common.glsl"
#include "/lib/frame.glsl"
#include "/lib/shadows.glsl"

#ifdef VSH
out vec2 texcoord;
void main() {
	texcoord = gl_MultiTexCoord0.xy;
	gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D depthtex0;

in vec2 texcoord;

/* RENDERTARGETS: 5 */
layout(location = 0) out vec4 outShafts;

#if LIGHT_SHAFTS >= 4
const int SHAFT_STEPS = 28;
#elif LIGHT_SHAFTS == 3
const int SHAFT_STEPS = 18;
#elif LIGHT_SHAFTS == 2
const int SHAFT_STEPS = 12;
#else
const int SHAFT_STEPS = 7;
#endif

float PhaseHG(float mu, float g) { float g2 = g * g; return (1.0 - g2) / (4.0 * PI * pow(max(1.0 + g2 - 2.0 * g * mu, 1.0e-4), 1.5)); }

void main() {
	float depth = texture(depthtex0, texcoord).r;
	vec3 player = ViewToPlayer(ScreenToView(texcoord, depth));
	float linear = length(player);
	outShafts = vec4(0.0, 0.0, 0.0, linear);
#if LIGHT_SHAFTS > 0 && defined HAS_AIR
	vec4 light = Frame(F_DIRECT);
	if (Max3(light.rgb) <= 0.0 || isEyeInWater != 0 || depth >= 1.0) return;
	vec3 dir = player / max(linear, 1.0e-4);
	float reach = min(linear, shadowDistance);
	vec3 L = Frame(F_LIGHT_DIR).xyz;
	float mu = dot(dir, L);
	float density;
	vec3 tint = vec3(1.0);
#if defined WORLD_EARTH
	float low = 1.0 - smoothstep(0.05, 0.6, Frame(F_LIGHT_DIR).w);
	density = (0.003 + 0.016 * low + 0.012 * rainStrength) * (light.a > 0.5 ? 1.0 : 0.6);
	float phase = mix(PhaseHG(mu, 0.6), 1.0 / (4.0 * PI), 0.2);
#elif defined WORLD_MARS
	density = 0.01 + 0.03 * Frame(F_WORLD).a;
	tint = mix(vec3(1.0), Frame(F_WORLD).rgb / max(Luma(Frame(F_WORLD).rgb), 1.0e-3), 0.55);
	float phase = mix(PhaseHG(mu, 0.55), 1.0 / (4.0 * PI), 0.25);
#else
	density = 0.003 * Frame(F_SUN_DIR).a;
	float phase = PhaseHG(mu, 0.6);
#endif
	float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
	float dt = reach / float(SHAFT_STEPS);
	float lit = 0.0, airAbove = cameraPosition.y;
	for (int i = 0; i < SHAFT_STEPS; i++) {
		vec3 p = dir * (dt * (float(i) + jitter));
		vec4 clip = shadowProjection * (shadowModelView * vec4(p, 1.0));
		vec3 s = ShadowDistort(clip.xyz) * 0.5 + 0.5;
		float seen = step(s.z - 1.0e-4, texelFetch(shadowtex1, ivec2(clamp(s.xy, 0.0, 1.0) * float(shadowMapResolution - 1)), 0).r);
#if defined WORLD_EARTH
		seen *= exp(-max(p.y + airAbove - 63.0, 0.0) / 120.0);
#endif
		lit += seen;
	}
	float path = lit * dt * density;
	vec3 scattered = light.rgb * tint * (1.0 - exp(-path)) * phase * 4.0 * PI * 0.3 * SHAFT_STRENGTH;
	outShafts = vec4(scattered, linear);
#endif
}
#endif
