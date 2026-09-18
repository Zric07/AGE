package com.example.render;

import java.nio.ByteBuffer;

import com.example.math.Matrix;
import com.example.math.Vertex;

import static org.lwjgl.opengl.GL33.*;

public class PointShadow {
    public static final int MAX_LIGHTS = 3;

    public static final float FAR_PLANE = 14.0f;

    private static final int SIZE = 512;

    private static final Vertex[] FORWARD = {
        new Vertex(1, 0, 0), new Vertex(-1, 0, 0), new Vertex(0, 1, 0),
        new Vertex(0, -1, 0), new Vertex(0, 0, 1), new Vertex(0, 0, -1)
    };

    private static final Vertex[] UP = {
        new Vertex(0, -1, 0), new Vertex(0, -1, 0), new Vertex(0, 0, 1),
        new Vertex(0, 0, -1), new Vertex(0, -1, 0), new Vertex(0, -1, 0)
    };

    private int fbo;
    private int cube;
    private int depthBuffer;

    public void create() {
        cube = glGenTextures();
        glBindTexture(GL_TEXTURE_CUBE_MAP, cube);

        for (int face = 0; face < 6; face++) {
            glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL_R16F,
                    SIZE, SIZE, 0, GL_RED, GL_FLOAT, (ByteBuffer) null);
        }

        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);

        depthBuffer = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, depthBuffer);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, SIZE, SIZE);

        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                GL_TEXTURE_CUBE_MAP_POSITIVE_X, cube, 0);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                GL_RENDERBUFFER, depthBuffer);

        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Punktschattenpuffer unvollstaendig.");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, 0);
    }

    public static Matrix faceMatrix(int face, Vertex lightPosition) {
        Matrix view = Matrix.lookAt(lightPosition,
                lightPosition.add(FORWARD[face]), UP[face]);
        Matrix projection = Matrix.perspective(90.0f, 1.0f, 0.05f, FAR_PLANE);

        return projection.multiply(view);
    }

    public void beginFace(int face) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, cube, 0);

        glViewport(0, 0, SIZE, SIZE);
        glClearColor(1.0f, 1.0f, 1.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    }

    public void end(int screenWidth, int screenHeight) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, screenWidth, screenHeight);
    }

    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_CUBE_MAP, cube);
    }

    public void destroy() {
        glDeleteFramebuffers(fbo);
        glDeleteRenderbuffers(depthBuffer);
        glDeleteTextures(cube);
    }
}
