#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 CloudCenter;
uniform float CloudHalfSize;
uniform mat3 CloudFrame;

out vec3 cloudPoint;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    cloudPoint = CloudFrame * ((Position - CloudCenter) / CloudHalfSize);
    vertexColor = Color;
}
