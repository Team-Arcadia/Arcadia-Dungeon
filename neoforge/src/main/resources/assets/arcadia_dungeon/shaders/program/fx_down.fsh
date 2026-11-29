#version 150

// Arcadia Dungeon: downsample of the light-only effect target (13 taps), soft knee.
uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec2 o = oneTexel;
    vec3 c = texture(DiffuseSampler, texCoord).rgb * 0.25;
    c += (texture(DiffuseSampler, texCoord + vec2(-o.x, -o.y)).rgb + texture(DiffuseSampler, texCoord + vec2(o.x, -o.y)).rgb
        + texture(DiffuseSampler, texCoord + vec2(-o.x, o.y)).rgb + texture(DiffuseSampler, texCoord + vec2(o.x, o.y)).rgb) * 0.125;
    c += (texture(DiffuseSampler, texCoord + vec2(-2.0 * o.x, 0.0)).rgb + texture(DiffuseSampler, texCoord + vec2(2.0 * o.x, 0.0)).rgb
        + texture(DiffuseSampler, texCoord + vec2(0.0, -2.0 * o.y)).rgb + texture(DiffuseSampler, texCoord + vec2(0.0, 2.0 * o.y)).rgb) * 0.0625;
    float peak = max(c.r, max(c.g, c.b));
    c *= smoothstep(0.02, 0.25, peak);
    fragColor = vec4(c, 1.0);
}
