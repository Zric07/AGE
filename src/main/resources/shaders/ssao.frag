#version 330 core
in vec2 vUV;

uniform sampler2D uDepth;
uniform mat4 uProj;
uniform mat4 uInvProj;

uniform vec3  uKernel[16];
uniform float uRadius;
uniform float uBias;
uniform float uStrength;
uniform vec3  uLightView;
uniform float uContact;
uniform vec2  uDepthParams;

out vec4 FragColor;

/* Vom Tiefenwert zurueck auf den Punkt im Blickraum. */
vec3 viewPosition(vec2 uv) {
    float d = texture(uDepth, uv).r;
    vec4 view = uInvProj * vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);

    return view.xyz / view.w;
}

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

float contactShadow(vec3 pos, vec3 N, float jitter) {
    if (uContact <= 0.0 || dot(N, uLightView) <= 0.0) {
        return 1.0;
    }

    float distanceToEye = -pos.z;
    float fade = 1.0 - smoothstep(20.0, 45.0, distanceToEye);

    if (fade <= 0.0) {
        return 1.0;
    }

    float span = uContact * (1.0 + distanceToEye * 0.02);
    vec3 start = pos + N * (0.01 + distanceToEye * 0.0015);
    float shadow = 0.0;

    for (int i = 0; i < 12; i++) {
        float t = (float(i) + fract(jitter * 0.15915494)) / 12.0;
        vec3 p = start + uLightView * span * t;
        vec4 clip = uProj * vec4(p, 1.0);
        vec2 uv = clip.xy / clip.w * 0.5 + 0.5;

        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
            break;
        }

        float gap = -p.z - linearDepth(texture(uDepth, uv).r);

        if (gap > 0.015 + distanceToEye * 0.001 && gap < 0.3 + span * 0.5) {
            shadow = 1.0 - t * 0.5;
            break;
        }
    }

    return 1.0 - shadow * fade;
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

    float contact = contactShadow(pos, N, angle);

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

    FragColor = vec4(clamp(1.0 - (occlusion / 16.0) * uStrength, 0.0, 1.0), contact, 0.0, 1.0);
}
