#version 150

uniform sampler2D Scene;
uniform vec2 TargetSize;
uniform vec3 Tint;
uniform float Strength;

out vec4 fragColor;

void main() {
    vec3 colour = texture(Scene, gl_FragCoord.xy / TargetSize).rgb;
    float brightness = dot(colour, vec3(0.299, 0.587, 0.114));
    fragColor = vec4(mix(colour, min(brightness * Tint, vec3(1.0)), Strength), 1.0);
}
