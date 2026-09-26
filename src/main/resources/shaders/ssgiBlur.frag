#version 330 core
/* Raeumlich glaetten, aber nur ueber gleich tiefe Nachbarn. */
in vec2 vUV;

uniform sampler2D uSource;
uniform sampler2D uDepth;
uniform vec2  uTexel;
uniform vec2  uDepthParams;
uniform float uSpread;

out vec4 FragColor;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

void main() {
    float here = linearDepth(texture(uDepth, vUV).r);
    vec4 sum = vec4(0.0);
    float weights = 0.0;

    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 uv = vUV + vec2(x, y) * uTexel * uSpread;
            float there = linearDepth(texture(uDepth, uv).r);
            float w = exp(-abs(there - here) / (0.02 * here + 0.02)) * exp(-float(x * x + y * y) * 0.18);
            sum += texture(uSource, uv) * w;
            weights += w;
        }
    }

    FragColor = sum / max(weights, 0.0001);
}
