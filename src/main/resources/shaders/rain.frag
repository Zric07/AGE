#version 330 core
in float vAlpha;
in float vSide;
in float vAlong;
in float vDepth;
in vec3  vView;

uniform sampler2D uDepth;
uniform vec2  uDepthParams;
uniform vec2  uScreenSize;
uniform vec3  uAmbient;
uniform vec3  uSunDir;
uniform vec3  uSunColor;
uniform float uFlash;
uniform float uStrength;

out vec4 FragColor;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

void main() {
    float scene = linearDepth(texture(uDepth, gl_FragCoord.xy / uScreenSize).r);

    if (vDepth > scene || vAlpha <= 0.0) {
        discard;
    }

    float across = 1.0 - vSide * vSide;
    float along = smoothstep(0.0, 0.25, vAlong) * smoothstep(1.0, 0.6, vAlong);
    float alpha = vAlpha * across * (0.3 + 0.7 * along) * uStrength * 0.9;
    float glint = pow(max(dot(vView, uSunDir), 0.0), 5.0);
    vec3 light = uAmbient * 2.6 + uSunColor * (0.08 + glint * 0.4) + vec3(0.75, 0.8, 1.0) * uFlash * 0.4;

    FragColor = vec4(light * alpha, alpha);
}
