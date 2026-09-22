package com.example.engine.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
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
    private static final float TINY_PIXELS = 0.5f;
    private static final float OCCLUDER_SHARE = 0.08f;
    private static final int OCCLUDER_TRIANGLES = 6000;
    private static final int OCCLUSION_FROM = 64;

    private static final int COLOR_UNIT = 0;
    private static final int NORMAL_UNIT = 1;
    private static final int SURFACE_UNIT = 2;
    private static final int SHADOW_UNIT = 3;
    private static final int SSAO_UNIT = 4;
    private static final int VOLUME_UNIT = 5;
    private static final int PREFILTER_UNIT = 6;
    private static final int BRDF_UNIT = 7;
    private static final int LIGHTS_UNIT = 8;
    private static final int CLUSTERS_UNIT = 9;
    private static final int LOCAL_SHADOW_UNIT = 10;
    private static final int SCENE_UNIT = 11;
    private static final int RAW_SHADOW_UNIT = 12;
    private static final int EMISSIVE_UNIT = 13;
    private static final int BONE_UNIT = 14;
    private static final int DECAL_UNIT = 15;
    private static final int DECAL_NORMAL_UNIT = 16;
    private static final float CUT_DISTANCE = 3.0f;
    private static final float SHARPEN = 0.2f;

    private static final String[] CASCADE_MATRIX = names("uCascadeMatrix[", 3);
    private static final String[] CASCADE_CENTRE = names("uCascadeCentre[", 3);
    private static final String[] CASCADE_END = names("uCascadeEnd[", 3);
    private static final String[] CASCADE_TEXEL = names("uCascadeTexel[", 3);
    private static final String[] CASCADE_DEPTH = names("uCascadeDepth[", 3);

    static final class LightInputs {
        int sunShadows;
        int lights;
        int clusters;
        int localShadows;
        int shadowBase;
        Cascades cascades;
        final float[] cluster = new float[4];
    }

    private int program;
    private int depthProgram;
    private int shadowProgram;
    private int velocityProgram;
    private int rawSampler;

    private final Shader shader = new Shader();
    private final Cascades cascades = new Cascades();
    private final ShadowAtlas atlas = new ShadowAtlas();
    private final LightGrid grid = new LightGrid();
    private final IrradianceVolume volume = new IrradianceVolume();
    private final Volumetric shafts = new Volumetric();
    private final LightInputs inputs = new LightInputs();
    private LightBuffers lightBuffers;
    private final Particles particles = new Particles();
    private final Sky sky = new Sky();
    private final Ssao ssao = new Ssao();
    private final PostProcess post = new PostProcess();
    private final EnvMap env = new EnvMap();
    private final Frustum frustum = new Frustum();
    private final Textures textures = new Textures();
    private final BoneBuffers boneBuffers = new BoneBuffers();
    private final Profiler profiler = new Profiler();
    private final Cells cells = new Cells();
    private final Occlusion occlusion = new Occlusion();
    private final Frustum lightFrustum = new Frustum();
    private final Batches solid = new Batches();
    private final Batches transparent = new Batches();
    private final Batches shadows = new Batches();
    private final Batches captured = new Batches();
    private final Batches moving = new Batches();
    private final List<Node> movers = new ArrayList<>();
    private final Temporal temporal = new Temporal();
    private final DepthOfField dof = new DepthOfField();
    private final DecalAtlas decals = new DecalAtlas();
    private Matrix previousViewProjection;
    private Vertex lastEye;
    private boolean smooth = true;
    private final List<Node> found = new ArrayList<>();
    private final List<Node> nearby = new ArrayList<>();
    private final List<Node> glassy = new ArrayList<>();
    private final List<Node> occluders = new ArrayList<>();
    private final List<Light> ranked = new ArrayList<>();
    private final float[] sphere = new float[6];
    private final Map<Integer, Map<String, Integer>> locations = new HashMap<>();

    private Scene scene;
    private Vertex shadowSun;
    private Vertex eye = new Vertex();
    private float pixelsPerUnit = 1000.0f;
    private float detail = 1.0f;
    private float far = FAR_PLANE;
    private boolean culling = true;
    private boolean occluding;
    private long frame;
    private int width = 1;
    private int height = 1;

    private int drawCalls;
    private long triangles;
    private int hidden;
    private int tiny;
    private int visible;
    private float cullTime;

    public void init(Scene scene) {
        glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);

        program = shader.load("default");
        depthProgram = shader.load("default", "depth");
        shadowProgram = shader.load("shad");
        velocityProgram = shader.load("velocity");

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
        volume.init(shader);
        shafts.init(shader);
        temporal.init(shader);
        dof.init(shader);

        cascades.create(scene.cascades, FAR_PLANE, SHADOW_RANGE);
        atlas.create();
        lightBuffers = new LightBuffers();

        bake(scene);
    }

    public void bake(Scene scene) {
        this.scene = scene;

        resetState();
        textures.keepOnly(scene);
        boneBuffers.keepOnly(scene);

        for (Node node : scene.nodes()) {
            if (node.mesh != null) {
                node.mesh.levels();
            }
        }

        Vertex centre = scene.probes().get(0);
        eye = centre;
        pixelsPerUnit = 1000.0f;
        cells.update(scene.nodes());

        for (int level = 0; level < cascades.count(); level++) {
            cascades.aim(level, scene.sun, centre);
            drawCascade(level);
        }

        rank(centre, null);
        atlas.forget();
        atlas.assign(ranked, scene.pointShadows);
        drawLocalShadows(atlas.all());

        grid.build(scene.lights(), centre, null, Matrix.identity(), Matrix.identity(), NEAR_PLANE, FAR_PLANE, atlas, true);
        lightBuffers.upload(grid, atlas);

        volume.bake(this, scene);
        env.capture(this, scene.probes());

        shadowSun = null;
        temporal.reset();
        resetState();
        backToScreen();
        GlError.check("Umgebung backen");
    }

    void drawSky(Matrix inverseViewProjection, Vertex eye) {
        sky.draw(scene, inverseViewProjection, eye, false);
    }

    void captureScene(Matrix view, Matrix projection, Vertex eye, int size) {
        setFrameUniforms(eye, projection, view, false, size, size);
        setInt("uCapture", 1);
        lightFrustum.update(projection.multiply(view));

        found.clear();
        cells.inFrustum(lightFrustum, found);
        captured.clear();

        for (Node node : found) {
            if (!node.material.transparent()) {
                captured.add(node, level(node, eye, size * projection.m[5] * 0.5f, detail), probeOf(node));
            }
        }

        captured.build(true, false);
        drawBatches(captured);
        setInt("uCapture", 0);
    }

    public Particles particles() {
        return particles;
    }

    public Shader shader() {
        return shader;
    }

    public String report() {
        return profiler.report() + "\n"
                + String.format("%-14s %6.2f ms%n", "Sichtpruefung", cullTime)
                + String.format("%-14s %6d%n", "sichtbar", visible)
                + String.format("%-14s %6d%n", "verdeckt", hidden)
                + String.format("%-14s %6d%n", "zu klein", tiny)
                + String.format("%-14s %6d%n", "Zeichnungen", drawCalls)
                + String.format("%-14s %6d%n", "Dreiecke", triangles)
                + String.format("%-14s %6d%n", "Texturen", textures.count())
                + String.format("%-14s %6d%n", "Lichter", grid.lightCount())
                + String.format("%-14s %6d%n", "Aufkleber", grid.decalCount())
                + String.format("%-14s %6d", "Lichtproben", volume.probes());
    }

    public void detail(float pixels) {
        detail = Math.max(pixels, 0.0f);
    }

    public void occlusionCulling(boolean on) {
        culling = on;
    }

    public void refreshPointShadows() {
        atlas.forget();
    }

    public void draw(Scene scene, Camera camera, int width, int height, float dt) {
        this.scene = scene;
        this.width = width;
        this.height = height;
        frame++;

        post.resize(width, height, smooth ? 0 : PostProcess.MSAA);
        ssao.resize(width, height);
        shafts.resize(width, height);
        temporal.resize(width, height, ssao.depthTexture());
        dof.resize(width, height);

        far = Math.max(scene.view, 10.0f);
        Matrix projection = Matrix.perspective(
                camera.fieldOfView, (float) width / height, NEAR_PLANE, far);
        Matrix view = camera.viewMatrix();
        Matrix viewProjection = projection.multiply(view);
        Matrix lens = smooth ? Temporal.jittered(projection, frame, width, height) : projection;
        Matrix lensViewProjection = lens.multiply(view);

        if (frame % 600 == 0) {
            boneBuffers.keepOnly(scene);
        }

        if (lastEye == null || camera.position.subtract(lastEye).length() > CUT_DISTANCE) {
            temporal.reset();
        }
        lastEye = new Vertex(camera.position.x, camera.position.y, camera.position.z);

        particles.update(dt);
        drawCalls = 0;
        triangles = 0;

        long start = System.nanoTime();
        eye = camera.position;
        pixelsPerUnit = height * projection.m[5] * 0.5f;
        cells.update(scene.nodes());
        frustum.update(viewProjection);
        selectVisible(viewProjection);
        rank(camera.position, frustum);
        cullTime = (System.nanoTime() - start) / 1e6f;

        atlas.assign(ranked, scene.pointShadows);
        decals.prepare(scene.decals());

        profiler.collect();
        resetState();

        profiler.begin("Schatten");
        drawSunShadows(camera.position);
        done("Schatten");

        profiler.begin("Lampenschatten");
        drawLocalShadows(atlas.due(frame));
        grid.build(ranked, scene.decals(), decals::layer, camera.position, frustum, view, lens,
                NEAR_PLANE, far, atlas, false);
        lightBuffers.upload(grid, atlas);
        done("Lampenschatten");

        post.begin();
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        profiler.begin("Tiefe");
        drawDepth(view, lens);
        done("Tiefe");

        profiler.begin("Verdeckung");
        ssao.copyDepth(post.sceneFbo());
        ssao.drawOcclusion(lens);
        done("Verdeckung");

        if (smooth && !movers.isEmpty()) {
            profiler.begin("Bewegung");
            drawVelocity(view, lens, projection.multiply(view));
            done("Bewegung");
        }

        boolean volumetric = Volumetric.wanted(scene);

        if (volumetric) {
            profiler.begin("Lichtstrahlen");
            shafts.march(scene, view, lens, camera.position, ssao.depthTexture(), lightInputs(width, height));
            done("Lichtstrahlen");
        }

        post.begin();

        profiler.begin("Szene");
        glDepthFunc(GL_LEQUAL);
        glDepthMask(false);
        setFrameUniforms(camera.position, lens, view, true, width, height);
        drawBatches(solid);
        done("Szene");

        profiler.begin("Himmel");
        sky.draw(scene, Matrix.inverse(lensViewProjection), camera.position, true);
        done("Himmel");

        profiler.begin("Teilchen");
        particles.draw(view, lens, ssao.depthTexture(), width, height, scene.fog);
        done("Teilchen");

        profiler.begin("Durchsichtiges");
        drawTransparent(camera.position, lens, view);
        done("Durchsichtiges");

        profiler.begin("Post");
        int color = post.resolve(volumetric ? shafts : null);

        if (smooth) {
            Matrix reproject = (previousViewProjection == null ? viewProjection : previousViewProjection)
                    .multiply(Matrix.inverse(lensViewProjection));
            color = temporal.resolve(color, reproject, !movers.isEmpty());
        }
        previousViewProjection = viewProjection;

        if (DepthOfField.wanted(scene)) {
            color = dof.apply(scene, color, ssao.depthTexture(), lens, dt);
        }

        post.finish(scene, color, smooth ? SHARPEN : 0.0f);
        resetState();
        done("Post");
    }

    public void temporalAntialiasing(boolean on) {
        if (on != smooth) {
            smooth = on;
            temporal.reset();
        }
    }

    private void drawVelocity(Matrix view, Matrix lens, Matrix current) {
        temporal.beginVelocity();
        glUseProgram(velocityProgram);
        setMatrix(velocityProgram, "uView", view);
        setMatrix(velocityProgram, "uProj", lens);
        setMatrix(velocityProgram, "uCurrent", current);
        setMatrix(velocityProgram, "uPrevious", previousViewProjection == null ? current : previousViewProjection);
        glDisable(GL_CULL_FACE);

        moving.clear();
        moving.motion(frame);

        for (Node node : movers) {
            moving.add(node, level(node, eye, pixelsPerUnit, detail), 0);
        }

        moving.build(true, true);
        moving.upload();

        for (Batches.Batch batch : moving.list()) {
            bindBones(velocityProgram, batch.node);
            submit(moving, batch);
        }

        glBindVertexArray(0);
        glEnable(GL_CULL_FACE);
        temporal.endVelocity();
        post.begin();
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
        volume.destroy();
        shafts.destroy();
        atlas.destroy();
        lightBuffers.destroy();
        textures.destroy();
        boneBuffers.destroy();
        cascades.destroy();
        solid.destroy();
        transparent.destroy();
        shadows.destroy();
        captured.destroy();
        moving.destroy();
        temporal.destroy();
        dof.destroy();
        decals.destroy();

        particles.destroy();
        profiler.destroy();
        sky.destroy();
        ssao.destroy();
        post.destroy();

        glDeleteSamplers(rawSampler);
        glDeleteProgram(program);
        glDeleteProgram(depthProgram);
        glDeleteProgram(shadowProgram);
        glDeleteProgram(velocityProgram);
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

        setInt("uLights", LIGHTS_UNIT);
        setInt("uClusters", CLUSTERS_UNIT);
        setInt("uLocalShadow", LOCAL_SHADOW_UNIT);
        setInt("uSSAO", SSAO_UNIT);
        setInt("uVolume", VOLUME_UNIT);
        setInt("uPrefilter", PREFILTER_UNIT);
        setInt("uBrdfLut", BRDF_UNIT);
        setInt("uSceneColor", SCENE_UNIT);
        setInt("uDecalMaps", DECAL_UNIT);
        setInt("uDecalNormals", DECAL_NORMAL_UNIT);

        for (int depth : new int[] { depthProgram, shadowProgram, velocityProgram }) {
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

    private void selectVisible(Matrix viewProjection) {
        found.clear();
        cells.inFrustum(frustum, found);

        nearby.clear();
        tiny = 0;

        for (Node node : found) {
            float distance = distance(node, eye);
            float radius = node.boundingRadius();

            if (distance > radius && radius * pixelsPerUnit < TINY_PIXELS * distance) {
                tiny++;
            } else {
                nearby.add(node);
            }
        }

        occluding = culling && nearby.size() >= OCCLUSION_FROM;

        if (occluding) {
            fillOcclusion(viewProjection);
        }

        solid.clear();
        glassy.clear();
        movers.clear();
        hidden = 0;

        for (Node node : nearby) {
            if (occluding && !occlusion.visible(node.box())) {
                hidden++;
            } else if (node.material.transparent()) {
                glassy.add(node);
            } else {
                solid.add(node, level(node, eye, pixelsPerUnit, detail), probeOf(node));

                if (smooth && node.moving(frame)) {
                    movers.add(node);
                }
            }
        }

        visible = nearby.size() - hidden;
        glassy.sort((a, b) -> Float.compare(distance(b, eye), distance(a, eye)));
        transparent.clear();

        for (Node node : glassy) {
            transparent.add(node, level(node, eye, pixelsPerUnit, detail), probeOf(node));
        }

        solid.build(true, false);
        transparent.build(false, false);
    }

    private void fillOcclusion(Matrix viewProjection) {
        occlusion.begin(viewProjection, (float) width / height);
        occluders.clear();

        for (Node node : nearby) {
            Material material = node.material;

            if (!material.transparent() && material.cutout <= 0.0f && !node.skinned()
                    && screenSize(node) >= OCCLUDER_SHARE * height) {
                occluders.add(node);
            }
        }

        occluders.sort((a, b) -> Float.compare(screenSize(b), screenSize(a)));

        float occlusionUnit = occlusion.height() * pixelsPerUnit / height;
        int budget = OCCLUDER_TRIANGLES;

        for (Node node : occluders) {
            int level = level(node, eye, occlusionUnit, 0.5f);
            int count = node.mesh.triangles(level);

            if (count <= budget) {
                occlusion.draw(node.mesh, level, node.model(), node.material.doubleSided);
                budget -= count;
            }
        }

        occlusion.finish();
    }

    private float screenSize(Node node) {
        float distance = distance(node, eye);
        float radius = node.boundingRadius();
        return distance <= radius ? Float.MAX_VALUE : radius * pixelsPerUnit / distance;
    }

    private static float distance(Node node, Vertex from) {
        Vertex c = node.center();
        float dx = c.x - from.x, dy = c.y - from.y, dz = c.z - from.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static int level(Node node, Vertex from, float unit, float pixels) {
        Mesh mesh = node.mesh;

        if (pixels <= 0.0f || mesh.levels() == 1 || mesh.radius() <= 0.0f) {
            return 0;
        }

        float radius = node.boundingRadius();
        float distance = distance(node, from) - radius;

        if (distance <= 0.0f) {
            return 0;
        }

        float scale = radius / mesh.radius();
        return mesh.level(pixels * distance / (unit * scale));
    }

    private int probeOf(Node node) {
        return env.probeCount() > 1 ? env.nearest(node.center()) : 0;
    }

    private void rank(Vertex eye, Frustum visible) {
        ranked.clear();

        for (Light light : scene.lights()) {
            if (light.enabled && light.intensity > 0.0f && light.range > 0.0f
                    && (visible == null || seen(light, eye, visible))) {
                ranked.add(light);
            }
        }

        ranked.sort((a, b) -> Float.compare(a.position.subtract(eye).length() - a.range,
                b.position.subtract(eye).length() - b.range));
    }

    private boolean seen(Light light, Vertex eye, Frustum visible) {
        Vertex centre = LightGrid.center(light);
        float radius = LightGrid.radius(light);

        if (!visible.contains(centre, radius)) {
            return false;
        }
        if (!occluding || centre.subtract(eye).length() <= radius) {
            return true;
        }

        sphere[0] = centre.x - radius;
        sphere[1] = centre.y - radius;
        sphere[2] = centre.z - radius;
        sphere[3] = centre.x + radius;
        sphere[4] = centre.y + radius;
        sphere[5] = centre.z + radius;
        return occlusion.visible(sphere);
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
        float texel = cascades.span(level) / ShadowMap.SIZE;

        lightFrustum.update(light, false);
        found.clear();
        cells.inFrustum(lightFrustum, found);
        shadows.clear();

        for (Node node : found) {
            if (!node.material.transparent() && node.boundingRadius() * 2.0f >= texel) {
                shadows.add(node, level(node, eye, pixelsPerUnit, detail * 2.0f), 0);
            }
        }

        glUseProgram(shadowProgram);
        beginShadowState();
        cascades.map().begin(level);
        setMatrix(shadowProgram, "uLightSpaceMatrix", light);
        shadows.build(true, true);
        drawDepthBatches(shadowProgram, shadows);
        endShadowState();
        backToScreen();
    }

    private void drawLocalShadows(List<ShadowAtlas.Slot> slots) {
        if (slots.isEmpty()) {
            return;
        }

        glUseProgram(shadowProgram);
        beginShadowState();

        for (ShadowAtlas.Slot slot : slots) {
            atlas.prepare(slot);

            Light light = slot.light;
            Vertex at = slot.at;

            found.clear();
            cells.inSphere(at, light.range, found);
            nearby.clear();

            for (Node node : found) {
                if (casts(node, light, slot)) {
                    nearby.add(node);
                }
            }

            for (int face = 0; face < atlas.faces(slot); face++) {
                atlas.begin(slot, face);
                setMatrix(shadowProgram, "uLightSpaceMatrix", slot.matrices[face]);
                lightFrustum.update(slot.matrices[face]);
                shadows.clear();

                for (Node node : nearby) {
                    if (lightFrustum.contains(node.center(), node.boundingRadius())) {
                        shadows.add(node, level(node, eye, pixelsPerUnit, detail * 2.0f), 0);
                    }
                }

                shadows.build(true, true);
                drawDepthBatches(shadowProgram, shadows);
            }
            atlas.end();
        }

        endShadowState();
        backToScreen();
    }

    private static boolean casts(Node node, Light light, ShadowAtlas.Slot slot) {
        if (node.material.transparent()) {
            return false;
        }

        Vertex offset = node.center().subtract(slot.at);
        float radius = node.boundingRadius();
        float distance = offset.length();

        if (distance <= radius * 0.5f) {
            return false;
        }

        return !light.spot() || distance <= radius || offset.mul(1.0f / distance).dot(slot.facing)
                >= (float) Math.cos(Math.toRadians(Math.min(light.angle + 5.0f, 89.0f))) - radius / distance;
    }

    private LightInputs lightInputs(int viewWidth, int viewHeight) {
        float slices = LightGrid.Z / (float) Math.log(far / NEAR_PLANE);

        inputs.sunShadows = cascades.map().texture();
        inputs.lights = lightBuffers.lights();
        inputs.clusters = lightBuffers.clusters();
        inputs.localShadows = atlas.texture();
        inputs.shadowBase = grid.shadowBase();
        inputs.cascades = cascades;
        inputs.cluster[0] = (float) LightGrid.X / viewWidth;
        inputs.cluster[1] = (float) LightGrid.Y / viewHeight;
        inputs.cluster[2] = slices;
        inputs.cluster[3] = (float) Math.log(NEAR_PLANE) * slices;
        return inputs;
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
        drawDepthBatches(depthProgram, solid);
        glColorMask(true, true, true, true);
    }

    private void drawDepthBatches(int target, Batches batches) {
        if (batches.instances() == 0) {
            return;
        }

        batches.upload();

        for (Batches.Batch batch : batches.list()) {
            Material material = batch.material;

            if (material.cutout > 0.0f) {
                bind(COLOR_UNIT, GL_TEXTURE_2D, textures.color(material));
                glUniform2f(location(target, "uTiling"), material.tilingU, material.tilingV);
            }
            glUniform1f(location(target, "uCutout"), material.cutout);
            cullFor(material, target == depthProgram);
            bindBones(target, batch.node);
            submit(batches, batch);
        }
        glBindVertexArray(0);
    }

    private void submit(Batches batches, Batches.Batch batch) {
        batch.mesh.draw(batch.level, batch.count, batches.buffer(), batch.first);
        drawCalls++;
        triangles += (long) batch.mesh.triangles(batch.level) * batch.count;
    }

    private void drawTransparent(Vertex eye, Matrix projection, Matrix view) {
        if (transparent.instances() == 0) {
            return;
        }

        for (Node node : glassy) {
            if (node.material.refracting) {
                post.grab();
                break;
            }
        }

        setFrameUniforms(eye, projection, view, true, width, height);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glDepthFunc(GL_LESS);

        transparent.upload();

        for (Batches.Batch batch : transparent.list()) {
            if (!batch.material.refracting) {
                glCullFace(GL_FRONT);
                drawBatch(transparent, batch);
            }

            glCullFace(GL_BACK);
            drawBatch(transparent, batch);
        }

        glBindVertexArray(0);
        resetState();
    }

    private void setFrameUniforms(Vertex eye, Matrix projection, Matrix view, boolean useSsao,
                                  int viewWidth, int viewHeight) {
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

        LightInputs light = lightInputs(viewWidth, viewHeight);
        setInt("uShadowBase", light.shadowBase);
        setInt("uDecalBase", grid.decalBase());
        glUniform4f(location(program, "uClusterParams"), light.cluster[0], light.cluster[1],
                light.cluster[2], light.cluster[3]);

        setVertex("uVolumeMin", volume.min());
        setVertex("uVolumeStep", volume.step());
        setVertex("uVolumeCount", volume.count());

        setFloat("uPrefilterMaxLod", env.maxLod());
        setFloat("uReflection", scene.reflection);
        setInt("uProbeBox", scene.probeBox ? 1 : 0);
        setVertex("uProbeMin", scene.probeMin);
        setVertex("uProbeMax", scene.probeMax);
        setVertex("uProbePos", scene.probes().get(0));

        setFloat("uFog", scene.fog);
        setVertex("uFogColor", scene.fogColor());

        setInt("uUseSSAO", useSsao ? 1 : 0);
        glUniform2f(location(program, "uScreenSize"), viewWidth, viewHeight);
    }

    private void bindTextures() {
        bind(SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());
        bind(RAW_SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());

        bind(SSAO_UNIT, GL_TEXTURE_2D, ssao.texture());
        bind(VOLUME_UNIT, GL_TEXTURE_3D, volume.texture());
        bind(PREFILTER_UNIT, GL_TEXTURE_CUBE_MAP, env.prefilterMap(0));
        bind(BRDF_UNIT, GL_TEXTURE_2D, env.brdfLut());
        bind(LIGHTS_UNIT, GL_TEXTURE_BUFFER, lightBuffers.lights());
        bind(CLUSTERS_UNIT, GL_TEXTURE_BUFFER, lightBuffers.clusters());
        bind(LOCAL_SHADOW_UNIT, GL_TEXTURE_2D, atlas.texture());

        bind(SCENE_UNIT, GL_TEXTURE_2D, post.grabTexture());
        bind(DECAL_UNIT, GL_TEXTURE_2D_ARRAY, decals.colors());
        bind(DECAL_NORMAL_UNIT, GL_TEXTURE_2D_ARRAY, decals.normals());
    }

    private void drawBatches(Batches batches) {
        if (batches.instances() == 0) {
            return;
        }

        batches.upload();

        for (Batches.Batch batch : batches.list()) {
            drawBatch(batches, batch);
        }
        glBindVertexArray(0);
    }

    private void drawBatch(Batches batches, Batches.Batch batch) {
        if (env.probeCount() > 1) {
            bind(PREFILTER_UNIT, GL_TEXTURE_CUBE_MAP, env.prefilterMap(batch.probe));
            setVertex("uProbePos", scene.probes().get(batch.probe));
        }

        Material material = batch.material;

        bindMaps(material);
        cullFor(material, !material.transparent());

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
        setInt("uDecals", material.decals && !material.transparent() && !batch.node.skinned()
                && grid.decalCount() > 0 ? 1 : 0);
        bindBones(program, batch.node);

        submit(batches, batch);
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
