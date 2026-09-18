#version 330 core
        in vec2 vUV;

        uniform sampler2D uSource;
        uniform sampler2D uDepth;
        uniform vec2 uTexel;
        uniform float uNear;
        uniform float uFar;

        out vec4 FragColor;

        float linearDepth(vec2 uv) {
            float d = textureLod(uDepth, clamp(uv, vec2(0.0), vec2(1.0)), 0.0).r * 2.0 - 1.0;

            return (2.0 * uNear * uFar) / (uFar + uNear - d * (uFar - uNear));
        }

        void main() {
            /*
             * 5x5-Kasten, aber kantenbewusst. Die Verdeckung ist verrauscht,
             * weil pro Bildpunkt zufaellig gedreht abgetastet wird - genau
             * dieses Rauschen glaettet der Weichzeichner weg. Nachbarn mit
             * deutlich anderer Tiefe zaehlen dabei kaum mit, sonst laeuft
             * die Verdeckung eines Objekts als dunkler Saum ueber seine
             * Silhouette hinaus.
             */
            float centre = linearDepth(vUV);

            float sum = 0.0;
            float total = 0.0;

            for (int x = -2; x <= 2; x++) {
                for (int y = -2; y <= 2; y++) {
                    vec2 uv = vUV + vec2(x, y) * uTexel;
                    float weight = exp(-abs(linearDepth(uv) - centre) * 6.0);

                    sum += texture(uSource, uv).r * weight;
                    total += weight;
                }
            }

            FragColor = vec4(total > 0.0001 ? sum / total : texture(uSource, vUV).r);
        }
