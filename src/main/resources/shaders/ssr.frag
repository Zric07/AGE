#version 330 core
in vec2 vUV;

uniform sampler2D uDepth;
uniform sampler2D uColor;
uniform sampler2D uMirror;
uniform sampler2D uGloss;
uniform sampler2D uFacing;

uniform mat4  uProj;
uniform mat4  uInvProj;
uniform mat4  uView;
uniform vec2  uDepthParams;
uniform float uFrame;
uniform float uMaxRough;
uniform float uMaxLod;
uniform int   uSteps;

out vec4 FragColor;

const float GROWTH = 1.08;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

vec3 viewPosition(vec2 uv, float raw) {
    vec4 p = uInvProj * vec4(uv * 2.0 - 1.0, raw * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

vec3 decodeNormal(vec2 e) {
    vec3 n = vec3(e.x, 1.0 - abs(e.x) - abs(e.y), e.y);

    if (n.y < 0.0) {
        vec2 f = (1.0 - abs(n.zx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.z >= 0.0 ? 1.0 : -1.0);
        n.x = f.x;
        n.z = f.y;
    }
    return normalize(n);
}

vec2 project(vec3 p) {
    vec4 clip = uProj * vec4(p, 1.0);
    return clip.xy / clip.w * 0.5 + 0.5;
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p + uFrame * 5.588238, vec2(0.06711056, 0.00583715))));
}

void main() {
    float raw = texture(uDepth, vUV).r;
    vec4 mirror = texture(uMirror, vUV);
    vec3 gloss = texture(uGloss, vUV).rgb;
    float rough = mirror.a;

    if (raw >= 0.99999 || rough > uMaxRough || dot(gloss, vec3(1.0)) < 0.004) {
        FragColor = vec4(0.0);
        return;
    }

    vec3 P = viewPosition(vUV, raw);
    vec3 N = normalize(mat3(uView) * decodeNormal(texture(uFacing, vUV).xy));
    vec3 V = normalize(P);
    vec3 R = normalize(reflect(V, N));

    float towardCamera = 1.0 - smoothstep(0.15, 0.55, R.z);

    if (towardCamera <= 0.0) {
        FragColor = vec4(0.0);
        return;
    }

    float distanceToEye = -P.z;
    float stride = 0.02 + distanceToEye * 0.006;
    float travelled = stride * (0.35 + 0.65 * noise(gl_FragCoord.xy));
    vec3 origin = P + N * (0.01 + distanceToEye * 0.002);
    float before = 0.0;
    float hitAt = -1.0;
    int step = 0;

    for (int i = 0; i < 64; i++) {
        if (i >= uSteps) {
            break;
        }

        vec3 Q = origin + R * travelled;

        if (Q.z > -0.05) {
            break;
        }

        vec2 uv = project(Q);

        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
            break;
        }

        float scene = linearDepth(texture(uDepth, uv).r);
        float gap = -Q.z - scene;
        float thickness = max(0.04 + scene * 0.01, stride * 2.0);

        if (gap > 0.0 && gap < thickness) {
            float low = before;
            float high = travelled;

            for (int k = 0; k < 6; k++) {
                float mid = (low + high) * 0.5;
                vec3 M = origin + R * mid;
                float d = -M.z - linearDepth(texture(uDepth, project(M)).r);

                if (d > 0.0) {
                    high = mid;
                } else {
                    low = mid;
                }
            }
            hitAt = high;
            step = i;
            break;
        }

        before = travelled;
        travelled += stride;
        stride *= GROWTH;
    }

    if (hitAt < 0.0) {
        FragColor = vec4(0.0);
        return;
    }

    vec3 H = origin + R * hitAt;
    vec2 uv = project(H);

    if (texture(uDepth, uv).r >= 0.99999) {
        FragColor = vec4(0.0);
        return;
    }

    vec2 border = min(uv, 1.0 - uv);
    float edge = smoothstep(0.0, 0.08, min(border.x, border.y));
    float reach = 1.0 - smoothstep(0.65, 1.0, float(step) / float(uSteps));
    float smoothness = 1.0 - smoothstep(uMaxRough * 0.55, uMaxRough, rough);
    float confidence = clamp(edge * reach * smoothness * towardCamera, 0.0, 1.0);

    float spread = rough * rough * hitAt / max(distanceToEye, 0.1) * 40.0;
    vec3 color = textureLod(uColor, uv, clamp(log2(max(spread, 1.0)) + rough * 2.0, 0.0, uMaxLod)).rgb;

    if (any(isnan(color)) || any(isinf(color))) {
        color = vec3(0.0);
        confidence = 0.0;
    }

    FragColor = vec4(min(color, vec3(64.0)) * confidence, confidence);
}
