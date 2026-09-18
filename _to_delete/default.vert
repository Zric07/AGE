#version 330 core
        layout(location=0) in vec3 aPos;
        layout(location=1) in vec3 aNormal;
        layout(location=2) in vec2 aUV;
        layout(location=3) in vec3 aTangent;
        layout(location=4) in vec4 aSkin;

        uniform mat4 uModel;
        uniform mat4 uView;
        uniform mat4 uProj;
        uniform mat4 uNormalMat;
        uniform mat4 uLightSpaceMatrix;

        /*
         * Verschiebt den Punkt fuer die Schattensuche ein Stueck entlang
         * seiner Normale. Das ist der Normal-Offset-Bias: er loest das
         * Streifenmuster (Shadow Acne) sauberer als ein reiner
         * Tiefenversatz, weil er den Fehler dort verschiebt, wo er
         * entsteht - an schraeg beleuchteten Flaechen.
         */
        uniform float uNormalOffset;

        uniform int  uSkinned;
        uniform mat4 uBones[32];

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec2 vUV;
        out mat3 vTBN;
        out vec4 vLightSpacePos;

        void main() {
            vec3 localPos = aPos;
            vec3 localNormal = aNormal;
            vec3 localTangent = aTangent;

            if (uSkinned == 1) {
                int a = int(aSkin.x);
                int b = int(aSkin.y);
                float wa = aSkin.z;
                float wb = aSkin.w;

                mat4 skin = uBones[a] * wa + uBones[b] * wb;

                localPos     = (skin * vec4(aPos, 1.0)).xyz;
                localNormal  = (skin * vec4(aNormal, 0.0)).xyz;
                localTangent = (skin * vec4(aTangent, 0.0)).xyz;
            }

            vec4 world  = uModel * vec4(localPos, 1.0);
            vWorldPos   = world.xyz;
            gl_Position = uProj * uView * world;

            vec3 N = normalize((uNormalMat * vec4(localNormal,  0.0)).xyz);
            vec3 T = normalize((uNormalMat * vec4(localTangent, 0.0)).xyz);
            T = normalize(T - dot(T, N) * N);
            vec3 B = cross(N, T);
            vTBN = mat3(T, B, N);

            vNormal        = N;
            vUV            = aUV;
            vLightSpacePos = uLightSpaceMatrix * vec4(world.xyz + N * uNormalOffset, 1.0);
        }
