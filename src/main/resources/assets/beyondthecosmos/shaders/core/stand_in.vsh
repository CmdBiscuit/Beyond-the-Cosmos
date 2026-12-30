#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 ViewInv;
uniform float Shrink;
uniform vec3 CoverOrigin;

out vec2 texCoord0;
out vec4 vertexColor;
out vec3 coverPosition;

void main() {
    vec4 eyeSpace = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * eyeSpace;
    vec3 fromEye = (ViewInv * eyeSpace).xyz / Shrink;
    coverPosition = vec3(fromEye.x + CoverOrigin.x, Position.y - CoverOrigin.y, fromEye.z + CoverOrigin.z);
    texCoord0 = UV0;
    vertexColor = Color;
}
