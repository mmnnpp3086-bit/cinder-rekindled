#version 150

uniform sampler2D Sampler0;
in vec3 Position;
out vec2 uv;
flat out float gain;
flat out float daylight;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
    uv = Position.xy * 0.5 + 0.5;
    // the tubes adjust themselves: the darker the picture, the more they amplify. Lamps count only a little.
    float sum = 0.0;
    for (int y = 0; y < 14; y++) for (int x = 0; x < 24; x++) {
        vec2 at = vec2(0.04, 0.27) + vec2(0.92, 0.46) * vec2(float(x) + 0.5, float(y) + 0.5) / vec2(24.0, 14.0);
        sum += min(dot(textureLod(Sampler0, at, 0.0).rgb, vec3(0.30, 0.56, 0.14)), 0.35);
    }
    float mean = max(sum / 336.0, 0.002);
    gain = clamp(0.72 * (1.0 - mean) / mean, 1.4, 48.0);
    daylight = clamp(0.60 + mean * 2.4, 0.65, 1.0);
}
