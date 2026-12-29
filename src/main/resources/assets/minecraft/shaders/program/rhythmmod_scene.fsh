#version 150

// Everything a level can do to the picture as a whole, each with its own strength. 0 = leave it alone.
uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float Clock, Gray, Sepia, Invert, Vhs, Tv, Dots, Pixel, Poster, Glitch, Waves, Static, Grain, Blur, Focus, Fish, Aber, Edge, Neon, Night, Funk, Hexa, Sharp, Contrast;
uniform float Bloom, BloomFrom, BloomR, BloomG, BloomB, TileX, TileY, ScrollX, ScrollY;

in vec2 texCoord;
out vec4 fragColor;

float rand(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float light(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
vec3 at(vec2 p) { return texture(DiffuseSampler, clamp(p, vec2(0.001), vec2(0.999))).rgb; }

vec2 bend(vec2 p) {
    if (TileX != 1.0 || TileY != 1.0 || ScrollX != 0.0 || ScrollY != 0.0) p = fract((p - 0.5) * vec2(TileX, TileY) + 0.5 + vec2(ScrollX, ScrollY));
    if (Fish != 0.0) { vec2 d = p - 0.5; float r = dot(d, d); p = 0.5 + d * (1.0 + Fish * (r * 1.6 - 0.35)); }
    if (Tv > 0.0) { vec2 d = p - 0.5; p = 0.5 + d * (1.0 + Tv * dot(d, d) * 0.22); }
    if (Waves > 0.0) p += vec2(sin(p.y * 18.0 + Clock * 2.4), cos(p.x * 14.0 + Clock * 1.9)) * 0.008 * Waves;
    if (Vhs > 0.0) { float line = floor(p.y * 90.0); p.x += (rand(vec2(line, floor(Clock * 9.0))) - 0.5) * 0.006 * Vhs; float roll = fract(p.y + Clock * 0.13); p.x += smoothstep(0.96, 1.0, roll) * 0.03 * Vhs; }
    if (Glitch > 0.0) {
        float tick = floor(Clock * 7.0), band = floor(p.y * (6.0 + 14.0 * rand(vec2(tick, 3.0))));
        if (rand(vec2(band, tick)) > 1.0 - 0.32 * Glitch) p.x += (rand(vec2(tick, band + 7.0)) - 0.5) * 0.22 * Glitch;
    }
    if (Pixel > 0.0) { float n = mix(420.0, 46.0, clamp(Pixel, 0.0, 1.0)); vec2 s = vec2(n, n * InSize.y / InSize.x); p = (floor(p * s) + 0.5) / s; }
    return p;
}

void main() {
    vec2 one = 1.0 / InSize, p = bend(texCoord);
    vec3 c;
    float split = Aber * 0.009 + Vhs * 0.0022 + Glitch * 0.004 * step(0.5, rand(vec2(floor(Clock * 8.0), 1.0)));
    if (split != 0.0) { vec2 d = (p - 0.5) * split * 2.0 + vec2(split * 0.5, 0.0); c = vec3(at(p + d).r, at(p).g, at(p - d).b); } else c = at(p);

    float soft = Blur + Focus * smoothstep(0.12, 0.6, length(texCoord - 0.5));
    if (soft > 0.004) {
        vec3 s = c; float all = 1.0;
        for (int i = 0; i < 20; i++) { float a = float(i) * 2.39996, r = sqrt(float(i) + 0.5) * soft * InSize.y / 720.0 * 2.6; s += at(p + vec2(cos(a), sin(a)) * r * one); all += 1.0; }
        c = s / all;
    }
    if (Sharp > 0.0) c += (c * 4.0 - at(p + vec2(one.x, 0.0)) - at(p - vec2(one.x, 0.0)) - at(p + vec2(0.0, one.y)) - at(p - vec2(0.0, one.y))) * 0.35 * Sharp;
    if (Edge > 0.0 || Neon > 0.0) {
        vec2 e = one * InSize.y / 720.0 * 1.3;
        vec3 gx = at(p + vec2(e.x, 0.0)) - at(p - vec2(e.x, 0.0)), gy = at(p + vec2(0.0, e.y)) - at(p - vec2(0.0, e.y));
        vec3 g = sqrt(gx * gx + gy * gy);
        c = mix(c, c * (1.0 - clamp(light(g) * 3.0, 0.0, 1.0)), clamp(Edge, 0.0, 1.0));
        c = mix(c, g * 2.6, clamp(Neon, 0.0, 1.0));
    }
    if (Bloom > 0.004) {
        vec3 s = vec3(0.0); float all = 0.0;
        for (int i = 0; i < 32; i++) { float a = float(i) * 2.39996, r = sqrt(float(i) + 0.5) * InSize.y / 720.0 * 5.2, w = 1.0 - float(i) / 40.0; vec3 q = at(p + vec2(cos(a), sin(a)) * r * one); s += max(q - BloomFrom * 0.9, 0.0) * w; all += w; }
        c += s / all * Bloom * 2.1 * vec3(BloomR, BloomG, BloomB);
    }
    if (Dots > 0.0) { vec2 s = vec2(120.0, 120.0 * InSize.y / InSize.x), q = (floor(p * s) + 0.5) / s; vec3 k = at(q); float d = length(fract(p * s) - 0.5); c = mix(c, k * smoothstep(0.5, 0.36, d) * 1.2, clamp(Dots, 0.0, 1.0)); }
    if (Hexa > 0.0) { vec2 q = p * vec2(InSize.x / InSize.y, 1.0) * 26.0; q.x += mod(floor(q.y), 2.0) * 0.5; float d = length(fract(q) - 0.5); c *= 1.0 - Hexa * smoothstep(0.4, 0.5, d); }
    if (Poster > 0.0) { float n = mix(24.0, 4.0, clamp(Poster, 0.0, 1.0)); c = floor(c * n + 0.5) / n; }
    c = mix(c, vec3(light(c)), clamp(Gray, 0.0, 1.0));
    if (Sepia > 0.0) c = mix(c, vec3(dot(c, vec3(0.393, 0.769, 0.189)), dot(c, vec3(0.349, 0.686, 0.168)), dot(c, vec3(0.272, 0.534, 0.131))), clamp(Sepia, 0.0, 1.0));
    c = mix(c, 1.0 - c, clamp(Invert, 0.0, 1.0));
    if (Night > 0.0) c = mix(c, vec3(0.1, 1.0, 0.25) * light(c) * 1.5 * (0.85 + 0.15 * rand(p + Clock)), clamp(Night, 0.0, 1.0));
    if (Funk > 0.0) { vec3 w = 0.5 + 0.5 * cos(Clock * 2.2 + light(c) * 6.0 + vec3(0.0, 2.1, 4.2)); c = mix(c, w * (0.25 + light(c)), clamp(Funk, 0.0, 1.0) * 0.8); }
    if (Contrast != 0.0) c = (c - 0.5) * (1.0 + Contrast * 0.8) + 0.5;
    if (Static > 0.0) c = mix(c, vec3(rand(floor(p * InSize / 2.0) + floor(Clock * 24.0))), clamp(Static, 0.0, 1.0) * 0.45);
    if (Grain > 0.0) c += (rand(p * InSize + fract(Clock) * 91.0) - 0.5) * 0.16 * Grain;
    if (Vhs > 0.0) { c *= 1.0 - 0.1 * Vhs * step(0.5, fract(texCoord.y * InSize.y / 4.0)); c += (rand(vec2(floor(p.y * 240.0), floor(Clock * 20.0))) - 0.5) * 0.05 * Vhs; }
    if (Tv > 0.0) { vec2 d = texCoord - 0.5; c *= (1.0 - 0.18 * Tv * (0.5 + 0.5 * sin(texCoord.y * InSize.y * 1.6))) * (1.0 - Tv * dot(d, d) * 0.9); }
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
