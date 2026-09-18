#version 330 core
        in vec2 vUV;

        uniform sampler2D uScene;
        uniform float uThreshold;

        out vec4 FragColor;

        void main() {
            vec3 c = texture(uScene, vUV).rgb;

            /*
             * Weiche Schwelle: ein harter Schnitt liesse Kanten flackern,
             * sobald ein Pixel zwischen den Frames knapp ueber und unter
             * dem Wert liegt. Deshalb ueber eine kleine Spanne ausblenden.
             */
            float brightness = max(c.r, max(c.g, c.b));
            float weight = smoothstep(uThreshold, uThreshold + 0.6, brightness);

            FragColor = vec4(c * weight, 1.0);
        }
