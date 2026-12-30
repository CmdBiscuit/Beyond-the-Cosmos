#version 150

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 InvViewProj;
uniform vec2 TargetSize;
uniform sampler2D DepthSampler;
uniform float FogEnd;

uniform vec3 Wave;
uniform vec2 Widths;
uniform float Seconds;
uniform float EyeZ;
uniform float Underwater;
uniform float Spray;
uniform float Flat;
uniform vec3 LightDir;
uniform vec3 LightColour;
uniform vec3 SkyColour;
uniform vec3 Water;
uniform float Ambient;
uniform vec2 Reach;

out vec4 fragColor;

const float CLEAR = 14.0;
const float CLEAR_IN = 18.0;
const float SEA_FLOOR = 0.6;
const float MIN_RISE = 0.5;
const float WATER_INDEX = 1.333;

uvec3 pcg3d(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return v;
}
float hash1(vec3 p) { return float(pcg3d(uvec3(ivec3(floor(p)) + ivec3(1048576))).x) * (1.0 / 4294967295.0); }
float vnoise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float a = hash1(i), b = hash1(i + vec3(1.0, 0.0, 0.0)), c = hash1(i + vec3(0.0, 1.0, 0.0)), d = hash1(i + vec3(1.0, 1.0, 0.0));
    float e = hash1(i + vec3(0.0, 0.0, 1.0)), g = hash1(i + vec3(1.0, 0.0, 1.0)), k = hash1(i + vec3(0.0, 1.0, 1.0)), l = hash1(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(a, b, u.x), mix(c, d, u.x), u.y), mix(mix(e, g, u.x), mix(k, l, u.x), u.y), u.z);
}
float fbm(vec3 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 3; i++) { s += a * vnoise(p); p = p * 2.03 + vec3(1.7, 9.2, 4.1); a *= 0.5; }
    return s / 0.875;
}

float widthAt(float ahead) { return mix(Widths.y, Widths.x, step(0.0, ahead)); }
float heightAt(float ahead) { float s = ahead / widthAt(ahead); return Wave.z * exp(-s * s); }
float slopeAt(float ahead) { float w = widthAt(ahead); float s = ahead / w; return -2.0 * s / w * Wave.z * exp(-s * s); }
float above(vec3 p) { return p.y - Wave.y - heightAt(Wave.x + p.x); }
bool inWater(vec3 p) { return above(p) < 0.0 && heightAt(Wave.x + p.x) > MIN_RISE; }

float riseAlong(float dx, float a1, float a2) {
    if (dx < 0.0) {
        if (a2 > 0.0) return dx * slopeAt(clamp(Widths.x * 0.70710678, max(a1, 0.0), a2));
        return max(dx * slopeAt(a1), dx * slopeAt(a2));
    }
    if (a1 < 0.0) return dx * slopeAt(clamp(-Widths.y * 0.70710678, a1, min(a2, 0.0)));
    return max(dx * slopeAt(a1), dx * slopeAt(a2));
}
float safeStep(vec3 origin, vec3 dir, float t, float f, float want) {
    float a1 = Wave.x + origin.x + dir.x * t, a2 = a1 + dir.x * want;
    float side = step(0.0, f) * 2.0 - 1.0;
    float closing = riseAlong(side * dir.x, min(a1, a2), max(a1, a2)) - side * dir.y;
    if (closing <= 1.0e-6) return want;
    return min(want, abs(f) / closing);
}

vec2 between(float o, float d, float lo, float hi) {
    float dd = max(abs(d), 1.0e-7) * (step(0.0, d) * 2.0 - 1.0);
    float t0 = (lo - o) / dd, t1 = (hi - o) / dd;
    return vec2(min(t0, t1), max(t0, t1));
}
float depthOf(vec3 p) {
    vec4 clip = ProjMat * ModelViewMat * vec4(p, 1.0);
    return clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
}

vec3 skyToward(vec3 r) {
    vec3 up = SkyColour * (1.0 - 0.22 * max(r.y, 0.0));
    vec3 down = Water * 0.45 * Ambient + SkyColour * 0.1;
    vec3 sky = mix(down, up, smoothstep(-0.06, 0.06, r.y));
    float toward = max(dot(r, LightDir), 0.0);
    return sky + LightColour * (0.3 * pow(toward, 8.0) + 1.4 * pow(toward, 140.0) + 5.0 * pow(toward, 1400.0));
}

vec3 rippled(vec3 n, float ahead, float along, float dist, float strength) {
    float keep = strength * (1.0 - smoothstep(80.0, 450.0, dist));
    if (keep < 0.002) return n;
    float e = 0.25;
    vec3 q = vec3(ahead * 0.3, along * 0.3, Seconds * 0.7);
    float n0 = vnoise(q), nx = vnoise(q + vec3(e, 0.0, 0.0)), nz = vnoise(q + vec3(0.0, e, 0.0));
    vec3 r = q * 2.7 + vec3(3.1, 7.7, Seconds * 0.6);
    float m0 = vnoise(r), mx = vnoise(r + vec3(e, 0.0, 0.0)), mz = vnoise(r + vec3(0.0, e, 0.0));
    vec2 grad = vec2(nx - n0, nz - n0) * (0.3 / e) + vec2(mx - m0, mz - m0) * (0.3 * 2.7 * 0.35 / e);
    return normalize(n - vec3(grad.x, 0.0, grad.y) * 0.12 * keep);
}

float foamAt(float ahead, float along, float over, float crest, float dist) {
    float front = step(0.0, ahead);
    float n1 = fbm(vec3(ahead * 0.045, along * 0.03, Seconds * 0.2));
    float top = smoothstep(0.86, 0.95, crest + 0.1 * (n1 - 0.5));
    float face = front * smoothstep(0.15, 0.5, crest) * (1.0 - smoothstep(0.93, 0.99, crest));
    float rising = over + Seconds * 6.0;
    float streak = fbm(vec3(along * 0.05, rising * 0.009, ahead * 0.004 + 3.7));
    float mottle = vnoise(vec3(along * 0.23, rising * 0.06, ahead * 0.02 + 9.1));
    float streaks = smoothstep(0.62, 0.8, streak) * (0.25 + 0.75 * mottle) * (0.45 + 0.55 * smoothstep(0.35, 0.85, crest)) * 0.8;
    float foot = front * smoothstep(0.0008, 0.01, crest) * (1.0 - smoothstep(0.05, 0.14, crest));
    float grain = vnoise(vec3(ahead * 0.45 - Seconds * 2.0, along * 0.4, Seconds * 1.3));
    float churn = 0.75 * fbm(vec3(ahead * 0.09 - Seconds * 0.55, along * 0.08, Seconds * 0.45)) + 0.25 * grain;
    float back = (1.0 - front) * smoothstep(0.06, 0.4, crest) * (1.0 - smoothstep(0.82, 0.92, crest));
    float lace = 1.0 - abs(2.0 * vnoise(vec3(ahead * 0.035, along * 0.035, Seconds * 0.08)) - 1.0);
    float foam = max(max(top * (0.75 + 0.25 * n1), face * streaks),
                     max(foot * smoothstep(0.34, 0.6, churn) * (0.7 + 0.3 * grain), back * smoothstep(0.9, 0.975, lace) * 0.75));
    float share = max(max(top * 0.8, face * 0.12), max(foot * 0.45, back * 0.08));
    return mix(foam, share, smoothstep(500.0, 2500.0, dist));
}

vec3 murkToward(vec3 d, float light) { return Water * light * (0.78 + 0.22 * d.y + 0.21 * min(d.y, 0.0)); }

vec4 fromWithin(vec3 origin, vec3 dir, float sceneT) {
    float overEye = Wave.y + heightAt(Wave.x);
    float light = Ambient * (0.1 + 0.9 * exp(-max(overEye, 0.0) / 32.0));
    vec3 murk = murkToward(dir, light);
    float limit = min(sceneT, 6.0 * CLEAR_IN);
    float t = 0.0, before = 0.0, exitT = -1.0, stride = 0.25;
    for (int i = 0; i < 64; i++) {
        float f = above(origin + dir * t);
        if (f > 0.0) {
            float a = before, b = t;
            for (int j = 0; j < 10; j++) {
                float m = 0.5 * (a + b);
                if (above(origin + dir * m) > 0.0) b = m;
                else a = m;
            }
            exitT = b;
            break;
        }
        before = t;
        stride = max(safeStep(origin, dir, t, f, 2.0 * stride), 0.1);
        t += stride;
        if (t >= limit) break;
    }
    if (exitT < 0.0) {
        float through = exp(-limit / CLEAR_IN);
        return vec4(murk * (1.0 - through), 1.0 - through);
    }
    vec3 p = origin + dir * exitT;
    float ahead = Wave.x + p.x;
    vec3 n = rippled(normalize(vec3(-slopeAt(ahead), 1.0, 0.0)), ahead, p.z + EyeZ, exitT, 1.0);
    float cosIn = dot(dir, n);
    float sinOut2 = WATER_INDEX * WATER_INDEX * (1.0 - cosIn * cosIn);
    vec3 surface = murkToward(reflect(dir, n), light);
    if (cosIn > 0.0 && sinOut2 < 1.0) {
        float cosOut = sqrt(1.0 - sinOut2);
        float fresnel = 0.02 + 0.98 * pow(1.0 - cosOut, 5.0);
        vec3 outward = normalize(dir * WATER_INDEX + n * (cosOut - WATER_INDEX * cosIn));
        float toward = max(dot(outward, LightDir), 0.0);
        vec3 seen = SkyColour * (0.85 + 0.3 * max(outward.y, 0.0)) + LightColour * (0.4 * pow(toward, 6.0) + 2.5 * pow(toward, 120.0));
        surface = mix(seen, surface, fresnel);
    }
    float through = exp(-exitT / CLEAR_IN);
    return vec4(murk * (1.0 - through) + surface * through, 1.0);
}

void main() {
    vec2 uv = gl_FragCoord.xy / TargetSize;
    vec2 ndc = uv * 2.0 - 1.0;
    vec4 nearPoint = InvViewProj * vec4(ndc, -1.0, 1.0), farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 origin = nearPoint.xyz / nearPoint.w;
    vec3 dir = normalize(farPoint.xyz / farPoint.w - origin);
    float sceneRaw = texture(DepthSampler, uv).r;
    float sceneT = 1.0e9;
    if (sceneRaw < 1.0) {
        vec4 scene = InvViewProj * vec4(ndc, sceneRaw * 2.0 - 1.0, 1.0);
        vec3 at = scene.xyz / scene.w;
        if (Underwater > 0.5 || length(at) < FogEnd * 0.97) sceneT = dot(at - origin, dir);
    }
    if (Underwater > 0.5) {
        fragColor = fromWithin(origin, dir, sceneT);
        gl_FragDepth = 0.0;
        return;
    }

    float spread = sqrt(max(log(Wave.z / (MIN_RISE * 1.02)), 0.0));
    vec2 across = between(origin.x, dir.x, -Widths.y * spread - Wave.x, Widths.x * spread - Wave.x);
    vec2 up = between(origin.y, dir.y, Wave.y - SEA_FLOOR, Wave.y + Wave.z + 1.0);
    float tNear = max(max(across.x, up.x), 0.0);
    float slabOut = min(across.y, up.y);
    float tFar = min(slabOut, min(sceneT, Reach.y * 1.25));
    float hitT = -1.0;
    if (tFar > tNear) {
        float t = tNear, before = tNear, stride = 1.0;
        for (int i = 0; i < 160; i++) {
            vec3 p = origin + dir * t;
            float f = above(p);
            if (f < 0.0 && heightAt(Wave.x + p.x) > MIN_RISE) {
                float a = before, b = t;
                for (int j = 0; j < 12; j++) {
                    float m = 0.5 * (a + b);
                    if (inWater(origin + dir * m)) b = m;
                    else a = m;
                }
                hitT = b;
                break;
            }
            float least = 0.001 * t + 0.02;
            stride = max(safeStep(origin, dir, t, f, max(2.0 * stride, least)), least);
            before = t;
            t += stride;
            if (t > tFar) break;
        }
    }
    if (Flat > 0.5) {
        if (hitT < 0.0) discard;
        vec3 at = origin + dir * hitT;
        fragColor = vec4(1.0, 0.0, 1.0, 1.0) * smoothstep(MIN_RISE, 2.5, heightAt(Wave.x + at.x));
        gl_FragDepth = depthOf(at);
        return;
    }

    vec4 water = vec4(0.0);
    vec3 hit = vec3(0.0);
    float seenAt = 0.0;
    if (hitT >= 0.0) {
        hit = origin + dir * hitT;
        float ahead = Wave.x + hit.x, along = hit.z + EyeZ, over = hit.y - Wave.y;
        float h = heightAt(ahead), crest = h / Wave.z;
        seenAt = length(hit.xz);
        float limit = min(min(sceneT, slabOut), hitT + 6.0 * CLEAR);
        float t = hitT + 0.05, stride = 0.25;
        for (int i = 0; i < 48; i++) {
            if (t >= limit) break;
            float f = above(origin + dir * t);
            if (f > 0.0) break;
            stride = max(safeStep(origin, dir, t, f, 2.0 * stride), 0.2);
            t += stride;
        }
        float through = exp(-(min(t, limit) - hitT) / CLEAR);
        vec3 n = rippled(normalize(vec3(-slopeAt(ahead), 1.0, 0.0)), ahead, along, hitT, 0.6 + 0.4 * (1.0 - crest));
        float facing = clamp(dot(n, -dir), 0.0, 1.0);
        float fresnel = 0.02 + 0.98 * pow(1.0 - facing, 5.0);
        vec3 mirrored = skyToward(reflect(dir, n));
        float toLight = max(dot(dir, LightDir), 0.0);
        float lit = max(dot(n, LightDir), 0.0);
        float strength = dot(LightColour, vec3(0.3333));
        vec3 body = Water * 0.5 * (0.75 * Ambient + 0.35 * lit * strength) * (0.8 + 0.35 * crest)
                  + vec3(0.12, 0.42, 0.36) * (0.32 * Ambient * smoothstep(0.6, 0.97, crest))
                  + vec3(0.10, 0.46, 0.38) * LightColour * (pow(toLight, 4.0) * smoothstep(0.55, 0.98, crest) * 1.5);
        vec3 surface = fresnel * mirrored + (1.0 - fresnel) * (1.0 - through) * body;
        float left = (1.0 - fresnel) * through;
        float foam = foamAt(ahead, along, over, crest, seenAt);
        vec3 foamColour = vec3(0.90, 0.94, 0.94) * (0.72 * Ambient + 0.5 * lit * strength + 0.15 * toLight * strength);
        surface = mix(surface, foamColour, foam);
        left *= 1.0 - foam;
        float rise = mix(1.0, smoothstep(MIN_RISE, 2.5, h), through);
        water = vec4(surface, 1.0 - left) * rise;
    }

    vec4 spray = vec4(0.0);
    if (Spray > 0.0) {
        vec2 sx = between(origin.x, dir.x, -120.0 - Wave.x, 60.0 - Wave.x);
        vec2 sy = between(origin.y, dir.y, Wave.y + 0.55 * Wave.z, Wave.y + Wave.z + 60.0);
        float s0 = max(max(sx.x, sy.x), 0.0);
        float s1 = min(min(sx.y, sy.y), min(sceneT, Reach.y * 1.25));
        if (hitT >= 0.0) s1 = min(s1, hitT);
        if (s1 > s0) {
            float dt = (s1 - s0) / 10.0;
            float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
            vec3 mistLight = vec3(0.92, 0.95, 0.95) * 0.8 * Ambient + LightColour * (0.25 + 1.1 * pow(max(dot(dir, LightDir), 0.0), 6.0));
            float left = 1.0;
            vec3 sum = vec3(0.0);
            for (int i = 0; i < 10; i++) {
                vec3 q = origin + dir * (s0 + (float(i) + jitter) * dt);
                float a = Wave.x + q.x;
                float over = q.y - Wave.y - heightAt(a);
                if (over < 0.0) continue;
                float k = (a + 20.0) / 40.0;
                float rho = exp(-k * k) * exp(-over / 15.0) * Spray * Wave.z / 220.0;
                rho *= 0.35 + 0.9 * vnoise(vec3(a * 0.05 + Seconds * 0.8, q.y * 0.045 - Seconds * 0.3, (q.z + EyeZ) * 0.035));
                float absorb = 1.0 - exp(-rho * dt * 0.03);
                sum += left * absorb * mistLight;
                left *= 1.0 - absorb;
            }
            spray = vec4(sum, 1.0 - left);
            if (hitT < 0.0) seenAt = length((origin + dir * (0.5 * (s0 + s1))).xz);
        }
    }
    vec4 colour = vec4(spray.rgb + (1.0 - spray.a) * water.rgb, spray.a + (1.0 - spray.a) * water.a);
    if (hitT >= 0.0) {
        float mist = smoothstep(0.5 * FogEnd, 1.5 * FogEnd, seenAt) * exp(-max(hit.y - Wave.y, 0.0) / 18.0);
        colour.rgb = mix(colour.rgb, SkyColour * colour.a, mist);
    }
    float pale = 0.7 * (1.0 - exp(-seenAt / 1800.0));
    colour.rgb = mix(colour.rgb, SkyColour * colour.a, pale);
    float fade = 1.0 - smoothstep(Reach.x, Reach.y, seenAt);
    colour *= fade;
    if (colour.a < 0.002) discard;
    fragColor = colour;
    if (water.a * fade > 0.5) gl_FragDepth = depthOf(hit);
    else gl_FragDepth = sceneRaw;
}
