#version 330 core
        in vec2 vUV;

        uniform sampler2D uSource;
        uniform vec2 uDirection;   /* ein Texel nach rechts ODER nach oben */

        out vec4 FragColor;

        /* Gauss-Gewichte fuer 9 Abtastungen. */
        const float weight[5] = float[](0.227027, 0.194595, 0.121622,
                                        0.054054, 0.016216);

        void main() {
            vec3 sum = texture(uSource, vUV).rgb * weight[0];

            for (int i = 1; i < 5; i++) {
                vec2 offset = uDirection * float(i);
                sum += texture(uSource, vUV + offset).rgb * weight[i];
                sum += texture(uSource, vUV - offset).rgb * weight[i];
            }

            FragColor = vec4(sum, 1.0);
        }
