#ifndef BTC_FRAME
#define BTC_FRAME

uniform sampler2D colortex8;

const int F_DIRECT = 0;
const int F_AMBIENT_UP = 1;
const int F_AMBIENT_SIDE = 2;
const int F_AMBIENT_DOWN = 3;
const int F_FOG = 4;
const int F_FOG_SUN = 5;
const int F_MISC = 6;
const int F_SKY_ZENITH = 7;
const int F_SKY_HORIZON = 8;
const int F_WORLD = 9;
const int F_LIGHT_DIR = 10;
const int F_SUN_DIR = 11;
const int F_SHINE_DIR = 12;
const int F_SHINE = 13;
const int F_COUNT = 14;

vec4 Frame(int i) { return texelFetch(colortex8, ivec2(i, 0), 0); }
float FrameExposure() { return Frame(F_MISC).x; }

const int SKY_TABLE_Y = 2, SKY_TABLE_W = 128, SKY_TABLE_H = 64;

vec2 SkyTablePlace(vec3 dir) {
	float across = (atan(dir.x, dir.z) / (2.0 * PI) + 0.5) * float(SKY_TABLE_W);
	float height = asin(clamp(dir.y, -1.0, 1.0)) / (0.5 * PI);
	float up = 0.5 + 0.5 * sign(height) * sqrt(abs(height));
	return vec2(across, up * float(SKY_TABLE_H));
}
vec3 SkyTableDirection(vec2 place) {
	float compass = (place.x / float(SKY_TABLE_W) - 0.5) * 2.0 * PI;
	float u = place.y / float(SKY_TABLE_H) * 2.0 - 1.0;
	float height = sign(u) * u * u * 0.5 * PI;
	return vec3(cos(height) * sin(compass), sin(height), cos(height) * cos(compass));
}
vec4 SkyTable(vec3 dir) {
	vec2 st = SkyTablePlace(dir) - 0.5;
	ivec2 i = ivec2(floor(st));
	vec2 f = st - floor(st);
	int x0 = i.x < 0 ? SKY_TABLE_W - 1 : min(i.x, SKY_TABLE_W - 1);
	int x1 = x0 + 1 >= SKY_TABLE_W ? 0 : x0 + 1;
	int y0 = clamp(i.y, 0, SKY_TABLE_H - 1) + SKY_TABLE_Y, y1 = clamp(i.y + 1, 0, SKY_TABLE_H - 1) + SKY_TABLE_Y;
	vec4 a = texelFetch(colortex8, ivec2(x0, y0), 0), b = texelFetch(colortex8, ivec2(x1, y0), 0);
	vec4 c = texelFetch(colortex8, ivec2(x0, y1), 0), d = texelFetch(colortex8, ivec2(x1, y1), 0);
	return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

#endif
