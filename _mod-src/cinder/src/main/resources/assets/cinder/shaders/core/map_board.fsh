#version 150

// The drawn map on its paper: 64 paper pixels wide, the colours a little warmer, the rim frayed out into the paper.
uniform sampler2D Sampler0;

in vec2 uv;
in vec4 tint;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 cell = floor(uv * 64.0);
    float rim = min(min(cell.x, cell.y), min(63.0 - cell.x, 63.0 - cell.y));
    if (rim < 1.0 && hash(cell) < 0.35) discard;
    vec3 c = texture(Sampler0, uv).rgb * vec3(1.0, 0.975, 0.92);
    c *= 0.975 + 0.05 * hash(cell + 7.0);
    fragColor = vec4(c * tint.rgb, 1.0);
}
