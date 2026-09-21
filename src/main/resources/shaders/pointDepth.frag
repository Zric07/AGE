#version 330 core
in vec3 vWorldPos;

uniform vec3  uLightPos;
uniform float uFarPlane;

void main() {
    gl_FragDepth = length(vWorldPos - uLightPos) / uFarPlane;
}
