#version 330 core
in vec2 vCorner;
in vec4 vColor;
in float vDistance;
in float vSize;

uniform sampler2D uDepth;
uniform vec2  uScreenSize;
uniform vec2  uDepthParams;
uniform float uFog;

out vec4 FragColor;

void main() {
    float radius = length(vCorner);

    if (radius > 1.0) {
        discard;
    }

    float ndc = texture(uDepth, gl_FragCoord.xy / uScreenSize).r * 2.0 - 1.0;
    float scene = uDepthParams.y / (ndc + uDepthParams.x);
    float contact = clamp((scene - vDistance) / max(vSize, 0.01), 0.0, 1.0);
    float haze = exp(-vDistance * uFog);

    FragColor = vec4(vColor.rgb, vColor.a * (1.0 - radius * radius) * contact * haze);
}
