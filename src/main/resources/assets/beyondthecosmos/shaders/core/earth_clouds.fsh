#version 150

uniform vec4 ColorModulator;
uniform float CloudTime;
uniform float CloudShadow;
uniform vec3 ShadowShift;

in vec3 cloudPoint;
in vec4 vertexColor;
out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 cell = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(cell), hash(cell + vec3(1,0,0)), f.x),
                   mix(hash(cell + vec3(0,1,0)), hash(cell + vec3(1,1,0)), f.x), f.y),
               mix(mix(hash(cell + vec3(0,0,1)), hash(cell + vec3(1,0,1)), f.x),
                   mix(hash(cell + vec3(0,1,1)), hash(cell + vec3(1,1,1)), f.x), f.y), f.z);
}

float cover(vec3 p) {
    return 0.55 * noise(p * 8.0) + 0.30 * noise(p * 16.0 + 23.0) + 0.15 * noise(p * 32.0 + 37.0);
}

vec4 tone(float n) {
    if (n > 0.625) return vec4(1.0, 1.0, 1.0, 0.94);
    if (n > 0.565) return vec4(0.894, 0.925, 0.957, 0.69);
    return vec4(0.0);
}

void main() {
    vec3 a = abs(cloudPoint);
    vec3 p = (floor(cloudPoint * 64.0) + 0.5) / 64.0;
    if (a.x >= a.y && a.x >= a.z) p.x = sign(cloudPoint.x);
    else if (a.y >= a.z) p.y = sign(cloudPoint.y);
    else p.z = sign(cloudPoint.z);

    float t = CloudTime;
    vec3 wind = vec3(0.016, 0.004, 0.009) * t, wind2 = vec3(-0.011, 0.012, 0.019) * t;
    if (CloudShadow > 0.5) {
        float shade = tone(cover(p + ShadowShift + wind)).a > 0.0 ? 1.0 : 0.0;
        fragColor = vec4(0.0, 0.0, 0.0, shade * vertexColor.a) * ColorModulator;
        return;
    }
    vec4 low = tone(cover(p + wind));
    vec4 high = tone(cover(p / 1.9 + wind2 + 71.0));
    high.a *= 0.55;
    float alpha = low.a + high.a * (1.0 - low.a);
    if (alpha <= 0.0) discard;
    vec3 color = (low.rgb * low.a + high.rgb * high.a * (1.0 - low.a)) / alpha;
    fragColor = vec4(color * vertexColor.rgb, alpha * vertexColor.a) * ColorModulator;
}
