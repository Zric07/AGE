package com.example.render;

import com.example.math.Matrix;
import com.example.math.Vertex;
import com.example.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public class Sky {
    private int program;
    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        program = shader.load("sky");
    }

    public void draw(Scene scene, Camera camera, Matrix projection) {
        draw(scene, Matrix.inverse(projection.multiply(camera.viewMatrix())), camera.position);
    }

    public void draw(Scene scene, Matrix inverseViewProj, Vertex eye) {
        glUseProgram(program);
        glDepthFunc(GL_LEQUAL);

        setMatrix("uInvViewProj", inverseViewProj);
        setVertex("uViewPos", eye);

        setVertex("uSkyColor", scene.skyHorizon);
        setVertex("uZenithColor", scene.skyZenith);
        setVertex("uGroundColor", scene.skyGround);

        setVertex("uSunDir", scene.sun.negate().normalize());
        setVertex("uSunColor", scene.sunColor);
        setFloat("uSunSize", (float) Math.cos(Renderer.SUN_ANGULAR_RADIUS));

        setFloat("uAtmosphere", scene.atmosphere);
        setFloat("uTurbidity", scene.turbidity);

        setInt("uTonemap", 0);
        setFloat("uExposure", scene.exposure);

        quad.draw();

        glDepthFunc(GL_LESS);
    }

    public void destroy() {
        quad.destroy();
        glDeleteProgram(program);
    }

    private void setMatrix(String name, Matrix value) {
        glUniformMatrix4fv(glGetUniformLocation(program, name), false, value.toArray());
    }

    private void setVertex(String name, Vertex value) {
        glUniform3f(glGetUniformLocation(program, name), value.x, value.y, value.z);
    }

    private void setFloat(String name, float value) {
        glUniform1f(glGetUniformLocation(program, name), value);
    }

    private void setInt(String name, int value) {
        glUniform1i(glGetUniformLocation(program, name), value);
    }
}
