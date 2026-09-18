#version 330 core
        /*
         * Vollbild-Dreieck ohne Vertexpuffer.
         * Aus der Ecken-Nummer werden die drei Punkte (0,0) (2,0) (0,2)
         * gebaut - das Dreieck ragt ueber den Schirm hinaus und deckt ihn
         * damit vollstaendig ab. Billiger als zwei Dreiecke eines Quads,
         * weil die Diagonale in der Mitte entfaellt.
         */
        out vec2 vUV;

        void main() {
            vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));

            vUV = p;
            gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
        }
