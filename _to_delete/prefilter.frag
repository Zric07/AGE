#version 330 core
        in vec2 vNdc;

        uniform mat4 uInvViewProj;
        uniform samplerCube uEnvMap;
        uniform float uRoughness;
        uniform float uEnvSize;

        out vec4 FragColor;

        const float PI = 3.14159265359;
        const uint SAMPLES = 128u;

        /* Van-der-Corput-Folge: gleichmaessig verteilte Zufallszahlen. */
        float radicalInverse(uint bits) {
            bits = (bits << 16u) | (bits >> 16u);
            bits = ((bits & 0x55555555u) << 1u) | ((bits & 0xAAAAAAAAu) >> 1u);
            bits = ((bits & 0x33333333u) << 2u) | ((bits & 0xCCCCCCCCu) >> 2u);
            bits = ((bits & 0x0F0F0F0Fu) << 4u) | ((bits & 0xF0F0F0F0u) >> 4u);
            bits = ((bits & 0x00FF00FFu) << 8u) | ((bits & 0xFF00FF00u) >> 8u);
            return float(bits) * 2.3283064365386963e-10;
        }

        /* Zieht eine Mikrofacetten-Normale passend zur Rauheit. */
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

        void main() {
            vec4 far = uInvViewProj * vec4(vNdc, 1.0, 1.0);
            vec3 N = normalize(far.xyz / far.w);

            /*
             * Vereinfachung: die Blickrichtung wird gleich der Normale
             * gesetzt. Dadurch fehlen streifende Spiegelungen etwas, aber
             * die Karte haengt nur noch von der Rauheit ab - sonst
             * braeuchte man eine eigene Karte pro Blickwinkel.
             */
            vec3 R = N;
            vec3 V = N;

            vec3 sum = vec3(0.0);
            float weight = 0.0;

            for (uint i = 0u; i < SAMPLES; i++) {
                vec2 xi = vec2(float(i) / float(SAMPLES), radicalInverse(i));
                vec3 H = importanceSampleGGX(xi, N, uRoughness);
                vec3 L = normalize(2.0 * dot(V, H) * H - V);

                float ndotl = max(dot(N, L), 0.0);

                if (ndotl > 0.0) {
                    /*
                     * Aus einer groberen Mip-Stufe lesen, wo die Abtastung
                     * duenn wird. Ohne das entstehen helle Sprenkel.
                     */
                    float ndoth = max(dot(N, H), 0.0);
                    float hdotv = max(dot(H, V), 0.0);
                    float a = uRoughness * uRoughness;
                    float d = (ndoth * ndoth * (a * a - 1.0) + 1.0);
                    float pdf = (a * a * ndoth) / (PI * d * d * 4.0 * hdotv) + 0.0001;

                    float texelSolid = 4.0 * PI / (6.0 * uEnvSize * uEnvSize);
                    float sampleSolid = 1.0 / (float(SAMPLES) * pdf + 0.0001);

                    float lod = (uRoughness == 0.0)
                              ? 0.0
                              : 0.5 * log2(sampleSolid / texelSolid);

                    sum += textureLod(uEnvMap, L, lod).rgb * ndotl;
                    weight += ndotl;
                }
            }

            FragColor = vec4(sum / max(weight, 0.001), 1.0);
        }
