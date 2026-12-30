#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 ViewToFar;
uniform float Time;
uniform float Progress;
uniform float Across;
uniform float Cube;

in vec3 viewPosition;
out vec4 fragColor;

const float PI = 3.14159265;

vec3 sky(vec3 dir) {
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

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

float across(vec2 q) {
    if (Cube > 0.5) {
        vec2 a = abs(q);
        return pow(pow(a.x, 8.0) + pow(a.y, 8.0), 0.125);
    }
    return length(q);
}

float travelled(float t) {
    return 2.2 * t + 1.6 * t * smoothstep(0.0, 3.0, t) * smoothstep(10.5, 7.0, t);
}

void main() {
    vec3 dir = normalize(viewPosition);
    float t = Time, p = clamp(Progress, 0.0, 1.0);
    vec2 q = dir.xy / max(-dir.z, 0.05);
    vec2 bend = vec2(sin(0.55 * t) + 0.35 * sin(1.3 * t + 0.7), sin(0.43 * t + 1.3) + 0.3 * sin(1.1 * t)) * 0.16;
    float r0 = across(q);
    vec2 c = q - bend * smoothstep(1.6, 0.0, r0);
    float roll = 0.35 * t + 0.25 * sin(0.3 * t);
    float r = max(across(c), 1e-4);
    float phi = atan(c.y, c.x) + roll;
    float depth = 1.0 / r;
    float s = depth + travelled(t);

    vec3 wall = vec3(0.0);
    float weight = 0.0;
    for (int k = 0; k < 6; k++) {
        float sk = s - float(k) * 0.035 * (1.0 + depth * 0.3);
        float lean = 0.55 * sin(0.21 * sk + phi * 1.0) + 0.25 * sin(0.53 * sk);
        vec3 local = normalize(vec3(cos(phi + 0.08 * sk), sin(phi + 0.08 * sk), lean));
        float w = exp(-float(k) * 0.45);
        wall += sky(normalize(ViewToFar * local)) * w;
        weight += w;
    }
    wall /= weight;
    wall = pow(wall, vec3(0.85)) * 2.2;
    float ring = exp(-pow((fract(s * 0.42 + 0.04 * sin(phi * 3.0 + t)) - 0.5) / 0.04, 2.0));
    float thread = pow(max(0.0, cos(phi * 14.0 + 1.8 * sin(s * 0.35 + phi * 3.0))), 90.0)
            * pow(0.5 + 0.5 * sin(s * 2.3 + phi * 7.0), 3.0);
    vec3 glowTint = mix(vec3(0.55, 0.75, 1.0), vec3(1.0, 0.85, 0.6), smoothstep(0.55, 0.95, p));
    vec3 shade = mix(vec3(0.45, 0.55, 1.0), glowTint, smoothstep(1.5, 8.0, depth));
    wall = wall * shade * 1.2 + shade * (0.25 * ring + 0.7 * thread * smoothstep(0.9, 1.6, depth));
    float far = smoothstep(2.0, 14.0, depth);
    vec3 glow = glowTint * (0.35 + 1.4 * p * p);
    vec3 throat = mix(wall, glow, far);
    throat *= mix(0.55, 1.0, smoothstep(0.6, 3.0, depth));

    float open = smoothstep(0.72, 1.0, p);
    float exitR = 0.02 + 3.2 * open * open;
    vec4 clip = ProjMat * ModelViewMat * vec4(dir, 1.0);
    vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
    float inside = (1.0 - smoothstep(exitR * 0.92, exitR, r)) * Across;
    vec2 toward = c / r;
    float nearRim = exp(-max(exitR - r, 0.0) / max(exitR, 1e-3) * 6.0);
    vec2 bent = uv - toward * 0.06 * nearRim * (1.0 - open * 0.7);
    vec3 beyond = texture(Sampler6, clamp(bent, 0.0, 1.0)).rgb;
    float rim = exp(-pow((r - exitR) / (0.005 + 0.006 * exitR), 2.0)) * (1.0 - smoothstep(0.8, 0.95, p));
    vec3 colour = mix(throat, beyond, inside) + vec3(1.0, 0.8, 0.55) * rim * 0.9;

    float flash = exp(-t * 5.0);
    colour = mix(colour, vec3(0.85, 0.92, 1.0), flash);
    fragColor = vec4(colour, 1.0);
}
