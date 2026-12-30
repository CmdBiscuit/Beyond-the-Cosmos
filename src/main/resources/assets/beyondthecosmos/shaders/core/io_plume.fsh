#version 150

uniform vec4 ColorModulator;
uniform vec3 BoxMin;
uniform vec3 BoxMax;
uniform vec3 Base;
uniform vec3 Shape;
uniform float Kind;
uniform float Scale;
uniform float Seed;
uniform float Time;
uniform vec3 SunDir;
uniform float Light;
uniform float Night;
uniform mat4 InvViewProj;
uniform vec2 TargetSize;
uniform sampler2D DepthSampler;
uniform vec3 Curve;
uniform float Horizon;

in vec3 viewPosition;
out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float density(vec3 p, out float rim, out float glow) {
    float height = Shape.x, reach = Shape.y;
    rim = 0.0;
    glow = 0.0;
    float y = p.y;
    if (y < -3.0 || y > height * 1.15) return 0.0;
    float r = length(p.xz);
    if (r > reach * 1.12) return 0.0;
    float u = r / reach;
    float h = clamp(y / height, 0.0, 1.2);
    float dome = height * (1.0 - u * u);
    float thick = height * (0.05 + 0.12 * u) * mix(1.0, 1.5, Kind);
    float below = (dome - y) / thick;
    float above = (y - dome) / (thick * 0.45);
    float shell = exp(-below * below);
    if (y > dome) shell = exp(-above * above);
    float width = reach * (0.025 + 0.09 * h) * mix(1.0, 1.5, Kind);
    float q = r / width;
    float column = exp(-q * q) * (1.0 - smoothstep(0.7, 1.05, h)) * mix(0.5, 1.15, Kind);
    float fill = 0.1 * (1.0 - u) * (1.0 - step(dome, y)) * smoothstep(0.0, 0.25, h);
    float edge = (u - 0.93) / 0.07;
    float streaks = noise(vec3(atan(p.z, p.x) * 20.0 + Seed, (y + Time * height * 0.025) * (9.0 / height), Seed * 0.37));
    float curtain = exp(-edge * edge) * (1.0 - smoothstep(0.04, 0.55, h)) * (0.3 + 1.0 * streaks);
    vec3 flow = vec3(p.x, y - Time * height * 0.012, p.z) * (7.0 / reach);
    float billow = 0.35 + 1.15 * (0.6 * noise(flow + vec3(Seed)) + 0.4 * noise(flow * 2.7 + vec3(Seed * 1.7)));
    float rho = (shell * 0.9 + column + fill + curtain * 0.8) * billow;
    rim = clamp(u * shell * 1.3 + curtain * 0.6, 0.0, 1.0);
    float v = length(vec3(p.x, max(p.y, 0.0) * 0.5, p.z)) / (reach * 0.01 + 5.0);
    glow = exp(-v * v) * (0.75 + 0.25 * noise(vec3(Time * 3.0, Seed, 0.0)));
    vec3 w = p * Scale + Base;
    float side = min(min(w.x - BoxMin.x, BoxMax.x - w.x), min(w.z - BoxMin.z, BoxMax.z - w.z)) / Scale;
    return (rho * Shape.z + glow * 0.6) * smoothstep(0.0, reach * 0.06, side);
}

void main() {
    vec2 uv = gl_FragCoord.xy / TargetSize;
    vec2 ndc = uv * 2.0 - 1.0;
    vec4 nearPoint = InvViewProj * vec4(ndc, -1.0, 1.0), farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 origin = nearPoint.xyz / nearPoint.w;
    vec3 dir = normalize(farPoint.xyz / farPoint.w - origin);
    vec3 inv = 1.0 / dir;
    vec3 t0 = (BoxMin - origin) * inv, t1 = (BoxMax - origin) * inv;
    vec3 tmin = min(t0, t1), tmax = max(t0, t1);
    float near = max(max(max(tmin.x, tmin.y), tmin.z), 0.0);
    float far = min(min(tmax.x, tmax.y), tmax.z);
    float sceneDepth = texture(DepthSampler, uv).r;
    if (sceneDepth < 1.0) {
        vec4 scene = InvViewProj * vec4(ndc, sceneDepth * 2.0 - 1.0, 1.0);
        far = min(far, dot(scene.xyz / scene.w - origin, dir));
    } else if (Curve.x > 0.0) {
        float a = dot(dir.xz, dir.xz) * Curve.x;
        float disc = dir.y * dir.y + 4.0 * a * Horizon;
        if (dir.y < 0.0 && disc >= 0.0) far = min(far, -2.0 * Horizon / (sqrt(disc) - dir.y) * Scale);
    }
    if (far <= near) discard;

    int steps = 56;
    float dt = (far - near) / float(steps);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float g = 0.6, cosTheta = dot(dir, SunDir);
    float forward = (1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * cosTheta, 1.5) * (1.0 - g) * (1.0 - g) / (1.0 + g);
    vec3 gas = mix(vec3(0.74, 0.84, 1.0), vec3(1.0, 0.96, 0.8), Kind);
    vec3 rose = vec3(0.98, 0.7, 0.6);
    vec3 lava = vec3(1.0, 0.42, 0.1);
    float transmittance = 1.0;
    vec3 light = vec3(0.0);
    for (int i = 0; i < steps; i++) {
        float t = near + (float(i) + jitter) * dt;
        vec3 q = (origin + dir * t) / Scale;
        float d = length(q.xz);
        q.y += max(0.0, (d * d - Curve.y * Curve.y * (1.0 - smoothstep(Curve.y, Curve.y + Curve.z, d))) * Curve.x);
        vec3 p = q - Base / Scale;
        float rim, glow;
        float rho = density(p, rim, glow);
        if (rho <= 0.002) continue;
        float absorb = 1.0 - exp(-rho * (dt / Scale) * 0.006);
        float lit = Light * (0.4 + 1.1 * forward) + Night;
        vec3 colour = mix(gas, rose, rim * (1.0 - Kind) * 0.6) * lit;
        colour = mix(colour, lava * 1.6, clamp(glow * 1.4, 0.0, 1.0));
        light += transmittance * absorb * colour;
        transmittance *= 1.0 - absorb;
        if (transmittance < 0.02) break;
    }
    float alpha = 1.0 - transmittance;
    if (alpha < 0.003) discard;
    fragColor = vec4(light / alpha, alpha) * ColorModulator;
}
