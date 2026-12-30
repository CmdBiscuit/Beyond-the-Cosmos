#version 150

uniform mat4 InvViewProj;
uniform vec2 TargetSize;
uniform sampler2D DepthSampler;
uniform sampler2D MapSampler;
uniform sampler3D VolumeSampler;
uniform vec3 Origin;
uniform vec3 SunDir;
uniform vec3 SunLight;
uniform vec3 SkyLight;
uniform vec3 TopLight;
uniform vec3 BaseLight;
uniform vec3 GroundLight;
uniform float PixelAngle;
uniform float MaxSteps;
uniform float Quality;
uniform float Fade;
uniform vec3 Haze;
uniform vec4 HazeLight;
uniform sampler2D StormSampler;
uniform vec4 Storm;
uniform float Calm;
uniform mat4 FlashPlaces;
uniform mat4 FlashLights;

out vec4 fragColor;

const float TOP_FLOOR = 430.0, HEAPS = 64.0, BASE_CEIL = 350.0, LUMPS = 44.0, MAP_SIZE = 2048.0;
const float COARSE = 512.0, FINE = 256.0, BULGE = 11.0, CAULI = 5.0;
const float MARGIN = BULGE + CAULI + 3.0;
const float SIGMA_EDGE = 0.11, SIGMA_DEEP = 0.045;
const float BASE = 330.0, TOP = 458.0;
const float HAZE = 0.007, HAZE_HEIGHT = 55.0, UNDER_HAZE = 1.0 / 1000.0, UNDER_LOW = 180.0, CLEAR_HAZE = 1.0 / 1600.0, CLEAR_HEIGHT = 250.0;
const vec3 ALBEDO = vec3(1.0, 0.975, 0.91);
const float REACH = 4000.0;
const float STORM_SPAN = 8192.0, STORM_BULGE = 2.3, DROOP = 70.0, ROUGH = 0.45;
const float GIANT = 1536.0, GIANT_BULGE = 62.0;
const float STORM_SEA = 0.13;

float swell(vec2 xz) {
    const float K = 6.28318531 / 16384.0;
    return 1.0 + 0.15 * sin(xz.x * K * 2.0 + 1.6 * sin(xz.y * K * 3.0)) + 0.1 * sin(xz.y * K * 5.0 + 0.9 * sin(xz.x * K * 4.0 + 2.0));
}

struct Footprint { float blocks; float level; };
Footprint footprint(float t) {
    float blocks = max(t, 1.0) * PixelAngle;
    return Footprint(blocks, log2(blocks));
}

vec4 deckMap(vec2 xz, Footprint f) {
    return textureLod(MapSampler, xz / MAP_SIZE, max(f.level - 1.0, 0.0));
}

vec3 stormAt(vec2 xz, Footprint f) {
    if (Storm.x <= 0.0) return vec3(0.0);
    vec4 s = textureLod(StormSampler, (xz + Storm.y * vec2(2731.0, 5461.0)) / STORM_SPAN, max(f.level - 4.0, 0.0));
    float breath = 0.87 + 0.13 * sin(Storm.z * (6.28318531 / 240.0) + s.a * 6.28318531);
    return vec3(Storm.x * s.r * breath, s.g * Storm.w, s.b);
}
float bulgeOf(vec3 storm) {
    return BULGE * (1.0 + STORM_BULGE * smoothstep(0.0, 0.3 * max(Storm.x, 1.0), storm.x));
}
float topOf(vec4 map, float sw, vec3 storm) {
    return TOP_FLOOR + HEAPS * (1.0 + ROUGH * min(Storm.x, 1.0)) * map.r * sw + storm.x;
}
float baseOf(vec4 map, float sw, vec3 storm) {
    return BASE_CEIL - LUMPS * map.g * sw - DROOP * storm.y;
}

vec4 coarseAt(vec3 w, Footprint f, float blur) {
    return textureLod(VolumeSampler, w / COARSE, max(f.level - 3.0, 0.0) + blur);
}

float rounded(float cells) {
    float off = 1.0 - cells, steep = off * off * 1.8, ease = max(0.3 - abs(steep - 1.0), 0.0) / 0.3;
    float fall = min(steep, 1.0) - ease * ease * 0.075;
    return 1.0 - fall * fall;
}

float giantOf(vec3 storm, float y) {
    if (Storm.x <= 0.0) return 0.0;
    return GIANT_BULGE * smoothstep(0.04 * Storm.x, 0.3 * Storm.x, storm.x) * smoothstep(TOP_FLOOR + 30.0, TOP_FLOOR + 0.45 * Storm.x, y);
}
float giantAt(vec3 w, vec3 storm, Footprint f, float blur) {
    float reach = giantOf(storm, w.y);
    if (reach <= 0.0) return 0.0;
    return (rounded(textureLod(VolumeSampler, w / GIANT, max(f.level - 4.5, 0.0) + blur).r) - 0.5) * 2.0 * reach;
}

vec2 insideOf(vec3 w, float top, float base, vec4 coarse, Footprint f, float blur, float reach, float giant, out float puff) {
    float bulge = (rounded(coarse.r) - 0.5) * 2.0 * reach + giant;
    vec2 inside = vec2(top + bulge - w.y, w.y - base + bulge);
    float fine = (1.0 - smoothstep(2.5, 5.0, f.blocks)) * (1.0 - smoothstep(CAULI + 3.0, CAULI + 6.0, min(abs(inside.x), abs(inside.y))));
    puff = 0.5;
    if (fine > 0.0) {
        puff = mix(0.5, rounded(textureLod(VolumeSampler, w / FINE, max(f.level - 2.0, 0.0) + blur).a), fine);
        inside += (puff - 0.5) * 2.0 * CAULI;
    }
    return inside;
}

float solidAt(vec3 p, Footprint f, bool bulges, bool puffs) {
    vec4 map = deckMap(p.xz, f);
    vec3 storm = stormAt(p.xz, f);
    float top = topOf(map, swell(p.xz), storm);
    if (!bulges) return clamp((top - p.y) * 0.12 + 0.5, 0.0, 1.0);
    float puff, below = top - p.y, bulge = bulgeOf(storm);
    float cauli = puffs ? CAULI : 0.0;
    float reach = bulge + giantOf(storm, p.y) + cauli + 1.7;
    if (abs(below) > reach) return below > 0.0 ? 1.0 : 0.0;
    if (puffs) below = insideOf(p, top, -1000.0, coarseAt(p, f, 0.0), f, 0.0, bulge, giantAt(p, storm, f, 0.0), puff).x;
    else below += (rounded(coarseAt(p, f, 0.0).r) - 0.5) * 2.0 * bulge + giantAt(p, storm, f, 0.0);
    return clamp(below * 0.3 + 0.5, 0.0, 1.0);
}

float cloudAt(vec3 p, Footprint f) {
    vec4 map = deckMap(p.xz, f);
    vec3 storm = stormAt(p.xz, f);
    float sw = swell(p.xz);
    return clamp(min(topOf(map, sw, storm) - p.y, p.y - baseOf(map, sw, storm)) * 0.06 + 0.5, 0.0, 1.0);
}

float insideAt(vec3 p, Footprint f, float blur) {
    vec4 map = deckMap(p.xz, f);
    vec3 storm = stormAt(p.xz, f);
    float sw = swell(p.xz), puff;
    vec2 inside = insideOf(p, topOf(map, sw, storm), baseOf(map, sw, storm), coarseAt(p, f, blur), f, blur, bulgeOf(storm), giantAt(p, storm, f, blur), puff);
    return min(inside.x, inside.y);
}

float pocketBand(float y) {
    return smoothstep(BASE_CEIL + 6.0, BASE_CEIL + 24.0, y) * (1.0 - smoothstep(TOP_FLOOR - 18.0, TOP_FLOOR + 2.0, y));
}

float phase(float cosine, float g) {
    float g2 = g * g;
    return (1.0 - g2) / pow(1.0 + g2 - 2.0 * g * cosine, 1.5);
}

float hazeDepth(float y0, float y1, float t) {
    float a = exp(-(y0 - 64.0) / HAZE_HEIGHT), b = exp(-(y1 - 64.0) / HAZE_HEIGHT);
    float average = abs(y1 - y0) < 0.5 ? HAZE * a : HAZE * HAZE_HEIGHT * (a - b) / (y1 - y0);
    float under = abs(y1 - y0) < 0.5 ? step(UNDER_LOW, y0) * step(y0, BASE)
            : abs(clamp(y1, UNDER_LOW, BASE) - clamp(y0, UNDER_LOW, BASE)) / abs(y1 - y0);
    float hi = max(y0, y1), lo = min(y0, y1), clear;
    if (hi - lo < 0.5) clear = step(BASE, hi) * exp(-max(0.0, hi - TOP) / CLEAR_HEIGHT);
    else {
        float bottom = clamp(BASE, lo, hi), from = clamp(TOP, lo, hi);
        clear = (from - bottom + CLEAR_HEIGHT * (exp(-(from - TOP) / CLEAR_HEIGHT) - exp(-(hi - TOP) / CLEAR_HEIGHT))) / (hi - lo);
    }
    if (Haze.x <= 0.0) average = 0.0;
    return (average * Haze.x + (UNDER_HAZE * under + CLEAR_HAZE * clear) * Haze.y + Haze.z) * t;
}

void main() {
    vec2 uv = gl_FragCoord.xy / TargetSize;
    vec2 ndc = uv * 2.0 - 1.0;
    vec4 nearPoint = InvViewProj * vec4(ndc, -1.0, 1.0), farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 origin = nearPoint.xyz / nearPoint.w;
    vec3 dir = normalize(farPoint.xyz / farPoint.w - origin);
    float y0 = Origin.y + origin.y;

    float stormy = min(Storm.x, 1.0);
    float low = BASE_CEIL - LUMPS * 1.25 - MARGIN - DROOP * Storm.w * stormy;
    float high = TOP_FLOOR + HEAPS * 1.25 + MARGIN + (Storm.x * 1.03 + HEAPS * 1.25 * ROUGH + BULGE * STORM_BULGE + GIANT_BULGE) * stormy, near, far;
    if (abs(dir.y) < 1.0e-4) {
        if (y0 < low || y0 > high) discard;
        near = 0.0; far = REACH;
    } else {
        float ta = (low - y0) / dir.y, tb = (high - y0) / dir.y;
        near = max(min(ta, tb), 0.0); far = min(max(ta, tb), REACH);
    }
    float sceneDepth = texture(DepthSampler, uv).r;
    if (sceneDepth < 1.0) {
        vec4 scene = InvViewProj * vec4(ndc, sceneDepth * 2.0 - 1.0, 1.0);
        far = min(far, dot(scene.xyz / scene.w - origin, dir));
    }
    if (far <= near) discard;
    if (exp(-hazeDepth(y0, y0 + dir.y * near, near)) < 0.004) discard;

    float cosine = dot(dir, SunDir);
    float scatter = mix(phase(cosine, 0.55), phase(cosine, -0.25), 0.3);
    float glow = 1.0 + 0.7 * pow(max(cosine, 0.0), 4.0);
    float across = length(dir.xz);
    bool sunUp = SunLight.r + SunLight.g + SunLight.b > 0.003;
    vec3 start = vec3(Origin.x, 0.0, Origin.z) + origin;

    float transmittance = 1.0, cover = 0.0;
    vec3 light = vec3(0.0);
    float t = near, inStep = 0.0, lastT = -1.0, lastInside = 0.0, clear = 0.0;
    float sunThrough = -1.0;
    float stopAt = 0.06;
    float more = y0 > TOP_FLOOR ? 1.25 : 1.0;
    int steps = int(MaxSteps * more);
    float coarser = 1.0 / max(Quality, 0.25);
    for (int i = 0; i < steps && t < far; i++) {
        float tm = inStep > 0.0 ? t + 0.5 * min(inStep, far - t) : t;
        vec3 w = start + dir * tm;
        w.y = y0 + dir.y * tm;
        Footprint f = footprint(tm);
        float fp = f.blocks;
        vec4 map = deckMap(w.xz, f);
        float sw = swell(w.xz);
        vec3 storm = stormAt(w.xz, f);
        float top = topOf(map, sw, storm), base = baseOf(map, sw, storm);
        float bulge = bulgeOf(storm), margin = bulge + giantOf(storm, w.y) + CAULI + 3.0;
        float growing = min(max(1.0, fp * 2.0) * pow(1.3, min(clear, 14.0)), 30.0 + fp * 6.0);
        float gap = max(w.y - top, base - w.y) - margin;
        if (gap > 0.0) {
            if (inStep > 0.0) { t += min(inStep, far - t); inStep = 0.0; continue; }
            lastT = t; lastInside = -gap - margin;
            float safe = gap / (abs(dir.y) + (2.0 + 2.2 * stormy) * across), go = max(safe, growing);
            if (go > safe) {
                float looks = min(ceil((go - safe) / 16.0), 8.0);
                for (float k = 1.0; k <= looks; k += 1.0) {
                    float s = t + safe + (go - safe) * k / looks;
                    vec3 p = start + dir * s;
                    p.y = y0 + dir.y * s;
                    Footprint fs = footprint(s);
                    vec4 there = deckMap(p.xz, fs);
                    vec3 stormThere = stormAt(p.xz, fs);
                    float reachThere = bulgeOf(stormThere) + giantOf(stormThere, p.y) + CAULI + 3.0 + 0.1 * Storm.x;
                    if (max(p.y - topOf(there, sw, stormThere), baseOf(there, sw, stormThere) - p.y) <= reachThere) {
                        go = safe + (go - safe) * k / looks;
                        break;
                    }
                }
            }
            t += go;
            clear += 1.0;
            continue;
        }
        vec4 coarse = coarseAt(w, f, 0.0);
        float puff;
        vec2 inside2 = insideOf(w, top, base, coarse, f, 0.0, bulge, giantAt(w, storm, f, 0.0), puff);
        float inside = min(inside2.x, inside2.y);
        if (inStep == 0.0) {
            if (inside <= 0.0) {
                lastT = t; lastInside = inside;
                float least = w.y > 0.5 * (BASE_CEIL + TOP_FLOOR) ? 0.75 + max(min(fp * 5.0, 3.0), fp * 2.0) : 0.75 + fp * 5.0;
                t += max(-inside / (abs(dir.y) + (3.0 + 1.5 * stormy) * across),
                        min(min(growing, max(0.75, fp * 2.0) * pow(1.3, min(clear, 14.0))), max(least, -inside * 0.8)));
                clear += 1.0;
                continue;
            }
            if (lastT >= 0.0) {
                float outside = lastT, within = t, fromOutside = lastInside, fromWithin = inside, here = 0.0, guess = t;
                float atOutside = lastInside, atWithin = inside;
                vec3 e = vec3(0.0);
                for (int k = 0; k < 5; k++) {
                    guess = k < 2 ? 0.5 * (outside + within) : mix(outside, within, clamp(fromOutside / (fromOutside - fromWithin), 0.02, 0.98));
                    e = start + dir * guess;
                    e.y = y0 + dir.y * guess;
                    here = insideAt(e, footprint(guess), 0.0);
                    if (here > 0.0) { within = guess; fromWithin = here; atWithin = here; if (k >= 2) fromOutside *= 0.5; }
                    else { outside = guess; fromOutside = here; atOutside = here; if (k >= 2) fromWithin *= 0.5; }
                }
                t = mix(outside, within, clamp(atOutside / (atOutside - atWithin), 0.0, 1.0));
            } else stopAt = 0.025;
            sunThrough = -1.0;
            inStep = max(0.6, fp * 0.8) * coarser;
            lastT = -1.0;
            clear = 0.0;
            continue;
        }
        float span = min(inStep, far - t);
        float band = pocketBand(w.y);
        float masses = coarse.g, patches = 0.5, nearby = 1.0 - smoothstep(2.5, 3.5, fp);
        if (band > 0.01 && nearby > 0.0) {
            vec4 close = textureLod(VolumeSampler, w / FINE, max(f.level - 2.0, 0.0));
            patches = mix(0.5, close.r, nearby);
            masses = mix(coarse.g, mix(coarse.g, close.g, 0.6) + (close.r - 0.5) * 0.16, nearby);
        }
        float deep = band * smoothstep(10.0, 22.0, inside2.x) * smoothstep(28.0, 45.0, inside2.y);
        float d = smoothstep(0.0, max(2.5, fp * 1.2), inside) * (1.0 - deep * smoothstep(0.5, 0.6, masses))
                * mix(1.0, 0.35 + 0.65 * smoothstep(0.2, 0.8, patches), deep);
        if (d > 0.003) {
            float sigma = d * mix(SIGMA_DEEP, SIGMA_EDGE, max(1.0 - smoothstep(8.0, 26.0, inside), 0.3 * band));
            float depth = max(inside2.x, 0.0);
            float column = max(top - w.y, 0.0);
            float h = clamp((w.y - base) / max(top - base, 1.0), 0.0, 1.0);
            float bulging = rounded(coarse.r);
            vec3 lower = BaseLight * clamp(1.35 - 0.0045 * column, mix(0.4, 0.1, storm.y), 1.1) * (0.8 + 0.5 * map.a) * mix(1.15, 0.78, bulging)
                    * mix(1.1, 0.88, puff) * glow;
            vec3 diffuse = mix(lower, BaseLight, smoothstep(0.08, 0.5, h));
            if (band > 0.01) {
                float overhead = coarseAt(w + vec3(0.0, 14.0, 0.0), f, 0.0).g, underneath = coarseAt(w - vec3(0.0, 14.0, 0.0), f, 0.0).g;
                diffuse *= (1.0 + band * (0.5 * smoothstep(0.45, 0.65, overhead) - 0.35 * smoothstep(0.45, 0.65, underneath)))
                        * mix(1.0, mix(0.55, 1.12, smoothstep(0.1, 0.5, masses)) * (1.15 - 0.3 * smoothstep(0.2, 0.8, patches)), band);
            }
            float tops = 1.0 - smoothstep(4.0, 32.0, depth);
            float fromPuffs = 0.55 - 0.3 * stormy;
            float openness = mix(0.6, 1.1, clamp(bulging * (1.0 - fromPuffs) + puff * fromPuffs, 0.0, 1.0)) * (1.0 - 0.4 * map.b);
            if (Storm.x > 0.0) openness *= (1.0 - 0.5 * storm.z) * mix(1.0, 0.45, smoothstep(0.0, 0.7 * Storm.x, top - w.y) * smoothstep(0.0, 0.25 * Storm.x, storm.x));
            diffuse = mix(diffuse, TopLight * openness, tops);
            vec3 open = SkyLight * openness * (1.0 - 0.6 * map.b) * exp(-depth * 0.07)
                    + GroundLight * (1.0 - 0.5 * map.a) * exp(-max(inside2.y, 0.0) * 0.08);
            vec3 sun = vec3(0.0);
            if (sunUp && depth < 28.0) {
                if (transmittance > 0.25 || sunThrough < 0.0 || inside < 6.0) {
                    float tau = 3.5 * solidAt(w + SunDir * 3.0, f, true, true) + 6.0 * solidAt(w + SunDir * 8.5, f, true, false)
                            + 10.0 * solidAt(w + SunDir * 18.0, f, true, false) + 24.0 * solidAt(w + SunDir * 38.0, f, false, false);
                    if (Storm.x > 0.0) tau += 40.0 * solidAt(w + SunDir * 80.0, f, false, false) + 80.0 * solidAt(w + SunDir * 160.0, f, false, false)
                            + 140.0 * solidAt(w + SunDir * 300.0, f, false, false);
                    tau *= SIGMA_EDGE;
                    float soft = mix(0.38, 0.2, stormy);
                    sunThrough = (1.0 - soft) * exp(-tau) + soft * exp(-0.18 * tau);
                }
                sun = SunLight * sunThrough * scatter * (1.0 - 0.3 * map.b) * (1.0 - smoothstep(20.0, 28.0, depth));
                if (Storm.x > 0.0) sun *= mix(mix(STORM_SEA, 1.0, smoothstep(0.0, 0.5 * Storm.x, w.y - TOP_FLOOR - 0.5 * HEAPS)), 1.0, Calm * (1.0 - smoothstep(0.0, 0.6, storm.y)));
            }
            vec3 flashes = vec3(0.0);
            if (Storm.x > 0.0) {
                vec3 here = vec3(w.x - Origin.x, w.y, w.z - Origin.z);
                float relief = mix(1.25, 0.75, clamp(bulging * 0.6 + puff * 0.4, 0.0, 1.0));
                for (int k = 0; k < 4; k++) {
                    vec4 lit = FlashLights[k];
                    if (lit.r + lit.g + lit.b <= 0.0) continue;
                    vec4 place = FlashPlaces[k];
                    vec3 toFlash = place.xyz - here;
                    float away = length(toFlash), ratio = away / max(place.w, 1.0);
                    float fall = 1.0 / (1.0 + ratio * ratio + 0.12 * ratio * ratio * ratio * ratio);
                    if (fall < 0.015) continue;
                    vec3 toward = toFlash / max(away, 1.0);
                    float between = 0.5 * (cloudAt(w + toward * min(away * 0.3, 45.0), f) + cloudAt(w + toward * min(away * 0.7, 140.0), f));
                    flashes += lit.rgb * fall * mix(1.5, 0.55, between) * relief;
                }
                flashes = 1.2 * (1.0 - exp(-flashes / 1.2));
            }
            vec3 source = (sun + diffuse + open + flashes) * ALBEDO;
            float hazed = exp(-hazeDepth(y0, w.y, tm));
            float haze = (1.0 - smoothstep(0.7 * REACH, REACH, tm)) * mix(hazed, 1.0, HazeLight.a);
            source = mix(source, mix(HazeLight.rgb, source, hazed), HazeLight.a);
            float absorb = 1.0 - exp(-sigma * span);
            light += transmittance * haze * absorb * source;
            cover += transmittance * haze * absorb;
            transmittance *= 1.0 - absorb;
            float stopHere = inside > 6.0 ? mix(stopAt, 0.025, band) : 0.003;
            if (transmittance < stopHere) {
                float rest = transmittance * haze;
                light += rest * source;
                cover += rest;
                break;
            }
        }
        t += span;
        if (inside < 0.0) {
            inStep = 0.0;
            lastT = tm; lastInside = inside;
        } else {
            float further = 2.5 * smoothstep(8.0, 24.0, inside) * (1.0 - band);
            inStep = min(inStep * 1.35, max(2.5 + further, tm * 0.02 + fp * 2.0) * coarser);
        }
    }
    if (cover < 0.003) discard;
    vec3 shown = light / cover;
    float peak = max(shown.r, max(shown.g, shown.b));
    if (peak > 0.75) shown *= (0.75 + 0.25 * (1.0 - exp((0.75 - peak) * 4.0))) / peak;
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4((shown + grain / 255.0) * cover, cover) * Fade;
}
