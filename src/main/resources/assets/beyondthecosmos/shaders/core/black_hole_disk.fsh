#version 150

uniform vec2 BakeSize;
uniform vec2 DiskU;

out vec4 fragColor;

uvec3 pcg3d(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return v;
}
vec3 hash3(vec3 p) { return vec3(pcg3d(uvec3(ivec3(floor(p)) + ivec3(1048576)))) * (1.0 / 4294967295.0); }
float hash1(vec3 p) { return hash3(p).x; }

float vnoise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float a = hash1(i), b = hash1(i + vec3(1.0, 0.0, 0.0)), c = hash1(i + vec3(0.0, 1.0, 0.0)), d = hash1(i + vec3(1.0, 1.0, 0.0));
    float e = hash1(i + vec3(0.0, 0.0, 1.0)), f1 = hash1(i + vec3(1.0, 0.0, 1.0)), g = hash1(i + vec3(0.0, 1.0, 1.0)), h = hash1(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(a, b, u.x), mix(c, d, u.x), u.y), mix(mix(e, f1, u.x), mix(g, h, u.x), u.y), u.z);
}
float fbm(vec3 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { s += a * vnoise(p); p = p * 2.03 + vec3(1.7, 9.2, 4.1); a *= 0.5; }
    return s;
}

float clumpsAndTufts(float u, float phi, float seed) {
    vec2 ring = vec2(cos(phi), sin(phi));
    float big = fbm(vec3(ring * 2.3, u * 3.4 + seed));
    float tufts = fbm(vec3(ring * 7.0, u * 15.0 + seed * 2.0));
    return 2.1 * big + 1.1 * tufts;
}

void main() {
    vec2 at = gl_FragCoord.xy / BakeSize;
    float phi = at.x * 6.28318531;
    float u = mix(DiskU.x, DiskU.y, at.y);
    fragColor = vec4(clumpsAndTufts(u, phi, 0.0), clumpsAndTufts(u, phi, 17.0), 0.0, 1.0);
}
