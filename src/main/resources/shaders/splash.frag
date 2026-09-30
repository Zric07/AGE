#version 330 core
in vec2  vUv;
in float vAge;
in float vDepth;
in float vFade;

uniform sampler2D uDepth;
uniform vec2  uDepthParams;
uniform vec2  uScreenSize;
uniform vec3  uAmbient;
uniform vec3  uSunColor;
uniform float uFlash;
uniform float uStrength;

out vec4 FragColor;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

void main() {
    float scene = linearDepth(texture(uDepth, gl_FragCoord.xy / uScreenSize).r);

    if (vDepth > scene + 0.05 || vFade <= 0.0) {
        discard;
    }

    float t = vAge;
    float spray = 0.0;

    for (int k = 0; k < 6; k++) {
        float lean = (float(k) / 5.0) * 2.0 - 1.0;
        vec2 drop = vec2(lean * t * 0.9, (1.0 - lean * lean * 0.6) * 3.2 * t * (1.0 - t) * 0.7);
        spray += smoothstep(0.09, 0.03, length((vUv - drop) * vec2(1.0, 1.3)));
    }

    float ring = smoothstep(0.1, 0.0, abs(length(vec2(vUv.x, vUv.y * 5.0)) - t * 0.95)) * step(vUv.y, 0.12);
    float alpha = clamp(spray + ring * 0.5, 0.0, 1.0) * (1.0 - t) * vFade * uStrength * 0.65;
    vec3 light = uAmbient * 1.5 + uSunColor * 0.06 + vec3(0.75, 0.8, 1.0) * uFlash * 0.25;

    FragColor = vec4(light * alpha, alpha);
}
