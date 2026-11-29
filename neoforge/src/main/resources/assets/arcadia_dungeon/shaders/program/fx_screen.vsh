#version 150

// Arcadia Dungeon: full-screen pass. The quad spans 0..OutSize, mapped straight to clip space
// (does not depend on ProjMat, so fixed-size targets are covered whole).
in vec4 Position;

uniform vec2 InSize;
uniform vec2 OutSize;

out vec2 texCoord;
out vec2 oneTexel;

void main() {
    vec2 p = Position.xy / OutSize;
    gl_Position = vec4(p * 2.0 - 1.0, 0.2, 1.0);
    texCoord = p;
    oneTexel = 1.0 / InSize;
}
