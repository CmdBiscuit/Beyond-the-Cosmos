#version 150

uniform vec4 ColorModulator;
uniform float CloudTurn;
uniform float CloudTime;
uniform vec3 SunDir;
uniform float Detail;
uniform float DetailScale;
uniform mat3 CloudFrame;
uniform vec3 CloudCenter;
uniform float CloudHalfSize;
uniform float Exposure;
uniform float Minnaert;
uniform float TwilightStrength;
uniform float TwilightReach;
uniform float DisplayGamma;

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
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(mix(hash(cell), hash(cell + vec3(1, 0, 0)), f.x),
                   mix(hash(cell + vec3(0, 1, 0)), hash(cell + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(cell + vec3(0, 0, 1)), hash(cell + vec3(1, 0, 1)), f.x),
                   mix(hash(cell + vec3(0, 1, 1)), hash(cell + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p, int octaves) {
    float sum = 0.0, amplitude = 0.5, total = 0.0;
    for (int i = 0; i < octaves; i++) {
        sum += amplitude * noise(p);
        total += amplitude;
        p = p * 2.03 + vec3(1.7, 9.2, 4.1);
        amplitude *= 0.5;
    }
    return sum / total;
}

vec3 racing(vec3 d) {
    float c = cos(CloudTurn), s = sin(CloudTurn);
    return vec3(c * d.x + s * d.z, d.y, -s * d.x + c * d.z);
}

float markings(vec3 q, float t) {
    float lat = asin(clamp(q.y, -1.0, 1.0)), lon = atan(-q.z, q.x);
    vec3 w = q + 0.06 * vec3(fbm(q * 2.5 + vec3(t), 4), fbm(q * 2.5 + vec3(5.2, 1.3, 2.8) - vec3(t), 4),
            fbm(q * 2.5 + vec3(9.1, 4.7, 7.3), 4));
    float streaks = fbm(vec3(w.x * 3.0, w.y * 16.0, w.z * 3.0) + vec3(t, 0.0, -t), 5);
    float tone = 0.5 + 0.12 * sin(lat * 7.0 + streaks * 4.0) + 0.6 * (streaks - 0.5);
    float stem = smoothstep(0.0, 0.6, lon) * smoothstep(1.9, 0.9, lon) * exp(-lat * lat / 0.03);
    float arm = clamp(-lon / 1.6, 0.0, 1.0);
    float arms = step(lon, 0.0) * smoothstep(-2.0, -1.3, lon) * exp(-pow(abs(lat) - arm * 0.7, 2.0) / 0.02);
    tone -= 0.2 * max(stem, arms) * (0.6 + 0.8 * streaks);
    float cells = 0.6 * noise(w * 26.0) + 0.4 * noise(w * 55.0);
    tone += 0.14 * (cells - 0.5) * (1.0 - smoothstep(0.35, 0.75, abs(lat)));
    float polar = abs(lat);
    tone -= 0.18 * exp(-pow(polar - 1.10, 2.0) / 0.006);
    float r = (1.5708 - polar) / 0.45;
    float swirl = 0.5 + 0.5 * sin(2.0 * atan(q.z, q.x) * sign(q.y) + r * 9.0 - t * 40.0 + 3.0 * cells);
    tone += 0.08 * smoothstep(1.0, 0.3, r) * (0.4 + 0.6 * swirl);
    return tone;
}

float relief(vec3 q, float t) {
    return 0.6 * fbm(q * 9.0, 2) + 0.4 * fbm(vec3(q.x * 3.0, q.y * 16.0, q.z * 3.0) + vec3(t, 0.0, -t), 2);
}

float billows(vec3 d) {
    vec3 p = d * DetailScale;
    float rolls = 1.0 - abs(2.0 * noise(p) - 1.0);
    return 0.65 * rolls + 0.35 * fbm(p * 2.7, 3);
}

vec3 sunlight(vec3 d) {
    float sun = dot(d, SunDir);
    vec3 eye = CloudFrame * (-CloudCenter) / CloudHalfSize;
    float seen = dot(d, normalize(eye - cloudPoint));
    float light = sun <= 0.0 ? 0.0 : pow(sun, Minnaert) * pow(max(seen, 0.05), Minnaert - 1.0);
    float t = clamp(1.0 + sun / TwilightReach, 0.0, 1.0);
    light = pow(min(1.0, (light + TwilightStrength * t * t * (3.0 - 2.0 * t)) * Exposure), 1.0 / DisplayGamma);
    float warm = exp(-(sun - 0.02) * (sun - 0.02) / 0.012) * 0.5;
    return vec3(min(1.0, light * (1.0 + warm * 0.25)), light * (1.0 - warm * 0.2), light * (1.0 - warm * 0.55));
}

float slopeShade(vec3 d, vec3 gradient, float bump) {
    float level = dot(d, SunDir);
    if (level <= 0.02) return 1.0;
    vec3 tilted = normalize(d - bump * gradient);
    return clamp(max(dot(tilted, SunDir), 0.0) / level, 0.7, 1.3);
}

void main() {
    vec3 d = normalize(cloudPoint);
    vec3 q = racing(d);
    float t = CloudTime * 0.0015;
    float tone = markings(q, t);

    vec3 east = cross(vec3(0.0, 1.0, 0.0), d);
    east = dot(east, east) < 1.0e-4 ? vec3(1.0, 0.0, 0.0) : normalize(east);
    vec3 north = cross(d, east);
    float e = 0.004;
    float h = relief(q, t);
    vec3 gradient = ((relief(racing(normalize(d + east * e)), t) - h) * east + (relief(racing(normalize(d + north * e)), t) - h) * north) / e;
    float shade = slopeShade(d, gradient, 0.0012);

    if (Detail > 0.002) {
        float b = billows(d), span = 0.35 / DetailScale;
        vec3 fine = ((billows(normalize(d + east * span)) - b) * east + (billows(normalize(d + north * span)) - b) * north) / span;
        tone += Detail * 0.10 * (b - 0.5);
        shade *= mix(1.0, slopeShade(d, fine, 0.35 / DetailScale), Detail);
    }

    vec3 colour = mix(vec3(0.80, 0.73, 0.57), vec3(0.99, 0.96, 0.88), clamp(tone, 0.0, 1.0)) * shade;
    fragColor = vec4(colour * sunlight(d) * vertexColor.rgb, vertexColor.a) * ColorModulator;
}
