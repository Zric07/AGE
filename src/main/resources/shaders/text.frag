#version 330 core
in vec2 vUV;
in vec4 vColor;

uniform sampler2D uAtlas;
uniform sampler2D uImages;
uniform sampler2D uPictures;

out vec4 FragColor;

void main() {
    if (vUV.x >= 3.5) {
        vec4 picture = texture(uPictures, vUV - vec2(4.0, 0.0)) * vColor;

        if (picture.a < 0.004) {
            discard;
        }

        FragColor = picture;
        return;
    }

    if (vUV.x >= 1.5) {
        vec4 picture = texture(uImages, vUV - vec2(2.0, 0.0)) * vColor;

        if (picture.a < 0.01) {
            discard;
        }

        FragColor = picture;
        return;
    }

    float mask = texture(uAtlas, vUV).r;

    if (mask < 0.02) {
        discard;
    }

    FragColor = vec4(vColor.rgb, vColor.a * mask);
}
