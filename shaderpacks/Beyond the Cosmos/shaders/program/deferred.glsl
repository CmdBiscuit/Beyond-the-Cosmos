#include "/lib/common.glsl"
#include "/lib/btc.glsl"
#include "/lib/frame.glsl"
#include "/lib/tonemap.glsl"
#include "/lib/lighting.glsl"
#include "/lib/fog.glsl"
#include "/lib/sky.glsl"

#ifdef VSH
out vec2 texcoord;
void main() {
	texcoord = gl_MultiTexCoord0.xy;
	gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D depthtex0;
uniform sampler2D colortex1;
uniform sampler2D colortex2;
uniform sampler2D colortex3;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outScene;

void main() {
	float depth = texture(depthtex0, texcoord).r;
	vec3 view = ScreenToView(texcoord, depth);
	vec3 player = ViewToPlayer(view);
	vec3 dir = normalize(player);
	float exposure = FrameExposure();
	vec4 layer = BtcPresent() ? DisplayLayerToScene(BtcSkyDisplay(texcoord), exposure) : vec4(0.0);

	if (depth >= 1.0) {
		vec3 through;
		vec3 sky = SkyLight(dir, through);
#ifdef WORLD_JUPITER
		if (BtcPresent()) {
			vec4 drawn = textureLod(btcSky, texcoord, 0.0);
			vec3 shown = LinearToSRGB(Filmic(sky * exposure)) * (1.0 - clamp(drawn.a, 0.0, 1.0)) + clamp(drawn.rgb, 0.0, 1.0);
			shown = SRGBToLinear(shown);
			shown *= min(1.0, 0.86 / max(Max3(shown), 1.0e-4));
			sky = FilmicInverse(shown) / max(exposure, 1.0e-4);
		}
#else
		sky += Stars(dir) * through * Sq(Frame(F_MISC).z);
		sky = sky * (1.0 - layer.a) + layer.rgb;
#endif
		sky *= 1.0 - max(blindness, darknessFactor);
		outScene = vec4(max(sky, 0.0), 1.0);
		return;
	}

	vec4 albedoAo = texture(colortex1, texcoord);
	vec4 normalLight = texture(colortex2, texcoord);
	vec4 kind = texture(colortex3, texcoord);
	int material = int(kind.r * 255.0 + 0.5);
	vec3 albedo = SRGBToLinear(albedoAo.rgb);
	if (material == MAT_UNLIT) {
		outScene = vec4(DisplayToScene(albedo, exposure), 1.0);
		return;
	}
	vec3 n = DecodeNormal(normalLight.xy);
	vec2 lm = normalLight.zw;
	float ao = albedoAo.a;
	ao = mix(1.0, ao, 0.85);
	bool hand = material == MAT_HAND;
	vec3 at = hand ? vec3(0.0, -0.4, 0.0) : player;
	float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));

	vec3 colour = albedo * SurfaceLight(at, n, lm, ao, material, noise);
	if (material == MAT_EMISSIVE || material == MAT_GLOWING) colour += albedo * kind.g * 3.0;

	float dist = length(player);
#ifdef AIRLESS
	float edge = hand ? 0.0 : smoothstep(far * 0.82, far * 0.98, dist);
	if (edge > 0.0) colour = mix(colour, layer.rgb + (1.0 - layer.a) * vec3(0.0), edge);
#else
	if (!hand && isEyeInWater == 0) colour = mix(colour, AirColour(dir), AirAmount(dist, player.y + cameraPosition.y));
#endif
	float blind = max(blindness, darknessFactor);
	if (blind > 0.0 && !hand) colour *= mix(1.0, exp(-max(dist - 2.0, 0.0) * 0.7), blind);
	outScene = vec4(max(colour, 0.0), 1.0);
}
#endif
