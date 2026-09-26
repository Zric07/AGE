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
uniform int   uTonemap;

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

vec3 tame(vec3 c) {
    return c / (1.0 + c);
}

/* Kontrastabhaengiges Schaerfen: flache Stellen staerker, Kanten schwaecher. */
vec3 sharpened() {
    vec3 e = clean(texture(uScene, vUV).rgb);

    if (uSharpen <= 0.0) {
        return e;
    }

    vec3 b = tame(clean(texture(uScene, vUV + vec2(0.0, uTexel.y)).rgb));
    vec3 d = tame(clean(texture(uScene, vUV - vec2(uTexel.x, 0.0)).rgb));
    vec3 f = tame(clean(texture(uScene, vUV + vec2(uTexel.x, 0.0)).rgb));
    vec3 h = tame(clean(texture(uScene, vUV - vec2(0.0, uTexel.y)).rgb));
    vec3 c = tame(e);

    vec3 low = min(c, min(min(b, d), min(f, h)));
    vec3 high = max(c, max(max(b, d), max(f, h)));
    vec3 amount = sqrt(clamp(min(low, 1.0 - high) / max(high, vec3(0.0001)), 0.0, 1.0));
    vec3 w = amount * (-1.0 / mix(8.0, 5.0, clamp(uSharpen, 0.0, 1.0)));
    vec3 result = clamp((b * w + d * w + f * w + h * w + c) / (1.0 + 4.0 * w), 0.0, 0.999);
    return result / (1.0 - result);
}

vec3 agxCurve(vec3 x) {
    vec3 x2 = x * x;
    vec3 x4 = x2 * x2;
    return 15.5 * x4 * x2 - 40.14 * x4 * x + 31.96 * x4 - 6.868 * x2 * x + 0.4298 * x2 + 0.1191 * x - 0.00232;
}

/* AgX: weiche Uebergaenge auch bei sehr hellen, satten Farben. Ergebnis ist schon fuer den Schirm kodiert. */
vec3 agx(vec3 c) {
    const mat3 into = mat3(0.842479062253094, 0.0423282422610123, 0.0423756549057051,
                           0.0784335999999992, 0.878468636469772, 0.0784336,
                           0.0792237451477643, 0.0791661274605434, 0.879142973793104);
    const mat3 back = mat3(1.19687900512017, -0.0528968517574562, -0.0529716355144438,
                           -0.0980208811401368, 1.15190312990417, -0.0980434501171241,
                           -0.0990297440797205, -0.0989611768448433, 1.15107367264116);
    const float low = -12.47393;
    const float high = 4.026069;
    vec3 v = into * max(c, vec3(1e-10));
    v = (clamp(log2(v), low, high) - low) / (high - low);
    return clamp(back * agxCurve(v), 0.0, 1.0);
}

void main() {
    vec3 color = sharpened();

    color += texture(uBloom, vUV).rgb * uBloomStrength;
    float exposure = uAuto == 1 ? texelFetch(uAdapted, ivec2(0), 0).r * uExposure : uExposure;
    color = uTonemap == 1 ? agx(max(color, 0.0) * exposure)
                          : pow(tonemap(max(color, 0.0) * exposure), vec3(1.0 / 2.2));

    if (uGrade == 1) {
        color = texture(uLut, clamp(color, 0.0, 1.0) * (31.0 / 32.0) + 0.5 / 32.0).rgb;
    }
    color += (noise(gl_FragCoord.xy + uFrame * 5.588238) - 0.5) / 255.0;

    FragColor = vec4(color, 1.0);
}
