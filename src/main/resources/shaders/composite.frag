#version 330 core
in vec2 vUV;

uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uExposure;
uniform float uBloomStrength;
uniform float uFrame;
uniform float uSharpen;
uniform vec2  uTexel;
uniform sampler2D uAdapted;
uniform sampler3D uLut;
uniform int   uAuto;
uniform int   uGrade;

out vec4 FragColor;

vec3 tonemap(vec3 c) {
    return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

vec3 clean(vec3 c) {
    return (any(isnan(c)) || any(isinf(c))) ? vec3(0.0) : max(c, vec3(0.0));
}

vec3 sharpened() {
    vec3 centre = clean(texture(uScene, vUV).rgb);

    if (uSharpen <= 0.0) {
        return centre;
    }

    vec3 around = clean(texture(uScene, vUV + vec2(uTexel.x, 0.0)).rgb)
                + clean(texture(uScene, vUV - vec2(uTexel.x, 0.0)).rgb)
                + clean(texture(uScene, vUV + vec2(0.0, uTexel.y)).rgb)
                + clean(texture(uScene, vUV - vec2(0.0, uTexel.y)).rgb);

    vec3 tamedCentre = centre / (1.0 + centre);
    vec3 tamedAround = around * 0.25 / (1.0 + around * 0.25);
    vec3 weights = vec3(0.2126, 0.7152, 0.0722);
    float centreLuma = dot(tamedCentre, weights);
    float aroundLuma = dot(tamedAround, weights);
    float luma = clamp(centreLuma + (centreLuma - aroundLuma) * uSharpen, 0.0, 0.999);
    vec3 tamed = min(tamedCentre * (luma / max(centreLuma, 0.0001)), vec3(0.999));
    return tamed / (1.0 - tamed);
}

void main() {
    vec3 color = sharpened();

    color += texture(uBloom, vUV).rgb * uBloomStrength;
    float exposure = uAuto == 1 ? texelFetch(uAdapted, ivec2(0), 0).r * uExposure : uExposure;
    color = pow(tonemap(max(color, 0.0) * exposure), vec3(1.0 / 2.2));

    if (uGrade == 1) {
        color = texture(uLut, clamp(color, 0.0, 1.0) * (31.0 / 32.0) + 0.5 / 32.0).rgb;
    }
    color += (noise(gl_FragCoord.xy + uFrame * 5.588238) - 0.5) / 255.0;

    FragColor = vec4(color, 1.0);
}
