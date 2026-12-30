#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 SunCenter;
uniform float SunHalfSize;
uniform mat3 SunFrame;

out vec3 solarPoint;
out vec2 texCoord;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    solarPoint = SunFrame * ((Position - SunCenter) / SunHalfSize);
    texCoord = UV0;
    vertexColor = Color;
}
