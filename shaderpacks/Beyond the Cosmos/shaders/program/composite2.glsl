#include "/lib/common.glsl"

#ifdef VSH
out vec2 texcoord;
void main() {
	texcoord = gl_MultiTexCoord0.xy;
	gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D colortex0;

in vec2 texcoord;

/* RENDERTARGETS: 6 */
layout(location = 0) out vec4 outBloom;

#if BLOOM_QUALITY >= 3
const int BLOOM_FIRST = 1, BLOOM_LAST = 8;
#elif BLOOM_QUALITY == 2
const int BLOOM_FIRST = 2, BLOOM_LAST = 7;
#else
const int BLOOM_FIRST = 2, BLOOM_LAST = 6;
#endif

void main() {
	vec2 screen = vec2(viewWidth, viewHeight);
	vec3 sum = vec3(0.0);
	float total = 0.0;
	for (int level = BLOOM_FIRST; level <= BLOOM_LAST; level++) {
		float lod = float(level);
		vec2 texel = exp2(lod) / screen;
		vec3 s = textureLod(colortex0, texcoord + texel * vec2(-0.5, -0.5), lod).rgb
		       + textureLod(colortex0, texcoord + texel * vec2(0.5, -0.5), lod).rgb
		       + textureLod(colortex0, texcoord + texel * vec2(-0.5, 0.5), lod).rgb
		       + textureLod(colortex0, texcoord + texel * vec2(0.5, 0.5), lod).rgb;
		float weight = pow(0.82, lod);
		sum += s * 0.25 * weight;
		total += weight;
	}
	outBloom = vec4(sum / total, 1.0);
}
#endif
