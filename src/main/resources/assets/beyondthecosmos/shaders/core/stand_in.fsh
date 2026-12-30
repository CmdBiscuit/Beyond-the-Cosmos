#version 150

uniform sampler2D Sampler0;
uniform sampler2D Cover;
uniform vec4 ColorModulator;
uniform vec3 CoverSize;

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 coverPosition;

out vec4 fragColor;

float drawn(vec3 cell) {
    if (cell.x < 0.0 || cell.y < 0.0 || cell.z < 0.0 || cell.x >= CoverSize.x || cell.z >= CoverSize.x || cell.y >= CoverSize.y) {
        return 0.0;
    }
    return texelFetch(Cover, ivec2(int(cell.x), int(cell.z) * int(CoverSize.y) + int(cell.y)), 0).r;
}

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    vec3 below = floor((coverPosition - 1.0 / 64.0) / 16.0);
    vec3 above = floor((coverPosition + 1.0 / 64.0) / 16.0);
    float covered = drawn(below);
    if (covered > 0.5 && above != below) {
        covered = min(covered, drawn(vec3(above.x, below.y, below.z)));
        covered = min(covered, drawn(vec3(below.x, above.y, below.z)));
        covered = min(covered, drawn(vec3(above.x, above.y, below.z)));
        covered = min(covered, drawn(vec3(below.x, below.y, above.z)));
        covered = min(covered, drawn(vec3(above.x, below.y, above.z)));
        covered = min(covered, drawn(vec3(below.x, above.y, above.z)));
        covered = min(covered, drawn(above));
    }
    if (covered > 0.5) {
        discard;
    }
    if (color.a < 0.1) {
        discard;
    }
    fragColor = color * ColorModulator;
}
