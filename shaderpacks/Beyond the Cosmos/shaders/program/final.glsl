#include "/lib/common.glsl"
#include "/lib/frame.glsl"
#include "/lib/tonemap.glsl"

#ifdef VSH
out vec2 texcoord;
void main() {
	texcoord = gl_MultiTexCoord0.xy;
	gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D colortex0;
uniform sampler2D colortex5;
uniform sampler2D colortex6;
uniform sampler2D depthtex0;

in vec2 texcoord;

layout(location = 0) out vec4 outColour;

vec4 HalfSize(sampler2D tex, vec2 uv) {
	ivec2 size = textureSize(tex, 0);
	vec2 st = uv * vec2(size) - 0.5;
	ivec2 i = ivec2(floor(st));
	vec2 f = st - floor(st);
	ivec2 top = size - 1;
	vec4 a = texelFetch(tex, clamp(i, ivec2(0), top), 0), b = texelFetch(tex, clamp(i + ivec2(1, 0), ivec2(0), top), 0);
	vec4 c = texelFetch(tex, clamp(i + ivec2(0, 1), ivec2(0), top), 0), d = texelFetch(tex, clamp(i + ivec2(1, 1), ivec2(0), top), 0);
	return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 Shafts(vec2 uv, float here) {
	ivec2 size = textureSize(colortex5, 0);
	vec2 st = uv * vec2(size) - 0.5;
	ivec2 i = ivec2(floor(st));
	vec2 f = st - floor(st);
	ivec2 top = size - 1;
	vec3 sum = vec3(0.0);
	float total = 0.0;
	for (int k = 0; k < 4; k++) {
		ivec2 o = ivec2(k & 1, k >> 1);
		vec4 s = texelFetch(colortex5, clamp(i + o, ivec2(0), top), 0);
		float w = (o.x == 1 ? f.x : 1.0 - f.x) * (o.y == 1 ? f.y : 1.0 - f.y);
		w *= 1.0 / (1.0 + abs(s.a - here) * 4.0 / max(here, 1.0)) + 1.0e-4;
		sum += s.rgb * w;
		total += w;
	}
	return sum / total;
}

void main() {
	vec3 hdr = texture(colortex0, texcoord).rgb;
#if LIGHT_SHAFTS > 0 && defined HAS_AIR
	float depth = texture(depthtex0, texcoord).r;
	float here = length(ScreenToView(texcoord, depth));
	hdr += Shafts(texcoord, here);
#endif
	float exposure = FrameExposure();
	vec3 bloom = min(HalfSize(colortex6, texcoord).rgb, vec3(64.0));
#if LOOK == 1
	float bloomShare = 0.10 * BLOOM_STRENGTH;
#else
	float bloomShare = 0.035 * BLOOM_STRENGTH;
#endif
#ifdef AIRLESS
	bloom = max(bloom - 0.0035 / exposure, 0.0);
#endif
	hdr += bloom * bloomShare;

	vec3 x = hdr * exposure;
#if LOOK == 1
	x *= vec3(1.06, 1.0, 0.92);
	float l = Luma(x);
	x = max(l + (x - l) * 1.14, 0.0);
#else
	float l = Luma(x);
	float dim = 1.0 - smoothstep(0.0015, 0.03, l);
	x = mix(x, l * vec3(0.78, 0.9, 1.12), dim * 0.45);
#endif
	vec3 y = Filmic(x);
#if LOOK == 1
	float t = smoothstep(0.0, 0.65, Luma(y));
	y *= mix(vec3(0.93, 1.0, 1.07), vec3(1.05, 1.0, 0.93), t);
	vec2 c = texcoord - 0.5;
	y *= 1.0 - 0.3 * pow(clamp(length(c * vec2(aspectRatio, 1.0)) / length(vec2(aspectRatio, 1.0) * 0.5), 0.0, 1.0), 2.4);
#endif
	vec3 screen = LinearToSRGB(y);
	float n = PixelNoise(gl_FragCoord.xy) - 0.5;
	screen += n / 255.0 * smoothstep(0.0, 3.0 / 255.0, Max3(screen));
	outColour = vec4(clamp(screen, 0.0, 1.0), 1.0);
}
#endif
