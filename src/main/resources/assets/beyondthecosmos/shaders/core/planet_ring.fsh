#version 150

uniform vec4 ColorModulator;
uniform vec3 RingCenter;
uniform vec3 RingNormal;
uniform vec3 SunDir;
uniform mat3 BodyFrame;
uniform float Radius;
uniform float Round;
uniform float Strength;

in vec3 viewPosition;
out vec4 fragColor;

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

void main() {
    vec3 ray = normalize(viewPosition);
    float facing = dot(ray, RingNormal);
    if (abs(facing) < 1.0e-5) discard;
    float t = dot(RingCenter, RingNormal) / facing;
    if (t <= 0.0) discard;
    vec3 at = ray * t - RingCenter;
    float r = length(at) / Radius;
    if (Round < 0.5) {
        vec3 own = abs(BodyFrame * at);
        r = max(own.x, max(own.y, own.z)) / Radius;
    }
    if (r < 1.26 || r > 3.2) discard;
    float hidden = planetHit(-RingCenter, ray);
    if (hidden > 0.0 && hidden < t) discard;
    if (planetHit(at, SunDir) > 0.0) discard;
    float beyond = step(1.806, r);
    float dust = smoothstep(1.70, 1.765, r) * (1.0 - smoothstep(1.800, 1.812, r))
            + 0.18 * smoothstep(1.27, 1.40, r) * (1.0 - smoothstep(1.66, 1.74, r))
            + beyond * (0.07 * (1.0 - smoothstep(1.81, 2.55, r)) + 0.03 * (1.0 - smoothstep(2.55, 3.15, r)));
    float onward = dot(ray, SunDir);
    float phase = pow(0.0225 / (1.7225 - 1.7 * onward), 1.5) + 0.004;
    float through = min(1.0 / abs(facing), 14.0);
    float light = Strength * dust * phase * through * 0.13;
    fragColor = vec4(1.0, 0.84, 0.70, min(light, 1.0)) * ColorModulator;
}
