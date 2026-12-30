#version 150

uniform vec4 ColorModulator;
uniform vec3 CamPos;
uniform mat3 ViewToHole;
uniform vec3 Disk;
uniform float Time;
uniform float Cube;
uniform float Pass;
uniform float Exposure;
uniform float StarGain;
uniform vec3 GalaxyPole;
uniform vec3 GalaxyCore;
uniform float Static;
uniform float Blue;
uniform sampler2D Sampler0;
uniform float DiskPicture;
uniform vec2 DiskU;

in vec3 viewPosition;
out vec4 fragColor;

const int MAX_STEPS = 420;
const float FAR = 90.0;
const float FLOW_CYCLE = 12.0;
const float SPIN = 0.2;
const float PEAK_KELVIN = 5400.0;
const float RING = 2.5980762;
const float SQUARE = 5.0;
const float PIXEL = 0.085;
const float FRAME_RATE = 10.0;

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

vec3 blackbodyShown(float kelvin) {
    float t = clamp(kelvin, 1000.0, 40000.0) / 100.0;
    float r = 1.0, g, b = 1.0;
    if (t > 66.0) r = clamp(1.29293618606 * pow(t - 60.0, -0.1332047592), 0.0, 1.0);
    if (t <= 66.0) g = clamp(0.39008157876 * log(t) - 0.63184144378, 0.0, 1.0);
    else g = clamp(1.12989086089 * pow(t - 60.0, -0.0755148492), 0.0, 1.0);
    if (t < 66.0) b = clamp(0.54320678911 * log(max(t - 10.0, 1.0)) - 1.19625408914, 0.0, 1.0);
    if (t <= 19.0) b = 0.0;
    return vec3(r, g, b);
}
vec3 blackbody(float kelvin) { return pow(blackbodyShown(kelvin), vec3(2.2)); }

vec3 starLayer(vec3 d, float cells, float chance, float bright, float footprint, float seed) {
    vec3 a = abs(d);
    vec3 n, u, v;
    if (a.x >= a.y && a.x >= a.z) { n = vec3(sign(d.x), 0.0, 0.0); u = vec3(0.0, 1.0, 0.0); v = vec3(0.0, 0.0, 1.0); }
    else if (a.y >= a.z) { n = vec3(0.0, sign(d.y), 0.0); u = vec3(1.0, 0.0, 0.0); v = vec3(0.0, 0.0, 1.0); }
    else { n = vec3(0.0, 0.0, sign(d.z)); u = vec3(1.0, 0.0, 0.0); v = vec3(0.0, 1.0, 0.0); }
    vec2 uv = vec2(dot(d, u), dot(d, v)) / dot(d, n);
    vec2 cell = floor((uv * 0.5 + 0.5) * cells);
    float face = dot(n, vec3(1.0, 2.0, 3.0)) + 3.0;
    float r0 = 0.00045;
    float sigma = max(r0, footprint * 0.75);
    vec3 sum = vec3(0.0);
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 c = cell + vec2(float(i), float(j));
            vec3 h = hash3(vec3(c, seed + face * 131.0));
            if (h.z < chance) {
                vec2 suv = ((c + h.xy) / cells) * 2.0 - 1.0;
                vec3 s = normalize(n + u * suv.x + v * suv.y);
                vec3 off = d - s;
                float apart = dot(off, off) / (sigma * sigma);
                if (apart < 40.0) {
                    vec3 k = hash3(vec3(c + vec2(517.0, 83.0), seed + face * 131.0 + 7.0));
                    float flux = bright * k.x * k.x * k.x;
                    float kelvin = mix(3300.0, 15000.0, k.y * k.y);
                    sum += blackbody(kelvin) * flux * (r0 * r0) / (sigma * sigma) * exp(-apart);
                }
            }
        }
    }
    return sum;
}
vec3 galaxy(vec3 d) {
    float lat = asin(clamp(dot(d, GalaxyPole), -1.0, 1.0));
    float band = exp(-lat * lat / (0.15 * 0.15));
    float fromCore = acos(clamp(dot(d, GalaxyCore), -1.0, 1.0));
    float core = exp(-fromCore * fromCore / (0.7 * 0.7)) * exp(-lat * lat / (0.09 * 0.09)) * 0.65;
    float clumps = 0.0, dust = 0.0;
    if (band > 1e-6) clumps = fbm(d * 4.5);
    float dustBand = exp(-lat * lat / (0.06 * 0.06));
    if (dustBand > 1e-6) dust = smoothstep(0.42, 0.72, fbm(d * 10.0 + vec3(3.1, 0.4, 7.7))) * dustBand;
    float glow = (band * (0.2 + 1.0 * clumps) + core * 2.2) * (1.0 - 0.8 * dust);
    vec3 tint = mix(vec3(0.70, 0.78, 1.0), vec3(1.0, 0.84, 0.62), clamp(core * 1.4 + 0.25, 0.0, 1.0));
    return tint * glow * 0.0045;
}
vec3 skyLight(vec3 d, float footprint) {
    return (starLayer(d, 60.0, 0.55, 3.2, footprint, 1.0) + starLayer(d, 190.0, 0.30, 0.55, footprint, 2.0)) * StarGain + galaxy(d);
}

vec3 shown(vec3 light) {
    float lum = dot(light, vec3(0.2126, 0.7152, 0.0722));
    vec3 c = light * ((1.0 - exp(-lum * Exposure)) / max(lum, 1e-6));
    float over = max(max(c.r, max(c.g, c.b)) - 1.0, 0.0);
    c = mix(c, vec3(1.0), clamp(over * 0.6, 0.0, 1.0));
    vec3 s = pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2));
    float grey = dot(s, vec3(0.299, 0.587, 0.114));
    return clamp(mix(vec3(grey), s, 1.3), 0.0, 1.0);
}

vec3 pull(vec3 x, float h2) {
    float ir = inversesqrt(dot(x, x));
    float ir2 = ir * ir;
    return (-1.5 * h2 * ir2 * ir2 * ir) * x;
}
vec3 weakBend(vec3 x, vec3 d) {
    float s = -dot(x, d);
    vec3 p = x + d * s;
    float b = max(length(p), 1e-6);
    float bend = (1.0 + s / sqrt(b * b + s * s)) / b;
    return normalize(d * cos(bend) - (p / b) * sin(bend));
}

float swirl(float u, float phi, float seed) {
    vec2 ring = vec2(cos(phi), sin(phi));
    float big = fbm(vec3(ring * 2.3, u * 3.4 + seed));
    float tufts = fbm(vec3(ring * 7.0, u * 15.0 + seed * 2.0));
    float arcs = vnoise(vec3(ring * 3.2, u * 64.0 + seed * 3.0));
    float d = 0.55 + 2.1 * (big - 0.5) + 1.1 * (tufts - 0.5) + 0.35 * (arcs - 0.5);
    return clamp(d, 0.03, 1.6);
}
float layerAt(float u, float phi, float seed, float green) {
    if (DiskPicture < 0.5) return swirl(u, phi, seed);
    vec2 both = textureLod(Sampler0, vec2(phi / 6.28318531, (u - DiskU.x) / (DiskU.y - DiskU.x)), 0.0).rg;
    vec2 ring = vec2(cos(phi), sin(phi));
    float arcs = vnoise(vec3(ring * 3.2, u * 64.0 + seed * 3.0));
    return clamp(mix(both.r, both.g, green) - 1.05 + 0.35 * (arcs - 0.5), 0.03, 1.6);
}
float diskFlux(float r) {
    float k = min(Disk.x / r, 1.0);
    return max(k * k * k * (1.0 - sqrt(k)), 0.0) / 0.0567;
}
vec4 diskAt(vec3 x, vec3 v) {
    vec2 p = x.xz;
    float time = Time;
    if (Cube > 0.5) {
        p = (floor(p / PIXEL) + 0.5) * PIXEL;
        time = floor(Time * FRAME_RATE) / FRAME_RATE;
    }
    float r = length(p);
    vec3 along = vec3(-p.y, 0.0, p.x) / max(r, 1e-6);
    float rin = Disk.x, rout = Disk.y;
    if (r < rin * 0.9 || r > rout) return vec4(0.0);
    float flux = diskFlux(r);
    float kelvin = PEAK_KELVIN * pow(max(flux, 1e-4), 0.25);
    float beta = sqrt(0.5 / max(r - 1.0, 0.6));
    float gamma = 1.0 / sqrt(1.0 - beta * beta);
    vec3 toEye = -normalize(v);
    float g = sqrt(max(1.0 - 1.0 / r, 0.0)) / (gamma * (1.0 - beta * dot(along, toEye)));
    float phi = atan(p.y, p.x);
    float u = log(r / rin);
    float omega = SPIN * pow(rin / r, 1.5);
    float ta = mod(time, FLOW_CYCLE), tb = mod(time + FLOW_CYCLE * 0.5, FLOW_CYCLE);
    float wa = pow(sin(3.14159265 * ta / FLOW_CYCLE), 2.0);
    float dens = mix(layerAt(u, phi - omega * tb, 17.0, 1.0), layerAt(u, phi - omega * ta, 0.0, 0.0), wa);
    if (Cube > 0.5) dens = floor(dens * 6.0 + 0.5) / 6.0;
    float edge = smoothstep(rin * 0.9, rin * 1.15, r) * (1.0 - smoothstep(rout * 0.5, rout, r));
    float slant = max(abs(normalize(v).y), 0.05);
    float alpha = 1.0 - exp(-1.4 * dens * edge / slant);
    vec3 light = blackbody(min(kelvin * g, 7800.0)) * pow(flux, 0.75) * pow(g, 3.0) * Disk.z * (0.2 + 0.9 * dens * dens);
    return vec4(light * alpha, alpha);
}
float erfApprox(float x) {
    float x2 = x * x;
    return sign(x) * sqrt(1.0 - exp(-x2 * (1.27324 + 0.147 * x2) / (1.0 + 0.147 * x2)));
}
float layerThrough(float y0, float y1, float length, float h) {
    float dy = y1 - y0;
    if (abs(dy) < 1e-4 * h) return length * exp(-(y0 * y0) / (h * h));
    return length * h * 0.886227 * (erfApprox(y1 / h) - erfApprox(y0 / h)) / dy;
}

const vec3 NEON_HEART = vec3(1.0, 0.92, 0.62), NEON_MIDDLE = vec3(1.0, 0.55, 0.10), NEON_EDGE = vec3(1.0, 0.32, 0.55);

vec3 rayLight;
vec3 rayGlow;
float rayHidden;
float rayLost;
float rayTaken;
float skipCrossings;
vec3 startOff(vec3 x, vec3 d) {
    float r = length(x);
    vec3 out1 = x / max(r, 1e-6);
    float along = dot(d, out1);
    float k = inversesqrt(max(1.0 - 1.0 / max(r, 1.000001), 1e-6));
    return out1 * along + (d - out1 * along) * mix(1.0, k, Static);
}
void glowAlong(vec3 a, vec3 b, vec3 va) {
    vec3 m = 0.5 * (a + b);
    float rm = length(m.xz);
    bool nearPlane = a.y * b.y <= 0.0 || min(abs(a.y), abs(b.y)) < 0.325 * rm;
    if (!nearPlane || rm <= Disk.x * 0.85 || rm >= Disk.y * 1.1) return;
    float step1 = length(b - a);
    float heart = 0.0;
    if (a.y * b.y <= 0.0 || min(abs(a.y), abs(b.y)) < 0.1 * rm) heart = layerThrough(a.y, b.y, step1, 0.02 * rm);
    float layer = layerThrough(a.y, b.y, step1, 0.065 * rm);
    float fade = smoothstep(Disk.x * 0.85, Disk.x * 1.1, rm) * (1.0 - smoothstep(Disk.y * 0.55, Disk.y * 1.1, rm));
    float side = 1.0 - min(abs(normalize(va).y), 1.0);
    float side2 = side * side;
    float grazing = side2 * side2 * side2 * side2;
    float bright = Disk.z * pow(diskFlux(rm), 0.75) * fade * grazing / rm;
    rayGlow += (1.0 - rayHidden) * bright * (NEON_HEART * heart * 0.9 + NEON_MIDDLE * layer * 0.3);
}
vec3 trace(vec3 x, vec3 d, float part) {
    rayLight = vec3(0.0);
    rayGlow = vec3(0.0);
    rayHidden = 0.0;
    rayLost = 0.0;
    rayTaken = 0.0;
    float crossings = 0.0;
    if (length(x) > FAR) {
        float along = dot(x, d);
        vec3 closest = x - d * along;
        float c2 = dot(closest, closest);
        if (along > 0.0 || c2 > FAR * FAR) return weakBend(x, d);
        x = closest - d * sqrt(FAR * FAR - c2);
    }
    vec3 v = startOff(x, d);
    vec3 l0 = cross(x, v);
    float h2 = dot(l0, l0);
    float r0 = length(x);
    bool fallsIn = 0.5 * dot(v, v) - 0.5 * h2 / (r0 * r0 * r0) > h2 * (2.0 / 27.0) * 1.001;
    bool lit = Pass > 0.5;
    bool nearOnly = part > 0.5 && part < 1.5, farOnly = part > 1.5;
    bool away = false;
    for (int i = 0; i < MAX_STEPS; i++) {
        if (dot(x, x) < 1.0) { rayLost = 1.0; return d; }
        float r = length(x);
        if (r > FAR && dot(x, v) > 0.0) return normalize(v);
        if (fallsIn && r < Disk.x * 0.85 && dot(x, v) < 0.0) { rayLost = 1.0; return d; }
        if (dot(x, v) > 0.0) away = true;
        if (nearOnly && away) return normalize(v);
        if (rayHidden >= 0.995) return normalize(v);
        bool counted = part < 0.5 || away == farOnly;
        float dt = r * mix(0.02, 0.085, clamp((r - 1.35) / 3.0, 0.0, 1.0));
        if (Static > 0.0) dt /= max(length(v), 1.0);
        float share = mix(0.085, 0.12, clamp((r - 4.35) / 3.0, 0.0, 1.0));
        dt *= mix(share, 0.2, clamp((r - Disk.y * 1.2) / 16.0, 0.0, 1.0)) / 0.085;
        vec3 k1x = v, k1v = pull(x, h2);
        vec3 k2x = v + 0.5 * dt * k1v, k2v = pull(x + 0.5 * dt * k1x, h2);
        vec3 k3x = v + 0.5 * dt * k2v, k3v = pull(x + 0.5 * dt * k2x, h2);
        vec3 k4x = v + dt * k3v, k4v = pull(x + dt * k3x, h2);
        vec3 nx = x + dt / 6.0 * (k1x + 2.0 * k2x + 2.0 * k3x + k4x);
        vec3 nv = v + dt / 6.0 * (k1v + 2.0 * k2v + 2.0 * k3v + k4v);
        bool straddles = part > 0.5 && !away && dot(nx, nv) > 0.0;
        float nearest = 1.0;
        if (straddles) {
            vec3 chord = nx - x;
            nearest = clamp(-dot(x, chord) / max(dot(chord, chord), 1e-12), 0.0, 1.0);
        }
        if (lit && rayHidden < 0.995) {
            if (part < 0.5 || (counted && !straddles)) glowAlong(x, nx, v);
            else if (straddles && nearOnly) glowAlong(x, mix(x, nx, nearest), v);
            else if (straddles) glowAlong(mix(x, nx, nearest), nx, mix(v, nv, nearest));
        }
        if (x.y * nx.y <= 0.0) {
            float t = x.y / (x.y - nx.y + 1e-12);
            crossings += 1.0;
            bool take = part < 0.5;
            if (nearOnly) take = !away && (!straddles || t <= nearest);
            if (farOnly) take = crossings > skipCrossings;
            if (take && nearOnly) rayTaken += 1.0;
            if (take && lit && rayHidden < 0.995) {
                vec4 disk = diskAt(mix(x, nx, t), mix(v, nv, t));
                rayLight += (1.0 - rayHidden) * disk.rgb;
                rayHidden += (1.0 - rayHidden) * disk.a;
            }
        }
        x = nx;
        v = nv;
    }
    rayLost = 1.0;
    return d;
}

vec3 ringGlow(vec3 x, vec3 d) {
    float b = length(cross(x, d));
    if (dot(x, d) > 0.0) b = length(x);
    float out1 = b - RING;
    vec3 glow = NEON_HEART * 3.0 * exp(-max(out1, 0.0) / 0.05) + NEON_MIDDLE * 1.7 * exp(-max(out1, 0.0) / 0.22)
              + NEON_EDGE * 0.45 * exp(-max(out1, 0.0) / 0.4);
    return glow * step(0.0, out1) + NEON_HEART * 1.8 * exp(-max(-out1, 0.0) / 0.025) * step(out1, 0.0);
}

vec3 squared(vec3 d) {
    vec3 middle = normalize(mix(-CamPos, CamPos, step(0.5, Static)));
    vec3 up = vec3(0.0, 1.0, 0.0) - middle * middle.y;
    if (dot(up, up) < 1e-6) up = vec3(1.0, 0.0, 0.0) - middle * middle.x;
    up = normalize(up);
    vec3 right = normalize(cross(middle, up));
    float c = clamp(dot(d, middle), -1.0, 1.0);
    float off = acos(c);
    vec2 across = vec2(dot(d, right), dot(d, up));
    float l = length(across);
    if (l < 1e-7) return d;
    vec2 dir2 = across / l;
    float k = pow(pow(abs(dir2.x), SQUARE) + pow(abs(dir2.y), SQUARE), 1.0 / SQUARE);
    float reach = asin(clamp(Disk.y * 1.25 / length(CamPos), 0.0, 1.0));
    float squareness = 1.0 - smoothstep(reach, reach * 1.6, off);
    float off2 = off * mix(1.0, k, squareness);
    return normalize(middle * cos(off2) + (right * dir2.x + up * dir2.y) * sin(off2));
}

bool meetsNearSide(vec3 x, vec3 d) {
    if (x.y * d.y >= 0.0) return false;
    float toPlane = -x.y / d.y;
    float toNearest = max(-dot(x, d), 0.0);
    return toPlane < toNearest * 1.5 + 2.0;
}

void main() {
    vec3 d = normalize(ViewToHole * normalize(viewPosition));
    vec3 nearLight = vec3(0.0), nearGlow = vec3(0.0);
    float nearHidden = 0.0;
    float part = 0.0;
    skipCrossings = 0.0;
    if (Cube > 0.5) {
        if (Pass > 0.5 && meetsNearSide(CamPos, d)) {
            trace(CamPos, d, 1.0);
            nearLight = rayLight;
            nearGlow = rayGlow;
            nearHidden = rayHidden;
            skipCrossings = rayTaken;
            part = 2.0;
        }
        d = squared(d);
    }
    vec3 dir = trace(CamPos, d, part);
    vec3 fw = fwidth(dir);
    float footprint = max(max(fw.x, fw.y), fw.z);
    float hidden = nearHidden + (1.0 - nearHidden) * rayHidden;
    vec3 diskLight = nearLight + (1.0 - nearHidden) * rayLight;
    vec3 glow = nearGlow + (1.0 - nearHidden) * rayGlow;
    vec3 neon = ringGlow(CamPos, d) * (1.0 - hidden) + glow / (1.0 + 0.4 * glow);
    vec3 sky = vec3(0.0);
    if ((Pass < 0.5 || Pass > 1.5) && rayLost < 0.5) sky = skyLight(dir, footprint);
    vec3 light;
    float alpha;
    if (Pass < 0.5) {
        light = sky;
        alpha = 1.0;
    } else if (Pass < 1.5) {
        light = diskLight + neon;
        alpha = max(hidden, rayLost);
    } else {
        light = diskLight + neon + (1.0 - hidden) * sky;
        alpha = 1.0;
    }
    vec3 seen = shown(light);
    if (Blue > 0.0) seen = mix(seen, vec3(seen.g * 0.85 + seen.r * 0.1, seen.b * 0.8 + seen.g * 0.3, max(seen.b, seen.g) * 1.1 + seen.r * 0.35) * (1.0 + 0.7 * Blue), Blue);
    fragColor = vec4(seen, alpha) * ColorModulator;
}
