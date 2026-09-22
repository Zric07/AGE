#version 330 core
in vec2 vUV;

uniform sampler2D uDepth;
uniform sampler2D uBefore;
uniform vec2  uDepthParams;
uniform float uFocus;
uniform float uAdapt;

out float Focus;

float distanceAt(vec2 uv) {
    float ndc = texture(uDepth, uv).r * 2.0 - 1.0;
    return uDepthParams.y / (ndc + uDepthParams.x);
}

void main() {
    if (uFocus > 0.0) {
        Focus = uFocus;
        return;
    }

    float nearest = distanceAt(vec2(0.5));

    for (int i = 0; i < 8; i++) {
        float angle = float(i) * 0.785398;
        nearest = min(nearest, distanceAt(vec2(0.5) + vec2(cos(angle), sin(angle)) * vec2(0.03, 0.05)));
    }

    float before = texelFetch(uBefore, ivec2(0), 0).r;
    Focus = before > 0.0 ? mix(before, nearest, uAdapt) : nearest;
}
