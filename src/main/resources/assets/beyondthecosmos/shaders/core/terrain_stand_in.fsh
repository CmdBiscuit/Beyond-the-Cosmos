#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float ClipY;
uniform vec2 CamInChunk;
uniform float Reach;

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 fromEye;
in float worldY;

out vec4 fragColor;

void main() {
    if (worldY > ClipY) {
        discard;
    }
    vec2 chunk = floor((fromEye.xz + CamInChunk) / 16.0);
    vec2 beyond = max(abs(chunk) - 1.0, 0.0);
    if (dot(beyond, beyond) >= Reach * Reach) {
        discard;
    }
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    if (color.a < 0.1) {
        discard;
    }
    fragColor = color * ColorModulator;
}
