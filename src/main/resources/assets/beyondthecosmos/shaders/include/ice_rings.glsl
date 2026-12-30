
uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform vec3 RingCenter;
uniform vec3 RingNormal;
uniform vec3 SunDir;
uniform mat3 BodyFrame;
uniform float Radius;
uniform float Strength;
uniform vec2 Strip;
uniform vec3 Tint;
uniform float Blocks;
uniform vec4 Near;
uniform vec4 Local;
uniform vec4 Cell;
uniform vec3 Along;
uniform vec3 Outward;
uniform float PixelAngle;
uniform float Census;
uniform sampler2D Sampler1;
uniform vec4 HalfView;

in vec3 viewPosition;
out vec4 fragColor;

const float BIG_CELL = 96.0;
const float BOULDERS_REACH = 1100.0;
const float STONES_REACH = 90.0;
const float MOONLET_CELL = 384.0;
const float MOON_RISE = 14.0;
const float TUMBLE_LOOP = 4096.0;
const float HAZE = 0.05;
const float FAR_PIXELS = 4.0;

float planetHit(vec3 o, vec3 d) {
    if (Round > 0.5) {
        float b = dot(o, d), c = dot(o, o) - Radius * Radius, h = b * b - c;
        if (h < 0.0) return -1.0;
        return -b - sqrt(h);
    }
    vec3 ob = BodyFrame * o, db = BodyFrame * d;
    vec3 inv = 1.0 / db;
    vec3 t0 = (-Radius - ob) * inv, t1 = (Radius - ob) * inv;
    vec3 tmin = min(t0, t1), tmax = max(t0, t1);
    float near = max(max(tmin.x, tmin.y), tmin.z), far = min(min(tmax.x, tmax.y), tmax.z);
    if (near > far) return -1.0;
    return near;
}

vec4 ringAt(float u, float span) {
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 5; i++) {
        float at = u + (float(i) - 2.0) * 0.2 * span;
        vec4 texel = textureLod(Sampler0, vec2(clamp(at, 0.0, 1.0), 0.5), 0.0);
        float inside = step(0.0, at) * step(at, 1.0);
        sum += vec4(texel.rgb * texel.a, texel.a) * inside;
    }
    sum *= 0.2;
    if (sum.a < 0.0005) return vec4(0.0);
    return vec4(sum.rgb / sum.a, sum.a);
}
vec3 toned(vec4 ring) {
    if (Round < 0.5) return ring.rgb;
    vec3 dusky = vec3(dot(ring.rgb, vec3(0.3333))) * vec3(1.07, 0.98, 0.88);
    return mix(dusky, ring.rgb, smoothstep(0.35, 0.75, ring.a));
}
float depthOf(float hides) { return -log(1.0 - min(hides, 0.985)); }

float layerLight(float tau, float mu, float mu0, float same) {
    float back = mu0 / (mu0 + mu) * (1.0 - exp(-tau * (1.0 / mu0 + 1.0 / mu)));
    float gap = mu - mu0;
    float through = tau / mu * exp(-tau / mu);
    if (abs(gap) > 0.001) through = mu0 / gap * (exp(-tau / mu) - exp(-tau / mu0));
    return mix(through, back, same);
}
float icePhase(float cosine) {
    float angle = acos(clamp(cosine, -1.0, 1.0));
    return 0.92 * (sin(angle) + (3.14159265 - angle) * cosine) / 3.14159265 + 0.08;
}

float hash3(vec3 p) {
    uvec3 q = uvec3(ivec3(floor(p * 16.0)));
    q = q * 1664525u + 1013904223u;
    q.x += q.y * q.z;
    q.y += q.z * q.x;
    q.z += q.x * q.y;
    q ^= q >> 16u;
    q.x += q.y * q.z;
    q.y += q.z * q.x;
    q.z += q.x * q.y;
    return float(q.x >> 8u) * (1.0 / 16777216.0);
}
vec3 hash33(vec3 p) { return vec3(hash3(p), hash3(p + 19.19), hash3(p + 47.47)); }

float noise3(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(mix(hash3(i), hash3(i + vec3(1.0, 0.0, 0.0)), f.x), mix(hash3(i + vec3(0.0, 1.0, 0.0)), hash3(i + vec3(1.0, 1.0, 0.0)), f.x), f.y);
    float b = mix(mix(hash3(i + vec3(0.0, 0.0, 1.0)), hash3(i + vec3(1.0, 0.0, 1.0)), f.x), mix(hash3(i + vec3(0.0, 1.0, 1.0)), hash3(i + vec3(1.0, 1.0, 1.0)), f.x), f.y);
    return mix(a, b, f.z);
}
float lumpsAt(vec3 q, vec3 phase) {
    return 0.31 * (sin(dot(q, vec3(2.7, 1.4, -2.1)) + phase.x) * sin(dot(q, vec3(-1.0, 2.9, 1.8)) + phase.y)
                 + 0.6 * sin(dot(q, vec3(1.9, -2.2, 3.0)) + phase.z));
}

float outAt(vec2 place) {
    if (Round > 0.5) return length(place);
    return max(abs(place.x), abs(place.y));
}

vec4 ringHere(vec2 g) {
    vec2 place = Near.xy + (g - Local.xy) / Blocks;
    float u = (outAt(place) - Strip.x) / Strip.y;
    vec4 ring = vec4(0.0);
    if (u > 0.0 && u < 1.0) ring = textureLod(Sampler0, vec2(u, 0.5), 0.0);
    return ring;
}

vec4 moonletOf(vec2 big) {
    vec2 id = mod(big, 1024.0 * Cell.x / MOONLET_CELL);
    vec3 h = hash33(vec3(id, 3.7));
    if (h.x > 0.17) return vec4(0.0);
    vec2 at = (big + 0.5 + (h.yz - 0.5) * 0.3) * MOONLET_CELL;
    if (ringHere(at).a < 0.3) return vec4(0.0);
    return vec4(at, 0.5 * Cell.y + (hash3(vec3(id, 5.3)) - 0.5) * 4.0, 22.0 + 26.0 * hash3(vec3(id, 9.1)));
}

float crowdAt(vec2 g, float a, vec4 moon) {
    if (a < 0.015) return 0.0;
    float k = 6.2831853 / (1024.0 * Cell.x);
    float warp = 1.4 * sin(k * dot(g, vec2(37.0, 11.0)));
    vec2 wave = vec2(51.0, 127.0);
    if (Round < 0.5) {
        vec2 place = Near.xy + (g - Local.xy) / Blocks;
        wave = vec2(0.0, 137.0);
        if (abs(place.x) > abs(place.y)) wave = vec2(137.0, 0.0);
    }
    float wake = 0.5 + 0.5 * sin(k * dot(g, wave) + 1.6 * warp);
    float clump = 0.5 + 0.5 * sin(k * dot(g, vec2(233.0, -71.0)) + 2.1 * warp);
    float gather = mix(0.85, 0.15 + 1.5 * smoothstep(0.3, 0.9, wake), smoothstep(0.3, 0.85, a));
    float crowd = a * gather * (0.55 + 0.9 * clump);
    if (moon.w > 0.0) crowd *= smoothstep(1.5 * moon.w, 3.0 * moon.w, length(g - moon.xy));
    return crowd;
}

vec4 boulderOf(vec3 cell, float crowd, vec3 eye, float reachHere) {
    vec3 id = mod(cell, 1024.0);
    float h = hash3(id + 7.3);
    if (h > min(0.15 + 0.85 * crowd, 0.95)) return vec4(0.0);
    vec4 more = fract(h * vec4(97.13, 211.71, 389.29, 563.37));
    float r = min(2.4 * inversesqrt(max(1.0 - 0.95 * more.x, 0.05)), 7.0) * (0.85 + 0.2 * min(crowd, 1.3));
    vec3 centre = (cell + 0.5) * Cell.x + (more.yzw - 0.5) * max(Cell.x - 2.6 * r, 0.0);
    float cut = reachHere - 100.0 + 60.0 * fract(h * 733.91);
    return vec4(centre, r * (1.0 - smoothstep(cut, cut + 40.0, length(centre - eye))));
}

vec4 bigOf(vec2 cell, float crowd, float a) {
    vec2 id = mod(cell, 1024.0 * Cell.x / BIG_CELL);
    float h = hash3(vec3(id, 1.9));
    if (h > 0.6 * smoothstep(0.15, 0.7, a) * (0.45 + 0.6 * min(crowd / max(a, 0.01), 1.6))) return vec4(0.0);
    vec4 more = fract(h * vec4(97.13, 211.71, 389.29, 563.37));
    float r = 6.0 + 8.0 * more.x * more.x;
    vec3 jitter = more.yzw - 0.5;
    return vec4((cell + 0.5) * BIG_CELL + jitter.xy * (BIG_CELL - 2.6 * r), 0.5 * Cell.y + jitter.z * max(Cell.y - 2.6 * r, 0.0), r);
}

vec4 stoneOf(vec3 cell, float j, float crowd, vec3 eye) {
    float seed = 5.7;
    if (j > 0.5) seed = 6.07;
    float h = hash3(mod(cell, 1024.0) + seed);
    if (h > min(0.15 + 0.7 * crowd, 0.9)) return vec4(0.0);
    vec4 more = fract(h * vec4(97.13, 211.71, 389.29, 563.37));
    float r = min(0.3 * inversesqrt(max(1.0 - 0.99 * more.x, 0.01)), 2.4);
    vec3 centre = (cell + 0.5) * Cell.x + (more.yzw - 0.5) * (Cell.x - 2.6 * r);
    float cut = STONES_REACH - 60.0 + 20.0 * fract(h * 733.91);
    return vec4(centre, r * (1.0 - smoothstep(cut, cut + 40.0, length(centre - eye))));
}

mat3 tumble(vec3 s) {
    vec3 k = normalize(hash33(s + 1.3) - 0.5 + 0.0001);
    float turns = floor(6.0 + 40.0 * hash3(s + 5.3));
    float angle = 6.2831853 * (hash3(s + 6.7) + turns * Cell.w / TUMBLE_LOOP);
    float c = cos(angle), sn = sin(angle), ic = 1.0 - c;
    return mat3(c + k.x * k.x * ic, k.y * k.x * ic + k.z * sn, k.z * k.x * ic - k.y * sn,
                k.x * k.y * ic - k.z * sn, c + k.y * k.y * ic, k.z * k.y * ic + k.x * sn,
                k.x * k.z * ic + k.y * sn, k.y * k.z * ic - k.x * sn, c + k.z * k.z * ic);
}

float sdEllipsoid(vec3 p, vec3 r) {
    float k0 = length(p / r), k1 = length(p / (r * r));
    return k0 * (k0 - 1.0) / max(k1, 0.00001);
}
float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}
vec3 axesOf(vec3 s) {
    float kind = hash3(s + 0.7);
    vec3 axes = vec3(1.0, 0.62 + 0.3 * hash3(s + 2.9), 0.5 + 0.35 * hash3(s + 6.1));
    if (kind >= 0.8) axes = vec3(0.86, 0.74, 0.66);
    else if (kind >= 0.58) axes = vec3(1.0, 0.42 + 0.12 * hash3(s + 2.9), 0.36 + 0.1 * hash3(s + 6.1));
    return axes;
}
float rockShape(vec3 q, float kind, vec3 axes, vec4 b0, vec4 b1, vec4 b2, vec4 b3, vec4 b4, vec3 lumps, float grow, float detail) {
    float d = sdEllipsoid(q, axes);
    if (kind >= 0.8) {
        float pile = length(q - b0.xyz) - b0.w;
        pile = smin(pile, length(q - b1.xyz) - b1.w, 0.14);
        pile = smin(pile, length(q - b2.xyz) - b2.w, 0.14);
        pile = smin(pile, length(q - b3.xyz) - b3.w, 0.14);
        pile = smin(pile, length(q - b4.xyz) - b4.w, 0.14);
        d = mix(d, pile, grow);
    }
    d += 0.26 * grow * lumpsAt(q, lumps);
    if (detail > 0.0) d += 0.07 * detail * lumpsAt(q * 2.7 + 1.3, lumps.yzx);
    return d;
}
vec4 rubbleBall(vec3 s, float f) {
    float a = 1.0, b = 3.0;
    if (f > 0.5) { a = 4.7; b = 12.1; }
    if (f > 1.5) { a = 8.4; b = 21.2; }
    if (f > 2.5) { a = 12.1; b = 30.3; }
    if (f > 3.5) { a = 15.8; b = 39.4; }
    return vec4((hash33(s + a) - 0.5) * vec3(0.8, 0.6, 0.5) * step(0.5, f), 0.3 + 0.15 * hash3(s + b) + 0.15 * (1.0 - step(0.5, f)));
}

vec2 boxSpan(vec3 o, vec3 invd, vec3 lo, vec3 hi) {
    vec3 a = (lo - o) * invd, b = (hi - o) * invd;
    vec3 mn = min(a, b), mx = max(a, b);
    return vec2(max(max(mn.x, mn.y), mn.z), min(min(mx.x, mx.y), mx.z));
}
vec3 largest(vec3 v) {
    vec3 w = vec3(1.0, 0.0, 0.0);
    if (v.y > v.x && v.y >= v.z) w = vec3(0.0, 1.0, 0.0);
    else if (v.z > v.x && v.z > v.y) w = vec3(0.0, 0.0, 1.0);
    return w;
}
vec3 smallest(vec3 v) { return largest(-v); }
vec3 inFace(vec3 o, vec3 invd, vec3 way, vec3 lo, vec3 hi) { return -way * largest(min((lo - o) * invd, (hi - o) * invd)); }
vec3 outFace(vec3 o, vec3 invd, vec3 way, vec3 lo, vec3 hi) { return way * smallest(max((lo - o) * invd, (hi - o) * invd)); }

void cellBox(vec4 id, out vec3 lo, out float size) {
    size = Cell.x;
    lo = id.xyz * Cell.x;
    if (mod(id.w, 4.0) > 2.5) {
        size = BIG_CELL;
        lo = vec3(id.xy * BIG_CELL, 0.0);
    }
}
void clusterMain(vec3 cellLo, float size, vec4 rock, vec3 s, out vec3 lo, out vec3 hi) {
    vec3 extent = clamp(floor(2.0 * rock.w * (0.6 + 0.8 * fract(hash3(s + 1.7) * vec3(97.13, 211.71, 389.29))) + 0.5), vec3(1.0), vec3(size - 4.0));
    lo = clamp(floor(rock.xyz - 0.5 * extent + 0.5), cellLo + 2.0, cellLo + size - 2.0 - extent);
    hi = lo + extent;
}
float clusterHit(vec3 o, vec3 invd, vec3 way, vec3 cellLo, float size, vec4 rock, vec3 s, float from, out vec3 n, out float which) {
    float r = rock.w;
    vec3 cellHi = cellLo + size, mainLo, mainHi;
    clusterMain(cellLo, size, rock, s, mainLo, mainHi);
    vec3 mainSize = mainHi - mainLo;
    float best = 1.0e9, found = 0.0;
    vec2 span = boxSpan(o, invd, mainLo, mainHi);
    if (span.x < span.y && span.x >= from) {
        float tin = span.x;
        vec3 nin = inFace(o, invd, way, mainLo, mainHi);
        float hc = hash3(s + 8.3);
        if (hc < 0.5 && min(mainSize.x, min(mainSize.y, mainSize.z)) >= 2.0) {
            vec3 chipSize = max(floor(mainSize * (0.25 + 0.3 * fract(hc * vec3(97.13, 211.71, 389.29)))), vec3(1.0));
            vec3 chipLo = mix(mainLo, mainHi - chipSize, step(0.5, fract(hc * vec3(563.37, 733.91, 821.17))));
            vec2 chip = boxSpan(o, invd, chipLo, chipLo + chipSize);
            if (chip.x < chip.y && span.x >= chip.x - 0.0001 && span.x <= chip.y) {
                tin = -1.0;
                if (chip.y < span.y) {
                    tin = chip.y;
                    nin = -outFace(o, invd, way, chipLo, chipLo + chipSize);
                }
            }
        }
        if (tin >= from) { best = tin; n = nin; which = 0.0; found = 1.0; }
    }
    for (int j = 0; j < 3; j++) {
        float f = float(j);
        float seed = 20.0;
        if (j == 1) seed = 33.7;
        if (j == 2) seed = 47.4;
        float hp = hash3(s + seed);
        if (hp > 0.3 + 0.06 * r) continue;
        vec4 p1 = fract(hp * vec4(97.13, 211.71, 389.29, 563.37)), p2 = fract(hp * vec4(733.91, 821.17, 919.73, 1031.3));
        float pick = floor(p1.x * 3.0);
        vec3 axis = vec3(1.0 - step(0.5, pick), step(0.5, pick) * (1.0 - step(1.5, pick)), step(1.5, pick));
        vec3 partSize = max(floor(mainSize * (0.3 + 0.5 * vec3(p1.zw, p2.x))), vec3(1.0));
        vec3 partLo = mainLo + floor(p2.yzw * (mainSize - partSize + 1.0));
        partLo = mix(partLo, mix(mainLo - partSize, mainHi, step(0.5, p1.y)), axis);
        vec3 partHi = min(partLo + partSize, cellHi);
        partLo = max(partLo, cellLo);
        if (any(lessThanEqual(partHi, partLo))) continue;
        vec2 part = boxSpan(o, invd, partLo, partHi);
        if (part.x < part.y && part.x >= from && part.x < best) {
            best = part.x;
            n = inFace(o, invd, way, partLo, partHi);
            which = f + 1.0;
            found = 1.0;
        }
    }
    float result = -1.0;
    if (found > 0.5) result = best;
    return result;
}

float blockyRock(vec3 q, vec3 axes, vec3 phase) {
    return sdEllipsoid(q, axes) + 0.3 * lumpsAt(q * 1.7, phase);
}
float blockyHit(vec3 o, vec3 d, vec3 invd, vec3 way, vec3 inv, vec3 c, float r, vec3 s, float from, out vec3 n) {
    vec3 lo = floor(c - 1.2 * r), hi = ceil(c + 1.2 * r);
    vec2 span = boxSpan(o, invd, lo, hi);
    vec3 oc = o - c;
    float b = dot(oc, d), h = b * b - dot(oc, oc) + 1.44 * r * r;
    if (h <= 0.0) return -1.0;
    span = vec2(max(span.x, -b - sqrt(h)), min(span.y, -b + sqrt(h)));
    if (span.x >= span.y || span.y < from) return -1.0;
    vec3 axes = vec3(1.0, 0.65 + 0.3 * hash3(s + 2.9), 0.55 + 0.35 * hash3(s + 6.1)), phase = fract(s * 3.17) * 6.2831853;
    float t = max(span.x, from) + 0.0005;
    vec3 last = abs(inFace(o, invd, way, lo, hi));
    vec3 p = o + d * t;
    vec3 v = clamp(floor(p), lo, hi - 1.0);
    vec3 side = ((v + max(way, 0.0)) - p) * way * inv + t;
    for (int i = 0; i < 64; i++) {
        if (t > span.y) break;
        if (blockyRock((v + 0.5 - c) / r, axes, phase) < 0.0) {
            n = -way * last;
            return t;
        }
        float next = min(side.x, min(side.y, side.z));
        last = smallest(side);
        v += last * way;
        side += last * inv;
        t = next;
    }
    return -1.0;
}

vec3 iceFace(vec3 base, vec2 f, vec3 block, vec3 n, float kind, float crack, float fade) {
    vec2 texel = floor(fract(f) * 16.0);
    vec3 key = block * 1.37 + n * 5.1;
    float h = hash3(vec3(texel, kind) + key * 16.0);
    vec3 plain = base;
    vec3 col = base * (1.0 - 0.09 * step(h, 0.16) + 0.06 * step(0.86, h));
    if (kind > 0.5 && kind < 1.5) {
        plain = mix(base, vec3(0.80, 0.88, 0.97), 0.5);
        float streak = step(abs(texel.x - texel.y + floor(hash3(key + 1.1) * 12.0) - 6.0), 0.5);
        col = plain * (1.0 + 0.1 * step(0.8, h) + 0.12 * streak);
    } else if (kind > 1.5 && kind < 2.5) {
        plain = vec3(0.95, 0.95, 0.93);
        col = plain * (1.0 - 0.07 * step(h, 0.22));
    } else if (kind > 2.5) {
        plain = base * vec3(0.78, 0.74, 0.70);
        col = plain * (1.0 - 0.25 * step(h, 0.12) + 0.05 * step(0.9, h));
    }
    if (hash3(key + 4.4) < crack) {
        float across = 3.0 + floor(hash3(key + 6.6) * 10.0), slope = floor(hash3(key + 7.7) * 3.0) - 1.0;
        float jag = floor(hash3(vec3(texel.x, key.xy) + 8.8) * 3.0) - 1.0;
        if (abs(texel.y - (across + floor(texel.x * slope * 0.5) + jag)) < 0.5) col *= 0.55;
    }
    float shade = 0.95 + 0.1 * hash3(key + 2.2);
    return mix(plain, col, fade) * shade;
}

float ballIn(vec3 o, vec3 d, vec3 c, float r, float from, float to) {
    vec3 oc = o - c;
    float b = dot(oc, d), h = b * b - dot(oc, oc) + r * r;
    float t = 1.0e9;
    if (h > 0.0) {
        float sq = sqrt(h);
        if (-b + sq > from && -b - sq < to) t = max(-b - sq, from);
    }
    return t;
}
vec3 seedOf(vec4 id) {
    float kind = mod(id.w, 4.0);
    vec3 s = mod(id.xyz, 2048.0) + 0.61;
    if (kind > 2.5) s = vec3(mod(id.xy, 1024.0 * Cell.x / BIG_CELL), 0.53);
    else if (kind > 1.5) s = vec3(mod(id.xy, 64.0), 77.0);
    else if (kind > 0.5) s = mod(id.xyz, 1024.0) + 0.37;
    return s;
}
void plainBox(vec4 geo, vec4 id, out vec3 lo, out vec3 hi) {
    float kind = mod(id.w, 4.0);
    if (kind < 0.5) {
        float edge = max(floor(2.0 * geo.w + 0.5), 0.5);
        lo = floor((geo.xyz - 0.5 * edge) * 2.0 + 0.5) * 0.5;
        hi = lo + edge;
    } else if (kind < 1.5 || kind > 2.5) {
        vec3 cellLo;
        float size;
        cellBox(id, cellLo, size);
        clusterMain(cellLo, size, geo, seedOf(id), lo, hi);
    } else {
        lo = floor(geo.xyz - 0.7 * geo.w + 0.5);
        hi = max(ceil(geo.xyz + 0.7 * geo.w - 0.5), lo + 1.0);
    }
}
float boundIn(vec3 o, vec3 d, vec3 invd, vec4 geo, vec4 id, float from, float to) {
    if (Round > 0.5) return ballIn(o, d, geo.xyz, 1.25 * geo.w, from, to);
    float kind = mod(id.w, 4.0);
    vec3 lo, hi;
    if (kind < 0.5) plainBox(geo, id, lo, hi);
    else {
        lo = floor(geo.xyz - 1.2 * geo.w);
        hi = ceil(geo.xyz + 1.2 * geo.w);
    }
    vec3 outLo = lo, outHi = hi;
    if (kind > 0.5 && (kind < 1.5 || kind > 2.5)) {
        vec3 cellLo;
        float size;
        cellBox(id, cellLo, size);
        clusterMain(cellLo, size, geo, seedOf(id), lo, hi);
        vec3 grow = ceil(0.8 * (hi - lo));
        outLo = max(lo - grow, cellLo);
        outHi = min(hi + grow, cellLo + size);
    }
    vec3 a = (lo - o) * invd, b = (hi - o) * invd, c = (outLo - o) * invd, e = (outHi - o) * invd;
    vec3 inN = min(a, b), inF = max(a, b), outN = min(c, e), outF = max(c, e);
    vec3 armIn = vec3(max(outN.x, max(inN.y, inN.z)), max(outN.y, max(inN.x, inN.z)), max(outN.z, max(inN.x, inN.y)));
    vec3 armOut = vec3(min(outF.x, min(inF.y, inF.z)), min(outF.y, min(inF.x, inF.z)), min(outF.z, min(inF.x, inF.y)));
    vec3 enter = mix(vec3(1.0e9), max(armIn, vec3(from)), step(armIn, armOut) * step(vec3(from), armOut) * step(armIn, vec3(to)));
    return min(enter.x, min(enter.y, enter.z));
}

void meet(vec3 o, vec3 d, vec3 invd, vec3 way, vec4 geo, vec4 id, float from,
          inout float bestT, inout vec4 bestGeo, inout vec4 bestId, inout vec3 hitN, inout float hitWhich,
          inout vec4 aId, inout float aT, inout vec4 bId, inout float bT, inout vec4 cId, inout float cT) {
    float pixels = geo.w / (max(length(geo.xyz - o), geo.w) * PixelAngle);
    if (Round > 0.5 && pixels < FAR_PIXELS) {
        float th = ballIn(o, d, geo.xyz, max(0.78 * geo.w, 1.2 * PixelAngle * length(geo.xyz - o)), from, bestT);
        if (th < bestT) {
            bestT = th;
            bestGeo = geo;
            bestId = vec4(id.xyz, id.w + 4.0);
        }
        return;
    }
    if (Round > 0.5 && pixels < 18.0 && abs(mod(id.w, 4.0) - 2.0) > 0.5) {
        if (ballIn(o, d, geo.xyz, geo.w, from, bestT) >= bestT) return;
        vec3 s = seedOf(id);
        mat3 turn = tumble(s);
        vec3 axes = axesOf(s);
        vec3 eo = (((o - geo.xyz) * turn) / geo.w) / axes, ed = (d * turn) / axes;
        float ea = dot(ed, ed), eb = dot(eo, ed), eh = eb * eb - ea * (dot(eo, eo) - 1.0);
        if (eh > 0.0) {
            float th = (-eb - sqrt(eh)) / ea * geo.w;
            if (th >= from && th < bestT) {
                bestT = th;
                bestGeo = geo;
                bestId = vec4(id.xyz, id.w + 8.0);
            }
        }
        return;
    }
    if (Round < 0.5 && abs(mod(id.w, 4.0) - 2.0) > 0.5) {
        float t0 = boundIn(o, d, invd, geo, id, from, bestT);
        if (t0 >= bestT) return;
        float edge = from - 0.01;
        vec3 n = vec3(0.0, 0.0, 1.0);
        float which = 0.0, th = -1.0;
        if (mod(id.w, 4.0) < 0.5) {
            vec3 lo, hi;
            plainBox(geo, id, lo, hi);
            vec2 span = boxSpan(o, invd, lo, hi);
            if (span.x < span.y && span.x >= edge) { th = span.x; n = inFace(o, invd, way, lo, hi); }
        } else {
            vec3 cellLo;
            float cellSize;
            cellBox(id, cellLo, cellSize);
            th = clusterHit(o, invd, way, cellLo, cellSize, geo, seedOf(id), edge, n, which);
        }
        if (th >= edge && th < bestT) {
            bestT = th;
            bestGeo = geo;
            bestId = id;
            hitN = n;
            hitWhich = which;
        }
        return;
    }
    float t = boundIn(o, d, invd, geo, id, from, min(bestT, cT));
    if (t >= cT || t >= bestT) return;
    if (t < aT) {
        cId = bId; cT = bT;
        bId = aId; bT = aT;
        aId = id; aT = t;
    } else if (t < bT) {
        cId = bId; cT = bT;
        bId = id; bT = t;
    } else {
        cId = id; cT = t;
    }
}
vec4 remake(vec4 id, vec3 eye, float reachHere) {
    float kind = mod(id.w, 4.0);
    if (kind > 1.5 && kind < 2.5) return moonletOf(id.xy);
    if (kind > 2.5) {
        vec2 middle = (id.xy + 0.5) * BIG_CELL;
        vec4 ring = ringHere(middle);
        return bigOf(id.xy, crowdAt(middle, ring.a, moonletOf(floor(middle / MOONLET_CELL))), ring.a);
    }
    vec3 cell = id.xyz;
    float j = 0.0;
    if (kind < 0.5) {
        cell = floor(id.xyz * 0.5);
        j = id.x - 2.0 * cell.x;
    }
    vec2 middle = (cell.xy + 0.5) * Cell.x;
    float crowd = crowdAt(middle, ringHere(middle).a, moonletOf(floor(middle / MOONLET_CELL)));
    vec4 geo = boulderOf(cell, crowd, eye, reachHere);
    if (kind < 0.5) geo = stoneOf(cell, j, crowd, eye);
    return geo;
}

float shadowOf(vec3 at, vec3 sun, vec3 sunInv, vec4 geo, vec4 id) {
    if (Round > 0.5) {
        vec3 to = geo.xyz - at;
        float ahead = dot(to, sun);
        float lit = 1.0;
        if (ahead > 0.0) lit = smoothstep(0.55 * geo.w, 1.05 * geo.w, length(to - sun * ahead));
        return lit;
    }
    vec3 lo, hi;
    plainBox(geo, id, lo, hi);
    vec2 span = boxSpan(at, sunInv, lo, hi);
    return 1.0 - step(span.x, span.y) * step(0.0, span.y);
}
float boulderShade(vec3 at, vec3 sun, vec4 own, vec4 moon, vec3 eye, float reachHere) {
    float size = Cell.x, lit = 1.0;
    vec3 way = sign(sun);
    way += 1.0 - abs(way);
    vec3 inv = 1.0 / max(abs(sun), vec3(1.0e-6));
    vec3 sunInv = way * inv;
    vec3 cell = floor(at / size);
    vec3 side = ((cell + max(way, 0.0)) * size - at) * way * inv;
    for (int i = 0; i < 3; i++) {
        if (cell.z < 0.0 || cell.z * size >= Cell.y) break;
        if (any(notEqual(vec4(cell, 1.0), own))) {
            vec2 middle = (cell.xy + 0.5) * size;
            vec4 b = boulderOf(cell, crowdAt(middle, ringHere(middle).a, moon), eye, reachHere);
            if (b.w > 0.0) lit *= shadowOf(at, sun, sunInv, b, vec4(cell, 1.0));
        }
        vec3 which = smallest(side);
        cell += which * way;
        side += which * size * inv;
    }
    for (int i = 0; i < 2; i++) {
        vec2 column = floor((at.xy + sun.xy * (40.0 * float(i))) / BIG_CELL);
        if (i == 1 && all(equal(column, floor(at.xy / BIG_CELL)))) break;
        if (all(equal(vec4(column, 0.0, 3.0), own))) continue;
        vec2 middle = (column + 0.5) * BIG_CELL;
        vec4 ring = ringHere(middle);
        vec4 b = bigOf(column, crowdAt(middle, ring.a, moon), ring.a);
        if (b.w > 0.0) lit *= shadowOf(at, sun, sunInv, b, vec4(column, 0.0, 3.0));
    }
    return lit;
}

bool lineIn(vec3 ray, out vec3 o, out vec3 d, out vec3 way, out vec3 inv, out vec3 invd, out vec4 span, out float reachHere) {
    float deep = Cell.y, reach = Cell.z;
    d = vec3(dot(ray, Along), dot(ray, Outward), dot(ray, RingNormal));
    o = vec3(Local.xy, Local.z + 0.5 * deep);
    float from = 0.0, to = reach, wideFrom = 0.0, wideTo = reach;
    if (abs(d.z) > 1.0e-5) {
        float a = -o.z / d.z, b = (deep - o.z) / d.z;
        from = max(from, min(a, b));
        to = min(to, max(a, b));
        a = (-MOON_RISE - o.z) / d.z;
        b = (deep + MOON_RISE - o.z) / d.z;
        wideFrom = max(wideFrom, min(a, b));
        wideTo = min(wideTo, max(a, b));
    } else {
        if (o.z < 0.0 || o.z > deep) to = from;
        if (o.z < -MOON_RISE || o.z > deep + MOON_RISE) wideTo = wideFrom;
    }
    if (from >= to) {
        from = wideFrom;
        to = wideFrom;
    }
    way = sign(d);
    way += 1.0 - abs(way);
    inv = 1.0 / max(abs(d), vec3(1.0e-6));
    invd = way * inv;
    span = vec4(from, to, wideFrom, wideTo);
    reachHere = mix(BOULDERS_REACH, 420.0, smoothstep(0.0, 24.0, min(o.z, deep - o.z)));
    return wideFrom < wideTo;
}

vec4 findChunk(vec3 ray) {
    vec3 o, d, way, inv, invd;
    vec4 span;
    float reachHere;
    if (!lineIn(ray, o, d, way, inv, invd, span, reachHere)) return vec4(0.0);
    float size = Cell.x, deep = Cell.y;
    float from = span.x, to = span.y, wideFrom = span.z, wideTo = span.w;
    vec3 sun = normalize(vec3(dot(SunDir, Along), dot(SunDir, Outward), dot(SunDir, RingNormal)));

    float bestT = wideTo, aT = 1.0e9, bT = 1.0e9, cT = 1.0e9;
    vec4 bestGeo = vec4(0.0), bestId = vec4(0.0, 0.0, 0.0, -1.0), aId = vec4(0.0), bId = vec4(0.0), cId = vec4(0.0);
    vec3 hitN = vec3(0.0, 0.0, 1.0);
    float hitWhich = 0.0, glints = 0.0;
    vec2 lastBig = vec2(-99999.0);
    vec4 moon = vec4(0.0);
    float crowd = 0.0;

    float boulderTo = min(to, reachHere), t = from + 0.001, dusty = 0.0;
    if (t < boulderTo) {
        vec3 p = o + d * t;
        vec3 cell = floor(p / size);
        vec3 side = ((cell + max(way, 0.0)) * size - p) * way * inv + t;
        for (int i = 0; i < 36; i++) {
            if (t > boulderTo || t > min(bestT, cT) || dusty > 2.5) break;
            if (cell.z < 0.0 || cell.z * size > deep - 1.0) break;
            vec2 middle = (cell.xy + 0.5) * size;
            vec2 big = floor(middle / MOONLET_CELL);
            if (any(notEqual(big, lastBig))) {
                lastBig = big;
                moon = moonletOf(big);
            }
            float a = ringHere(middle).a;
            crowd = crowdAt(middle, a, moon);
            vec4 rock = boulderOf(cell, crowd, o, reachHere);
            if (rock.w > 0.03) meet(o, d, invd, way, rock, vec4(cell, 1.0), from, bestT, bestGeo, bestId, hitN, hitWhich, aId, aT, bId, bT, cId, cT);
            if (t < STONES_REACH) {
                for (int j = 0; j < 2; j++) {
                    vec4 stone = stoneOf(cell, float(j), crowd, o);
                    if (stone.w > 0.03) meet(o, d, invd, way, stone, vec4(cell * 2.0 + float(j), 0.0), from, bestT, bestGeo, bestId, hitN, hitWhich, aId, aT, bId, bT, cId, cT);
                }
                vec3 gid = mod(cell, 1024.0);
                if (hash3(gid + 83.9) < 0.8 * crowd) {
                    vec3 grain = (cell + hash33(gid + 71.3)) * size;
                    float tg = dot(grain - o, d);
                    if (tg > from && tg < bestT && tg < STONES_REACH) {
                        float miss = length(o + d * tg - grain) / (1.5 * max(tg * PixelAngle, 0.015));
                        if (miss < 1.0) {
                            float glint = pow(max(dot(reflect(-sun, normalize(hash33(gid + 3.3) - 0.5 + 0.0001)), -d), 0.0), 24.0);
                            glints += 4.0 * glint * (1.0 - miss) * (1.0 - miss);
                        }
                    }
                }
            }
            float next = min(side.x, min(side.y, side.z));
            dusty += HAZE * 2.6 / deep * (0.6 * a + 0.4 * crowd) * (next - t);
            vec3 step1 = smallest(side);
            cell += step1 * way;
            side += step1 * size * inv;
            t = next;
        }
    }
    t = wideFrom + 0.001;
    if (t < min(bestT, cT)) {
        vec2 p = (o + d * t).xy;
        vec2 column = floor(p / BIG_CELL);
        vec2 side = ((column + max(way.xy, 0.0)) * BIG_CELL - p) * way.xy * inv.xy + t;
        lastBig = vec2(-99999.0);
        for (int i = 0; i < 30; i++) {
            if (t > wideTo || t > min(bestT, cT)) break;
            vec2 middle = (column + 0.5) * BIG_CELL;
            vec2 big = floor(middle / MOONLET_CELL);
            if (any(notEqual(big, lastBig))) {
                lastBig = big;
                moon = moonletOf(big);
                if (moon.w > 0.0) meet(o, d, invd, way, moon, vec4(big, 0.0, 2.0), wideFrom, bestT, bestGeo, bestId, hitN, hitWhich, aId, aT, bId, bT, cId, cT);
            }
            float next = min(side.x, side.y);
            if (next > from && t < to && hash3(vec3(mod(column, 1024.0 * Cell.x / BIG_CELL), 1.9)) < 0.85) {
                vec4 ring = ringHere(middle);
                vec4 rock = bigOf(column, crowdAt(middle, ring.a, moon), ring.a);
                if (rock.w > 0.0) meet(o, d, invd, way, rock, vec4(column, 0.0, 3.0), from, bestT, bestGeo, bestId, hitN, hitWhich, aId, aT, bId, bT, cId, cT);
            }
            vec2 step2 = vec2(1.0, 0.0);
            if (side.y < side.x) step2 = vec2(0.0, 1.0);
            column += step2 * way.xy;
            side += step2 * BIG_CELL * inv.xy;
            t = next;
        }
    }

    for (int k = 0; k < 3; k++) {
        vec4 id = aId;
        float te = aT;
        if (k == 1) { id = bId; te = bT; }
        if (k == 2) { id = cId; te = cT; }
        if (te >= bestT) continue;
        vec4 geo = remake(id, o, reachHere);
        if (geo.w <= 0.0) continue;
        vec3 s = seedOf(id);
        float th = -1.0;
        if (Round > 0.5) {
            mat3 turn = tumble(s);
            vec3 qo = ((o - geo.xyz) * turn) / geo.w, qd = d * turn;
            vec3 axes = axesOf(s);
            float pixels = geo.w / (max(length(o - geo.xyz), geo.w) * PixelAngle);
            if (pixels < 18.0) {
                vec3 eo = qo / axes, ed = qd / axes;
                float ea = dot(ed, ed), eb = dot(eo, ed), ec = dot(eo, eo) - 1.0, eh = eb * eb - ea * ec;
                if (eh > 0.0) {
                    float tl = (-eb - sqrt(eh)) / ea;
                    if (tl * geo.w >= wideFrom) th = tl * geo.w;
                }
            } else {
                float kind = hash3(s + 0.7);
                vec3 lumps = fract(s * 7.13) * 6.2831853;
                vec4 b0 = rubbleBall(s, 0.0), b1 = rubbleBall(s, 1.0), b2 = rubbleBall(s, 2.0), b3 = rubbleBall(s, 3.0), b4 = rubbleBall(s, 4.0);
                float grow = smoothstep(18.0, 30.0, pixels), detail = smoothstep(40.0, 60.0, pixels), tl = te / geo.w, end = tl + 2.6;
                for (int i = 0; i < 28; i++) {
                    float dist = rockShape(qo + qd * tl, kind, axes, b0, b1, b2, b3, b4, lumps, grow, detail);
                    if (dist < max(0.003, 0.35 * tl * PixelAngle)) {
                        th = tl * geo.w;
                        break;
                    }
                    tl += dist * 0.65;
                    if (tl > end) break;
                }
            }
        } else {
            vec3 n;
            th = blockyHit(o, d, invd, way, inv, geo.xyz, geo.w, s, wideFrom, n);
        }
        if (th >= wideFrom && th < bestT) {
            bestT = th;
            bestId = id;
        }
    }
    float xy = 0.0, zw = 0.0;
    if (bestId.w > -0.5) {
        xy = (bestId.x + 512.0) + 4096.0 * (bestId.y + 512.0);
        zw = 16.0 * bestId.z + bestId.w + 1.0;
    }
    return vec4(xy, zw, bestT, glints);
}

float exactHit(vec3 o, vec3 d, vec3 invd, vec3 way, vec3 inv, vec4 id, float hint, vec4 span, float reachHere,
               out vec4 geo, out vec3 n, out vec3 local, out float which) {
    float from = span.x, wideFrom = span.z, wideTo = span.w;
    float kind = mod(id.w, 4.0);
    vec4 plain = vec4(id.xyz, kind);
    geo = remake(plain, o, reachHere);
    n = vec3(0.0, 0.0, 1.0);
    local = vec3(0.0);
    which = 0.0;
    float t = 1.0e9;
    if (geo.w <= 0.0) return t;
    vec3 s = seedOf(plain);
    if (Round > 0.5) {
        float pixels = geo.w / (max(length(geo.xyz - o), geo.w) * PixelAngle);
        if (pixels < FAR_PIXELS) {
            float th = ballIn(o, d, geo.xyz, 0.78 * geo.w, from, wideTo);
            if (th < wideTo) {
                t = th;
                n = normalize(o + d * th - geo.xyz);
                local = n;
            }
            return t;
        }
        mat3 turn = tumble(s);
        vec3 axes = axesOf(s);
        vec3 qo = ((o - geo.xyz) * turn) / geo.w, qd = d * turn;
        if (pixels < 18.0) {
            vec3 eo = qo / axes, ed = qd / axes;
            float ea = dot(ed, ed), eb = dot(eo, ed), eh = eb * eb - ea * (dot(eo, eo) - 1.0);
            float least = from;
            if (kind > 1.5 && kind < 2.5) least = wideFrom;
            if (eh > 0.0) {
                float tl = (-eb - sqrt(eh)) / ea;
                if (tl * geo.w >= least && tl * geo.w < wideTo) {
                    t = tl * geo.w;
                    local = qo + qd * tl;
                    n = turn * normalize(local / (axes * axes));
                }
            }
            return t;
        }
        float te = boundIn(o, d, invd, geo, plain, wideFrom, wideTo);
        if (te >= wideTo) return t;
        float rock = hash3(s + 0.7);
        vec3 lumps = fract(s * 7.13) * 6.2831853;
        vec4 b0 = rubbleBall(s, 0.0), b1 = rubbleBall(s, 1.0), b2 = rubbleBall(s, 2.0), b3 = rubbleBall(s, 3.0), b4 = rubbleBall(s, 4.0);
        float grow = smoothstep(18.0, 30.0, pixels), detail = smoothstep(40.0, 60.0, pixels);
        float first = te / geo.w, end = first + 2.6, tl = max(first, (hint - 0.35 * geo.w) / geo.w);
        if (tl > first && rockShape(qo + qd * tl, rock, axes, b0, b1, b2, b3, b4, lumps, grow, detail) < 0.0) tl = first;
        for (int i = 0; i < 28; i++) {
            vec3 q = qo + qd * tl;
            float dist = rockShape(q, rock, axes, b0, b1, b2, b3, b4, lumps, grow, detail);
            if (dist < max(0.003, 0.35 * tl * PixelAngle)) {
                vec2 e = vec2(0.01, -0.01);
                vec3 g = e.xyy * rockShape(q + e.xyy, rock, axes, b0, b1, b2, b3, b4, lumps, grow, detail)
                       + e.yyx * rockShape(q + e.yyx, rock, axes, b0, b1, b2, b3, b4, lumps, grow, detail)
                       + e.yxy * rockShape(q + e.yxy, rock, axes, b0, b1, b2, b3, b4, lumps, grow, detail)
                       + e.xxx * rockShape(q + e.xxx, rock, axes, b0, b1, b2, b3, b4, lumps, grow, detail);
                n = turn * normalize(g);
                local = q;
                t = tl * geo.w;
                break;
            }
            tl += dist * 0.65;
            if (tl > end) break;
        }
        return t;
    }
    float edge = from - 0.01;
    if (kind < 0.5) {
        vec3 lo, hi;
        plainBox(geo, plain, lo, hi);
        vec2 box = boxSpan(o, invd, lo, hi);
        if (box.x < box.y && box.x >= edge) {
            t = box.x;
            n = inFace(o, invd, way, lo, hi);
        }
    } else if (kind > 1.5 && kind < 2.5) {
        float th = blockyHit(o, d, invd, way, inv, geo.xyz, geo.w, s, wideFrom, n);
        if (th >= wideFrom) t = th;
    } else {
        vec3 cellLo;
        float cellSize;
        cellBox(plain, cellLo, cellSize);
        float th = clusterHit(o, invd, way, cellLo, cellSize, geo, s, edge, n, which);
        if (th >= edge) t = th;
    }
    return t;
}

vec4 drawChunks(vec3 ray) {
    vec3 o, d, way, inv, invd;
    vec4 span;
    float reachHere;
    if (!lineIn(ray, o, d, way, inv, invd, span, reachHere)) return vec4(0.0);
    float deep = Cell.y, reach = Cell.z;
    float from = span.x, to = span.y;
    vec3 sun = normalize(vec3(dot(SunDir, Along), dot(SunDir, Outward), dot(SunDir, RingNormal)));
    vec2 halfAt = (gl_FragCoord.xy - HalfView.xy - 1.0) * 0.5;
    vec2 halfLow = floor(halfAt), halfFrac = halfAt - halfLow, halfTop = HalfView.zw - 1.0;
    ivec2 texA = ivec2(clamp(halfLow, vec2(0.0), halfTop)), texB = ivec2(clamp(halfLow + 1.0, vec2(0.0), halfTop));
    vec4 s0 = texelFetch(Sampler1, texA, 0);
    vec4 s1 = texelFetch(Sampler1, ivec2(texB.x, texA.y), 0);
    vec4 s2 = texelFetch(Sampler1, ivec2(texA.x, texB.y), 0);
    vec4 s3 = texelFetch(Sampler1, texB, 0);
    float glints = mix(mix(s0.w, s1.w, halfFrac.x), mix(s2.w, s3.w, halfFrac.x), halfFrac.y);
    float bestT = span.w;
    vec4 bestGeo = vec4(0.0), bestId = vec4(0.0, 0.0, 0.0, -1.0);
    vec3 hitN = vec3(0.0, 0.0, 1.0), hitLocal = vec3(0.0);
    float hitWhich = 0.0;
    for (int k = 0; k < 4; k++) {
        vec4 kept = s0;
        if (k == 1) kept = s1;
        if (k == 2) kept = s2;
        if (k == 3) kept = s3;
        if (kept.y < 0.5) continue;
        if (k > 0 && kept.xy == s0.xy) continue;
        if (k > 1 && kept.xy == s1.xy) continue;
        if (k > 2 && kept.xy == s2.xy) continue;
        float cellY = floor(kept.x / 4096.0), cellZ = floor(kept.y / 16.0);
        vec4 id = vec4(kept.x - 4096.0 * cellY - 512.0, cellY - 512.0, cellZ, kept.y - 16.0 * cellZ - 1.0);
        vec4 geo;
        vec3 n, local;
        float which;
        float th = exactHit(o, d, invd, way, inv, id, kept.z, span, reachHere, geo, n, local, which);
        if (th < bestT) {
            bestT = th;
            bestGeo = geo;
            bestId = vec4(id.xyz, mod(id.w, 4.0));
            hitN = n;
            hitLocal = local;
            hitWhich = which;
        }
    }
    float found = step(-0.5, bestId.w);
    float kindOf = mod(bestId.w, 4.0);
    vec3 hitS = seedOf(bestId);
    vec3 at = o + d * bestT;
    if (Census > 0.5) {
        if (found < 0.5) return vec4(0.0, 0.0, 0.0, 1.0);
        float made = hash3(hitS + 41.0), shape = hash3(hitS + 0.7);
        float madeCode = step(0.42, made) + step(0.72, made) + step(0.92, made);
        float shapeCode = step(0.58, shape) + step(0.8, shape);
        if (Round < 0.5) {
            madeCode = floor(hash3(hitS + hitWhich * 3.1 + 41.0) * 4.0);
            shapeCode = hitWhich;
        }
        return vec4((50.0 * (kindOf + 1.0) + 10.0 * madeCode) / 255.0, clamp(floor(bestGeo.w * 8.0), 1.0, 255.0) / 255.0, (50.0 * shapeCode + 25.0) / 255.0, 1.0);
    }
    vec3 glitter = vec3(1.0, 0.97, 0.92) * glints;

    float mu0 = max(abs(sun.z), 0.02);
    float cosv = dot(d, sun);
    float stretch = max(min(bestT, to) - from, 0.0) / 3.0, through = 1.0;
    vec3 hazeTint = vec3(0.0);
    float hazeWeight = 0.0;
    for (int i = 0; i < 3; i++) {
        float tm = from + (float(i) + 0.5) * stretch;
        vec3 pm = o + d * tm;
        vec4 ring = ringHere(pm.xy);
        float tauV = depthOf(ring.a);
        float gather = crowdAt(pm.xy, ring.a, vec4(0.0)) / max(ring.a, 0.01);
        float over = clamp(1.0 - pm.z / deep, 0.0, 1.0);
        if (sun.z < 0.0) over = clamp(pm.z / deep, 0.0, 1.0);
        float lit = step(planetHit(ray * (tm * Radius / Blocks) - RingCenter, SunDir), 0.0);
        float pass = exp(-HAZE * tauV / deep * (0.75 + 0.25 * gather) * stretch);
        float w = through * (1.0 - pass) * lit * exp(-0.5 * tauV * over / mu0);
        hazeTint += toned(ring) * Tint * w;
        hazeWeight += w;
        through *= pass;
    }
    vec3 hazeLight = hazeTint * hazeTint / max(hazeWeight, 0.00001) * (2.4 * icePhase(-cosv));

    vec3 colour = hazeLight;
    float alpha = 1.0 - through;
    if (found > 0.5) {
        vec4 hitRing = ringHere(at.xy);
        vec3 fromPlanet = ray * (bestT * Radius / Blocks) - RingCenter;
        float sunlit = step(planetHit(fromPlanet, SunDir), 0.0);
        float above = clamp(1.0 - at.z / deep, 0.0, 1.0);
        if (sun.z < 0.0) above = clamp(at.z / deep, 0.0, 1.0);
        float tauHit = depthOf(hitRing.a);
        float reaches = exp(-0.5 * tauHit * above / mu0);
        float pixels = bestGeo.w / (bestT * PixelAngle);
        float shade = 1.0;
        if (sunlit > 0.5 && reaches > 0.02 && pixels > 7.0)
            shade = mix(1.0, boulderShade(at, sun, vec4(bestId.xyz, kindOf), moonletOf(floor(at.xy / MOONLET_CELL)), o, reachHere), smoothstep(7.0, 11.0, pixels));
        float sunVis = sunlit * reaches * shade;

        float mat = hash3(hitS + 41.0);
        vec3 base = mix(toned(hitRing) * Tint, vec3(0.93, 0.95, 0.98), 0.3);
        vec3 albedo = base;
        float gloss = 0.05, shine = 16.0, clear = 0.0;
        if (Round > 0.5) {
            if (mat < 0.42) albedo = mix(base, vec3(0.97, 0.97, 0.96), 0.35);
            else if (mat < 0.72) { albedo = mix(base, vec3(0.78, 0.87, 0.97), 0.5); gloss = 0.45; shine = 200.0; clear = 1.0; }
            else if (mat < 0.92) albedo = base * vec3(0.80, 0.74, 0.66);
            else { albedo = base * vec3(0.56, 0.53, 0.50); gloss = 0.03; shine = 10.0; }
            if (kindOf > 1.5 && kindOf < 2.5) albedo = base * vec3(0.86, 0.84, 0.80);
            if (pixels > 16.0) {
                float near = smoothstep(16.0, 36.0, pixels);
                vec3 phase = fract(hitS * 3.71) * 6.2831853;
                albedo *= 1.0 + 0.22 * near * lumpsAt(hitLocal * 4.3 + 2.0, phase.zxy);
                float frost = smoothstep(0.06, 0.28, lumpsAt(hitLocal * 2.6, phase));
                float dust = smoothstep(0.1, 0.35, lumpsAt(hitLocal * 2.1 + 5.0, phase.yzx));
                albedo = mix(albedo, vec3(0.98, 0.98, 0.97), 0.45 * frost * near);
                albedo = mix(albedo, albedo * vec3(0.72, 0.66, 0.58), 0.6 * dust * (1.0 - frost) * near);
                gloss *= 1.0 - 0.8 * frost * near;
                if (hash3(hitS + 51.0) < 0.4) {
                    vec3 cn = normalize(hash33(hitS + 61.0) - 0.5 + 0.0001);
                    vec3 helper = vec3(1.0, 0.0, 0.0);
                    if (abs(cn.x) > 0.9) helper = vec3(0.0, 1.0, 0.0);
                    vec3 cu = normalize(cross(cn, helper));
                    vec3 cv = cross(cn, cu);
                    vec3 crackPhase = fract(hitS * 5.3) * 6.2831853;
                    float line = abs(dot(hitLocal, cn) - 0.3 * (hash3(hitS + 67.0) - 0.5) + 0.06 * lumpsAt(hitLocal * 3.3, crackPhase)
                                     + 0.022 * lumpsAt(hitLocal * 11.0, crackPhase.yzx) + 0.01 * lumpsAt(hitLocal * 29.0, crackPhase.zxy));
                    float wide = 0.007 + 0.016 * clamp(0.5 + 1.6 * lumpsAt(hitLocal * 5.0 + 3.1, crackPhase.zyx), 0.0, 1.0);
                    float drawn = max(wide, 0.6 / pixels);
                    float spin = 6.2831853 * hash3(hitS + 71.0);
                    vec3 across = hitLocal - cn * dot(hitLocal, cn);
                    float arcCos = dot(across, cu * cos(spin) + cv * sin(spin)) / max(length(across), 0.0001);
                    float arcEnd = cos(1.1 + 1.2 * hash3(hitS + 73.0));
                    float arc = smoothstep(arcEnd, arcEnd + 0.35, arcCos);
                    albedo *= 1.0 - 0.55 * (wide / drawn) * (1.0 - smoothstep(0.4 * drawn, drawn, line)) * arc * near;
                }
            }
        } else {
            vec3 hn = abs(hitN);
            vec2 f = at.xy;
            if (hn.x > 0.5) f = at.yz;
            else if (hn.y > 0.5) f = at.xz;
            vec3 block = floor(at - hitN * 0.5);
            float kind = floor(hash3(hitS + hitWhich * 3.1 + 41.0) * 4.0);
            if (kindOf > 1.5 && kindOf < 2.5) {
                float n3 = noise3(block * 0.35 + hitS);
                kind = 0.0;
                if (n3 > 0.62) kind = 2.0;
                else if (n3 < 0.3) kind = 1.0;
                if (hash3(block + 0.5) < 0.08) kind = 3.0;
                hitN = normalize(mix(hitN, normalize(at - bestGeo.xyz), smoothstep(0.35, 0.7, bestT * PixelAngle)));
            }
            albedo = iceFace(base, f, block, hitN, kind, 0.18, 1.0 - smoothstep(0.06, 0.25, bestT * PixelAngle));
            if (kind > 0.5 && kind < 1.5) { gloss = 0.4; shine = 160.0; clear = 1.0; }
        }
        vec3 lin = albedo * albedo;
        float lambert = max(dot(hitN, sun), 0.0);
        float fill = 0.035 * smoothstep(0.0, 0.5, hitRing.a) * sunlit * (0.35 + 0.65 * reaches);
        vec3 toSaturn = normalize(vec3(dot(RingCenter, Along), dot(RingCenter, Outward), dot(RingCenter, RingNormal)));
        float phase = acos(clamp(dot(normalize(-RingCenter), SunDir), -1.0, 1.0));
        float saturnLit = (sin(phase) + (3.14159265 - phase) * cos(phase)) / 3.14159265 * sunlit;
        vec3 saturnshine = vec3(0.95, 0.84, 0.62) * (0.12 * saturnLit * max(dot(hitN, toSaturn), 0.0) * exp(-tauHit * min(above, 1.0 - above) / 0.35));
        vec3 h = normalize(sun - d);
        float fresnel = 0.25 + 0.75 * pow(1.0 - max(dot(hitN, -d), 0.0), 5.0);
        float spec = gloss * fresnel * pow(max(dot(hitN, h), 0.0), shine) * step(0.0, dot(hitN, sun)) * sunVis * (shine + 8.0) / 25.0;
        float glow = clear * pow(max(cosv, 0.0), 8.0) * pow(1.0 - abs(dot(hitN, d)), 2.0) * sunVis * 0.6;
        vec3 lit = lin * (vec3(1.6 * lambert * sunVis + fill) + saturnshine) + vec3(spec) + vec3(0.75, 0.88, 1.0) * glow;
        float shown = 1.0 - smoothstep(0.65 * reach, reach, bestT);
        colour = lit * through * shown + colour;
        alpha = shown * through + alpha;
    }
    alpha = min(alpha, 1.0);
    vec3 screen = vec3(0.0);
    if (alpha > 0.0001) screen = sqrt(max(colour / alpha, vec3(0.0))) * alpha;
    screen += sqrt(glitter * through * step(planetHit(-RingCenter, SunDir), 0.0));
    return vec4(min(screen, vec3(1.0)), alpha);
}

void main() {
    vec3 ray = normalize(viewPosition);
    if (Find > 0.5) {
        fragColor = findChunk(ray);
        return;
    }
    if (Census > 0.5) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        if (Near.w > 0.5) fragColor = drawChunks(ray);
        return;
    }
    float facing = dot(ray, RingNormal);
    float height = dot(RingCenter, RingNormal);
    float safe = facing;
    if (abs(safe) < 1.0e-6) safe = 1.0e-6;
    float t = height / safe;
    vec3 at = ray * t - RingCenter;
    float r = length(at) / Radius;
    if (Round < 0.5) {
        vec3 own = abs(BodyFrame * at);
        r = max(own.x, max(own.y, own.z)) / Radius;
    }
    float u = (r - Strip.x) / Strip.y;
    float span = min(fwidth(u), 0.25);
    float sunSide = dot(SunDir, RingNormal);
    float same = step(0.0, -height * sunSide);

    vec4 colour = vec4(0.0);
    if (t > 0.0 && u > -span && u < 1.0 + span) {
        float hidden = planetHit(-RingCenter, ray);
        if (!(hidden > 0.0 && hidden < t)) {
            vec4 ring = ringAt(u, span);
            if (ring.a > 0.0) {
                float tau = depthOf(ring.a), mu = max(abs(facing), 0.003), mu0 = max(abs(sunSide), 0.003);
                float hides = 1.0 - exp(-tau / mu);
                float light = 0.0;
                if (planetHit(at, SunDir) <= 0.0) light = 2.4 * layerLight(tau, mu, mu0, same) * icePhase(-dot(ray, SunDir));
                colour = vec4(toned(ring) * Tint * pow(min(light, 1.0), 1.0 / 2.2), hides);
                if (Near.w > 0.5) colour *= smoothstep(0.55 * Cell.z, Cell.z, t * Blocks / Radius);
            }
        }
    }
    if (Near.w > 0.5) {
        vec4 ice = drawChunks(ray);
        colour = vec4(ice.rgb + colour.rgb * (1.0 - ice.a), ice.a + colour.a * (1.0 - ice.a));
    }
    if (colour.a <= 0.0005 && dot(colour.rgb, vec3(1.0)) <= 0.0005) discard;
    fragColor = vec4(min(colour.rgb, vec3(1.0)) * Strength, colour.a * Strength) * ColorModulator;
}
