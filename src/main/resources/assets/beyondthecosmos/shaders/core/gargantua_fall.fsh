#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform float Mode;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Blue;
uniform float UseDepth;
uniform float Window;
uniform vec3 Middle;
uniform vec3 SquareUp;
uniform float Ring;
uniform float Stretch;
uniform float Flash;
uniform float Cube;
uniform float Time;

in vec3 viewPosition;
out vec4 fragColor;

vec3 frame(vec2 uv) {
    vec2 inside = step(vec2(0.0), uv) * step(uv, vec2(1.0));
    return texture(Sampler0, clamp(uv, 0.0, 1.0)).rgb * inside.x * inside.y;
}

vec3 blueshift(vec3 c, float b) {
    vec3 shifted = vec3(c.g * 0.85 + c.r * 0.1, c.b * 0.8 + c.g * 0.3, max(c.b, c.g) * 1.1 + c.r * 0.35);
    return mix(c, shifted * (1.0 + 0.7 * b), b);
}

void main() {
    if (Mode > 0.5) {
        float depth = texture(Sampler1, gl_FragCoord.xy / vec2(textureSize(Sampler1, 0))).r;
        fragColor = vec4(vec3(step(0.99999, depth)), 1.0);
        return;
    }
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 uv = gl_FragCoord.xy / size;
    vec2 p = uv - 0.5;

    float s = Stretch;
    float pull = 1.0 + 30.0 * s * s * s + 2.0 * s;
    float pinch = 1.0 + 4.0 * s * s;
    vec2 q = vec2(p.x * pinch, p.y / pull);
    float steps = mix(1.0, 48.0, Cube * step(0.001, s));
    q = mix(q, floor(q * steps + 0.5) / steps, Cube * step(0.001, s));
    float smear = 0.18 * s * s;
    float split = 0.035 * s;
    vec3 c = vec3(0.0);
    for (int i = -2; i <= 2; i++) {
        float k = float(i) / 2.0;
        float flicker = 1.0 + 0.15 * sin(Time * 37.0 + float(i) * 1.7) * s;
        vec2 at = vec2(q.x, q.y * (1.0 + smear * k * flicker));
        c.r += frame(vec2(at.x, at.y * (1.0 + split)) + 0.5).r;
        c.g += frame(at + 0.5).g;
        c.b += frame(vec2(at.x, at.y * (1.0 - split)) + 0.5).b;
    }
    c /= 5.0;

    vec3 d = normalize(viewPosition);
    vec3 m = normalize(Middle);
    float off = acos(clamp(dot(d, m), -1.0, 1.0));
    vec3 upward = SquareUp - m * dot(SquareUp, m);
    upward = upward / max(length(upward), 1e-6);
    vec3 sideways = cross(m, upward);
    vec2 aside = vec2(dot(d, sideways), dot(d, upward));
    vec2 way2 = aside / max(length(aside), 1e-6);
    float k = pow(pow(abs(way2.x), 5.0) + pow(abs(way2.y), 5.0), 0.2);
    off *= mix(1.0, k, Cube);
    float hasWindow = step(0.0, Window) * Ring;
    float w = max(Window, 0.0);
    float across = (off - w) / max(0.004, w * 0.08);
    float ring = exp(-across * across) * 2.2 + exp(-max(off - w, 0.0) / max(0.01, w * 0.35)) * 0.35 * step(w, off);
    vec3 ringLight = vec3(0.75, 0.88, 1.0) * ring * hasWindow * (1.0 - s);

    float sky = mix(1.0, texture(Sampler1, clamp(vec2(q.x, q.y) + 0.5, 0.0, 1.0)).r, UseDepth);
    vec3 light = blueshift(c, Blue * sky) + ringLight;
    float thin = p.x * pinch * 40.0 * s;
    float line = mix(1.0, exp(-thin * thin), smoothstep(0.75, 1.0, s));
    light *= line;
    light = mix(light, vec3(1.0), clamp(Flash, 0.0, 1.0));
    fragColor = vec4(light, 1.0);
}
