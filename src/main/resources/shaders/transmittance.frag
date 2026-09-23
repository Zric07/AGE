#version 330 core
in vec2 vUV;

const float GROUND = 6360e3;
const float TOP = 6460e3;
const vec3 RAYLEIGH = vec3(5.802e-6, 13.558e-6, 33.1e-6);
const float MIE_EXTINCTION = 4.40e-6;
const vec3 OZONE = vec3(0.650e-6, 1.881e-6, 0.085e-6);
const int STEPS = 40;

out vec4 FragColor;

vec3 extinction(float h) {
    float ozone = max(0.0, 1.0 - abs(h - 25000.0) / 15000.0);
    return RAYLEIGH * exp(-h / 8000.0) + MIE_EXTINCTION * exp(-h / 1200.0) + OZONE * ozone;
}

void main() {
    float h = vUV.y * vUV.y * (TOP - GROUND);
    float x = vUV.x * 2.0 - 1.0;
    float mu = sign(x) * x * x;
    float r = GROUND + max(h, 1.0);

    if (mu < 0.0 && r * r * (mu * mu - 1.0) + GROUND * GROUND >= 0.0) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    float span = max(-r * mu + sqrt(max(r * r * (mu * mu - 1.0) + TOP * TOP, 0.0)), 0.0);
    float step = span / float(STEPS);
    vec3 depth = vec3(0.0);

    for (int i = 0; i < STEPS; i++) {
        float t = (float(i) + 0.5) * step;
        depth += extinction(sqrt(r * r + t * t + 2.0 * r * mu * t) - GROUND) * step;
    }

    FragColor = vec4(exp(-depth), 1.0);
}
