#ifndef BTC_TONEMAP
#define BTC_TONEMAP

#if LOOK == 1
const float TONE_A = 2.80, TONE_B = 0.02, TONE_C = 2.70, TONE_D = 0.50, TONE_E = 0.16;
#else
const float TONE_A = 2.20, TONE_B = 0.08, TONE_C = 2.10, TONE_D = 1.25, TONE_E = 0.08;
#endif

vec3 Filmic(vec3 x) {
	x = max(x, 0.0);
	return clamp(x * (TONE_A * x + TONE_B) / (x * (TONE_C * x + TONE_D) + TONE_E), 0.0, 1.0);
}
vec3 FilmicInverse(vec3 y) {
	y = clamp(y, 0.0, 0.985 * min(1.0, TONE_A / TONE_C));
	vec3 a = y * TONE_C - TONE_A, b = y * TONE_D - TONE_B, c = y * TONE_E;
	return max((-b - sqrt(max(b * b - 4.0 * a * c, 0.0))) / (2.0 * a), 0.0);
}

vec4 DisplayLayerToScene(vec4 layer, float exposure) {
	float a = layer.a;
	vec3 shown = a > 0.05 ? min(layer.rgb / a, vec3(1.0)) : layer.rgb;
	shown *= min(1.0, 0.86 / max(Max3(shown), 1.0e-4));
	vec3 scene = FilmicInverse(shown) / max(exposure, 1.0e-4);
	return vec4(scene * (a > 0.05 ? a : 1.0), a);
}
vec3 DisplayToScene(vec3 display, float exposure) { return FilmicInverse(display) / max(exposure, 1.0e-4); }

#endif
