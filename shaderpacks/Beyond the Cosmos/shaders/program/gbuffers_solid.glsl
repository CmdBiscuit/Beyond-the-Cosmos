#include "/lib/common.glsl"
#if defined GB_UNLIT || defined GB_GLOWING
#include "/lib/frame.glsl"
#include "/lib/tonemap.glsl"
#endif

#ifdef VSH
#ifdef GB_TERRAIN
in vec4 mc_Entity;
#endif
out vec2 texcoord;
out vec2 lmcoord;
out vec4 tint;
out vec3 normal;
flat out int blockId;

void main() {
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	lmcoord = clamp(((gl_TextureMatrix[1] * gl_MultiTexCoord1).xy - 0.03125) * 1.06667, 0.0, 1.0);
	tint = gl_Color;
	normal = normalize(mat3(gbufferModelViewInverse) * normalize(gl_NormalMatrix * gl_Normal));
#ifdef GB_TERRAIN
	blockId = int(mc_Entity.x + 0.5);
#else
	blockId = 0;
#endif
	gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D gtexture;
uniform vec4 entityColor;
#ifdef GB_GLOWING
uniform int renderStage;
#endif

in vec2 texcoord;
in vec2 lmcoord;
in vec4 tint;
in vec3 normal;
flat in int blockId;

#if defined GB_DAMAGED || defined GB_GLINT
/* RENDERTARGETS: 1 */
layout(location = 0) out vec4 outAlbedo;
#elif defined GB_GLOWING
/* RENDERTARGETS: 0,1,2,3,9 */
layout(location = 0) out vec4 outScene;
layout(location = 1) out vec4 outAlbedo;
layout(location = 2) out vec4 outNormal;
layout(location = 3) out vec4 outMaterial;
layout(location = 4) out vec4 outLight;
#elif defined GB_UNLIT
/* RENDERTARGETS: 0,1,2,3 */
layout(location = 0) out vec4 outScene;
layout(location = 1) out vec4 outAlbedo;
layout(location = 2) out vec4 outNormal;
layout(location = 3) out vec4 outMaterial;
#else
/* RENDERTARGETS: 1,2,3 */
layout(location = 0) out vec4 outAlbedo;
layout(location = 1) out vec4 outNormal;
layout(location = 2) out vec4 outMaterial;
#endif

void main() {
	vec4 colour = texture(gtexture, texcoord);
#if defined GB_DAMAGED
	outAlbedo = vec4(colour.rgb, 0.5);
	return;
#elif defined GB_GLINT
	outAlbedo = vec4(colour.rgb * tint.rgb, 0.0);
	return;
#else
	float ao = 1.0;
#ifdef GB_TERRAIN
	colour.rgb *= tint.rgb;
	ao = tint.a;
#else
	colour *= tint;
#endif
#ifdef GB_GLOWING
	if (renderStage == MC_RENDER_STAGE_NONE) {
		const float GLOW_LATE = 2.5;
		vec3 light = DisplayToScene(SRGBToLinear(colour.rgb), FrameExposure()) * GLOW_LATE;
		outScene = vec4(light, colour.a * (1.5 - 0.5 * colour.a));
		outLight = vec4(light * colour.a, 0.0);
		outAlbedo = vec4(0.0);
		outNormal = vec4(0.0);
		outMaterial = vec4(0.0);
		return;
	}
	outScene = vec4(0.0);
	outLight = vec4(0.0);
#endif
	if (colour.a < 0.1) discard;
#ifdef GB_ENTITIES
	colour.rgb = mix(colour.rgb, entityColor.rgb, entityColor.a);
#endif
	int material = MAT_SOLID;
	float emission = 0.0;
#if defined GB_TERRAIN
	if (blockId == ID_LEAVES) material = MAT_LEAVES;
	else if (blockId == ID_PLANT || blockId == ID_PLANT_TALL_LOWER || blockId == ID_PLANT_TALL_UPPER) material = MAT_PLANT;
	else if (blockId == ID_GLOW_FULL) { material = MAT_EMISSIVE; emission = 0.55 + 0.45 * Max3(colour.rgb); }
	else if (blockId == ID_GLOW_BRIGHT) {
		emission = smoothstep(0.55, 0.92, Max3(colour.rgb));
		if (emission > 0.0) material = MAT_EMISSIVE;
	}
	else if (blockId == ID_LAVA) { material = MAT_EMISSIVE; emission = 1.0; }
#elif defined GB_ENTITIES
	material = MAT_ENTITY;
#elif defined GB_HAND
	material = MAT_HAND;
#elif defined GB_GLOWING
	if (Max3(colour.rgb) < 0.04) discard;
	material = MAT_GLOWING;
	emission = 1.0;
#elif defined GB_UNLIT
	material = MAT_UNLIT;
#endif
#ifdef GB_UNLIT
	outScene = vec4(DisplayToScene(SRGBToLinear(colour.rgb), FrameExposure()), colour.a);
#endif
	outAlbedo = vec4(colour.rgb, ao);
	outNormal = vec4(EncodeNormal(normalize(normal)), lmcoord);
	outMaterial = vec4(float(material) / 255.0, emission, 0.0, 1.0);
#endif
}
#endif
