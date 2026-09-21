package com.example.engine.render;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public class Sky {
    private int program;
    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        program = shader.load("sky");
    }

    public void draw(Scene scene, Matrix inverseViewProj, Vertex eye, boolean disc) {
        glUseProgram(program);
        glDepthFunc(GL_LEQUAL);

        glUniformMatrix4fv(location("uInvViewProj"), false, inverseViewProj.toArray());
        setVertex("uViewPos", eye);

        setVertex("uSkyColor", scene.skyHorizon);
        setVertex("uZenithColor", scene.skyZenith);
        setVertex("uGroundColor", scene.skyGround);

        setVertex("uSunDir", scene.sun.negate().normalize());
        setVertex("uSunColor", scene.sunColor);
        glUniform1f(location("uSunSize"), (float) Math.cos(Renderer.SUN_ANGULAR_RADIUS));

        glUniform1i(location("uMoon"), scene.moon ? 1 : 0);
        glUniform1i(location("uDisc"), disc ? 1 : 0);

        quad.draw();

        glDepthFunc(GL_LESS);
    }

    public void destroy() {
        quad.destroy();
        glDeleteProgram(program);
    }

    private int location(String name) {
        return glGetUniformLocation(program, name);
    }

    private void setVertex(String name, Vertex value) {
        glUniform3f(location(name), value.x, value.y, value.z);
    }
}
