#version 150

// Arcadia Dungeon: separable 9-tap gaussian blur along BlurDir (in texels).
uniform sampler2D DiffuseSampler;
uniform vec2 BlurDir;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec2 d = BlurDir * oneTexel;
    vec3 c = texture(DiffuseSampler, texCoord).rgb * 0.2270270;
    c += (texture(DiffuseSampler, texCoord + d * 1.3846154).rgb + texture(DiffuseSampler, texCoord - d * 1.3846154).rgb) * 0.3162162;
    c += (texture(DiffuseSampler, texCoord + d * 3.2307692).rgb + texture(DiffuseSampler, texCoord - d * 3.2307692).rgb) * 0.0702703;
    fragColor = vec4(c, 1.0);
}
