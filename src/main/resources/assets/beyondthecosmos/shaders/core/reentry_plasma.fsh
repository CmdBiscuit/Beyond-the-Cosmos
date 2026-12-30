#version 150

uniform mat4 InvViewProj;
uniform vec2 TargetSize;
uniform sampler2D DepthSampler;
uniform sampler2D Silhouette;
uniform mat4 WorldToFlow;
uniform vec3 BoxMin;
uniform vec3 BoxMax;
uniform vec4 Outline;
uniform vec2 Depths;
uniform vec4 Shape;
uniform vec4 Glow;
uniform vec3 Tint;
uniform float Seed;
uniform vec4 FogColor;
uniform float FogStart;
uniform float FogEnd;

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

vec3 outline(vec2 uw, float lod) {
    vec2 st = (uw - Outline.xy) / (Outline.zw - Outline.xy);
    vec4 s = textureLod(Silhouette, st, lod);
    float inside = step(0.0, st.x) * step(st.x, 1.0) * step(0.0, st.y) * step(st.y, 1.0);
    return vec3(s.r * inside, mix(Depths.x, Depths.y, s.g), mix(Depths.x, Depths.y, s.b));
}

vec3 heatColour(float tau) {
    vec3 c = mix(vec3(0.30, 0.02, 0.07), vec3(0.95, 0.16, 0.04), smoothstep(0.0, 0.3, tau));
    c = mix(c, vec3(1.0, 0.50, 0.10), smoothstep(0.25, 0.55, tau));
    c = mix(c, vec3(1.0, 0.80, 0.42), smoothstep(0.5, 0.8, tau));
    return mix(c, vec3(1.0, 0.97, 0.90), smoothstep(0.8, 1.0, tau));
}

void main() {
    vec2 uv = gl_FragCoord.xy / TargetSize;
    vec2 ndc = uv * 2.0 - 1.0;
    vec4 nearPoint = InvViewProj * vec4(ndc, -1.0, 1.0), farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 origin = nearPoint.xyz / nearPoint.w;
    vec3 dir = normalize(farPoint.xyz / farPoint.w - origin);
    vec3 o = (WorldToFlow * vec4(origin, 1.0)).xyz;
    vec3 d = mat3(WorldToFlow) * dir;
    vec3 inv = 1.0 / d;
    vec3 t0 = (BoxMin - o) * inv, t1 = (BoxMax - o) * inv;
    vec3 tmin = min(t0, t1), tmax = max(t0, t1);
    float near = max(max(max(tmin.x, tmin.y), tmin.z), 0.0);
    float far = min(min(tmax.x, tmax.y), tmax.z);
    float sceneDepth = texture(DepthSampler, uv).r;
    if (sceneDepth < 1.0) {
        vec4 scene = InvViewProj * vec4(ndc, sceneDepth * 2.0 - 1.0, 1.0);
        far = min(far, dot(scene.xyz / scene.w - origin, dir));
    }
    if (far <= near) discard;

    float plasma = Glow.x, vapor = Glow.y, daylight = Glow.z, time = Glow.w;
    float cell = Shape.x, size = Shape.y, standoff = Shape.z, trail = Shape.w;
    float fine = clamp(standoff * 0.3, 0.05, 0.3), coarse = clamp(size / 9.0, 0.3, 1.6);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float midLod = log2(1.0 + 1.1 * standoff / cell + 1.0);
    float flicker = 0.85 + 0.15 * noise(vec3(time * 9.0, Seed, 0.0));
    float hot = smoothstep(0.85, 1.45, plasma);
    vec3 light = vec3(0.0);
    float transmittance = 1.0, firstHit = -1.0;
    float t = near + jitter * fine;
    for (int i = 0; i < 64; i++) {
        if (t >= far) break;
        vec3 p = o + d * t;
        vec3 mid = outline(p.xy, midLod);
        float ahead = mid.y - p.z, behind = p.z - mid.z, back = max(behind, 0.0);
        float dt = mix(fine, coarse * (1.0 + back / trail), smoothstep(0.0, 4.0 * standoff + 0.5, abs(ahead)) * smoothstep(0.0, 1.0, behind + 1.0));
        dt = min(dt, far - t);
        float shock = mid.x * exp(-max(ahead, 0.0) / standoff) * smoothstep(-0.6 * standoff, 0.1 * standoff, ahead);
        float sheath = 0.0, sharp = 0.0;
        if (mid.x > 0.002 && ahead < 0.35 && behind < 0.35) {
            sharp = outline(p.xy, 0.0).x;
            sheath = mid.x * (1.0 - sharp) * (1.0 - smoothstep(-0.35, 0.35, ahead)) * (1.0 - smoothstep(-0.35, 0.35, behind));
        }
        float trailing = 0.0, wake = 0.0;
        if (behind > 0.0) {
            wake = outline(p.xy, log2(1.0 + back * 0.16 / cell + 0.8)).x;
            float rim = mix(1.0 - 0.8 * mid.x, 1.0, smoothstep(0.5 * size, 2.0 * size, back));
            trailing = wake * rim * exp(-back / trail) * smoothstep(0.0, 1.2 + 0.2 * size, back);
        }
        float body = shock * 2.6 + sheath + trailing * 0.6;
        if (body * plasma + vapor * (shock + wake) > 0.002) {
            float n = 0.6 * noise(vec3(p.x * 2.2, p.y * 2.2, p.z * 0.16 - time * 6.0) + Seed)
                    + 0.4 * noise(vec3(p.x * 5.1, p.y * 5.1, p.z * 0.5 - time * 17.0) + Seed * 1.7);
            n = n * n * 1.6;
            float along = clamp((p.z - mid.y) / max(mid.z - mid.y, 0.5), 0.0, 1.0);
            float gas = plasma * flicker * (shock * 2.6 + sheath * (1.0 - 0.5 * along) + trailing * 0.6) * (0.2 + 1.2 * n);
            float tau = clamp((shock * 1.0 + sheath * (0.86 - 0.25 * along) + trailing * 0.8 * exp(-back / (0.7 * trail)))
                    / max(shock + sheath + trailing, 0.0001), 0.0, 1.0);
            float outer = 1.0 - smoothstep(0.35, 0.9, max(sharp, wake * 1.6));
            vec3 colour = mix(heatColour(tau * (0.75 + 0.25 * n)), Tint * (0.75 + 0.5 * n), hot * outer * 0.75);
            float mist = vapor * (shock * 1.2 + sheath * 0.35 + wake * exp(-back / max(size, 1.0)) * smoothstep(0.0, 0.5, behind) * 0.6) * (0.3 + 0.9 * n);
            if (firstHit < 0.0) firstHit = t;
            float misty = 1.0 - exp(-mist * dt * 0.7);
            light += transmittance * (gas * dt * colour + misty * vec3(0.92, 0.95, 1.0) * (0.35 + 0.65 * daylight));
            transmittance *= exp(-gas * dt * 0.22) * (1.0 - 0.8 * misty);
            if (transmittance < 0.03) break;
        }
        t += dt;
    }
    light = 1.0 - exp(-light * 0.85);
    float alpha = 1.0 - transmittance;
    if (light.r + light.g + light.b < 0.003 && alpha < 0.003) discard;
    float fog = clamp((max(firstHit, 0.0) - FogStart) / max(FogEnd - FogStart, 0.001), 0.0, 1.0);
    fog = fog * fog * (3.0 - 2.0 * fog) * FogColor.a * step(0.0, firstHit);
    fragColor = vec4(light * (1.0 - fog), alpha * (1.0 - fog));
}
