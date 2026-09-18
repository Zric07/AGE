#version 330 core
        in vec2 vUV;

        out vec4 FragColor;

        const float PI = 3.14159265359;
        const uint SAMPLES = 512u;

        float radicalInverse(uint bits) {
            bits = (bits << 16u) | (bits >> 16u);
            bits = ((bits & 0x55555555u) << 1u) | ((bits & 0xAAAAAAAAu) >> 1u);
            bits = ((bits & 0x33333333u) << 2u) | ((bits & 0xCCCCCCCCu) >> 2u);
            bits = ((bits & 0x0F0F0F0Fu) << 4u) | ((bits & 0xF0F0F0F0u) >> 4u);
            bits = ((bits & 0x00FF00FFu) << 8u) | ((bits & 0xFF00FF00u) >> 8u);
            return float(bits) * 2.3283064365386963e-10;
        }

        vec3 importanceSampleGGX(vec2 xi, vec3 N, float roughness) {
            float a = roughness * roughness;

            float phi = 2.0 * PI * xi.x;
            float cosTheta = sqrt((1.0 - xi.y) / (1.0 + (a * a - 1.0) * xi.y));
            float sinTheta = sqrt(1.0 - cosTheta * cosTheta);

            vec3 h = vec3(sinTheta * cos(phi), sinTheta * sin(phi), cosTheta);

            vec3 up = abs(N.z) < 0.999 ? vec3(0.0, 0.0, 1.0) : vec3(1.0, 0.0, 0.0);
            vec3 tangent = normalize(cross(up, N));
            vec3 bitangent = cross(N, tangent);

            return normalize(tangent * h.x + bitangent * h.y + N * h.z);
        }

        float geometrySmithIBL(float ndotv, float ndotl, float roughness) {
            float k = (roughness * roughness) / 2.0;
            float gv = ndotv / (ndotv * (1.0 - k) + k);
            float gl = ndotl / (ndotl * (1.0 - k) + k);
            return gv * gl;
        }

        /*
         * Die zweite Haelfte der Split-Sum-Naeherung.
         * Ergebnis ist eine reine Nachschlagetabelle: fuer jede Kombination
         * aus Blickwinkel und Rauheit stehen hier die zwei Zahlen, mit
         * denen sich der Fresnel-Term spaeter zur Spiegelung verrechnet.
         * Haengt von keiner Szene ab - einmal berechnet, immer gueltig.
         */
        void main() {
            float ndotv = max(vUV.x, 0.001);
            float roughness = vUV.y;

            vec3 V = vec3(sqrt(1.0 - ndotv * ndotv), 0.0, ndotv);
            vec3 N = vec3(0.0, 0.0, 1.0);

            float scale = 0.0;
            float bias = 0.0;

            for (uint i = 0u; i < SAMPLES; i++) {
                vec2 xi = vec2(float(i) / float(SAMPLES), radicalInverse(i));
                vec3 H = importanceSampleGGX(xi, N, roughness);
                vec3 L = normalize(2.0 * dot(V, H) * H - V);

                float ndotl = max(L.z, 0.0);
                float ndoth = max(H.z, 0.0);
                float vdoth = max(dot(V, H), 0.0);

                if (ndotl > 0.0) {
                    float G = geometrySmithIBL(ndotv, ndotl, roughness);
                    float vis = (G * vdoth) / (ndoth * ndotv + 0.0001);
                    float fc = pow(1.0 - vdoth, 5.0);

                    scale += (1.0 - fc) * vis;
                    bias += fc * vis;
                }
            }

            FragColor = vec4(scale / float(SAMPLES), bias / float(SAMPLES), 0.0, 1.0);
        }
