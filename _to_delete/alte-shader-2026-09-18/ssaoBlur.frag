#version 330 core
        in vec2 vUV;

        uniform sampler2D uSource;
        uniform vec2 uTexel;

        out vec4 FragColor;

        void main() {
            /*
             * Einfacher 4x4-Kasten. Die Verdeckung ist verrauscht, weil
             * pro Pixel zufaellig gedreht abgetastet wird - genau dieses
             * Rauschen glaettet der Weichzeichner wieder weg.
             */
            float sum = 0.0;

            for (int x = -2; x < 2; x++) {
                for (int y = -2; y < 2; y++) {
                    sum += texture(uSource, vUV + vec2(x, y) * uTexel).r;
                }
            }

            FragColor = vec4(sum / 16.0);
        }
