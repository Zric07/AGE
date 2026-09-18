#version 330 core
layout(location = 0) in vec3 aCenter;
layout(location = 1) in vec2 aCorner;
layout(location = 2) in vec4 aColor;
layout(location = 3) in float aSize;

uniform mat4 uView;
uniform mat4 uProj;

out vec2 vCorner;
out vec4 vColor;

void main() {
    vec3 right = vec3(uView[0][0], uView[1][0], uView[2][0]);
    vec3 up    = vec3(uView[0][1], uView[1][1], uView[2][1]);

    vec3 world = aCenter + (right * aCorner.x + up * aCorner.y) * aSize;

    vCorner = aCorner;
    vColor = aColor;
    gl_Position = uProj * uView * vec4(world, 1.0);
}
