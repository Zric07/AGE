#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform sampler2D uDepth;
uniform sampler2D uFocus;
uniform vec2  uTexel;
uniform vec2  uDepthParams;
uniform float uStrength;
uniform float uMaxCoC;
uniform float uHalfTexelY;

out vec4 FragColor;

float coc(vec2 uv) {
    float ndc = texture(uDepth, uv).r * 2.0 - 1.0;
    float distance = uDepthParams.y / (ndc + uDepthParams.x);
    float focus = texelFetch(uFocus, ivec2(0), 0).r;
    return clamp((distance - focus) / max(distance, 0.0001) * uStrength * uMaxCoC, -uMaxCoC, uMaxCoC);
}

float brightest(vec3 c) {
    return max(c.r, max(c.g, c.b));
}

void main() {
    vec2 o = uTexel * 0.5;
    vec2 uv0 = vUV + vec2(-o.x, -o.y);
    vec2 uv1 = vUV + vec2(o.x, -o.y);
    vec2 uv2 = vUV + vec2(-o.x, o.y);
    vec2 uv3 = vUV + vec2(o.x, o.y);

    vec3 c0 = texture(uSource, uv0).rgb;
    vec3 c1 = texture(uSource, uv1).rgb;
    vec3 c2 = texture(uSource, uv2).rgb;
    vec3 c3 = texture(uSource, uv3).rgb;

    float k0 = coc(uv0), k1 = coc(uv1), k2 = coc(uv2), k3 = coc(uv3);

    float w0 = 1.0 / (brightest(c0) + 1.0);
    float w1 = 1.0 / (brightest(c1) + 1.0);
    float w2 = 1.0 / (brightest(c2) + 1.0);
    float w3 = 1.0 / (brightest(c3) + 1.0);

    vec3 color = (c0 * w0 + c1 * w1 + c2 * w2 + c3 * w3) / (w0 + w1 + w2 + w3);

    float low = min(min(k0, k1), min(k2, k3));
    float high = max(max(k0, k1), max(k2, k3));
    float size = -low > high ? low : high;

    color *= smoothstep(0.0, uHalfTexelY * 2.0, abs(size));
    FragColor = vec4(color, size);
}
