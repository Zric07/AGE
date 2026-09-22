#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform sampler2D uDepth;
uniform vec2 uTexel;
uniform vec2 uDepthParams;

out vec4 FragColor;

float distanceAt(vec2 uv) {
    return uDepthParams.y / (texture(uDepth, uv).r * 2.0 - 1.0 + uDepthParams.x);
}

void main() {
    float centre = distanceAt(vUV);
    float tolerance = 0.1 * centre + 0.1;
    vec3 sum = vec3(0.0);
    float weight = 0.0;

    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 uv = vUV + vec2(x, y) * uTexel;
            float w = exp(-abs(distanceAt(uv) - centre) / tolerance) * (3.0 - 0.5 * float(abs(x) + abs(y)));

            sum += texture(uSource, uv).rgb * w;
            weight += w;
        }
    }

    FragColor = vec4(sum / max(weight, 0.0001), 1.0);
}
