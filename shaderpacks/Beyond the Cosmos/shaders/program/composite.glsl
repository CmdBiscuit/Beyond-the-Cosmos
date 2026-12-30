#include "/lib/common.glsl"
#include "/lib/btc.glsl"
#include "/lib/frame.glsl"
#include "/lib/tonemap.glsl"
#include "/lib/lighting.glsl"
#include "/lib/fog.glsl"
#include "/lib/sky.glsl"
#include "/lib/water.glsl"

#ifdef VSH
out vec2 texcoord;
void main() {
	texcoord = gl_MultiTexCoord0.xy;
	gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D colortex0;
uniform sampler2D colortex4;
uniform sampler2D colortex7;
uniform sampler2D colortex9;
uniform sampler2D colortex10;
uniform sampler2D depthtex0;
uniform sampler2D depthtex1;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outScene;

#if WATER_REFLECTIONS >= 3
const int SSR_STEPS = 40, SSR_REFINE = 6;
#elif WATER_REFLECTIONS == 2
const int SSR_STEPS = 24, SSR_REFINE = 5;
#else
const int SSR_STEPS = 14, SSR_REFINE = 4;
#endif

vec4 ScreenReflection(vec3 start, vec3 ray, float jitter) {
	float reach = far;
	if (ray.z > 0.0) reach = min(reach, (-near * 1.5 - start.z) / ray.z);
	if (reach <= 0.1) return vec4(0.0);
	vec3 a = ViewToScreen(start), b = ViewToScreen(start + ray * reach);
	vec2 delta = b.xy - a.xy;
	float scale = 1.0;
	if (b.x < 0.0) scale = min(scale, a.x / max(a.x - b.x, 1.0e-5));
	if (b.x > 1.0) scale = min(scale, (1.0 - a.x) / max(b.x - a.x, 1.0e-5));
	if (b.y < 0.0) scale = min(scale, a.y / max(a.y - b.y, 1.0e-5));
	if (b.y > 1.0) scale = min(scale, (1.0 - a.y) / max(b.y - a.y, 1.0e-5));
	b = a + (b - a) * clamp(scale, 0.0, 1.0);
	vec3 stepS = (b - a) / float(SSR_STEPS);
	vec3 p = a + stepS * jitter;
	for (int i = 0; i < SSR_STEPS; i++) {
		p += stepS;
		if (p.x < 0.0 || p.x > 1.0 || p.y < 0.0 || p.y > 1.0) break;
		float d = texture(depthtex1, p.xy).r;
		if (d < 1.0 && p.z > d) {
			vec3 lo = p - stepS, hi = p;
			for (int j = 0; j < SSR_REFINE; j++) {
				vec3 mid = 0.5 * (lo + hi);
				if (mid.z > texture(depthtex1, mid.xy).r) hi = mid; else lo = mid;
			}
			float dz = LinearDepth(hi.z) - LinearDepth(texture(depthtex1, hi.xy).r);
			if (dz > 2.0 + 0.04 * LinearDepth(hi.z)) return vec4(0.0);
			vec2 edge = smoothstep(0.0, 0.06, hi.xy) * (1.0 - smoothstep(0.94, 1.0, hi.xy));
			return vec4(texture(colortex0, hi.xy).rgb, edge.x * edge.y);
		}
	}
	return vec4(0.0);
}

float Glint(vec3 n, vec3 v, vec3 l, float roughness) {
	vec3 h = normalize(v + l);
	float nh = max(dot(n, h), 0.0), nl = max(dot(n, l), 0.0), nv = max(dot(n, v), 1.0e-3);
	float a2 = Sq(roughness * roughness);
	float d = a2 / (PI * Sq(nh * nh * (a2 - 1.0) + 1.0));
	float k = roughness * roughness * 0.5;
	float g = nl / (nl * (1.0 - k) + k) * nv / (nv * (1.0 - k) + k);
	float f = 0.02 + 0.98 * pow(1.0 - max(dot(v, h), 0.0), 5.0);
	return min(d * g * f / (4.0 * nv), 60.0);
}

void main() {
	vec3 colour = texture(colortex0, texcoord).rgb;
	vec4 water = texture(colortex4, texcoord);
	float depth0 = texture(depthtex0, texcoord).r;

	if (water.a > 0.5 && isEyeInWater == 0) {
		vec3 surfaceView = ScreenToView(texcoord, depth0);
		vec3 surface = ViewToPlayer(surfaceView);
		vec3 v = -normalize(surface);
		vec3 n = DecodeNormal(water.xy);
		if (dot(n, v) < 0.0) n = normalize(n - 2.0 * dot(n, v) * v * 0.5);
		float lmSky = water.z;
		vec3 tint = SRGBToLinear(texture(colortex7, texcoord).rgb);

		float depth1 = texture(depthtex1, texcoord).r;
		float thick = depth1 >= 1.0 ? 64.0 : distance(surface, ViewToPlayer(ScreenToView(texcoord, depth1)));
		vec3 nView = mat3(gbufferModelView) * n;
		vec2 bent = texcoord + nView.xy * 0.035 * clamp(thick * 0.25, 0.0, 1.0);
		float bentDepth = texture(depthtex1, bent).r;
		if (bentDepth < depth0 || bent.x < 0.0 || bent.x > 1.0 || bent.y < 0.0 || bent.y > 1.0) { bent = texcoord; bentDepth = depth1; }
		else thick = bentDepth >= 1.0 ? 64.0 : distance(surface, ViewToPlayer(ScreenToView(bent, bentDepth)));
		vec4 overBent = texture(colortex10, bent);
		vec3 under = max((texture(colortex0, bent).rgb - texture(colortex9, bent).rgb - overBent.rgb) / max(1.0 - overBent.a, 0.1), 0.0);
		vec3 absorption = WaterAbsorption(tint);
		vec3 through = exp(-absorption * thick);
		float fade;
		vec4 direct = Frame(F_DIRECT);
		vec3 sunAtSurface = direct.rgb * ShadowLight(surface, vec3(0.0, 1.0, 0.0), Frame(F_LIGHT_DIR).xyz, 0.0, 0.5, false, fade);
		vec3 scatter = tint * 0.1 * (sunAtSurface * 0.35 + AmbientLight(vec3(0.0, 1.0, 0.0), lmSky) * 0.8 + LightFloor());
		under = under * through + scatter * (1.0 - through);

		vec3 r = reflect(-v, n);
		vec3 reflected = SkyQuick(r) * Sq(lmSky);
#if WATER_REFLECTIONS > 0
		vec4 hit = ScreenReflection(surfaceView, normalize(mat3(gbufferModelView) * r), PixelNoise(gl_FragCoord.xy));
		reflected = mix(reflected, hit.rgb, hit.a);
#endif
		float cosine = max(dot(n, v), 0.0);
		float fresnel = 0.02 + 0.98 * pow(1.0 - cosine, 5.0);
		vec3 glint = sunAtSurface * Glint(n, v, Frame(F_LIGHT_DIR).xyz, 0.06) * direct.a;

		float dist = length(surface);
		float air = AirAmount(dist, surface.y + cameraPosition.y);
		vec3 airColour = AirColour(-v);
#ifndef AIRLESS
		reflected = mix(reflected, airColour, air);
		glint *= 1.0 - air;
#endif
		colour = mix(under, reflected, fresnel) + glint;
		vec4 over = texture(colortex10, texcoord);
		colour = colour * (1.0 - over.a) + over.rgb;
		colour += texture(colortex9, texcoord).rgb;
	} else if (isEyeInWater == 1) {
		float dist = depth0 >= 1.0 ? far : length(ScreenToView(texcoord, depth0));
		vec3 absorption = WaterAbsorption(vec3(0.25, 0.55, 0.75));
		vec3 through = exp(-absorption * dist * 1.4);
		vec3 scatter = vec3(0.25, 0.55, 0.75) * 0.1 * (Frame(F_DIRECT).rgb * 0.3 + Frame(F_AMBIENT_UP).rgb * Sq(float(eyeBrightnessSmooth.y) / 240.0) + LightFloor());
		colour = colour * through + scatter * (1.0 - through);
	} else if (isEyeInWater == 2) {
		float dist = depth0 >= 1.0 ? far : length(ScreenToView(texcoord, depth0));
		colour = mix(colour, vec3(1.6, 0.45, 0.06), 1.0 - exp(-dist * 0.9));
	} else if (isEyeInWater == 3) {
		float dist = depth0 >= 1.0 ? far : length(ScreenToView(texcoord, depth0));
		colour = mix(colour, vec3(0.55, 0.62, 0.7) * (Frame(F_AMBIENT_UP).rgb + 0.05), 1.0 - exp(-dist * 0.6));
	}
	outScene = vec4(max(colour, 0.0), 1.0);
}
#endif
