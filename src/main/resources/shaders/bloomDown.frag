#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform vec2  uTexel;
uniform float uThreshold;

out vec4 FragColor;

vec3 safe(vec3 c) {
    return any(isnan(c)) || any(isinf(c)) ? vec3(0.0) : min(c, vec3(64.0));
}

void main() {
    vec3 c = safe(texture(uSource, vUV).rgb) * 0.5;

    c += safe(texture(uSource, vUV + uTexel * vec2(-1.0, -1.0)).rgb) * 0.125;
    c += safe(texture(uSource, vUV + uTexel * vec2( 1.0, -1.0)).rgb) * 0.125;
    c += safe(texture(uSource, vUV + uTexel * vec2(-1.0,  1.0)).rgb) * 0.125;
    c += safe(texture(uSource, vUV + uTexel * vec2( 1.0,  1.0)).rgb) * 0.125;

    if (uThreshold > 0.0) {
        float brightness = max(c.r, max(c.g, c.b));
        float knee = uThreshold * 0.5;
        float soft = clamp(brightness - uThreshold + knee, 0.0, 2.0 * knee);
        float weight = max(soft * soft / (4.0 * knee + 0.0001), brightness - uThreshold)
                     / max(brightness, 0.0001);

        c *= weight;
    }

    FragColor = vec4(c, 1.0);
}
