#version 330 core
/* Streulicht ueber die Zeit sammeln; Ruecksprung nur, wo die Tiefe passt. */
in vec2 vUV;

uniform sampler2D uCurrent;
uniform sampler2D uHistory;
uniform sampler2D uHistoryDepth;
uniform sampler2D uDepth;
uniform mat4  uReproject;
uniform vec2  uDepthParams;
uniform int   uReset;

layout(location = 0) out vec4 FragColor;
layout(location = 1) out float Depth;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

void main() {
    vec4 current = texture(uCurrent, vUV);
    float raw = texture(uDepth, vUV).r;
    float here = linearDepth(raw);
    Depth = here;

    vec4 before = uReproject * vec4(vUV * 2.0 - 1.0, raw * 2.0 - 1.0, 1.0);
    vec2 previous = before.xy / before.w * 0.5 + 0.5;
    float expected = linearDepth(before.z / before.w * 0.5 + 0.5);

    if (uReset == 1 || raw >= 0.9999 || any(lessThan(previous, vec2(0.0))) || any(greaterThan(previous, vec2(1.0)))) {
        FragColor = current;
        return;
    }

    float past = texture(uHistoryDepth, previous).r;

    if (abs(past - expected) > 0.05 * expected + 0.05) {
        FragColor = current;
        return;
    }

    vec4 history = texture(uHistory, previous);
    FragColor = mix(history, current, 0.08);
}
