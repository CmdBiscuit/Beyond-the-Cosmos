#include "/lib/common.glsl"
#include "/lib/shadows.glsl"

#ifdef VSH
in vec4 mc_Entity;
out vec2 texcoord;
out vec4 tint;
flat out int blockId;

void main() {
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	tint = gl_Color;
	blockId = int(mc_Entity.x + 0.5);
	vec4 p = ftransform();
	p.xyz = ShadowDistort(p.xyz);
	gl_Position = p;
}
#endif

#ifdef FSH
uniform sampler2D gtexture;

in vec2 texcoord;
in vec4 tint;
flat in int blockId;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outLight;

void main() {
	vec4 colour = texture(gtexture, texcoord);
	if (blockId == ID_WATER) { outLight = vec4(1.0, 1.0, 1.0, 0.0); return; }
	colour.rgb *= tint.rgb;
	if (colour.a < 0.1) discard;
	outLight = vec4(mix(vec3(1.0), SRGBToLinear(colour.rgb), clamp(colour.a * 1.2, 0.0, 1.0)), 1.0);
}
#endif
