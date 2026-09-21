#version 330 core
in vec2 vUV;

uniform sampler2D uDepth;
uniform mat4 uProj;
uniform mat4 uInvProj;

uniform vec3  uKernel[16];
uniform float uRadius;
uniform float uBias;
uniform float uStrength;

out vec4 FragColor;

/* Vom Tiefenwert zurueck auf den Punkt im Blickraum. */
vec3 viewPosition(vec2 uv) {
    float d = texture(uDepth, uv).r;
    vec4 view = uInvProj * vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);

    return view.xyz / view.w;
}

void main() {
    vec3 pos = viewPosition(vUV);

    /* Normale aus der Tiefe; Ableitungen vor jedem return bilden. */
    vec3 N = normalize(cross(dFdx(pos), dFdy(pos)));

    /* Nichts gezeichnet: die ferne Ebene bleibt unverdeckt. */
    if (texture(uDepth, vUV).r >= 0.9999) {
        FragColor = vec4(1.0);
        return;
    }

    if (dot(N, normalize(-pos)) < 0.0) {
        N = -N;
    }

    /* Zufaellig gedrehtes Achsenkreuz bricht das Abtastmuster auf. */
    float angle = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) * 6.2831853;
    vec3 randomVec = vec3(cos(angle), sin(angle), 0.0);

    vec3 T = normalize(randomVec - N * dot(randomVec, N));
    mat3 TBN = mat3(T, cross(N, T), N);

    float occlusion = 0.0;

    for (int i = 0; i < 16; i++) {
        vec3 samplePos = pos + TBN * uKernel[i] * uRadius;

        vec4 projected = uProj * vec4(samplePos, 1.0);
        vec2 uv = (projected.xy / projected.w) * 0.5 + 0.5;

        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
            continue;
        }

        float sceneZ = viewPosition(uv).z;

        /* Nur Nachbarn in Reichweite zaehlen, sonst dunkle Saeume. */
        float range = smoothstep(0.0, 1.0, uRadius / max(abs(pos.z - sceneZ), 0.0001));

        occlusion += (sceneZ >= samplePos.z + uBias ? 1.0 : 0.0) * range;
    }

    FragColor = vec4(clamp(1.0 - (occlusion / 16.0) * uStrength, 0.0, 1.0));
}
