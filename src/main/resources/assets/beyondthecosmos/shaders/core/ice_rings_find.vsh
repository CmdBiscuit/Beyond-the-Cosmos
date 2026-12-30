#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 HalfFit;

out vec3 viewPosition;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    gl_Position.xy = (gl_Position.xy + gl_Position.w) * HalfFit - gl_Position.w;
    viewPosition = Position;
}
