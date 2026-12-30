#version 150

uniform vec4 ColorModulator;
uniform vec3 AtmoCenter;
uniform mat3 AtmoFrame;
uniform float HalfSize;
uniform float Thickness;
uniform vec3 SunDir;
uniform float Strength;
uniform vec3 AirColor;
uniform vec3 DuskColor;
uniform float Density;
uniform float Round;

in vec3 viewPosition;
out vec4 fragColor;

vec2 boxHit(vec3 o, vec3 d, float h) {
    vec3 inv = 1.0 / d;
    vec3 t0 = (-h - o) * inv, t1 = (h - o) * inv;
    vec3 tmin = min(t0, t1), tmax = max(t0, t1);
    return vec2(max(max(tmin.x, tmin.y), tmin.z), min(min(tmax.x, tmax.y), tmax.z));
}

vec2 sphereHit(vec3 o, vec3 d, float r) {
    float b = dot(o, d), c = dot(o, o) - r * r, h = b * b - c;
    if (h < 0.0) return vec2(1.0, -1.0);
    h = sqrt(h);
    return vec2(-b - h, -b + h);
}

vec2 hit(vec3 o, vec3 d, float r) {
    if (Round > 0.5) return sphereHit(o, d, r);
    return boxHit(o, d, r);
}

float aboveGround(vec3 p) {
    if (Round > 0.5) return length(p) - HalfSize;
    vec3 q = abs(p) - HalfSize;
    return length(max(q, 0.0)) + min(max(q.x, max(q.y, q.z)), 0.0);
}

void main() {
    vec3 d = normalize(AtmoFrame * viewPosition);
    vec3 o = AtmoFrame * (-AtmoCenter);
    vec2 air = hit(o, d, HalfSize + Thickness);
    float t0 = max(air.x, 0.0), t1 = air.y;
    vec2 ground = hit(o, d, HalfSize);
    if (ground.x < ground.y && ground.y > 0.0) t1 = min(t1, max(ground.x, 0.0));
    if (t1 <= t0) discard;

    const int STEPS = 32;
    float dt = (t1 - t0) / float(STEPS);
    vec3 light = vec3(0.0);
    vec3 sky = AirColor, dusk = DuskColor;
    for (int i = 0; i < STEPS; i++) {
        vec3 p = o + d * (t0 + (float(i) + 0.5) * dt);
        float height = max(aboveGround(p), 0.0) / Thickness;
        float density = exp(-5.5 * height) * (1.0 - smoothstep(0.8, 1.0, height));
        float sun = dot(normalize(p), SunDir);
        float day = clamp((sun + 0.06) / 0.32, 0.0, 1.0);
        day = day * day * (3.0 - 2.0 * day);
        float twilight = exp(-(sun - 0.02) * (sun - 0.02) / 0.012);
        vec3 colour = mix(sky, dusk, twilight * 0.6) * day;
        light += colour * density * dt;
    }
    vec3 glow = 1.0 - exp(-light / Thickness * Density);
    fragColor = vec4(glow, Strength) * ColorModulator;
}
