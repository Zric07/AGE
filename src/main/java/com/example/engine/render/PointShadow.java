package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Light;

import static org.lwjgl.opengl.GL33.*;

public class PointShadow {
    public static final int MAX_LIGHTS = 3;
    public static final float FAR_PLANE = 14.0f;

    private static final int SIZE = 512;
    private static final Matrix PROJECTION = Matrix.perspective(90.0f, 1.0f, 0.05f, FAR_PLANE);

    private int fbo;
    private int cube;

    Light holds;
    Vertex at = new Vertex();

    public void create() {
        cube = glGenTextures();
        glBindTexture(GL_TEXTURE_CUBE_MAP, cube);

        for (int face = 0; face < 6; face++) {
            glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL_DEPTH_COMPONENT24,
                    SIZE, SIZE, 0, GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        }

        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);

        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                GL_TEXTURE_CUBE_MAP_POSITIVE_X, cube, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);
        GlError.requireComplete("Punktschattenpuffer");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, 0);
    }

    public static Matrix faceMatrix(int face, Vertex lightPosition) {
        return PROJECTION.multiply(EnvMap.faceView(face, lightPosition));
    }

    public void beginFace(int face) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, cube, 0);

        glViewport(0, 0, SIZE, SIZE);
        glClear(GL_DEPTH_BUFFER_BIT);
    }

    public int texture() {
        return cube;
    }

    public void destroy() {
        glDeleteFramebuffers(fbo);
        glDeleteTextures(cube);
    }
}
