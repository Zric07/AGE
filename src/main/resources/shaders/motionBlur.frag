#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform sampler2D uDepth;
uniform sampler2D uVelocity;
uniform mat4  uReproject;
uniform vec2  uTexel;
uniform vec2  uDepthParams;
uniform float uAmount;
uniform float uFrame;
uniform int   uMotion;

out vec4 FragColor;

const int SAMPLES = 12;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

vec2 motionAt(vec2 uv) {
    vec2 motion = uMotion == 1 ? texture(uVelocity, uv).rg : vec2(1000.0);

    if (motion.x > 100.0) {
        float depth = texture(uDepth, uv).r;
        vec4 before = uReproject * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        motion = uv - (before.xy / before.w * 0.5 + 0.5);
    }
    return motion;
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p + uFrame * 5.588238, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec3 centre = texture(uSource, vUV).rgb;
    vec2 motion = motionAt(vUV) * uAmount;
    float pixels = length(motion / uTexel);

    if (pixels < 0.5) {
        FragColor = vec4(centre, 1.0);
        return;
    }

    float most = 48.0;
    motion *= min(1.0, most / pixels);

    float depth = linearDepth(texture(uDepth, vUV).r);
    float jitter = noise(gl_FragCoord.xy) - 0.5;
    vec3 sum = centre;
    float weight = 1.0;

    for (int i = 0; i < SAMPLES; i++) {
        float t = (float(i) + 0.5 + jitter) / float(SAMPLES) - 0.5;
        vec2 uv = clamp(vUV + motion * t, uTexel, 1.0 - uTexel);
        float sampleDepth = linearDepth(texture(uDepth, uv).r);
        float front = sampleDepth < depth - 0.1 ? length(motionAt(uv) * uAmount / uTexel) / max(pixels, 1.0) : 1.0;
        float w = clamp(front, 0.0, 1.0);

        sum += texture(uSource, uv).rgb * w;
        weight += w;
    }

    FragColor = vec4(sum / weight, 1.0);
}
