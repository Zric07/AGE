#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform sampler2D uBlur;
uniform sampler2D uDepth;
uniform sampler2D uFocus;
uniform vec2  uBlurTexel;
uniform vec2  uDepthParams;
uniform float uStrength;
uniform float uMaxCoC;
uniform float uTexelY;

out vec4 FragColor;

void main() {
    vec3 sharp = texture(uSource, vUV).rgb;

    vec4 blur = (texture(uBlur, vUV + uBlurTexel * vec2(-0.5, -0.5))
               + texture(uBlur, vUV + uBlurTexel * vec2(0.5, -0.5))
               + texture(uBlur, vUV + uBlurTexel * vec2(-0.5, 0.5))
               + texture(uBlur, vUV + uBlurTexel * vec2(0.5, 0.5))) * 0.25;

    float ndc = texture(uDepth, vUV).r * 2.0 - 1.0;
    float distance = uDepthParams.y / (ndc + uDepthParams.x);
    float focus = texelFetch(uFocus, ivec2(0), 0).r;
    float coc = clamp((distance - focus) / max(distance, 0.0001) * uStrength * uMaxCoC, -uMaxCoC, uMaxCoC);

    float far = smoothstep(uTexelY * 2.0, uTexelY * 4.0, coc);
    float amount = far + blur.a - far * blur.a;

    FragColor = vec4(mix(sharp, blur.rgb, amount), 1.0);
}
