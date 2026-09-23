#version 330 core
in vec2 vUV;

const float PI = 3.14159265359;
const float GROUND = 6360e3;
const float TOP = 6460e3;
const vec3 RAYLEIGH = vec3(5.802e-6, 13.558e-6, 33.1e-6);
const float MIE = 3.996e-6;
const float MIE_EXTINCTION = 4.40e-6;
const float MIE_G = 0.8;
const vec3 OZONE = vec3(0.650e-6, 1.881e-6, 0.085e-6);
const float MULTIPLE = 0.6;
const int STEPS = 32;

uniform sampler2D uTransmittance;
uniform vec3  uSunTo;
uniform float uHeight;

out vec4 FragColor;

vec3 extinction(float h) {
    float ozone = max(0.0, 1.0 - abs(h - 25000.0) / 15000.0);
    return RAYLEIGH * exp(-h / 8000.0) + MIE_EXTINCTION * exp(-h / 1200.0) + OZONE * ozone;
}

vec3 transmittance(float h, float mu) {
    float x = sign(mu) * sqrt(abs(mu));
    return texture(uTransmittance, vec2(x * 0.5 + 0.5, sqrt(clamp(h / (TOP - GROUND), 0.0, 1.0)))).rgb;
}

float miePhase(float c) {
    float g = MIE_G;
    float k = 3.0 / (8.0 * PI) * (1.0 - g * g) / (2.0 + g * g);
    return k * (1.0 + c * c) / pow(1.0 + g * g - 2.0 * g * c, 1.5);
}

void main() {
    float azimuth = vUV.x * PI;
    float v = vUV.y * 2.0 - 1.0;
    float elevation = sign(v) * v * v * PI * 0.5;

    vec2 level = normalize(uSunTo.xz + vec2(1e-5, 0.0));
    vec2 side = vec2(-level.y, level.x);
    vec2 across = level * cos(azimuth) + side * sin(azimuth);
    vec3 view = vec3(across.x * cos(elevation), sin(elevation), across.y * cos(elevation));
    vec3 sun = normalize(uSunTo);

    float r = GROUND + max(uHeight, 1.0);
    float mu = view.y;
    bool ground = mu < 0.0 && r * r * (mu * mu - 1.0) + GROUND * GROUND >= 0.0;
    float span = ground
            ? max(-r * mu - sqrt(max(r * r * (mu * mu - 1.0) + GROUND * GROUND, 0.0)), 0.0)
            : max(-r * mu + sqrt(max(r * r * (mu * mu - 1.0) + TOP * TOP, 0.0)), 0.0);
    float step = span / float(STEPS);
    float c = dot(view, sun);
    float rayleighPhase = 3.0 / (16.0 * PI) * (1.0 + c * c);
    float mieP = miePhase(c);

    vec3 sum = vec3(0.0);
    vec3 depth = vec3(0.0);

    for (int i = 0; i < STEPS; i++) {
        float t = (float(i) + 0.5) * step;
        vec3 p = vec3(0.0, r, 0.0) + view * t;
        float pr = length(p);
        float h = pr - GROUND;
        vec3 ext = extinction(h);
        float rayleigh = exp(-h / 8000.0);
        float mie = exp(-h / 1200.0);

        depth += ext * step * 0.5;

        vec3 sunlight = transmittance(h, dot(p, sun) / pr);
        float fill = (sunlight.r + sunlight.g + sunlight.b) / 3.0 * MULTIPLE / (4.0 * PI);
        vec3 single = (RAYLEIGH * rayleigh * rayleighPhase + MIE * mie * mieP) * sunlight;
        vec3 multiple = (RAYLEIGH * rayleigh + MIE * mie) * fill;
        sum += exp(-depth) * (single + multiple) * step;

        depth += ext * step * 0.5;
    }

    FragColor = vec4(sum, 1.0);
}
