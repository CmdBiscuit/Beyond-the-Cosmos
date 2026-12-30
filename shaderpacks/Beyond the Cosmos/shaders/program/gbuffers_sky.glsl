#include "/lib/common.glsl"

#ifdef VSH
void main() {
	gl_Position = ftransform();
}
#endif

#ifdef FSH
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outScene;
void main() {
	discard;
}
#endif
