#version 150

// Arcadia Dungeon: one program for every effect quad, additive blending.
// UV encoding (see FxDraw): u = local.x + 2 * mode, v = local.y + 2 * code (0..255).
// Mode 0: atlas cell (code = white-core amount). Modes 1..9: animated procedural patterns.
// No alpha discard: soft gradients keep their tails.

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FxTime;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

const float PI = 3.14159265;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return v;
}

float hexDist(vec2 p) {
    p = abs(p);
    return max(dot(p, vec2(0.8660254, 0.5)), p.y);
}

// Distance to the hexagonal cell border (0 on the edge, 0.5 at the center) and cell id.
vec3 hexCell(vec2 p) {
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(p, r) - h;
    vec2 b = mod(p - h, r) - h;
    vec2 g = dot(a, a) < dot(b, b) ? a : b;
    return vec3(0.5 - hexDist(g), p - g);
}

// Angular reveal: 1 once the angle (0..1) has been drawn at the given progress.
float reveal(float ang01, float progress, float delay) {
    return smoothstep(0.0, 0.03, progress * (1.0 + delay) - delay - ang01);
}

float ringLine(float r, float c, float w) {
    float d = (r - c) / w;
    return exp(-d * d);
}

void main() {
    float mode = floor(texCoord0.x * 0.5);
    float code = floor(texCoord0.y * 0.5);
    vec2 uv = texCoord0 - 2.0 * vec2(mode, code);
    float param = code / 255.0;
    float variant = floor(code / 64.0);
    float prog = mod(code, 64.0) / 63.0;
    float t = FxTime;

    float lum = 0.0;
    float core = 0.0;

    if (mode < 0.5) {
        // Atlas: alpha = shape, core whitened where the shape is full.
        float a = texture(Sampler0, uv).a;
        lum = a;
        core = smoothstep(0.55, 1.0, a) * param;
    } else if (mode < 1.5) {
        // Arcane flames: x across, y along (0 base, 1 top).
        vec2 q = vec2(uv.x * 2.2 + param * 13.0, uv.y * 1.6 - t * 1.7);
        float n = fbm(q * 2.6);
        float n2 = fbm(q * 5.3 + vec2(3.1, -t * 0.9));
        float w = 1.0 - abs(uv.x * 2.0 - 1.0);
        float shape = w * pow(1.0 - uv.y, 0.7) * smoothstep(0.0, 0.08, uv.y);
        float f = smoothstep(0.18, 0.85, shape * 1.5 - n * 0.75 - n2 * 0.25 + 0.2);
        lum = f;
        core = smoothstep(0.62, 1.0, f) * (0.6 + 0.4 * w);
    } else if (mode < 2.5) {
        // Electric arc: x across, y along; jumping main line plus filaments.
        float tick = floor(t * 22.0 + param * 37.0);
        float off = (noise(vec2(uv.y * 7.0 + param * 31.0, tick)) - 0.5) * 0.55
                  + (noise(vec2(uv.y * 23.0, tick * 1.7 + 4.0)) - 0.5) * 0.22;
        float d = abs(uv.x - 0.5 - off * 0.55);
        float line = exp(-d * d * 1400.0);
        float glow = exp(-d * d * 60.0) * 0.55;
        float offB = (noise(vec2(uv.y * 11.0 - 5.0, tick * 2.3)) - 0.5) * 0.9;
        float dB = abs(uv.x - 0.5 - offB * 0.5);
        float fil = exp(-dB * dB * 2600.0) * step(0.55, noise(vec2(uv.y * 3.0, tick * 0.7))) * 0.7;
        float flick = 0.72 + 0.28 * hash(vec2(tick, param));
        float ends = smoothstep(0.0, 0.05, uv.y) * smoothstep(1.0, 0.95, uv.y);
        lum = (line + glow + fil) * flick * ends;
        core = (line + fil * 0.6) * ends;
    } else if (mode < 4.5) {
        // Shield (3 sacred, 4 hexagonal): camera-facing bubble, fresnel rim, pattern, ripple (prog).
        vec2 p = uv * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;
        float z = sqrt(max(0.0, 1.0 - r * r));
        float fres = pow(1.0 - z, 2.4);
        vec2 sp = p / (z + 0.35);
        float pattern;
        if (mode < 3.5) {
            float ang = atan(p.y, p.x);
            float rays = pow(abs(cos(ang * 6.0 + t * 0.6)), 24.0) * smoothstep(0.2, 0.9, r);
            float rings = ringLine(fract(length(sp) * 1.2 - t * 0.25), 0.5, 0.06);
            pattern = rays * 0.6 + rings * 0.35;
        } else {
            vec3 hc = hexCell(sp * 2.4 + vec2(0.0, t * 0.2));
            float edge = smoothstep(0.07, 0.0, hc.x);
            float blink = step(0.82, hash(hc.yz + floor(t * 3.0)));
            pattern = edge * 0.8 + blink * 0.25 * smoothstep(0.2, 0.0, hc.x - 0.25);
        }
        float wave = ringLine(r, prog * 1.15, 0.08) * (1.0 - prog);
        lum = fres * 0.95 + pattern * (0.25 + fres) + wave * 0.9 + 0.04;
        lum *= smoothstep(1.0, 0.96, r);
        core = smoothstep(0.7, 1.0, fres) * 0.55 + wave * 0.5;
    } else if (mode < 7.5) {
        // Ground circles drawn progressively (prog). 5 mage runes, 6 guardian sacred, 7 engineer gear.
        vec2 p = uv * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;
        float ang = atan(p.y, p.x);
        float a01 = (ang + PI) / (2.0 * PI);
        float outer = (ringLine(r, 0.95, 0.012) + ringLine(r, 0.90, 0.008) * 0.8) * reveal(a01, prog, 0.0);
        float inner = 0.0;
        float fill = 0.0;
        if (mode < 5.5) {
            float ticks = step(0.9, r) * step(r, 0.95) * smoothstep(0.08, 0.0, abs(fract(a01 * 64.0) - 0.5) - 0.42);
            float sector = floor(a01 * 28.0);
            vec2 cell = vec2(fract(a01 * 28.0), (r - 0.66) / 0.2);
            float glyph = 0.0;
            if (r > 0.66 && r < 0.86) {
                vec2 g = floor(cell * vec2(3.0, 4.0));
                vec2 f = fract(cell * vec2(3.0, 4.0));
                float on = step(0.5, hash(g + sector * 7.0 + variant));
                glyph = on * max(smoothstep(0.2, 0.0, abs(f.x - 0.5)),
                                 smoothstep(0.2, 0.0, abs(f.y - 0.5)) * step(0.4, hash(g.yx + sector)));
            }
            float star = 0.0;
            for (int k = 0; k < 6; k++) {
                float a = float(k) * PI / 3.0 + t * 0.15;
                star = max(star, smoothstep(0.012, 0.0, abs(r * cos(ang - a) - 0.52)) * step(r, 0.605));
            }
            inner = ticks * reveal(a01, prog, 0.1)
                  + glyph * reveal(a01, prog, 0.3) * (0.7 + 0.3 * sin(t * 3.0 + sector))
                  + (ringLine(r, 0.64, 0.01) + star * 0.8) * reveal(a01, prog, 0.5)
                  + ringLine(r, 0.2, 0.012) * reveal(a01, prog, 0.7);
        } else if (mode < 6.5) {
            float local = abs(fract(a01 * 12.0) - 0.5) * 2.0;
            float spike = step(0.5, r) * step(r, 0.86) * smoothstep(0.05, 0.0, local - (0.86 - r) / 0.36 * 0.9);
            float crossLine = max(smoothstep(0.015, 0.0, abs(p.x)), smoothstep(0.015, 0.0, abs(p.y))) * step(r, 0.84);
            float rays = pow(abs(cos(ang * 12.0 - t * 0.8)), 40.0) * smoothstep(0.3, 0.9, r) * 0.4;
            inner = spike * 0.6 * reveal(a01, prog, 0.2) + crossLine * reveal(a01, prog, 0.45)
                  + (ringLine(r, 0.42, 0.01) + ringLine(r, 0.48, 0.02) * 0.4) * reveal(a01, prog, 0.3) + rays * prog;
            fill = exp(-r * r * 30.0) * prog;
        } else {
            float teeth = step(0.5, fract(a01 * 24.0 + t * 0.05));
            float gear = smoothstep(0.012, 0.0, abs(r - (0.86 + 0.05 * teeth)))
                       + step(0.86, r) * step(r, 0.86 + 0.05 * teeth) * 0.25;
            vec3 hc = hexCell(p * 5.0);
            float grid = smoothstep(0.06, 0.0, hc.x) * step(hexDist(p), 0.62);
            float pulse = smoothstep(0.15, 0.0, abs(fract(length(hc.yz) * 0.12 - t * 0.6) - 0.5) - 0.35);
            float hexLine = smoothstep(0.012, 0.0, abs(hexDist(p) - 0.64));
            inner = gear * reveal(a01, prog, 0.1) + hexLine * reveal(a01, prog, 0.3) + grid * (0.35 + pulse * 0.65) * prog;
        }
        lum = outer + inner + fill;
        core = smoothstep(0.75, 1.0, lum) * 0.8;
    } else if (mode < 8.5) {
        // Thick torn shockwave, sharp outer front.
        vec2 p = uv * 2.0 - 1.0;
        float r = length(p);
        float ang = atan(p.y, p.x);
        float front = 0.9;
        float body = r > front ? smoothstep(front + 0.05, front, r) : exp(-pow((front - r) / 0.22, 2.0));
        float tear = fbm(vec2(ang * 3.0 + param * 9.0, r * 4.0 - t * 2.0));
        lum = body * (0.45 + tear * 0.9);
        core = smoothstep(0.03, 0.0, abs(r - front + 0.015)) * 0.8;
    } else {
        // Energy beam: x across, y along; scrolling streaks.
        float d = abs(uv.x * 2.0 - 1.0);
        float body = exp(-d * d * 6.0);
        float streaks = fbm(vec2(uv.x * 4.0 + param * 7.0, uv.y * 6.0 - t * 5.0));
        float ends = smoothstep(0.0, 0.04, uv.y) * smoothstep(1.0, 0.96, uv.y);
        lum = body * (0.55 + streaks * 0.8) * ends;
        core = exp(-d * d * 60.0) * ends;
    }

    lum = clamp(lum, 0.0, 1.0);
    vec3 rgb = mix(vertexColor.rgb, vec3(1.0), clamp(core, 0.0, 1.0));
    fragColor = vec4(rgb, lum * vertexColor.a) * ColorModulator;
}
