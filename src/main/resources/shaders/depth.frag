#version 330 core
in vec2 vUV;

uniform sampler2D uColorMap;
uniform vec2  uTiling;
uniform float uCutout;

void main() {
    if (uCutout > 0.0 && texture(uColorMap, vUV * uTiling).a < uCutout) {
        discard;
    }
}
