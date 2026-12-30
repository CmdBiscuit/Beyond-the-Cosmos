#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;

uniform vec4 ColorModulator;
uniform vec3 FaceEast;
uniform vec3 FaceUp;
uniform vec3 FaceNorth;
uniform vec2 Flow;
uniform float Lightning;
uniform float Planet;
uniform vec3 SunOwn;
uniform vec3 Rings;

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

const float SPOT_LON = 78.0, SPOT_LAT = -22.0, SPOT_WIDE = 11.5, SPOT_HIGH = 7.2;
const float SIDE = 50.0, ROUND = 0.3;
const float SWEEP = 5.0, SPOT_SWEEP = 50.0;
const float EDDY_SWEEP = 2.5, EDDY_SIZE = 4.4;

float jet(float lat, float at, float width) {
    float x = (lat - at) / width;
    return exp(-x * x);
}
float saturnWinds(float lat) {
    return 1.0 * jet(lat, 0.0, 13.0)
            + 0.32 * jet(lat, 31.0, 2.6) - 0.1 * jet(lat, 37.5, 2.4) + 0.28 * jet(lat, 44.4, 2.4) - 0.08 * jet(lat, 50.0, 2.2)
            + 0.24 * jet(lat, 55.0, 2.2) + 0.2 * jet(lat, 65.6, 2.0) + 3.0 * jet(lat, 85.5, 3.0)
            + 0.3 * jet(lat, -30.6, 2.6) - 0.1 * jet(lat, -34.5, 2.2) + 0.26 * jet(lat, -38.2, 2.4) + 0.24 * jet(lat, -45.4, 2.4)
            - 0.08 * jet(lat, -49.5, 2.2) + 0.22 * jet(lat, -53.2, 2.2) + 0.2 * jet(lat, -64.4, 2.0) - 3.0 * jet(lat, -85.5, 3.4);
}
float winds(float lat) {
    if (Planet > 0.5) return saturnWinds(lat);
    return 0.7 * jet(lat, 0.0, 8.0)
            - 0.25 * jet(lat, 19.5, 2.4) + 1.0 * jet(lat, 26.0, 2.2) - 0.25 * jet(lat, 31.0, 2.4) + 0.2 * jet(lat, 43.4, 2.4) - 0.1 * jet(lat, 47.2, 2.4)
            + 0.08 * jet(lat, 57.6, 2.4) - 0.05 * jet(lat, 62.0, 2.4)
            - 0.4 * jet(lat, -20.0, 2.4) + 0.4 * jet(lat, -28.0, 2.2) - 0.2 * jet(lat, -33.0, 2.2) + 0.25 * jet(lat, -39.0, 2.2) - 0.1 * jet(lat, -44.0, 2.4)
            + 0.08 * jet(lat, -56.6, 2.4) - 0.05 * jet(lat, -62.4, 2.4);
}

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y);
    float b = mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y);
    return mix(a, b, f.z);
}
float swirls(float lon, float lat) {
    float l = radians(lon), radius = 360.0 / (6.2831853 * EDDY_SIZE);
    vec3 p = vec3(cos(l) * radius, lat / EDDY_SIZE, sin(l) * radius);
    return noise(p) + 0.5 * noise(p * 2.07 + 5.3);
}
vec2 eddies(float lon, float lat) {
    float h = 0.3, here = swirls(lon, lat);
    float toEast = (swirls(lon + h, lat) - here) / h, toNorth = (swirls(lon, lat + h) - here) / h;
    float belts = max(jet(lat, 13.0, 6.5), jet(lat, -13.5, 6.5));
    float strength = (0.35 + 0.65 * belts) * (1.0 - smoothstep(50.0, 68.0, abs(lat))) * EDDY_SWEEP * EDDY_SIZE;
    if (Planet > 0.5) strength = 0.32 * (1.0 - smoothstep(50.0, 68.0, abs(lat))) * EDDY_SWEEP * EDDY_SIZE;
    return vec2(-toNorth * strength, toEast * strength);
}

float around(float x, float z) {
    if (x >= abs(z)) return mod(-45.0 * z, 360.0);
    if (-z >= abs(x)) return 90.0 - 45.0 * x;
    if (-x >= abs(z)) return 180.0 + 45.0 * z;
    return 270.0 + 45.0 * x;
}
vec2 bandOf(vec3 c) {
    float m = max(abs(c.x), abs(c.z));
    if (abs(c.y) >= m) {
        vec2 p = c.xz / abs(c.y);
        m = max(abs(p.x), abs(p.y));
        if (m < 0.000001) return vec2(0.0, sign(c.y) * 90.0);
        float s = smoothstep(ROUND, 1.0, m);
        float ring = pow(length(p), 1.0 - s) * pow(m, s);
        return vec2(around(p.x / m, p.y / m), sign(c.y) * (90.0 - (90.0 - SIDE) * ring));
    }
    return vec2(around(c.x / m, c.z / m), SIDE * c.y / m);
}
vec2 squareAt(float lon) {
    float l = mod(lon + 45.0, 360.0), t = (mod(l, 90.0) - 45.0) / 45.0;
    if (l < 90.0) return vec2(1.0, -t);
    if (l < 180.0) return vec2(-t, -1.0);
    if (l < 270.0) return vec2(-1.0, t);
    return vec2(t, 1.0);
}
vec3 cubeOf(vec2 at) {
    vec2 edge = squareAt(at.x);
    float lat = clamp(at.y, -90.0, 90.0);
    if (abs(lat) <= SIDE) return vec3(edge.x, lat / SIDE, edge.y);
    float ring = (90.0 - abs(lat)) / (90.0 - SIDE), far = length(edge), low = 0.0, high = 1.0;
    for (int i = 0; i < 15; i++) {
        float m = 0.5 * (low + high);
        if (m * pow(far, 1.0 - smoothstep(ROUND, 1.0, m)) < ring) low = m;
        else high = m;
    }
    float inward = 0.5 * (low + high);
    return vec3(edge.x * inward, sign(lat), edge.y * inward);
}

vec4 texelOf(sampler2D face, vec2 across) {
    return textureLod(face, clamp(vec2(across.x + 1.0, 1.0 - across.y) * 0.5, 0.0, 1.0), 0.0);
}
vec4 painted(vec3 d) {
    vec3 a = abs(d);
    if (a.y >= a.x && a.y >= a.z) {
        if (d.y >= 0.0) return texelOf(Sampler0, vec2(d.x, d.z) / a.y);
        return texelOf(Sampler2, vec2(-d.x, d.z) / a.y);
    }
    if (a.x >= a.z) {
        if (d.x >= 0.0) return texelOf(Sampler1, vec2(-d.y, d.z) / a.x);
        return texelOf(Sampler3, vec2(d.y, d.z) / a.x);
    }
    if (d.z >= 0.0) return texelOf(Sampler4, vec2(d.x, -d.y) / a.z);
    return texelOf(Sampler5, vec2(d.x, d.y) / a.z);
}

vec2 carried(float lon, float lat, vec2 from, float wind, vec2 eddy, float swirl, float turn) {
    float angle = radians(swirl * turn), ca = cos(angle), sa = sin(angle);
    vec2 was = vec2(ca * from.x + sa * from.y, -sa * from.x + ca * from.y);
    return vec2(lon + (was.x - from.x) * SPOT_WIDE - (wind + eddy.x) * turn, lat + (was.y - from.y) * SPOT_HIGH - eddy.y * turn);
}

float giantLightning(vec3 d, float size, float seconds) {
    const float CELLS = 26.0;
    vec3 cell = floor(d * CELLS);
    float slot = seconds * 0.8 + hash(cell + 3.7) * 7.0, n = floor(slot), since = fract(slot) / 0.8;
    float chance = hash(cell * 1.31 + vec3(n * 0.37, n * 0.11, n * 0.73));
    if (chance > 0.012) return 0.0;
    vec3 at = normalize((cell + 0.2 + 0.6 * vec3(hash(cell + 11.1), hash(cell + 23.3), hash(cell + 41.7))) / CELLS);
    float strokes = 1.0 + floor(chance * 330.0), glow = 0.0, begins = 0.0;
    for (int i = 0; i < 4; i++) {
        float after = since - begins;
        if (float(i) < strokes && after > 0.0) glow += (1.0 - 0.18 * float(i)) * min(after / 0.008, 1.0) * exp(-after / 0.05);
        begins += 0.05 + 0.09 * hash(cell + float(i) * 5.3 + n * 0.19);
    }
    float away = length(d - at) / size;
    return glow * exp(-away * away);
}

void main() {
    float texels = float(textureSize(Sampler0, 0).x);
    vec2 cell = (min(floor(texCoord0 * texels), texels - 1.0) + 0.5) / texels;
    vec3 skin = FaceUp + (2.0 * cell.x - 1.0) * FaceEast + (1.0 - 2.0 * cell.y) * FaceNorth, d = normalize(skin);
    vec2 among = bandOf(skin);
    float lon = among.x, lat = among.y;
    vec2 from = vec2((mod(lon - SPOT_LON + 180.0, 360.0) - 180.0) / SPOT_WIDE, (lat - SPOT_LAT) / SPOT_HIGH);
    float ring = length(from);
    float inSpot = 1.0 - smoothstep(1.0, 1.6, ring);
    if (Planet > 0.5) inSpot = 0.0;
    float wind = winds(lat) * (1.0 - inSpot) * SWEEP * Flow.y;
    float swirl = smoothstep(0.1, 0.5, ring) * (1.0 - smoothstep(1.0, 1.5, ring)) * SPOT_SWEEP * Flow.y;
    if (Planet > 0.5) swirl = 0.0;
    vec2 eddy = eddies(lon, lat) * (1.0 - inSpot) * Flow.y;
    float place = mix(0.5 + 0.5 * sin(lat * 0.11 + 0.8), 0.3 + 0.5 * ring, inSpot);
    float first = fract(Flow.x + place), second = fract(first + 0.5);
    vec4 a = painted(cubeOf(carried(lon, lat, from, wind, eddy, swirl, first - 0.5)));
    vec4 b = painted(cubeOf(carried(lon, lat, from, wind, eddy, swirl, second - 0.5)));
    fragColor = mix(a, b, abs(2.0 * first - 1.0)) * vertexColor * ColorModulator;
    if (Rings.z > 0.5 && skin.y * SunOwn.y < 0.0 && abs(SunOwn.y) > 1.0e-4) {
        vec3 through = skin - SunOwn * (skin.y / SunOwn.y);
        float u = (max(abs(through.x), abs(through.z)) - Rings.x) / Rings.y;
        if (u > 0.0 && u < 1.0) {
            float hides = min(textureLod(Sampler6, vec2(u, 0.5), 0.0).a, 0.985);
            fragColor.rgb *= pow(1.0 - hides, 1.0 / (2.2 * max(abs(SunOwn.y), 0.02)));
        }
    }
    float night = 1.0 - smoothstep(0.03, 0.15, max(vertexColor.r, max(vertexColor.g, vertexColor.b)));
    fragColor.rgb += vec3(0.72, 0.82, 1.0) * giantLightning(d, max(0.0035, 1.5 / texels), Flow.x * 10.0) * night * Lightning * fragColor.a;
}
