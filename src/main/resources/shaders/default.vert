#version 330 core
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNormal;
layout(location=2) in vec2 aUV;
layout(location=3) in vec4 aTangent;
layout(location = 4) in vec4 aJoints;
layout(location = 5) in vec4 aWeights;
layout(location = 6) in mat4 aModel;
layout(location = 10) in mat3 aNormalMat;

uniform mat4 uView;
uniform mat4 uProj;

uniform int  uSkinned;
uniform samplerBuffer uBones;

mat4 bone(float index) {
    int base = int(index) * 4;
    return mat4(texelFetch(uBones, base), texelFetch(uBones, base + 1),
                texelFetch(uBones, base + 2), texelFetch(uBones, base + 3));
}

mat4 skinMatrix() {
    return bone(aJoints.x) * aWeights.x + bone(aJoints.y) * aWeights.y
         + bone(aJoints.z) * aWeights.z + bone(aJoints.w) * aWeights.w;
}

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUV;
out vec4 vTangent;

invariant gl_Position;

void main() {
    vec3 localPos = aPos;
    vec3 localNormal = aNormal;
    vec3 localTangent = aTangent.xyz;

    if (uSkinned == 1) {
        mat4 skin = skinMatrix();

        localPos     = (skin * vec4(aPos, 1.0)).xyz;
        localNormal  = (skin * vec4(aNormal, 0.0)).xyz;
        localTangent = (skin * vec4(aTangent.xyz, 0.0)).xyz;
    }

    vec4 world  = aModel * vec4(localPos, 1.0);
    vWorldPos   = world.xyz;
    gl_Position = uProj * uView * world;

    vNormal = normalize(aNormalMat * localNormal);
    vTangent = vec4(normalize(mat3(aModel) * localTangent), aTangent.w);
    vUV = aUV;
}
