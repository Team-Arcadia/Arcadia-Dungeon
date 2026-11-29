#version 150

// Arcadia Dungeon: final composite. Shockwave distortion of the scene, additive bloom of the effects,
// impact frame (invert / high-contrast desaturation), desaturation, light chromatic aberration.
uniform sampler2D DiffuseSampler;
uniform sampler2D BloomSampler;

uniform float BloomStrength;
uniform float ImpactMode;
uniform float ImpactAmount;
uniform float Desaturate;
uniform float ShockX;
uniform float ShockY;
uniform float ShockRadius;
uniform float ShockStrength;
uniform float Aspect;
uniform float Aberration;
uniform float ImpactR;
uniform float ImpactG;
uniform float ImpactB;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
    if (ShockStrength > 0.0) {
        vec2 d = uv - vec2(ShockX, ShockY);
        d.x *= Aspect;
        float dist = length(d);
        float band = (dist - ShockRadius) / max(0.02, ShockRadius * 0.35);
        float wave = exp(-band * band) * band;
        if (dist > 0.0001) {
            vec2 dir = d / dist;
            dir.x /= Aspect;
            uv -= dir * wave * ShockStrength * 0.035;
        }
    }
    vec3 scene;
    if (Aberration > 0.0) {
        vec2 off = (uv - 0.5) * Aberration * 0.012;
        scene = vec3(texture(DiffuseSampler, uv + off).r, texture(DiffuseSampler, uv).g, texture(DiffuseSampler, uv - off).b);
    } else {
        scene = texture(DiffuseSampler, uv).rgb;
    }
    vec3 bloom = texture(BloomSampler, uv).rgb;
    vec3 c = scene + bloom * BloomStrength;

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
