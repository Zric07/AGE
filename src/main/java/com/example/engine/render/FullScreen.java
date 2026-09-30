package com.example.engine.render;

import static org.lwjgl.opengl.GL33.*;

public class FullScreen {
    private int vao;

    static int target(int texture, String name) {
        int fbo = glGenFramebuffers();

        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        GlError.requireComplete(name);
        Modern.label(Modern.FRAMEBUFFER, fbo, name);
        Modern.label(Modern.TEXTURE, texture, name);

        return fbo;
    }

    public void draw() {
        if (vao == 0) {
            vao = glGenVertexArrays();
        }

        glBindVertexArray(vao);
        GlCheck.draw("Vollbild");
        glDrawArrays(GL_TRIANGLES, 0, 3);
        GlCheck.after("Vollbild");
        glBindVertexArray(0);
    }

    public void destroy() {
        if (vao != 0) {
            glDeleteVertexArrays(vao);
            vao = 0;
        }
    }
}
