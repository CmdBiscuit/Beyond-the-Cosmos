#version 150

uniform vec4 ColorModulator;
uniform float SolarTime;

in vec3 solarPoint;
in vec2 texCoord;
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

void main() {
    vec3 p = floor(solarPoint * 64.0) / 64.0;
    float t = SolarTime * 0.065;
    vec3 drift = vec3(t, -t * 0.47, t * 0.31);
    vec3 warp = vec3(noise(p * 3.1 + drift), noise(p * 3.1 + drift + 19.7),
                     noise(p * 3.1 + drift + 37.2)) - 0.5;
    vec3 flow = p * 15.0 + warp * 3.8 + drift;
    float granules = noise(flow) * 0.60 + noise(flow * 2.03 + 11.0) * 0.28
                   + noise(flow * 4.07 + 31.0) * 0.12;
    float heat = smoothstep(0.16, 0.87, granules);
    vec3 color = mix(vec3(1.0, 0.58, 0.12), vec3(1.0, 0.98, 0.79), 0.52 + 0.48 * heat);
    float filament = pow(1.0 - abs(noise(flow * 0.61 + drift) * 2.0 - 1.0), 15.0);
    color = mix(color, vec3(1.0, 0.995, 0.91), filament * 0.35);
    float grain = hash(vec3(floor(texCoord * 128.0), 7.0)) - 0.5;
    color += vec3(0.0, grain * 0.018, grain * 0.026);
    fragColor = vec4(clamp(color, 0.0, 1.0), vertexColor.a) * ColorModulator;
}
