#ifndef BTC_COMMON
#define BTC_COMMON

#include "/lib/settings.glsl"

#if defined WORLD_MOON || defined WORLD_SPACE || defined WORLD_MERCURY
#define AIRLESS
#endif
#if defined WORLD_EARTH || defined WORLD_MARS || defined WORLD_VENUS || defined WORLD_JUPITER
#define HAS_AIR
#endif
#if !defined WORLD_NETHER && !defined WORLD_END
#define HAS_SUN
#endif

uniform float viewWidth, viewHeight, aspectRatio, near, far;
uniform float frameTimeCounter, sunAngle, rainStrength, wetness;
uniform float nightVision, blindness, darknessFactor;
uniform int frameCounter, isEyeInWater, worldTime, moonPhase;
uniform vec3 cameraPosition, sunPosition, moonPosition, shadowLightPosition, upPosition, fogColor, skyColor;
uniform ivec3 cameraPositionInt;
uniform vec3 cameraPositionFract;
uniform ivec2 eyeBrightnessSmooth;
uniform mat4 gbufferModelView, gbufferModelViewInverse, gbufferProjection, gbufferProjectionInverse;
uniform mat4 shadowModelView, shadowProjection;

const float PI = 3.14159265;

float Luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
float Max3(vec3 c) { return max(c.r, max(c.g, c.b)); }
float Sq(float x) { return x * x; }

vec3 SRGBToLinear(vec3 c) {
	c = clamp(c, 0.0, 1.0);
	return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(0.04045, c));
}
vec3 LinearToSRGB(vec3 c) {
	c = clamp(c, 0.0, 1.0);
	return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
}

vec2 EncodeNormal(vec3 n) {
	n /= abs(n.x) + abs(n.y) + abs(n.z);
	vec2 e = n.z >= 0.0 ? n.xy : (1.0 - abs(n.yx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.y >= 0.0 ? 1.0 : -1.0);
	return e * 0.5 + 0.5;
}
vec3 DecodeNormal(vec2 e) {
	e = e * 2.0 - 1.0;
	vec3 n = vec3(e, 1.0 - abs(e.x) - abs(e.y));
	float t = max(-n.z, 0.0);
	n.x += n.x >= 0.0 ? -t : t;
	n.y += n.y >= 0.0 ? -t : t;
	return normalize(n);
}

float PixelNoise(vec2 pixel) {
	pixel += float(frameCounter % 64) * vec2(5.588238, 5.588238);
	return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}
float Hash12(vec2 p) {
	vec3 q = fract(vec3(p.xyx) * 0.1031);
	q += dot(q, q.yzx + 33.33);
	return fract((q.x + q.y) * q.z);
}
float Hash13(vec3 p) {
	p = fract(p * 0.1031);
	p += dot(p, p.zyx + 31.32);
	return fract((p.x + p.y) * p.z);
}

vec3 ScreenToView(vec2 uv, float depth) {
	vec4 p = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
	return p.xyz / p.w;
}
vec3 ViewToScreen(vec3 view) {
	vec4 p = gbufferProjection * vec4(view, 1.0);
	return p.xyz / p.w * 0.5 + 0.5;
}
vec3 ViewToPlayer(vec3 view) { return mat3(gbufferModelViewInverse) * view + gbufferModelViewInverse[3].xyz; }
float LinearDepth(float depth) { return 2.0 * near * far / (far + near - (depth * 2.0 - 1.0) * (far - near)); }

vec3 CameraWorld() {
	return cameraPositionInt != ivec3(0) || cameraPositionFract != vec3(0.0) ? vec3(cameraPositionInt) + cameraPositionFract : cameraPosition;
}
vec3 CameraWrapped() {
	if (cameraPositionInt != ivec3(0) || cameraPositionFract != vec3(0.0))
		return vec3(cameraPositionInt & ivec3(511)) + cameraPositionFract;
	return mod(cameraPosition, 512.0);
}

vec3 SunDirection() { return normalize(mat3(gbufferModelViewInverse) * sunPosition); }
vec3 MoonDirection() { return normalize(mat3(gbufferModelViewInverse) * moonPosition); }
vec3 ShadowLightDirection() { return normalize(mat3(gbufferModelViewInverse) * shadowLightPosition); }

const int MAT_NONE = 0;
const int MAT_UNLIT = 1;
const int MAT_SOLID = 2;
const int MAT_LEAVES = 3;
const int MAT_PLANT = 4;
const int MAT_EMISSIVE = 5;
const int MAT_ENTITY = 6;
const int MAT_HAND = 7;
const int MAT_GLOWING = 8;

const int ID_WATER = 10001;
const int ID_LEAVES = 10002;
const int ID_PLANT = 10003;
const int ID_PLANT_TALL_LOWER = 10004;
const int ID_PLANT_TALL_UPPER = 10005;
const int ID_GLOW_FULL = 10010;
const int ID_GLOW_BRIGHT = 10011;
const int ID_LAVA = 10012;
const int ID_GLASS = 10020;
const int ID_ICE = 10021;
const int ID_PORTAL = 10022;

#endif
