#version 330 core
in vec2 vUV;

const int TAPS = 22;

uniform sampler2D uSource;
uniform vec2  uKernel[TAPS];
uniform float uMaxCoC;
uniform float uAspect;
uniform float uTexelY;

out vec4 FragColor;

void main() {
    vec4 centre = texture(uSource, vUV);
    vec4 back = vec4(0.0);
    vec4 front = vec4(0.0);
    float margin = uTexelY * 2.0;

    for (int i = 0; i < TAPS; i++) {
        vec2 offset = uKernel[i] * uMaxCoC;
        float distance = length(offset);
        vec4 tap = texture(uSource, vUV + vec2(offset.x / uAspect, offset.y));

        float backCoC = max(min(centre.a, tap.a), 0.0);
        float backWeight = clamp((backCoC - distance + margin) / margin, 0.0, 1.0);
        float frontWeight = clamp((-tap.a - distance + margin) / margin, 0.0, 1.0);
        frontWeight *= step(uTexelY, -tap.a);

        back += vec4(tap.rgb, 1.0) * backWeight;
        front += vec4(tap.rgb, 1.0) * frontWeight;
    }

    back.rgb /= back.a + (back.a == 0.0 ? 1.0 : 0.0);
    front.rgb /= front.a + (front.a == 0.0 ? 1.0 : 0.0);

    float frontAlpha = clamp(front.a * 3.14159265 / float(TAPS), 0.0, 1.0);
    FragColor = vec4(mix(back.rgb, front.rgb, frontAlpha), frontAlpha);
}
