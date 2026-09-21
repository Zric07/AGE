#version 330 core
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNormal;
layout(location=4) in vec4 aSkin;

uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProj;
uniform mat4 uNormalMat;

uniform int  uSkinned;
uniform mat4 uBones[32];

out vec3 vWorldPos;
out vec3 vNormal;

invariant gl_Position;

void main() {
    vec3 localPos = aPos;
    vec3 localNormal = aNormal;

    if (uSkinned == 1) {
        int a = int(aSkin.x);
        int b = int(aSkin.y);
        float wa = aSkin.z;
        float wb = aSkin.w;

        mat4 skin = uBones[a] * wa + uBones[b] * wb;

        localPos     = (skin * vec4(aPos, 1.0)).xyz;
        localNormal  = (skin * vec4(aNormal, 0.0)).xyz;
    }

    vec4 world  = uModel * vec4(localPos, 1.0);
    vWorldPos   = world.xyz;
    gl_Position = uProj * uView * world;

    vNormal = normalize((uNormalMat * vec4(localNormal, 0.0)).xyz);
}
