#version 330 core
        in vec3 vWorldPos;

        uniform vec3  uLightPos;
        uniform float uFarPlane;

        out vec4 FragColor;

        void main() {
            /*
             * Echte Entfernung statt Z-Puffer-Tiefe, auf 0..1 normiert.
             * Linear und damit im Shader direkt vergleichbar - kein
             * Zurueckrechnen aus der Projektion noetig.
             */
            FragColor = vec4(length(vWorldPos - uLightPos) / uFarPlane, 0.0, 0.0, 1.0);
        }
