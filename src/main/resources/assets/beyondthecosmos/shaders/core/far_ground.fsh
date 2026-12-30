#version 150

uniform vec3 LavaLight;
uniform vec3 Lava;
uniform float Fade;
uniform float Unboost;

in vec4 ground;
in float lava;
out vec4 fragColor;

vec3 unboosted(vec3 c) {
    float lum = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 s = c;
    for (int i = 0; i < 4; i++)
        s = lum + (c - lum) / (1.0 + 0.8 * smoothstep(0.45, 0.85, max(s.r, max(s.g, s.b))));
    return clamp(s, 0.0, 1.0);
}

void main() {
    vec3 shore = ground.rgb / max(ground.a, 0.001);
    vec3 colour = mix(shore, Lava * LavaLight, step(0.5, lava));
    fragColor = vec4(Unboost > 0.5 ? unboosted(colour) : colour, Fade);
}
