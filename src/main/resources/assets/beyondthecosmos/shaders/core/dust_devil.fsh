#version 150

uniform vec4 ColorModulator;
uniform vec3 BoxMin;
uniform vec3 BoxMax;
uniform vec3 Base;
uniform vec3 Shape;
uniform vec2 Lean;
uniform float Seed;
uniform float Time;
uniform vec3 DustColor;
uniform vec3 SunDir;
uniform float Light;
uniform vec4 FogColor;
uniform float FogStart;
uniform float FogEnd;
uniform mat4 InvViewProj;
uniform vec2 TargetSize;
uniform sampler2D DepthSampler;

in vec3 viewPosition;
out vec4 fragColor;

vec2 sunFlat;
float sunLow;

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

float density(vec3 p, out float debrisShare, out float sunlit) {
    float r0 = Shape.x, height = Shape.y;
    float h = p.y / height;
    debrisShare = 0.0;
    sunlit = 1.0;
    if (h < -0.06 || h > 1.0) return 0.0;
    float hc = clamp(h, 0.0, 1.0);
    vec2 axis = Lean * max(p.y, 0.0)
            + r0 * (0.3 + 1.4 * hc * hc) * vec2(sin(hc * 3.1 - Time * 0.8 + Seed), cos(hc * 2.3 - Time * 0.6 + Seed * 1.3));
    vec2 q = p.xz - axis;
    float d = length(q);
    float radius = r0 * (0.7 + hc + hc * hc * sqrt(hc));
    if (d > radius * 1.6 + r0 * 0.35 && (p.y > r0 * 5.0 || d > r0 * 5.5)) return 0.0;
    float turn = Time * 2.4 + p.y * 0.12;
    float c = cos(turn), s = sin(turn);
    vec2 rq = vec2(c * q.x - s * q.y, s * q.x + c * q.y);
    float churn = 0.6 * noise(vec3(rq * (0.8 / r0), p.y * 0.14 - Time * 0.8 + Seed))
            + 0.4 * noise(vec3(rq * (2.2 / r0), p.y * 0.4 - Time * 1.7 + Seed));
    float wallR = radius * (0.75 + 0.5 * churn);
    float u = (d - 0.62 * wallR) / (0.35 * wallR + 0.15 * r0), v = d / (0.6 * wallR);
    float tube = (exp(-u * u) + 0.5 * exp(-v * v)) * (1.3 - 0.8 * hc);
    float spiral = 0.25 + 0.375 * (1.0 + sin(3.0 * atan(q.y, q.x) + p.y * (2.0 / radius) - Time * 5.0));
    float top = (1.0 - smoothstep(0.55, 1.0, h + 0.25 * (churn - 0.5))) * (1.0 - smoothstep(0.9, 1.0, h));
    float dust = tube * top * smoothstep(-0.05, 0.05, h) * spiral * (0.1 + 1.6 * smoothstep(0.2, 0.8, churn));
    float k = d / (r0 * (2.3 + 0.4 * sin(Time * 0.6 + Seed)));
    float skirt = exp(-k * k) * exp(-max(p.y, 0.0) / (r0 * 1.2)) * smoothstep(-1.0, 0.5, p.y);
    float debris = skirt * 0.7 * smoothstep(0.15, 0.85, noise(vec3(rq * (0.6 / r0), p.y * 0.3 - Time * 0.9 + Seed * 0.7)));
    float outer = wallR * 1.1 + r0 * 0.2;
    float along = dot(q, sunFlat), disc = outer * outer - max(d * d - along * along, 0.0);
    float chord = disc > 0.0 ? max(-along + sqrt(disc) - max(-along - sqrt(disc), 0.0), 0.0) : 0.0;
    sunlit = mix(1.0, exp(-chord * 0.4 * Shape.z * (1.3 - 0.8 * hc)), sunLow);
    vec3 w = p + Base;
    float edge = min(min(w.x - BoxMin.x, BoxMax.x - w.x), min(w.z - BoxMin.z, BoxMax.z - w.z));
    debrisShare = debris / max(dust + debris, 0.0001);
    return (dust + debris) * smoothstep(0.0, r0 * 1.3, edge) * Shape.z;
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
    }
    if (far <= near) discard;

    float level = length(SunDir.xz);
    sunFlat = SunDir.xz / max(level, 0.0001);
    sunLow = clamp(level * 1.2, 0.0, 1.0);
    int steps = int(clamp((far - near) / (Shape.x * 0.35), 16.0, 48.0));
    float dt = (far - near) / float(steps);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float g = 0.55, cosTheta = dot(dir, SunDir);
    float forward = (1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * cosTheta, 1.5) * (1.0 - g) * (1.0 - g) / (1.0 + g);
    float transmittance = 1.0;
    vec3 light = vec3(0.0);
    float firstHit = -1.0;
    for (int i = 0; i < steps; i++) {
        float t = near + (float(i) + jitter) * dt;
        vec3 p = origin + dir * t - Base;
        float debrisShare, sunlit;
        float rho = density(p, debrisShare, sunlit);
        if (rho <= 0.002) continue;
        if (firstHit < 0.0) firstHit = t;
        float absorb = 1.0 - exp(-rho * dt * 0.35);
        vec3 lit = (0.45 + 0.1 * Light) * vec3(1.06, 0.98, 0.88) + Light * sunlit * (0.5 + 1.0 * forward);
        vec3 colour = DustColor * min(lit, vec3(1.35)) * mix(1.0, 0.7, debrisShare);
        light += transmittance * absorb * colour;
        transmittance *= 1.0 - absorb;
        if (transmittance < 0.02) break;
    }
    float alpha = 1.0 - transmittance;
    if (alpha < 0.003) discard;
    vec3 colour = light / alpha;
    float fog = firstHit <= FogStart ? 0.0 : smoothstep(FogStart, FogEnd, firstHit);
    colour = mix(colour, FogColor.rgb, fog * FogColor.a);
    fragColor = vec4(colour, alpha * (1.0 - fog * fog * fog * fog)) * ColorModulator;
}
