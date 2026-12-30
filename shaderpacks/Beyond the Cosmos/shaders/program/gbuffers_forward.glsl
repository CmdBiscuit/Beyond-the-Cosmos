#include "/lib/common.glsl"
#include "/lib/btc.glsl"
#include "/lib/frame.glsl"
#include "/lib/tonemap.glsl"
#include "/lib/lighting.glsl"
#include "/lib/fog.glsl"
#include "/lib/sky.glsl"
#ifdef GB_WATER
#include "/lib/water.glsl"
#endif

#if defined GB_PARTICLES || defined GB_TRANSLUCENT || defined GB_HAND_WATER
#define ALSO_DEFERRED
#endif

#ifdef VSH
#ifdef GB_WATER
in vec4 mc_Entity;
#endif
out vec2 texcoord;
out vec2 lmcoord;
out vec4 tint;
out vec3 normal;
out vec3 playerPos;
flat out int blockId;

void main() {
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	lmcoord = clamp(((gl_TextureMatrix[1] * gl_MultiTexCoord1).xy - 0.03125) * 1.06667, 0.0, 1.0);
	tint = gl_Color;
	normal = normalize(mat3(gbufferModelViewInverse) * normalize(gl_NormalMatrix * gl_Normal));
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	playerPos = ViewToPlayer(view.xyz);
#ifdef GB_WATER
	blockId = int(mc_Entity.x + 0.5);
#else
	blockId = 0;
#endif
	gl_Position = gl_ProjectionMatrix * view;
}
#endif

#ifdef FSH
uniform sampler2D gtexture;
uniform vec4 entityColor;

in vec2 texcoord;
in vec2 lmcoord;
in vec4 tint;
in vec3 normal;
in vec3 playerPos;
flat in int blockId;

#if defined GB_WATER
/* RENDERTARGETS: 0,4,7 */
layout(location = 0) out vec4 outScene;
layout(location = 1) out vec4 outWater;
layout(location = 2) out vec4 outTint;
#elif defined GB_PARTICLES
/* RENDERTARGETS: 0,1,2,3,10 */
layout(location = 0) out vec4 outScene;
layout(location = 1) out vec4 outAlbedo;
layout(location = 2) out vec4 outNormal;
layout(location = 3) out vec4 outMaterial;
layout(location = 4) out vec4 outOver;
#elif defined ALSO_DEFERRED
/* RENDERTARGETS: 0,1,2,3 */
layout(location = 0) out vec4 outScene;
layout(location = 1) out vec4 outAlbedo;
layout(location = 2) out vec4 outNormal;
layout(location = 3) out vec4 outMaterial;
#else
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outScene;
#endif

void main() {
	vec4 colour = texture(gtexture, texcoord);
	vec3 n = normalize(normal);
	vec3 toCamera = -normalize(playerPos);
	float noise = PixelNoise(gl_FragCoord.xy);
	float dist = length(playerPos);
#if defined GB_WEATHER || defined GB_CLOUDS
#ifndef WORLD_EARTH
	discard;
#endif
#endif

#if defined GB_WATER
	colour.rgb *= tint.rgb;
	if (blockId == ID_WATER) {
		vec3 worldPos = playerPos + CameraWrapped();
		vec3 waves = WaterNormal(worldPos, n);
		outScene = vec4(0.0);
		outWater = vec4(EncodeNormal(waves), lmcoord.y, 1.0);
		outTint = vec4(tint.rgb, 1.0);
		return;
	}
	outWater = vec4(0.0);
	outTint = vec4(0.0);
	if (colour.a < 0.02) discard;
	vec3 albedo = SRGBToLinear(colour.rgb);
	vec3 lit;
	if (blockId == ID_PORTAL) lit = albedo * 2.5;
	else {
		lit = albedo * SurfaceLight(playerPos, n, lmcoord, 1.0, MAT_SOLID, noise);
		float f = 0.04 + 0.96 * pow(1.0 - max(dot(n, toCamera), 0.0), 5.0);
		vec3 r = reflect(-toCamera, n);
		lit += SkyQuick(r) * f * Sq(lmcoord.y) * (1.0 - colour.a * 0.5);
	}
	float alpha = colour.a;
#else
	colour *= tint;
#if defined GB_CLOUDS
	colour.a *= BtcCloudCover();
#endif
	if (colour.a < 0.02) discard;
#if defined GB_TRANSLUCENT
	colour.rgb = mix(colour.rgb, entityColor.rgb, entityColor.a);
#endif
	vec3 albedo = SRGBToLinear(colour.rgb);
	vec3 lit;
#if defined GB_CLOUDS
	vec4 direct = Frame(F_DIRECT);
	vec3 L = Frame(F_LIGHT_DIR).xyz;
	float mu = dot(-toCamera, L);
	float sunSide = 0.45 + 0.55 * max(dot(n, L), 0.0) + 0.6 * pow(max(mu, 0.0), 6.0);
	lit = albedo * (direct.rgb * sunSide * 0.85 + AmbientLight(n, 1.0) * 1.1 + Frame(F_AMBIENT_UP).rgb * 0.25);
#elif defined GB_WEATHER
	lit = albedo * (AmbientLight(vec3(0.0, 1.0, 0.0), lmcoord.y) * 1.2 + Frame(F_DIRECT).rgb * 0.15 + BlockLight(lmcoord.x));
	colour.a *= 0.6;
#elif defined GB_HAND_WATER
	lit = albedo * SurfaceLight(vec3(0.0, -0.3, 0.0), n, lmcoord, 1.0, MAT_HAND, noise);
#elif defined GB_PARTICLES
	lit = albedo * SurfaceLight(playerPos, toCamera, lmcoord, 1.0, MAT_PLANT, noise);
#else
	lit = albedo * SurfaceLight(playerPos, n, lmcoord, 1.0, MAT_SOLID, noise);
#endif
	float alpha = colour.a;
#endif

#if !defined AIRLESS && !defined GB_HAND_WATER
	if (isEyeInWater == 0) lit = mix(lit, AirColour(-toCamera), AirAmount(dist, playerPos.y + cameraPosition.y));
#endif
	outScene = vec4(lit, alpha);
#ifdef GB_PARTICLES
	outOver = vec4(lit, alpha);
#endif
#ifdef ALSO_DEFERRED
	if (alpha < 0.1) discard;
	int material = MAT_ENTITY;
#if defined GB_HAND_WATER
	material = MAT_HAND;
#elif defined GB_PARTICLES
	material = MAT_PLANT;
#endif
	outAlbedo = vec4(colour.rgb, 1.0);
	outNormal = vec4(EncodeNormal(n), lmcoord);
	outMaterial = vec4(float(material) / 255.0, 0.0, 0.0, 1.0);
#endif
}
#endif
