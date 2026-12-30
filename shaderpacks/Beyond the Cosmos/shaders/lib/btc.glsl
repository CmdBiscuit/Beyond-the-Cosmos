#ifndef BTC_MOD
#define BTC_MOD

uniform sampler2D btcSky;
uniform sampler2D btcData;

vec4 BtcTexel(int i) { return texelFetch(btcData, ivec2(i, 0), 0); }
vec4 BtcLightTexel(int i) { return texelFetch(btcData, ivec2(i, 2), 0); }

bool BtcPresent() {
	vec3 signature = BtcTexel(3).rgb - vec3(0.2, 0.4, 0.6);
	return dot(abs(signature), vec3(1.0)) < 0.02;
}
bool BtcLightPresent() {
	if (textureSize(btcData, 0).y < 3) return false;
	vec3 signature = BtcLightTexel(3).rgb - vec3(0.6, 0.4, 0.2);
	return dot(abs(signature), vec3(1.0)) < 0.02;
}

vec4 BtcSkyDisplay(vec2 uv) {
	vec4 layer = textureLod(btcSky, uv, 0.0);
	float a = clamp(layer.a, 0.0, 1.0);
	return vec4(SRGBToLinear(clamp(layer.rgb, 0.0, 1.0)), a);
}

float BtcCloudCover() { return BtcPresent() ? BtcTexel(0).r : 1.0; }

#endif
