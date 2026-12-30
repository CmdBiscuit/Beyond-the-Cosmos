#ifndef BTC_SHADOWS
#define BTC_SHADOWS

uniform sampler2D shadowtex0;
uniform sampler2D shadowtex1;
uniform sampler2D shadowcolor0;

const float SHADOW_SQUEEZE = 0.85;
const float SHADOW_DEPTH_SCALE = 0.2;

vec2 ShadowDistortXY(vec2 p) { return p / (length(p) * SHADOW_SQUEEZE + (1.0 - SHADOW_SQUEEZE)); }
vec3 ShadowDistort(vec3 clip) { return vec3(ShadowDistortXY(clip.xy), clip.z * SHADOW_DEPTH_SCALE); }
float ShadowTexelBlocks(vec2 clipXY) {
	float f = length(clipXY) * SHADOW_SQUEEZE + (1.0 - SHADOW_SQUEEZE);
	return 2.0 * shadowDistance / float(shadowMapResolution) * f * f / (1.0 - SHADOW_SQUEEZE);
}
float ShadowDepthBlocks(float depth) { return depth * 2.0 / SHADOW_DEPTH_SCALE / abs(shadowProjection[2][2]); }

float ShadowTap(sampler2D map, vec2 uv, float z) {
	vec2 st = uv * float(shadowMapResolution) - 0.5;
	ivec2 i = ivec2(floor(st)), top = ivec2(shadowMapResolution - 1);
	vec2 f = st - floor(st);
	vec4 d = vec4(texelFetch(map, clamp(i, ivec2(0), top), 0).r,
	              texelFetch(map, clamp(i + ivec2(1, 0), ivec2(0), top), 0).r,
	              texelFetch(map, clamp(i + ivec2(0, 1), ivec2(0), top), 0).r,
	              texelFetch(map, clamp(i + ivec2(1, 1), ivec2(0), top), 0).r);
	vec4 lit = step(vec4(z), d);
	return mix(mix(lit.x, lit.y, f.x), mix(lit.z, lit.w, f.x), f.y);
}

vec2 VogelDisk(int i, int n, float turn) {
	float r = sqrt((float(i) + 0.5) / float(n));
	float a = float(i) * 2.39996323 + turn * 2.0 * PI;
	return r * vec2(cos(a), sin(a));
}

vec3 ShadowLight(vec3 playerPos, vec3 normal, vec3 toLight, float sunRadius, float noise, bool thin, out float fade) {
	vec4 clip0 = shadowProjection * (shadowModelView * vec4(playerPos, 1.0));
	float texel = ShadowTexelBlocks(clip0.xy);
	float facing = dot(normal, toLight);
	vec3 offset = thin ? toLight * texel * 1.5 : (normal * (facing >= 0.0 ? 1.0 : -1.0)) * texel * 1.25 + toLight * texel * 0.25;
	vec4 clip = shadowProjection * (shadowModelView * vec4(playerPos + offset, 1.0));
	vec3 p = ShadowDistort(clip.xyz) * 0.5 + 0.5;
	fade = smoothstep(0.9, 1.0, max(abs(clip.x), abs(clip.y)));
	if (any(lessThan(p, vec3(0.0))) || any(greaterThan(p, vec3(1.0)))) { fade = 1.0; return vec3(1.0); }
	float z = p.z - 1.0e-5;
	float lit;
#if SHADOW_FILTER == 0
	lit = ShadowTap(shadowtex1, p.xy, z);
#elif SHADOW_FILTER == 1
	vec2 step_ = vec2(0.75 / float(shadowMapResolution));
	lit = 0.25 * (ShadowTap(shadowtex1, p.xy + vec2(-step_.x, -step_.y), z) + ShadowTap(shadowtex1, p.xy + vec2(step_.x, -step_.y), z)
	            + ShadowTap(shadowtex1, p.xy + vec2(-step_.x, step_.y), z) + ShadowTap(shadowtex1, p.xy + vec2(step_.x, step_.y), z));
#else
#if SHADOW_FILTER >= 3
	const int SEARCH = 12, TAPS = 16;
#else
	const int SEARCH = 8, TAPS = 10;
#endif
	float searchBlocks = 24.0 * sunRadius * 2.0 + texel;
	float searchUv = clamp(searchBlocks / texel, 1.0, 24.0) / float(shadowMapResolution);
	float blockers = 0.0, sum = 0.0;
	for (int i = 0; i < SEARCH; i++) {
		vec2 at = p.xy + VogelDisk(i, SEARCH, noise) * searchUv;
		float d = texelFetch(shadowtex1, ivec2(clamp(at, 0.0, 1.0) * float(shadowMapResolution - 1)), 0).r;
		if (d < z) { blockers += d; sum += 1.0; }
	}
	if (sum < 0.5) lit = 1.0;
	else {
		float distanceBlocks = ShadowDepthBlocks(z - blockers / sum);
		float radiusTexels = clamp(distanceBlocks * sunRadius / texel, 0.5, 24.0);
		float radiusUv = radiusTexels / float(shadowMapResolution);
		lit = 0.0;
		for (int i = 0; i < TAPS; i++) lit += ShadowTap(shadowtex1, p.xy + VogelDisk(i, TAPS, noise) * radiusUv, z);
		lit /= float(TAPS);
	}
#endif
	if (lit <= 0.0) return vec3(0.0);
	ivec2 texelAt = ivec2(clamp(p.xy, 0.0, 1.0) * float(shadowMapResolution - 1));
	float front = texelFetch(shadowtex0, texelAt, 0).r;
	if (front < z - 2.0e-5) {
		vec4 through = texelFetch(shadowcolor0, texelAt, 0);
		if (through.a < 0.5) {
			float depthBlocks = ShadowDepthBlocks(z - front);
			return lit * exp(-vec3(0.32, 0.075, 0.05) * depthBlocks);
		}
		return lit * through.rgb;
	}
	return vec3(lit);
}

#endif
