#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform sampler2D Sampler0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Origin;
uniform float Scale;
uniform vec3 Curve;
uniform vec3 Sink;
uniform vec3 Gain;
uniform vec3 GroundLight;

out vec4 ground;
out float lava;

void main() {
    vec3 p = Position + Origin;
    float d2 = dot(p.xz, p.xz);
    float d = sqrt(d2);
    float caught = 1.0 - smoothstep(Curve.y, Curve.y + Curve.z, d);
    p.y -= max(0.0, (d2 - Curve.y * Curve.y * caught) * Curve.x) + Sink.x * (1.0 - smoothstep(Sink.y, Sink.z, d));
    gl_Position = ProjMat * ModelViewMat * vec4(p * Scale, 1.0);

    vec4 seen = texelFetch(Sampler0, ivec2(int(UV0.x + 0.5), 0), 0);
    vec3 base = mix(Color.rgb * Gain, seen.rgb, step(0.5, seen.a));
    lava = step(62.5, UV0.x);
    ground = vec4(base * GroundLight * Color.a * (1.0 - lava), 1.0 - lava);
}
