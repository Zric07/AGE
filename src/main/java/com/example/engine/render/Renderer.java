package com.example.engine.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public class Renderer {
    static final float SUN_ANGULAR_RADIUS = 0.0125f;
    static final float NEAR_PLANE = 0.1f;
    static final float FAR_PLANE = 100.0f;

    private static final float SHADOW_RANGE = 8.0f;
    private static final int MAX_POINT_LIGHTS = 4;

    private static final int COLOR_UNIT = 0;
    private static final int NORMAL_UNIT = 1;
    private static final int SURFACE_UNIT = 2;
    private static final int SHADOW_UNIT = 3;
    private static final int SSAO_UNIT = 4;
    private static final int IRRADIANCE_UNIT = 5;
    private static final int PREFILTER_UNIT = 6;
    private static final int BRDF_UNIT = 7;
    private static final int POINT_UNIT = 8;
    private static final int SCENE_UNIT = 11;
    private static final int RAW_SHADOW_UNIT = 12;
    private static final int EMISSIVE_UNIT = 13;
    private static final int BONE_UNIT = 14;

    private static final String[] CASCADE_MATRIX = names("uCascadeMatrix[", 3);
    private static final String[] CASCADE_CENTRE = names("uCascadeCentre[", 3);
    private static final String[] CASCADE_END = names("uCascadeEnd[", 3);
    private static final String[] CASCADE_TEXEL = names("uCascadeTexel[", 3);
    private static final String[] CASCADE_DEPTH = names("uCascadeDepth[", 3);
    private static final String[] POINT_POS = names("uPointPos[", MAX_POINT_LIGHTS);
    private static final String[] POINT_COLOR = names("uPointColor[", MAX_POINT_LIGHTS);
    private static final String[] POINT_RANGE = names("uPointRange[", MAX_POINT_LIGHTS);
    private static final String[] POINT_SHADOW_POS = names("uPointShadowPos[", PointShadow.MAX_LIGHTS);

    private int program;
    private int depthProgram;
    private int shadowProgram;
    private int pointDepthProgram;
    private int rawSampler;

    private final Shader shader = new Shader();
    private final Cascades cascades = new Cascades();
    private final PointShadow[] pointShadows = new PointShadow[PointShadow.MAX_LIGHTS];
    private final Particles particles = new Particles();
    private final Sky sky = new Sky();
    private final Ssao ssao = new Ssao();
    private final PostProcess post = new PostProcess();
    private final EnvMap env = new EnvMap();
    private final Frustum frustum = new Frustum();
    private final Textures textures = new Textures();
    private final BoneBuffers boneBuffers = new BoneBuffers();
    private final Profiler profiler = new Profiler();
    private final List<Node> solid = new ArrayList<>();
    private final List<Node> transparent = new ArrayList<>();
    private final List<Light> lights = new ArrayList<>();
    private final Map<Integer, Map<String, Integer>> locations = new HashMap<>();

    private Scene scene;
    private Vertex shadowSun;
    private long frame;
    private int width = 1;
    private int height = 1;

    public void init(Scene scene) {
        glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);

        program = shader.load("default");
        depthProgram = shader.load("default", "depth");
        shadowProgram = shader.load("shad");
        pointDepthProgram = shader.load("pointDepth");

        rawSampler = glGenSamplers();
        glSamplerParameteri(rawSampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glSamplerParameteri(rawSampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glSamplerParameteri(rawSampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(rawSampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(rawSampler, GL_TEXTURE_COMPARE_MODE, GL_NONE);

        assignUnits();

        sky.init(shader);
        ssao.init(shader);
        post.init(shader);
        env.init(shader);
        particles.init(shader);

        cascades.create(scene.cascades, FAR_PLANE, SHADOW_RANGE);

        for (int i = 0; i < PointShadow.MAX_LIGHTS; i++) {
            pointShadows[i] = new PointShadow();
            pointShadows[i].create();
        }

        bake(scene);
    }

    public void bake(Scene scene) {
        this.scene = scene;

        resetState();
        textures.keepOnly(scene);
        boneBuffers.keepOnly(scene);
        chooseLights(scene.probes().get(0));

        for (int level = 0; level < cascades.count(); level++) {
            cascades.aim(level, scene.sun, new Vertex(0, 0, 0));
            drawCascade(level);
        }
        for (int slot = 0; slot < shadowedLights(); slot++) {
            drawPointShadow(slot);
        }

        env.capture(this, scene.probes());

        shadowSun = null;
        resetState();
        backToScreen();
        GlError.check("Umgebung backen");
    }

    void drawSky(Matrix inverseViewProjection, Vertex eye) {
        sky.draw(scene, inverseViewProjection, eye, false);
    }

    void drawScene(Matrix view, Matrix projection, Vertex eye) {
        setFrameUniforms(eye, projection, view, false);

        for (Node node : scene.nodes()) {
            if (!node.material.transparent()) {
                drawNode(node);
            }
        }
    }

    public Particles particles() {
        return particles;
    }

    public Shader shader() {
        return shader;
    }

    public String report() {
        return profiler.report() + "\n"
                + String.format("%-14s %6d%n", "sichtbar", solid.size() + transparent.size())
                + String.format("%-14s %6d", "Texturen", textures.count());
    }

    public void refreshPointShadows() {
        for (PointShadow shadow : pointShadows) {
            shadow.holds = null;
        }
    }

    public void draw(Scene scene, Camera camera, int width, int height, float dt) {
        this.scene = scene;
        this.width = width;
        this.height = height;
        frame++;

        ssao.resize(width, height);
        post.resize(width, height);

        Matrix projection = Matrix.perspective(
                camera.fieldOfView, (float) width / height, NEAR_PLANE, FAR_PLANE);
        Matrix view = camera.viewMatrix();
        Matrix viewProjection = projection.multiply(view);

        if (frame % 600 == 0) {
            boneBuffers.keepOnly(scene);
        }

        particles.update(dt);
        frustum.update(viewProjection);
        selectVisible(camera.position);
        chooseLights(camera.position);
        keepShadowSlots();

        profiler.collect();
        resetState();

        profiler.begin("Schatten");
        drawSunShadows(camera.position);
        done("Schatten");

        profiler.begin("Punktschatten");
        drawPointShadows();
        done("Punktschatten");

        post.begin();
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        profiler.begin("Tiefe");
        drawDepth(view, projection);
        done("Tiefe");

        profiler.begin("Verdeckung");
        ssao.copyDepth(post.sceneFbo());
        ssao.drawOcclusion(projection);
        post.begin();
        done("Verdeckung");

        profiler.begin("Szene");
        glDepthFunc(GL_LEQUAL);
        glDepthMask(false);
        setFrameUniforms(camera.position, projection, view, true);

        for (Node node : solid) {
            drawNode(node);
        }
        done("Szene");

        profiler.begin("Himmel");
        sky.draw(scene, Matrix.inverse(viewProjection), camera.position, true);
        done("Himmel");

        profiler.begin("Teilchen");
        particles.draw(view, projection, ssao.depthTexture(), width, height, scene.fog);
        done("Teilchen");

        profiler.begin("Durchsichtiges");
        drawTransparent(camera.position, projection, view);
        done("Durchsichtiges");

        profiler.begin("Post");
        post.end(scene);
        resetState();
        done("Post");
    }

    public void shadowLevels(int count) {
        int wanted = Math.min(Math.max(count, 1), Cascades.MAX);

        if (wanted == cascades.count()) {
            return;
        }

        cascades.destroy();
        cascades.create(wanted, FAR_PLANE, SHADOW_RANGE);
        shadowSun = null;

        if (scene != null) {
            scene.cascades = wanted;
        }
        GlError.check("Schattenstufen wechseln");
    }

    public void destroy() {
        env.destroy();
        textures.destroy();
        boneBuffers.destroy();
        cascades.destroy();

        for (PointShadow shadow : pointShadows) {
            shadow.destroy();
        }

        particles.destroy();
        profiler.destroy();
        sky.destroy();
        ssao.destroy();
        post.destroy();

        glDeleteSamplers(rawSampler);
        glDeleteProgram(program);
        glDeleteProgram(depthProgram);
        glDeleteProgram(shadowProgram);
        glDeleteProgram(pointDepthProgram);
    }

    private static String[] names(String prefix, int count) {
        String[] names = new String[count];

        for (int i = 0; i < count; i++) {
            names[i] = prefix + i + "]";
        }
        return names;
    }

    private void assignUnits() {
        glUseProgram(program);

        setInt("uShadowMap", SHADOW_UNIT);
        setInt("uShadowDepth", RAW_SHADOW_UNIT);
        glBindSampler(RAW_SHADOW_UNIT, rawSampler);

        setInt("uColorMap", COLOR_UNIT);
        setInt("uNormalMap", NORMAL_UNIT);
        setInt("uSurfaceMap", SURFACE_UNIT);
        setInt("uEmissiveMap", EMISSIVE_UNIT);
        setInt("uBones", BONE_UNIT);

        for (int i = 0; i < PointShadow.MAX_LIGHTS; i++) {
            setInt("uPointShadow" + i, POINT_UNIT + i);
        }

        setInt("uSSAO", SSAO_UNIT);
        setInt("uIrradiance", IRRADIANCE_UNIT);
        setInt("uPrefilter", PREFILTER_UNIT);
        setInt("uBrdfLut", BRDF_UNIT);
        setInt("uSceneColor", SCENE_UNIT);

        for (int depth : new int[] { depthProgram, shadowProgram, pointDepthProgram }) {
            glUseProgram(depth);
            glUniform1i(location(depth, "uColorMap"), COLOR_UNIT);
            glUniform1i(location(depth, "uBones"), BONE_UNIT);
        }
        glUseProgram(0);
    }

    private void done(String where) {
        profiler.end();

        if (frame % 240 == 1) {
            GlError.check(where);
        }
    }

    private void resetState() {
        glDisable(GL_BLEND);
        glDepthMask(true);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LESS);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
        glColorMask(true, true, true, true);
    }

    private void backToScreen() {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width, height);
    }

    private void selectVisible(Vertex eye) {
        solid.clear();
        transparent.clear();

        for (Node node : scene.nodes()) {
            if (!frustum.contains(node.center(), node.boundingRadius())) {
                continue;
            }

            if (node.material.transparent()) {
                transparent.add(node);
            } else {
                solid.add(node);
            }
        }

        solid.sort((a, b) -> Float.compare(
                a.center().subtract(eye).length(), b.center().subtract(eye).length()));
        transparent.sort((a, b) -> Float.compare(
                b.center().subtract(eye).length(), a.center().subtract(eye).length()));
    }

    private void chooseLights(Vertex eye) {
        lights.clear();
        lights.addAll(scene.lights());
        lights.sort((a, b) -> Float.compare(
                a.position.subtract(eye).length() - a.range,
                b.position.subtract(eye).length() - b.range));

        while (lights.size() > MAX_POINT_LIGHTS) {
            lights.remove(lights.size() - 1);
        }
    }

    private void keepShadowSlots() {
        int count = shadowedLights();

        for (int round = 0; round < 2; round++) {
            for (int slot = 0; slot < count; slot++) {
                int at = lights.indexOf(pointShadows[slot].holds);

                if (at >= 0 && at < count && at != slot) {
                    Collections.swap(lights, slot, at);
                }
            }
        }
    }

    private int shadowedLights() {
        return Math.min(Math.min(lights.size(), PointShadow.MAX_LIGHTS), Math.max(scene.pointShadows, 0));
    }

    private void drawSunShadows(Vertex eye) {
        boolean sunMoved = shadowSun == null || shadowSun.subtract(scene.sun).length() > 0.0001f;

        for (int level = 0; level < cascades.count(); level++) {
            if (sunMoved || cascades.due(level, frame)) {
                cascades.aim(level, scene.sun, eye);
                drawCascade(level);
            }
        }

        shadowSun = new Vertex(scene.sun.x, scene.sun.y, scene.sun.z);
    }

    private void drawCascade(int level) {
        Matrix light = cascades.matrix(level);
        float radius = cascades.radius(level);

        glUseProgram(shadowProgram);
        beginShadowState();
        cascades.map().begin(level);
        setMatrix(shadowProgram, "uLightSpaceMatrix", light);

        for (Node node : scene.nodes()) {
            if (node.material.transparent() || !insideLight(light, node, radius)) {
                continue;
            }
            drawDepthNode(shadowProgram, node);
        }

        endShadowState();
        backToScreen();
    }

    private static boolean insideLight(Matrix light, Node node, float radius) {
        float[] m = light.m;
        Vertex p = node.center();
        float x = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12];
        float y = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13];
        float margin = 1.0f + node.boundingRadius() / radius;

        return Math.abs(x) <= margin && Math.abs(y) <= margin;
    }

    private void drawPointShadows() {
        int count = shadowedLights();

        if (count == 0) {
            return;
        }

        int refresh = (int) (frame % count);

        for (int slot = 0; slot < count; slot++) {
            if (pointShadows[slot].holds != lights.get(slot) || slot == refresh) {
                drawPointShadow(slot);
            }
        }
    }

    private void drawPointShadow(int slot) {
        PointShadow target = pointShadows[slot];
        Light light = lights.get(slot);
        Vertex position = new Vertex(light.position.x, light.position.y, light.position.z);
        float reach = Math.min(light.range, PointShadow.FAR_PLANE);

        target.holds = light;
        target.at = position;

        glUseProgram(pointDepthProgram);
        beginShadowState();
        setFloat(pointDepthProgram, "uFarPlane", PointShadow.FAR_PLANE);
        setVertex(pointDepthProgram, "uLightPos", position);

        for (int face = 0; face < 6; face++) {
            target.beginFace(face);
            setMatrix(pointDepthProgram, "uLightSpaceMatrix", PointShadow.faceMatrix(face, position));

            for (Node node : scene.nodes()) {
                float distance = node.center().subtract(position).length();

                if (!node.material.transparent()
                        && distance < reach + node.boundingRadius()
                        && distance > node.boundingRadius()) {
                    drawDepthNode(pointDepthProgram, node);
                }
            }
        }

        endShadowState();
        backToScreen();
    }

    private void beginShadowState() {
        glDisable(GL_CULL_FACE);
        glEnable(GL_DEPTH_CLAMP);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.5f, 2.0f);
    }

    private void endShadowState() {
        glDisable(GL_POLYGON_OFFSET_FILL);
        glDisable(GL_DEPTH_CLAMP);
        glEnable(GL_CULL_FACE);
    }

    private void drawDepth(Matrix view, Matrix projection) {
        glUseProgram(depthProgram);
        glColorMask(false, false, false, false);
        setMatrix(depthProgram, "uView", view);
        setMatrix(depthProgram, "uProj", projection);

        for (Node node : solid) {
            drawDepthNode(depthProgram, node);
        }

        glColorMask(true, true, true, true);
    }

    private void drawDepthNode(int target, Node node) {
        Material material = node.material;

        if (material.cutout > 0.0f) {
            bind(COLOR_UNIT, GL_TEXTURE_2D, textures.color(material));
            glUniform2f(location(target, "uTiling"), material.tilingU, material.tilingV);
        }
        glUniform1f(location(target, "uCutout"), material.cutout);
        cullFor(material, target == depthProgram);

        setMatrix(target, "uModel", node.model());
        bindBones(target, node);

        node.mesh.draw();
    }

    private void drawTransparent(Vertex eye, Matrix projection, Matrix view) {
        if (transparent.isEmpty()) {
            return;
        }

        for (Node node : transparent) {
            if (node.material.refracting) {
                post.grab();
                break;
            }
        }

        setFrameUniforms(eye, projection, view, true);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glDepthFunc(GL_LESS);

        for (Node node : transparent) {
            if (!node.material.refracting) {
                glCullFace(GL_FRONT);
                drawNode(node);
            }

            glCullFace(GL_BACK);
            drawNode(node);
        }

        resetState();
    }

    private void setFrameUniforms(Vertex eye, Matrix projection, Matrix view, boolean useSsao) {
        glUseProgram(program);
        bindTextures();

        setMatrix(program, "uProj", projection);
        setMatrix(program, "uView", view);
        setVertex("uViewPos", eye);

        setVertex("uLightDir", scene.sun.negate());
        setVertex("uLightColor", scene.sunColor);
        setFloat("uSunAngularRadius", SUN_ANGULAR_RADIUS);

        setInt("uCascadeCount", cascades.count());

        for (int i = 0; i < cascades.count(); i++) {
            setMatrix(program, CASCADE_MATRIX[i], cascades.matrix(i));
            setVertex(CASCADE_CENTRE[i], cascades.centre(i));
            setFloat(CASCADE_END[i], cascades.end(i));
            setFloat(CASCADE_TEXEL[i], cascades.span(i) / ShadowMap.SIZE);
            setFloat(CASCADE_DEPTH[i], cascades.depthRange(i));
        }

        setInt("uPointCount", lights.size());
        setInt("uPointShadowCount", shadowedLights());
        setFloat("uPointShadowFar", PointShadow.FAR_PLANE);

        for (int i = 0; i < lights.size(); i++) {
            Light light = lights.get(i);

            setVertex(POINT_POS[i], light.position);
            setVertex(POINT_COLOR[i], light.color);
            setFloat(POINT_RANGE[i], light.range);
        }
        for (int i = 0; i < shadowedLights(); i++) {
            setVertex(POINT_SHADOW_POS[i], pointShadows[i].at);
        }

        setFloat("uPrefilterMaxLod", env.maxLod());
        setFloat("uReflection", scene.reflection);
        setInt("uProbeBox", scene.probeBox ? 1 : 0);
        setVertex("uProbeMin", scene.probeMin);
        setVertex("uProbeMax", scene.probeMax);
        setVertex("uProbePos", scene.probes().get(0));

        setFloat("uFog", scene.fog);
        setVertex("uFogColor", scene.fogColor());

        setInt("uUseSSAO", useSsao ? 1 : 0);
        glUniform2f(location(program, "uScreenSize"), width, height);
    }

    private void bindTextures() {
        bind(SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());
        bind(RAW_SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());

        bind(SSAO_UNIT, GL_TEXTURE_2D, ssao.texture());
        bind(IRRADIANCE_UNIT, GL_TEXTURE_CUBE_MAP, env.irradianceMap(0));
        bind(PREFILTER_UNIT, GL_TEXTURE_CUBE_MAP, env.prefilterMap(0));
        bind(BRDF_UNIT, GL_TEXTURE_2D, env.brdfLut());

        for (int i = 0; i < PointShadow.MAX_LIGHTS; i++) {
            bind(POINT_UNIT + i, GL_TEXTURE_CUBE_MAP, pointShadows[i].texture());
        }

        bind(SCENE_UNIT, GL_TEXTURE_2D, post.grabTexture());
    }

    private void drawNode(Node node) {
        if (env.probeCount() > 1) {
            int probe = env.nearest(node.center());

            bind(IRRADIANCE_UNIT, GL_TEXTURE_CUBE_MAP, env.irradianceMap(probe));
            bind(PREFILTER_UNIT, GL_TEXTURE_CUBE_MAP, env.prefilterMap(probe));
            setVertex("uProbePos", scene.probes().get(probe));
        }

        Material material = node.material;

        bindMaps(material);
        cullFor(material, !material.transparent());
        setMatrix(program, "uModel", node.model());
        setMatrix(program, "uNormalMat", node.normalMatrix());

        setVertex("uAlbedo", material.albedo);
        setFloat("uMetallic", material.metallic);
        setFloat("uRoughness", material.roughness);
        setFloat("uSpecular", material.specular);
        setVertex("uEmissive", material.emissive);
        setFloat("uAlpha", material.alpha);
        setFloat("uClearcoat", material.clearcoat);
        setFloat("uClearcoatRoughness", material.clearcoatRoughness);
        setInt("uRefract", material.refracting ? 1 : 0);
        setFloat("uIor", material.ior);
        setFloat("uThickness", material.thickness);
        setVertex("uAbsorption", material.absorption);
        bindBones(program, node);

        node.mesh.draw();
    }

    private void bindBones(int target, Node node) {
        boolean skinned = node.skinned();

        glUniform1i(location(target, "uSkinned"), skinned ? 1 : 0);
        glActiveTexture(GL_TEXTURE0 + BONE_UNIT);
        glBindTexture(GL_TEXTURE_BUFFER, skinned ? boneBuffers.texture(node.skeleton, frame) : boneBuffers.empty());
    }

    private static void cullFor(Material material, boolean culling) {
        boolean both = material.cutout > 0.0f || material.doubleSided;

        if (culling && !both) {
            glEnable(GL_CULL_FACE);
        } else if (both) {
            glDisable(GL_CULL_FACE);
        }
    }

    private void bindMaps(Material material) {
        int normal = textures.normal(material);

        bind(COLOR_UNIT, GL_TEXTURE_2D, textures.color(material));
        bind(NORMAL_UNIT, GL_TEXTURE_2D, normal);
        bind(SURFACE_UNIT, GL_TEXTURE_2D, textures.surface(material));
        bind(EMISSIVE_UNIT, GL_TEXTURE_2D, textures.emissive(material));

        setInt("uHasNormal", normal != 0 ? 1 : 0);
        glUniform2f(location(program, "uTiling"), material.tilingU, material.tilingV);
        setFloat("uTriplanar", material.triplanar);
        setFloat("uNormalStrength", material.normalStrength);
        setFloat("uCutout", material.cutout);
    }

    private static void bind(int unit, int type, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(type, texture);
    }

    private int location(int target, String name) {
        return locations.computeIfAbsent(target, key -> new HashMap<>())
                .computeIfAbsent(name, key -> glGetUniformLocation(target, key));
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
