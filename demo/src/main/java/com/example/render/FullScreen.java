package com.example.render;

import static org.lwjgl.opengl.GL33.*;

public class FullScreen {
    private int vao;

    public void draw() {
        if (vao == 0) {
            vao = glGenVertexArrays();
        }

        glBindVertexArray(vao);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glBindVertexArray(0);
    }

    public void destroy() {
        if (vao != 0) {
            glDeleteVertexArrays(vao);
            vao = 0;
        }
    }
}
