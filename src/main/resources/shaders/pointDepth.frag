#version 330 core
in vec3 vWorldPos;
in vec2 vUV;

uniform vec3  uLightPos;
uniform float uFarPlane;
uniform sampler2D uColorMap;
uniform vec2  uTiling;
uniform float uCutout;

void main() {
    if (uCutout > 0.0 && texture(uColorMap, vUV * uTiling).a < uCutout) {
        discard;
    }
    gl_FragDepth = length(vWorldPos - uLightPos) / uFarPlane;
}
