#version 150

// Arcadia Dungeon: final composite. Up to four distortion sources (expanding shock rings, shimmering heat discs)
// bend the scene inside the clip rectangle; two-scale additive bloom of the effects (tight + wide halo, softened over
// bright pixels); impact frame (invert / high-contrast desaturation); desaturation; light chromatic aberration.
uniform sampler2D DiffuseSampler;
uniform sampler2D BloomSampler;
uniform sampler2D BloomWideSampler;

uniform float BloomStrength;
uniform float BloomWide;
uniform float ImpactMode;
uniform float ImpactAmount;
uniform float Desaturate;
uniform float Aspect;
uniform float Aberration;
uniform float ImpactR;
uniform float ImpactG;
uniform float ImpactB;
uniform float FxTime;
uniform float ClipX0;
uniform float ClipY0;
uniform float ClipX1;
uniform float ClipY1;

// Source i: centre (X, Y in uv), radius R and ring thickness T (uv height units, aspect-corrected), strength S (0..1),
// H > 0.5: heat shimmer instead of a shock ring, Q: vertical squash of a ring lying on the ground (1: circle).
uniform float DistX0;
uniform float DistY0;
uniform float DistR0;
uniform float DistT0;
uniform float DistS0;
uniform float DistH0;
uniform float DistQ0;
uniform float DistX1;
uniform float DistY1;
uniform float DistR1;
uniform float DistT1;
uniform float DistS1;
uniform float DistH1;
uniform float DistQ1;
uniform float DistX2;
uniform float DistY2;
uniform float DistR2;
uniform float DistT2;
uniform float DistS2;
uniform float DistH2;
uniform float DistQ2;
uniform float DistX3;
uniform float DistY3;
uniform float DistR3;
uniform float DistT3;
uniform float DistS3;
uniform float DistH3;
uniform float DistQ3;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec2 shock(vec2 uv, vec2 c, float r, float t, float s, float q) {
    vec2 d = uv - c;
    d.x *= Aspect;
    d.y /= q;
    float dist = length(d);
    float band = (dist - r) / max(0.004, t);
    if (dist < 0.0001 || abs(band) > 3.0) {
        return vec2(0.0);
    }
    float wave = exp(-band * band) * band;
    vec2 dir = d / dist;
    dir.x /= Aspect;
    dir.y *= q;
    return -dir * wave * s * clamp(t * 0.9, 0.003, 0.035);
}

vec2 heat(vec2 uv, vec2 c, float r, float s) {
    vec2 d = uv - c;
    d.x *= Aspect;
    float dist = length(d);
    if (dist >= r) {
        return vec2(0.0);
    }
    // Phases in disc units: the shimmer keeps its look at any distance, and rises.
    vec2 q = d / max(r, 0.001);
    float m = 1.0 - smoothstep(0.4, 1.0, dist / r);
    float a = sin(q.y * 9.0 - FxTime * 7.0 + sin(q.x * 6.0 + FxTime * 2.3) * 1.7);
    float b = sin(q.x * 11.0 + FxTime * 5.1 + q.y * 4.0);
    float amp = s * m * clamp(r * 0.05, 0.0015, 0.009);
    return vec2(a * amp / Aspect, b * amp * 0.6);
}

vec2 source(vec2 uv, float x, float y, float r, float t, float s, float h, float q) {
    if (s <= 0.0) {
        return vec2(0.0);
    }
    return h > 0.5 ? heat(uv, vec2(x, y), r, s) : shock(uv, vec2(x, y), r, t, s, clamp(q, 0.1, 1.0));
}

void main() {
    vec2 uv = texCoord;
    if (DistS0 + DistS1 + DistS2 + DistS3 > 0.0) {
        vec2 lo = vec2(ClipX0, ClipY0);
        vec2 hi = vec2(ClipX1, ClipY1);
        if (all(greaterThanEqual(uv, lo)) && all(lessThanEqual(uv, hi))) {
            vec2 off = source(uv, DistX0, DistY0, DistR0, DistT0, DistS0, DistH0, DistQ0)
                + source(uv, DistX1, DistY1, DistR1, DistT1, DistS1, DistH1, DistQ1)
                + source(uv, DistX2, DistY2, DistR2, DistT2, DistS2, DistH2, DistQ2)
                + source(uv, DistX3, DistY3, DistR3, DistT3, DistS3, DistH3, DistQ3);
            // Never pull pixels from outside the clip (the Atelier view stays inside its frame).
            uv = clamp(uv + off, lo + oneTexel * 0.5, hi - oneTexel * 0.5);
        }
    }
    vec3 scene;
    if (Aberration > 0.0) {
        vec2 off = (uv - 0.5) * Aberration * 0.012;
        scene = vec3(texture(DiffuseSampler, uv + off).r, texture(DiffuseSampler, uv).g, texture(DiffuseSampler, uv - off).b);
    } else {
        scene = texture(DiffuseSampler, uv).rgb;
    }
    vec3 c = scene;
    if (BloomStrength > 0.0) {
        vec3 bloom = texture(BloomSampler, uv).rgb + texture(BloomWideSampler, uv).rgb * BloomWide;
        // Softened over bright pixels: the halo reads on dark ground without washing light areas to white.
        c += bloom * BloomStrength * (vec3(1.0) - 0.45 * clamp(scene, 0.0, 1.0));
    }

    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(c, vec3(grey), clamp(Desaturate, 0.0, 1.0));

    if (ImpactAmount > 0.0) {
        vec3 frame;
        if (ImpactMode < 0.5) {
            frame = vec3(1.0) - clamp(c, 0.0, 1.0);
        } else {
            float g = smoothstep(0.18, 0.42, dot(c, vec3(0.299, 0.587, 0.114)));
            frame = mix(vec3(0.02), vec3(ImpactR, ImpactG, ImpactB), g);
        }
        c = mix(c, frame, clamp(ImpactAmount, 0.0, 1.0));
    }
    fragColor = vec4(c, 1.0);
}
