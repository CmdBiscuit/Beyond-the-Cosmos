#version 150

uniform vec4 ColorModulator;
uniform vec3 BallRight;
uniform vec3 BallTop;
uniform vec3 BallNose;

in vec2 ball;
out vec4 fragColor;

float lines(float angle, float every, float width, float across) {
    float off = abs(fract(angle / every + 0.5) - 0.5) * every;
    return 1.0 - smoothstep(0.5 * width * across, (0.5 * width + 1.0) * across, off);
}

void main() {
    float r2 = dot(ball, ball);
    float rim = max(fwidth(r2), 1.0e-6);
    float inside = 1.0 - smoothstep(1.0 - rim, 1.0, r2);
    if (inside <= 0.0) discard;
    float z = sqrt(max(0.0, 1.0 - r2));
    vec3 d = normalize(ball.x * BallRight + ball.y * BallTop + z * BallNose);
    float elevation = degrees(asin(clamp(d.y, -1.0, 1.0)));
    float heading = degrees(atan(d.x, -d.z));
    float turned = degrees(atan(-d.x, d.z));
    float acrossHeading = max(min(fwidth(heading), fwidth(turned)), 1.0e-4);
    float acrossElevation = max(fwidth(elevation), 1.0e-4);

    vec3 sky = mix(vec3(0.46, 0.69, 0.94), vec3(0.10, 0.27, 0.57), clamp(elevation / 90.0, 0.0, 1.0));
    vec3 ground = mix(vec3(0.64, 0.43, 0.20), vec3(0.27, 0.16, 0.07), clamp(-elevation / 90.0, 0.0, 1.0));
    vec3 colour = mix(ground, sky, step(0.0, elevation));
    float polar = 1.0 - smoothstep(70.0, 86.0, abs(elevation));
    float latitude = lines(elevation, 10.0, 0.8, acrossElevation) * 0.32;
    float longitude = lines(heading, 30.0, 0.8, acrossHeading) * 0.26 * polar;
    float north = lines(heading, 360.0, 1.4, acrossHeading) * 0.55 * polar;
    float horizon = lines(elevation, 360.0, 1.7, acrossElevation);
    colour = mix(colour, vec3(1.0), max(max(latitude, longitude), max(north, horizon * 0.95)));
    colour *= 0.58 + 0.42 * z;
    fragColor = vec4(colour, inside) * ColorModulator;
}
