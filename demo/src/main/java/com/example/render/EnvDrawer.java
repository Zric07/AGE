package com.example.render;

import com.example.math.Matrix;
import com.example.math.Vertex;

public interface EnvDrawer {
    void drawSky(Matrix inverseViewProjection, Vertex eye);

    void drawScene(Matrix view, Matrix projection, Vertex eye);
}
