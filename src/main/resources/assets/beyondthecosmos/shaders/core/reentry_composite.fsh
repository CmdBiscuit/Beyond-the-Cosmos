#version 150

uniform sampler2D PlasmaSampler;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 glow = texture(PlasmaSampler, texCoord);
    if (glow.r + glow.g + glow.b + glow.a < 0.002) discard;
    fragColor = glow;
}
