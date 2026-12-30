#version 150

// all lengths in screen heights, 0 0 = middle of the screen
uniform sampler2D Sampler0; // the finished picture of the world
uniform sampler2D Sampler1; // vanilla's spyglass overlay, taken as 64 x 64 units
uniform vec2 Screen;
uniform vec2 Offset;    // sway of the whole goggles
uniform float Roll;
uniform float Seed;     // changes every frame, for the grain
uniform float Power;    // 0 tubes dark .. 1 running

in vec2 uv;
flat in float gain;     // how much light the tubes add
flat in float daylight; // how bright the housing itself is lit
out vec4 fragColor;

// Four spyglass lenses side by side, the two in the middle joined into one: 246 x 64 units. The screen is VISIBLE units
// wide, so the outermost rims stay outside. The glass sits a little behind the rims and swings a little less.
const vec2 QUAD = vec2(246.0, 64.0);
const float VISIBLE = 222.0;
const int STEPS = 3;                 // short wall between rim and glass
const float WALL = 1.5;              // its width seen straight on, in units
const float NEAR = 1.10, FAR = 0.80; // how far rim and glass swing

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec3 world(vec2 p) {
    return texture(Sampler0, clamp(p * vec2(Screen.y / Screen.x, 1.0) + 0.5, 0.001, 0.999)).rgb;
}

float amplified(vec2 p) {
    float l = dot(world(p), vec3(0.30, 0.56, 0.14));
    return l * gain / (1.0 + l * (gain - 1.0));
}

float unit; // one unit in screen heights

// position in a layer that swings this far, in units from the upper left corner of the four lenses
vec2 at(vec2 p, float swing) {
    vec2 q = p - Offset * swing;
    float c = cos(Roll), s = sin(Roll);
    return vec2(c * q.x + s * q.y, s * q.x - c * q.y) / unit + QUAD * 0.5;
}

// left and right end of the glass at x: outer lens, the joined pair, outer lens
vec2 lens(float x) {
    return x < 64.0 ? vec2(4.0, 60.0) : x < 182.0 ? vec2(68.0, 178.0) : vec2(186.0, 242.0);
}

// how far inside the glass, in units; below 0 = on the rim
float inside(vec2 q) {
    vec2 x = lens(q.x);
    return min(min(q.x - x.x, x.y - q.x), min(q.y - 4.0, 60.0 - q.y));
}

vec4 spyglass(vec2 t) {
    ivec2 n = textureSize(Sampler1, 0);
    return texelFetch(Sampler1, clamp(ivec2(floor(t / 64.0 * vec2(n))), ivec2(0), n - 1), 0);
}

const vec2 RING8[8] = vec2[](vec2(1, 0), vec2(.707, .707), vec2(0, 1), vec2(-.707, .707), vec2(-1, 0), vec2(-.707, -.707), vec2(0, -1), vec2(.707, -.707));

void main() {
    vec2 p = (uv - 0.5) * vec2(Screen.x / Screen.y, 1.0);
    float px = 1.0 / Screen.y;
    unit = Screen.x / Screen.y / VISIBLE;

    // ---- rims, straight from the spyglass
    vec2 q = at(p, NEAR);
    if (any(lessThan(q, vec2(0.0))) || any(greaterThanEqual(q, QUAD))) { // past the goggles: the world as it is
        fragColor = vec4(texture(Sampler0, uv).rgb, 1.0);
        return;
    }
    if (inside(q) < 0.0) {
        float x = q.x < 64.0 ? q.x : q.x < 123.0 ? q.x - 64.0 : q.x < 182.0 ? q.x - 118.0 : q.x - 182.0;
        fragColor = vec4(spyglass(vec2(x, q.y)).rgb * daylight, 1.0);
        return;
    }

    // ---- short wall towards the glass, darker with every step; the lower one catches the light
    for (int i = 1; i <= STEPS; i++) {
        float f = float(i) / float(STEPS);
        q = at(p, mix(NEAR, FAR, f));
        if (inside(q) >= WALL * f) continue;
        float light = q.y > 60.0 - WALL * f ? 1.25 : q.y < 4.0 + WALL * f ? 0.55 : 0.85;
        fragColor = vec4(vec3(0.225, 0.140, 0.052) * light * mix(1.15, 0.60, f) * daylight, 1.0);
        return;
    }

    // ---- the picture on the glass
    q = at(p, FAR);
    vec2 ends = lens(q.x);
    float part = q.x < 64.0 ? -1.0 : q.x < 182.0 ? 0.0 : 1.0;
    vec2 t = vec2(q.x - (ends.x + ends.y) * 0.5, 32.0 - q.y) * unit;
    float depth = inside(q) - WALL;
    float edge = 1.0 - smoothstep(0.0, 11.0, depth);

    vec2 look = p + vec2(-part * 0.012, 0.0) - Offset * 0.35 + t * dot(t, t) * 0.08; // each part looks a little to its own side
    float l = amplified(look), soft = 0.0, glow = 0.0;
    for (int i = 0; i < 8; i++) {
        soft += amplified(look + RING8[i] * (1.2 * px + edge * 0.002));
        glow += max(amplified(look + RING8[i] * 0.016) - 0.8, 0.0) + max(amplified(look + RING8[i].yx * 0.036) - 0.8, 0.0) * 0.6;
    }
    l = mix(l, soft / 8.0, 0.45 + 0.35 * edge);
    l = l * 0.86 + 0.05 + glow * 0.14;

    // grain: coarse, livelier in the dark parts, now and then a spark
    vec2 grain = floor(gl_FragCoord.xy / max(1.0, Screen.y / 540.0));
    float n = hash(grain + Seed * 137.0) + hash(grain * 1.7 + 91.0 + Seed * 71.0) - 1.0;
    l += n * mix(0.115, 0.05, clamp(l, 0.0, 1.0));
    l += step(0.9996, hash(floor(grain / 2.0) + 7.0 + Seed * 211.0)) * 0.35;
    l *= 1.0 - 0.30 * edge * edge;

    vec3 tube = mix(vec3(0.010, 0.045, 0.040), vec3(0.42, 0.72, 0.64), smoothstep(0.0, 0.75, l));
    tube = mix(tube, vec3(0.86, 1.0, 0.96), smoothstep(0.68, 1.25, l));
    tube *= Power * (0.985 + 0.015 * sin(Seed * 40.0));
    // shadow of the rim on the glass
    tube *= mix(0.62, 1.0, smoothstep(0.0, 2.0, depth));

    // the spyglass' own glass on top: tints and glints, but with our black edge instead of its blue one
    vec2 g = (q - vec2(ends.x, 4.0) - WALL) / (vec2(ends.y - ends.x, 56.0) - 2.0 * WALL) * vec2(ends.y - ends.x, 56.0);
    vec4 glass = spyglass(vec2(part == 0.0 && g.x >= 55.0 ? g.x - 50.0 : g.x + 4.0, g.y + 4.0));
    if (depth >= 1.5) tube = mix(tube, glass.rgb * mix(1.0, daylight, 0.5), glass.a);
    if (depth < 0.9) tube = vec3(0.034, 0.034, 0.040);
    fragColor = vec4(tube, 1.0);
}
