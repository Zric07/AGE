package com.example.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.math.Matrix;
import com.example.math.Vertex;
import com.example.scene.Light;
import com.example.scene.Node;
import com.example.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public class Renderer implements EnvDrawer {
    public static final float SUN_ANGULAR_RADIUS = 0.03f;

    private static final float SHADOW_RANGE = 12.0f;
    private static final float NORMAL_OFFSET = 0.02f;
    private static final float NEAR_PLANE = 0.1f;
    private static final float FAR_PLANE = 100.0f;

    private static final int MAX_POINT_LIGHTS = 4;
    private int program;
    private int shadowProgram;
    private int pointDepthProgram;

    private final Shader shader = new Shader();
    private final Cascades cascades = new Cascades();
    private final PointShadow[] pointShadows = new PointShadow[PointShadow.MAX_LIGHTS];
    private final Particles particles = new Particles();
    private final Sky sky = new Sky();
    private final Ssao ssao = new Ssao();
    private final PostProcess post = new PostProcess();
    private final EnvMap env = new EnvMap();
    private final Frustum frustum = new Frustum();
    private final Profiler profiler = new Profiler();
    private final List<Node> visible = new ArrayList<>();
    private final List<Node> solid = new ArrayList<>();
    private final List<Node> transparent = new ArrayList<>();
    private final Map<Integer, Map<String, Integer>> locations = new HashMap<>();

    private boolean pointShadowsReady;

    private Scene scene;

    private int width = 1;
    private int height = 1;

    public void init(Scene scene) {
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
        glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);

        program = shader.load("default");
        shadowProgram = shader.load("shad");
        pointDepthProgram = shader.load("pointDepth");

        sky.init(shader);
        ssao.init(shader);
        post.init(shader);

        env.init(shader);

        cascades.create(scene.cascades, NEAR_PLANE, FAR_PLANE, SHADOW_RANGE);

        for (int i = 0; i < PointShadow.MAX_LIGHTS; i++) {
            pointShadows[i] = new PointShadow();
            pointShadows[i].create();
        }

        particles.init(shader);

        for (Node node : scene.nodes()) {
            node.material.prepare();
        }

        bake(scene);
    }

    public void bake(Scene scene) {
        this.scene = scene;

        cascades.aim(scene.sun, new Vertex(0, 0, 0), new Vertex(0, 0, -1));
        drawShadows(scene);
        drawPointShadows(scene);
        pointShadowsReady = true;

        env.capture(this, scene.probes(), 2);

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        resetState();
        GlError.check("Umgebung backen");
    }

    @Override
    public void drawSky(Matrix inverseViewProjection, Vertex eye) {
        sky.draw(scene, inverseViewProjection, eye);
    }

    @Override
    public void drawScene(Matrix view, Matrix projection, Vertex eye) {
        drawSceneWith(scene, eye, projection, view, false, scene.nodes());
    }

    public Particles particles() {
        return particles;
    }

    public void draw(Scene scene, Camera camera, int width, int height, float dt) {
        this.scene = scene;
        this.width = width;
        this.height = height;

        ssao.resize(width, height);
        post.resize(width, height);

        Matrix projection = Matrix.perspective(
                camera.fieldOfView, (float) width / height, NEAR_PLANE, FAR_PLANE);
        Matrix view = camera.viewMatrix();

        cascades.aim(scene.sun, camera.position, camera.forward());
        particles.update(dt);

        frustum.update(projection.multiply(view));
        selectVisible(scene, camera.position);

        profiler.collect();

        resetState();

        profiler.begin("Schatten");
        drawShadows(scene);
        profiler.end();
        GlError.check("Schatten");

        if (!pointShadowsReady || scene.pointShadowsMoving) {
            profiler.begin("Punktschatten");
            drawPointShadows(scene);
            pointShadowsReady = true;
            profiler.end();
            GlError.check("Punktschatten");
        }

        profiler.begin("Tiefe");
        ssao.drawDepth(solid, view, projection);
        profiler.end();
        GlError.check("Tiefenpass");

        profiler.begin("Verdeckung");
        ssao.drawOcclusion(projection, NEAR_PLANE, FAR_PLANE);
        profiler.end();
        GlError.check("Verdeckung");

        resetState();
        post.begin();
        glClearColor(scene.skyHorizon.x, scene.skyHorizon.y, scene.skyHorizon.z, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        profiler.begin("Himmel");
        sky.draw(scene, camera, projection);
        profiler.end();
        GlError.check("Himmel");

        profiler.begin("Szene");
        drawSceneWith(scene, camera.position, projection, view, true, solid);
        profiler.end();
        GlError.check("Szene");

        profiler.begin("Teilchen");
        particles.draw(view, projection);
        profiler.end();
        GlError.check("Teilchen");

        if (needsSceneColor()) {
            post.grab();
        }

        profiler.begin("Durchsichtiges");
        drawTransparent(scene, camera.position, projection, view);
        profiler.end();
        GlError.check("Durchsichtiges");

        profiler.begin("Post");
        post.focus(ssao.depthTexture(), NEAR_PLANE, FAR_PLANE,
                scene.focusDistance, scene.focusRange, scene.bokeh);
        post.end(scene.autoExposure ? post.exposure() : scene.exposure, scene.bloomStrength);

        if (scene.autoExposure) {
            post.adaptExposure(dt, scene.exposureKey);
        }
        profiler.end();
        GlError.check("Post");
    }

    private void resetState() {
        glDisable(GL_BLEND);
        glDepthMask(true);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LESS);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
    }

    private void selectVisible(Scene scene, Vertex eye) {
        visible.clear();
        solid.clear();
        transparent.clear();

        for (Node node : scene.nodes()) {
            if (!frustum.contains(node.position, node.boundingRadius())) {
                continue;
            }

            visible.add(node);

            if (node.material.transparent()) {
                transparent.add(node);
            } else {
                solid.add(node);
            }
        }

        transparent.sort((a, b) -> Float.compare(
                b.position.subtract(eye).length(), a.position.subtract(eye).length()));
    }

    public Shader shader() {
        return shader;
    }

    public String report() {
        return profiler.report() + "\n" + String.format("%-14s %6d", "sichtbar", visible.size());
    }

    public void refreshPointShadows() {
        pointShadowsReady = false;
    }

    public int shadowLevels() {
        return cascades.count();
    }

    public void shadowLevels(int count) {
        int wanted = Math.min(Math.max(count, 1), Cascades.MAX);

        if (wanted == cascades.count()) {
            return;
        }

        cascades.destroy();
        cascades.create(wanted, NEAR_PLANE, FAR_PLANE, SHADOW_RANGE);

        if (scene != null) {
            scene.cascades = wanted;
        }
        GlError.check("Schattenstufen wechseln");
    }

    private void drawShadows(Scene scene) {
        shader.use(shadowProgram);

        for (int level = 0; level < cascades.count(); level++) {
            cascades.map(level).begin();
            setMatrix(shadowProgram, "uLightSpaceMatrix", cascades.matrix(level));

            Vertex centre = cascades.centre(level);
            float reach = cascades.range(level) * 1.8f;

            for (Node node : scene.nodes()) {
                if (node.material.transparent()) {
                    continue;
                }
                if (node.position.subtract(centre).length() > reach + node.boundingRadius()) {
                    continue;
                }

                setMatrix(shadowProgram, "uModel", node.model());
                node.mesh.draw();
            }
        }

        cascades.map(0).end(width, height);
    }

    private void drawPointShadows(Scene scene) {
        int count = shadowedLights(scene);

        if (count == 0) {
            return;
        }

        shader.use(pointDepthProgram);
        setFloat(pointDepthProgram, "uFarPlane", PointShadow.FAR_PLANE);

        for (int light = 0; light < count; light++) {
            Vertex position = scene.lights().get(light).position;
            setVertex(pointDepthProgram, "uLightPos", position);

            for (int face = 0; face < 6; face++) {
                pointShadows[light].beginFace(face);
                setMatrix(pointDepthProgram, "uLightSpaceMatrix",
                        PointShadow.faceMatrix(face, position));

                for (Node node : scene.nodes()) {
                    if (node.material.transparent()) {
                        continue;
                    }
                    if (node.position.subtract(position).length()
                            > PointShadow.FAR_PLANE + node.boundingRadius()) {
                        continue;
                    }

                    setMatrix(pointDepthProgram, "uModel", node.model());
                    node.mesh.draw();
                }
            }
        }

        pointShadows[0].end(width, height);
    }

    private int shadowedLights(Scene scene) {
        return Math.min(Math.min(scene.lights().size(), PointShadow.MAX_LIGHTS),
                Math.max(scene.pointShadows, 0));
    }

    private void drawSceneWith(Scene scene, Vertex eye, Matrix projection,
                               Matrix view, boolean useSsao, List<Node> nodes) {
        setFrameUniforms(scene, eye, projection, view, useSsao);

        for (Node node : nodes) {
            if (!node.material.transparent()) {
                drawNode(node);
            }
        }
    }

    private void setFrameUniforms(Scene scene, Vertex eye, Matrix projection,
                                  Matrix view, boolean useSsao) {
        shader.use(program);

        bindEnvironment();

        setMatrix(program, "uProj", projection);
        setMatrix(program, "uView", view);
        setVertex("uViewPos", eye);

        setVertex("uLightDir", scene.sun.negate());
        setVertex("uLightColor", scene.sunColor);
        setFloat("uSunAngularRadius", SUN_ANGULAR_RADIUS);

        setMatrix(program, "uLightSpaceMatrix", cascades.matrix(0));
        setFloat("uNormalOffset", NORMAL_OFFSET);
        setFloat("uNormalOffsetFrag", NORMAL_OFFSET);
        setInt("uUseShadow", 1);
        setFloat("uShadowDepthRange", ShadowMap.depthRange(cascades.range(0)));
        setFloat("uShadowWorldSpan", cascades.spans()[0]);

        setInt("uCascadeCount", cascades.count());

        for (int i = 0; i < cascades.count(); i++) {
            setMatrix(program, "uCascadeMatrix[" + i + "]", cascades.matrix(i));
            setFloat("uCascadeEnd[" + i + "]", cascades.ends()[i]);
            setFloat("uCascadeSpan[" + i + "]", cascades.spans()[i]);
        }

        setPointLights(scene);

        setFloat("uPrefilterMaxLod", env.maxLod());
        setFloat("uAmbientStrength", 1.0f);
        setFloat("uReflection", scene.reflection);

        setInt("uProbeBox", scene.probeBox ? 1 : 0);
        setVertex("uProbeMin", scene.probeMin);
        setVertex("uProbeMax", scene.probeMax);
        setVertex("uProbePos", scene.probes().get(0));

        setInt("uUseSSAO", useSsao ? 1 : 0);
        glUniform2f(location(program, "uScreenSize"), width, height);

        setInt("uTonemap", 0);
        setFloat("uExposure", scene.exposure);
    }

    private boolean needsSceneColor() {
        for (Node node : transparent) {
            if (node.material.refracting) {
                return true;
            }
        }

        return false;
    }

    private void drawTransparent(Scene scene, Vertex eye, Matrix projection, Matrix view) {
        if (transparent.isEmpty()) {
            return;
        }

        setFrameUniforms(scene, eye, projection, view, true);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glDisable(GL_CULL_FACE);

        for (Node node : transparent) {
            drawNode(node);
        }

        resetState();
    }

    private void drawNode(Node node) {
        node.material.prepare();

        if (env.probeCount() > 1) {
            int probe = env.nearest(node.position);

            bindCube(6, "uIrradiance", env.irradianceMap(probe));
            bindCube(7, "uPrefilter", env.prefilterMap(probe));
            setVertex("uProbePos", scene.probes().get(probe));
        }


        bind2D(0, "uAlbedoMap", node.material.albedoMap());
        bind2D(1, "uNormalMap", node.material.normalMap());
        bind2D(2, "uRoughnessMap", node.material.roughnessMap());
        bind2D(3, "uAOMap", node.material.aoMap());

        Matrix model = node.model();

        setMatrix(program, "uModel", model);
        setMatrix(program, "uNormalMat", model.normalMatrix());

        setVertex("uAlbedo", node.material.albedo);
        setFloat("uMetallic", node.material.metallic);
        setFloat("uRoughness", node.material.roughness);
        setFloat("uNormalStrength", node.material.normalStrength);
        setFloat("uSpecular", node.material.specular);
        setFloat("uDetail", node.material.detail);
        setFloat("uDetailTiles", node.material.detailTiles);
        setFloat("uUvScale", node.material.uvScale);
        setVertex("uEmissive", node.material.emissive);
        setFloat("uAlpha", node.material.alpha);

        setFloat("uClearcoat", node.material.clearcoat);
        setFloat("uClearcoatRoughness", node.material.clearcoatRoughness);

        setInt("uRefract", node.material.refracting ? 1 : 0);
        setFloat("uIor", node.material.ior);
        setFloat("uThickness", node.material.thickness);
        setVertex("uAbsorption", node.material.absorption);

        if (node.skinned()) {
            setInt("uSkinned", 1);
            glUniformMatrix4fv(location(program, "uBones"), false, node.skeleton.palette());
        } else {
            setInt("uSkinned", 0);
        }

        node.mesh.draw();
    }

    private void setPointLights(Scene scene) {
        int count = Math.min(scene.lights().size(), MAX_POINT_LIGHTS);

        setInt("uPointCount", count);
        setInt("uPointShadowCount", shadowedLights(scene));
        setFloat("uPointShadowFar", PointShadow.FAR_PLANE);

        for (int i = 0; i < count; i++) {
            Light light = scene.lights().get(i);

            setVertex("uPointPos[" + i + "]", light.position);
            setVertex("uPointColor[" + i + "]", light.color);
            setFloat("uPointRange[" + i + "]", light.range);
        }
    }

    private void bindEnvironment() {
        bindCube(6, "uIrradiance", env.irradianceMap(0));
        bindCube(7, "uPrefilter", env.prefilterMap(0));
        bind2D(8, "uBrdfLut", env.brdfLut());

        String[] names = { "uPointShadow", "uPointShadow1", "uPointShadow2" };

        for (int i = 0; i < PointShadow.MAX_LIGHTS; i++) {
            pointShadows[i].bind(9 + i);
            setInt(names[i], 9 + i);
        }

        cascades.map(0).bind(4);
        setInt("uShadowMap", 4);

        if (cascades.count() > 1) {
            cascades.map(1).bind(13);
            setInt("uShadowMap1", 13);
        }
        if (cascades.count() > 2) {
            cascades.map(2).bind(14);
            setInt("uShadowMap2", 14);
        }
        bind2D(5, "uSSAO", ssao.texture());
        bind2D(12, "uSceneColor", post.grabTexture());
    }

    public void destroy(Scene scene) {
        for (Node node : scene.nodes()) {
            node.material.destroy();
        }

        env.destroy();

        cascades.destroy();

        for (PointShadow shadow : pointShadows) {
            shadow.destroy();
        }

        particles.destroy();
        profiler.destroy();
        sky.destroy();
        ssao.destroy();
        post.destroy();

        shader.destroy(program);
        shader.destroy(shadowProgram);
        shader.destroy(pointDepthProgram);
    }

    private void bind2D(int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        setInt(name, unit);
    }

    private void bindCube(int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_CUBE_MAP, texture);
        setInt(name, unit);
    }

    private int location(int target, String name) {
        Map<String, Integer> known = locations.computeIfAbsent(target, key -> new HashMap<>());
        Integer at = known.get(name);

        if (at == null) {
            at = glGetUniformLocation(target, name);
            known.put(name, at);
        }

        return at;
    }

    private void setMatrix(int target, String name, Matrix value) {
        glUniformMatrix4fv(location(target, name), false, value.toArray());
    }

    private void setVertex(String name, Vertex value) {
        setVertex(program, name, value);
    }

    private void setVertex(int target, String name, Vertex value) {
        glUniform3f(location(target, name), value.x, value.y, value.z);
    }

    private void setFloat(String name, float value) {
        setFloat(program, name, value);
    }

    private void setFloat(int target, String name, float value) {
        glUniform1f(location(target, name), value);
    }

    private void setInt(String name, int value) {
        glUniform1i(location(program, name), value);
    }
}
