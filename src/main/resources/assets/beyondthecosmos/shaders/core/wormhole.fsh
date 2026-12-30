#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;

uniform vec4 ColorModulator;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 MouthCenter;
uniform float MouthRadius;
uniform mat3 MouthFrame;
uniform mat3 ViewToFar;
uniform vec3 LightDir;
uniform vec2 ScreenSize;
uniform float Cube;
uniform float Behind;

in vec3 viewPosition;
out vec4 fragColor;

const float RING = 1.55;

mat4 toClip;

vec3 farSky(vec3 dir) {
    vec3 a = abs(dir);
    if (a.x >= a.y && a.x >= a.z) {
        if (dir.x > 0.0) return texture(Sampler0, vec2(dir.z, dir.y) / a.x * 0.5 + 0.5).rgb;
        return texture(Sampler1, vec2(-dir.z, dir.y) / a.x * 0.5 + 0.5).rgb;
    }
    if (a.y >= a.z) {
        if (dir.y > 0.0) return texture(Sampler2, vec2(dir.x, dir.z) / a.y * 0.5 + 0.5).rgb;
        return texture(Sampler3, vec2(dir.x, -dir.z) / a.y * 0.5 + 0.5).rgb;
    }
    if (dir.z > 0.0) return texture(Sampler4, vec2(-dir.x, dir.y) / a.z * 0.5 + 0.5).rgb;
    return texture(Sampler5, vec2(dir.x, dir.y) / a.z * 0.5 + 0.5).rgb;
}

vec2 screenAt(vec3 dir) {
    vec4 clip = toClip * vec4(dir, 1.0);
    return clip.xy / clip.w * 0.5 + 0.5;
}

bool onScreen(vec3 dir) {
    if (dir.z >= -1e-4) return false;
    vec2 uv = screenAt(dir);
    return uv.x >= -0.001 && uv.x <= 1.001 && uv.y >= -0.001 && uv.y <= 1.001;
}

vec4 thisSide(vec3 dir, out float seen) {
    seen = 0.0;
    if (Behind < 0.5 || !onScreen(dir)) return vec4(0.0);
    seen = 1.0;
    return texture(Sampler6, clamp(screenAt(dir), 0.0, 1.0));
}

float turnOnScreen(vec3 d, vec3 u, float want) {
    if (want <= 0.0) return 0.0;
    float reach = want * 1.34;
    if (onScreen(d * cos(reach) + u * sin(reach))) return want;
    float lo = 0.0, hi = reach;
    for (int i = 0; i < 14; i++) {
        float mid = 0.5 * (lo + hi);
        if (onScreen(d * cos(mid) + u * sin(mid))) lo = mid;
        else hi = mid;
    }
    return min(want, 0.75 * lo);
}

vec4 bentSky(vec3 d, vec3 u, float pull, float rim, vec4 here) {
    float turn = turnOnScreen(d, u, pull), seen;
    vec4 sky = thisSide(normalize(d * cos(turn) + u * sin(turn)), seen);
    sky = mix(here, sky, seen);
    sky.rgb += vec3(0.75, 0.85, 1.0) * 0.55 * rim;
    return sky;
}

vec3 turnToward(vec3 v, vec3 t, float angle) {
    vec3 k = cross(v, t);
    float kl = length(k);
    if (kl < 1e-7) return v;
    k /= kl;
    return v * cos(angle) + cross(k, v) * sin(angle);
}

void main() {
    toClip = ProjMat * ModelViewMat;
    vec3 d = normalize(viewPosition);
    float drawn;
    vec4 here = thisSide(d, drawn);
    vec4 colour;
    if (Cube < 0.5) {
        float cl = length(MouthCenter);
        vec3 ch = MouthCenter / cl;
        float cosA = dot(d, ch);
        float sinA = sqrt(max(1.0 - cosA * cosA, 0.0));
        float b = cl * sinA / MouthRadius;
        float fw = max(fwidth(b), 1e-5);
        float ahead = step(0.0, cosA);
        float near = mix(cl / MouthRadius, b, ahead);
        if (near >= RING) discard;
        if (drawn < 0.5 && (ahead < 0.5 || b >= 1.0 + fw)) discard;
        vec3 t = (d - ch * cosA) / max(sinA, 1e-7);
        float a = atan(sinA, cosA);
        float bend = 3.14159265 * pow(min(b, 1.0), 4.0);
        vec3 far = ch * cos(a + bend) + t * sin(a + bend);
        vec3 inside = farSky(normalize(ViewToFar * far));
        float hitAt = cl * cosA - sqrt(max(MouthRadius * MouthRadius - cl * cl * sinA * sinA, 0.0));
        vec3 normal = normalize(d * hitAt - MouthCenter);
        float glint = pow(max(dot(reflect(d, normal), normalize(LightDir)), 0.0), 2400.0);
        inside += vec3(0.55, 0.66, 0.82) * 0.10 * pow(min(b, 1.0), 10.0) + vec3(1.0, 0.97, 0.9) * 0.55 * glint;
        float pull = 0.32 / pow(max(near, 1.0), 6.0) * (1.0 - smoothstep(1.0, RING, near)) * 0.5 * (1.0 + cosA);
        float rim = exp(-pow((b - 1.0) / 0.012, 2.0)) * smoothstep(0.0, 0.05, cosA);
        vec4 ring = bentSky(d, ch * sinA - t * cosA, pull, rim, here);
        float inWeight = (1.0 - smoothstep(1.0 - fw, 1.0 + fw, b)) * ahead;
        colour = mix(ring, vec4(inside, 1.0), inWeight);
    } else {
        vec3 ro = -(MouthFrame * MouthCenter) / MouthRadius;
        vec3 rd = normalize(MouthFrame * d);
        vec3 inv = 1.0 / (rd + vec3(1e-9));
        vec3 t0 = (-1.0 - ro) * inv, t1 = (1.0 - ro) * inv;
        vec3 tmin = min(t0, t1), tmax = max(t0, t1);
        float tn = max(max(tmin.x, tmin.y), tmin.z), tf = min(min(tmax.x, tmax.y), tmax.z);
        float hit = step(tn, tf) * step(0.0, tf);
        float tc = max(-dot(ro, rd), 0.0);
        vec3 pc = ro + rd * tc;
        vec3 q = abs(pc) - vec3(1.0);
        float off = length(max(q, vec3(0.0))) + min(max(q.x, max(q.y, q.z)), 0.0);
        if (hit < 0.5 && (off >= RING - 1.0 || drawn < 0.5)) discard;
        vec3 inside = vec3(0.0);
        if (hit > 0.5) {
            vec3 p = ro + rd * tn;
            vec3 face = step(vec3(tn - 1e-5), tmin);
            vec3 n = -sign(rd) * face;
            vec3 across = p * (vec3(1.0) - face);
            float b = max(abs(across.x), max(abs(across.y), abs(across.z)));
            float bend = 3.14159265 * pow(min(b, 1.0), 4.0);
            vec3 farCube = turnToward(rd, normalize(across + vec3(1e-7)), bend);
            inside = farSky(normalize(ViewToFar * (transpose(MouthFrame) * farCube)));
            vec3 ap = abs(p);
            float most = max(ap.x, max(ap.y, ap.z)), least = min(ap.x, min(ap.y, ap.z));
            float edge = 1.0 - (ap.x + ap.y + ap.z - most - least);
            float glint = pow(max(dot(reflect(d, transpose(MouthFrame) * n), normalize(LightDir)), 0.0), 2400.0);
            inside += vec3(0.55, 0.66, 0.82) * 0.10 * pow(b, 10.0) + vec3(0.8, 0.9, 1.0) * 0.45 * exp(-edge / 0.012)
                    + vec3(1.0, 0.97, 0.9) * 0.55 * glint;
        }
        vec3 toMiddle = normalize(-ro);
        float cosM = dot(rd, toMiddle);
        float pull = 0.32 / pow(max(1.0 + off, 1.0), 6.0) * (1.0 - smoothstep(0.0, RING - 1.0, off)) * 0.5 * (1.0 + cosM);
        vec3 m = transpose(MouthFrame) * toMiddle;
        vec3 u = m - d * dot(m, d);
        u /= max(length(u), 1e-7);
        float rim = exp(-pow(max(off, 0.0) / 0.012, 2.0)) * (1.0 - hit) * smoothstep(0.0, 0.05, cosM);
        vec4 ring = bentSky(d, u, pull, rim, here);
        colour = mix(ring, vec4(inside, 1.0), hit);
    }
    fragColor = mix(here, colour, mix(1.0, ColorModulator.a, drawn));
}
