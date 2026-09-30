package com.example.engine.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.jobs.Jobs;
import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Water;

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
    private static final int GRASS_GROUND_UNIT = 17;
    private static final int GRASS_SPLAT_UNIT = 18;
    private static final int PREVIOUS_BONE_UNIT = 19;
    private static final int MORPH_UNIT = 20;
    private static final int GI_UNIT = 21;
    private static final int MOST_MORPHS = 8;
    private static final String[] MORPH_TARGET = Shader.names("uMorphTarget[", MOST_MORPHS);
    private static final String[] MORPH_WEIGHT = Shader.names("uMorphWeight[", MOST_MORPHS);
    private final int[] morphPick = new int[MOST_MORPHS];
    private static final float CUT_DISTANCE = 3.0f;
    private static final float SHARPEN = 0.2f;
    private static final float MIN_SCALE = 0.5f;

    private static final String[] CASCADE_MATRIX = Shader.names("uCascadeMatrix[", Cascades.MAX);
    private static final String[] CASCADE_CENTRE = Shader.names("uCascadeCentre[", Cascades.MAX);
    private static final String[] CASCADE_END = Shader.names("uCascadeEnd[", Cascades.MAX);
    private static final String[] CASCADE_TEXEL = Shader.names("uCascadeTexel[", Cascades.MAX);
    private static final String[] CASCADE_DEPTH = Shader.names("uCascadeDepth[", Cascades.MAX);
    private static final String[] SKY_LIGHT = Shader.names("uSkyLight[", 4);
    private static final Vertex ZERO = new Vertex();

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
    private int active;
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
    private final Rain rain = new Rain();
    private List<Vertex> bakedProbes = List.of();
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
    private final TerrainRenderer ground = new TerrainRenderer();
    private final WaterRenderer waters = new WaterRenderer();
    private final GrassRenderer grass = new GrassRenderer();
    private final Reflections reflections = new Reflections();
    private final AutoExposure exposure = new AutoExposure();
    private final ColorGrade grade = new ColorGrade();
    private final MotionBlur blur = new MotionBlur();
    private boolean mirrors = true;
    private Gpu gpu = Gpu.basic();
    private StreamRing ring;
    private GpuCulling culler;
    private boolean gpuCulling = true;
    private static final int CULL_CHECKS = 3;
    private int cullChecks;
    private int gpuTested;
    private int gpuShown = -1;
    private final Material blades = Material.matt(0.25f, 0.34f, 0.11f);
    private Matrix previousViewProjection;
    private Vertex lastEye;
    private boolean smooth = true;
    private Vertex skyLight;
    private Vertex skyDirection;
    private final SceneWatch watch = new SceneWatch();
    private final boolean[] mirrorsDirty = new boolean[8];
    private float giBudget = 1.0f;
    private final List<Node> found = new ArrayList<>();
    private final List<Node> nearby = new ArrayList<>();
    private final Jobs.Range testSome = this::testSome;
    private boolean[] covered = new boolean[256];
    private final List<Node> glassy = new ArrayList<>();
    private final List<Node> occluders = new ArrayList<>();
    private final List<Light> ranked = new ArrayList<>();
    private final float[] sphere = new float[6];
    private final Map<Integer, Map<String, Integer>> locations = new HashMap<>();
    private Map<String, Integer> lastLocations;
    private int lastTarget = -1;

    private Scene scene;
    private Vertex shadowSun;
    private Vertex eye = new Vertex();
    private float pixelsPerUnit = 1000.0f;
    private float detail = 1.0f;
    private float far = FAR_PLANE;
    private boolean culling = true;
    private boolean occluding;
    private long frame;
    private TextureStreamer streamer;
    public static final String STREAMING = "agej.texturstreaming";
    public static final String COMPRESSION = "agej.kompression";
    public static final String SHADER_CACHE = "agej.shaderspeicher";
    public static final String FEEDBACK = "agej.rueckmeldung";
    public static final String GPU_CULLING = "agej.gpuverdeckung";
    public static final String PERSISTENT = "agej.dauerpuffer";
    private int width = 1;
    private int height = 1;
    private float renderScale = 1.0f;
    private final Ssgi gi = new Ssgi();
    private final GpuClock clock = new GpuClock();
    private TextureFeedback feedback;
    private boolean watching;
    private float frameBudget;
    private float dynamicScale = 1.0f;
    private int budgetFrames;
    private float sharpen = SHARPEN;
    private int toneCurve;
    private boolean globalIllumination = true;
    private boolean useGi;
    private int radiance;
    private int radianceWidth;
    private int radianceHeight;
    private int cascadeLimit = Cascades.MAX;
    private int pointShadowLimit = ShadowAtlas.POINT_SLOTS;
    private boolean ambientOcclusion = true;
    private boolean volumetrics = true;
    private boolean motionBlur = true;
    private int multisample = PostProcess.MSAA;
    private float viewScale = 1.0f;

    private int drawCalls;
    private long triangles;
    private int hidden;
    private int tiny;
    private int visible;
    private float cullTime;

    public void init(Scene scene) {
        glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);
        detect();

        program = shader.load("default");
        depthProgram = shader.load("default", "depth");
        shadowProgram = shader.load("shad");
        velocityProgram = shader.load("velocity");
        ground.init(shader);
        waters.init(shader);
        grass.init(shader);
        modernize();

        rawSampler = glGenSamplers();
        glSamplerParameteri(rawSampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glSamplerParameteri(rawSampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glSamplerParameteri(rawSampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(rawSampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(rawSampler, GL_TEXTURE_COMPARE_MODE, GL_NONE);

        assignUnits();

        sky.init(shader);
        ssao.init(shader);
        gi.init(shader);
        post.init(shader);
        env.init(shader);
        particles.init(shader);
        rain.init(shader);
        volume.init(shader);
        shafts.init(shader);
        temporal.init(shader);
        dof.init(shader);
        reflections.init(shader);
        exposure.init(shader);
        blur.init(shader);

        cascades.create(Cascades.levels(cascadesWanted(scene), scene.view), Cascades.reach(scene.view, FAR_PLANE), SHADOW_RANGE);
        lightBuffers = new LightBuffers();

        bake(scene);
    }

    private void detect() {
        gpu = Gpu.detect();
        GpuGuard.Step step = GpuGuard.choose(gpu, System.getProperty("os.name", ""));
        GpuGuard.apply(step);

        if (step == GpuGuard.Step.BASIC && gpu.gpuDriven()) {
            gpu = Gpu.detect();
        }
        GpuGuard.start(gpu);
        System.out.println(gpu.describe());

        if (step != GpuGuard.Step.FULL) {
            System.out.println("Grafik laeuft in der Stufe \"" + step.text + "\" (Grund und Meldungen: "
                    + GpuGuard.LOG + ", voll erzwingen: -D" + GpuGuard.PROPERTY + "=voll)");
        }

        if (gpu.debug) {
            Modern.listen(Boolean.getBoolean("agej.debug"));
            Modern.labels(true);
        }
        if (gpu.programBinary && !"false".equals(System.getProperty(SHADER_CACHE))) {
            shader.cache(ShaderCache.standard(gpu.driver()));
        }
    }

    private void modernize() {
        if (!"false".equals(System.getProperty(STREAMING))) {
            boolean compress = gpu.compression && !"false".equals(System.getProperty(COMPRESSION));
            float anisotropy = gpu.anisotropy ? Math.min(glGetFloat(0x84FF), 8.0f) : 1.0f;
            streamer = new TextureStreamer(TextureCache.standard(), compress, gpu.bptc, anisotropy);
            textures.stream(streamer);

            if (compress) {
                ground.compress(TextureCache.standard());
            }
        }

        if (streamer != null && gpu.gpuDriven() && !"false".equals(System.getProperty(FEEDBACK))) {
            try {
                int wanting = shader.load("default", "default", Shader.MODERN, "FEEDBACK");
                glDeleteProgram(program);
                program = wanting;
                feedback = new TextureFeedback();
            } catch (RuntimeException failure) {
                System.err.println("Textur-Rueckmeldung aus: " + failure.getMessage());
                feedback = null;
            }
        }

        if (gpu.bufferStorage && !"false".equals(System.getProperty(PERSISTENT))) {
            ring = new StreamRing();

            for (Batches batches : new Batches[] { solid, transparent, shadows, captured, moving }) {
                batches.stream(ring);
            }
        }

        if (gpu.gpuDriven() && Modern.storageAlignment() <= 256 && !"false".equals(System.getProperty(GPU_CULLING))) {
            try {
                culler = new GpuCulling();
                culler.init(shader);
            } catch (RuntimeException failure) {
                System.err.println("GPU-Verdeckung aus: " + failure.getMessage());
                culler = null;
            }
        }
    }

    public Gpu gpu() {
        return gpu;
    }

    public void gpuCulling(boolean on) {
        gpuCulling = on;
    }

    public boolean gpuCulling() {
        return gpuCulling && culler != null;
    }

    public void refresh(Scene scene) {
        if (this.scene == null || !sameProbes(scene.probes()) || env.probeCount() != scene.probes().size()) {
            bake(scene);
            return;
        }

        this.scene = scene;
        resetState();
        textures.keepOnly(scene);
        textures.request(scene);
        boneBuffers.keepOnly(scene);
        cells.update(scene.nodes());
        ground.prepare(scene.terrain);
        atlas.forget();
        volume.markAll();
        java.util.Arrays.fill(mirrorsDirty, true);
        watch.reset();
        watch.watch(scene.nodes(), scene.lights(), this::changed);
        shadowSun = null;
        resetState();
        backToScreen();
    }

    private boolean sameProbes(List<Vertex> probes) {
        if (probes.size() != bakedProbes.size()) {
            return false;
        }
        for (int i = 0; i < probes.size(); i++) {
            if (probes.get(i).subtract(bakedProbes.get(i)).length() > 0.001f) {
                return false;
            }
        }
        return true;
    }

    public void bake(Scene scene) {
        this.scene = scene;
        bakedProbes = new ArrayList<>();

        for (Vertex probe : scene.probes()) {
            bakedProbes.add(probe.copy());
        }

        resetState();
        textures.keepOnly(scene);
        textures.request(scene);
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
        ground.prepare(scene.terrain);

        for (int level = 0; level < cascades.count(); level++) {
            cascades.aim(level, scene.sun, centre);
            drawCascade(level);
        }

        rank(centre, null);
        atlas.forget();
        atlas.assign(ranked, Math.min(scene.pointShadows, pointShadowLimit));
        drawLocalShadows(atlas.all());

        grid.build(scene.lights(), centre, null, Matrix.identity(), Matrix.identity(), NEAR_PLANE, FAR_PLANE, atlas, true);
        lightBuffers.upload(grid, atlas);

        scene.daylight();
        sky.update(scene, centre);
        volume.fallback(fallbackLight());
        volume.bake(this, scene, centre);
        env.capture(this, scene.probes());
        skyLight = scene.sunColor;
        skyDirection = scene.sun;
        java.util.Arrays.fill(mirrorsDirty, false);
        watch.reset();
        watch.watch(scene.nodes(), scene.lights(), this::changed);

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
        captureScene(view, projection, eye, size, 1.0f);
    }

    void captureScene(Matrix view, Matrix projection, Vertex eye, int size, float feedback) {
        setFrameUniforms(eye, projection, view, false, size, size);
        setInt("uCapture", 1);
        setFloat("uFeedback", feedback);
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

        if (ring != null) {
            ring.endFrame();
        }

        if (ground.terrain() != null) {
            int count = ground.selectOther(eye, lightFrustum, FAR_PLANE);
            setFrameUniforms(ground.litProgram(), eye, projection, view, false, size, size);
            setInt("uCapture", 1);
            setFloat("uFeedback", feedback);
            drawGround(1, count, eye, projection.multiply(view));
            setInt("uCapture", 0);
        }
    }

    private void drawGround(int which, int count, Vertex from, Matrix viewProjection) {
        int target = ground.litProgram();
        ground.bindTextures(COLOR_UNIT, NORMAL_UNIT, SURFACE_UNIT, EMISSIVE_UNIT, SCENE_UNIT);
        ground.setUniforms(target, from, viewProjection);

        setVertex("uAlbedo", new Vertex(1, 1, 1));
        setFloat("uMetallic", 0.0f);
        setFloat("uRoughness", 1.0f);
        setFloat("uSpecular", 0.35f);
        setVertex("uEmissive", new Vertex());
        setFloat("uAlpha", 1.0f);
        setFloat("uClearcoat", 0.0f);
        setInt("uRefract", 0);
        setFloat("uCutout", 0.0f);
        setInt("uDecals", grid.decalCount() > 0 ? 1 : 0);
        glEnable(GL_CULL_FACE);

        ground.draw(which, count);
        drawCalls++;
        triangles += ground.triangles(count);
    }

    private void drawGrass(Vertex from, Matrix lens, Matrix view, Matrix viewProjection) {
        int target = grass.litProgram();
        setFrameUniforms(target, from, lens, view, true, width, height);
        prepareGrass(target, from, viewProjection);

        Vertex color = scene.terrain.grassColor;
        blades.albedo = color;
        bindMaps(blades);
        setVertex("uAlbedo", color);
        setFloat("uMetallic", 0.0f);
        setFloat("uRoughness", 0.85f);
        setFloat("uSpecular", 0.3f);
        setVertex("uEmissive", ZERO);
        setFloat("uAlpha", 1.0f);
        setFloat("uClearcoat", 0.0f);
        setInt("uRefract", 0);
        setInt("uDecals", 0);
        setFloat("uTranslucency", 0.35f);
        glUniform1i(location(target, "uHasNormal"), 0);

        glDisable(GL_CULL_FACE);
        drawCalls += grass.draw(target);
        glEnable(GL_CULL_FACE);
        setFloat("uTranslucency", 0.0f);
    }

    private void prepareGrass(int target, Vertex from, Matrix viewProjection) {
        ground.setUniforms(target, from, viewProjection);
        grass.setUniforms(target, from, viewProjection, scene.wind, scene.clock);
        ground.bindGround(GRASS_GROUND_UNIT, GRASS_SPLAT_UNIT);
    }

    private void drawGroundDepth(int which, int count, Vertex from, Matrix viewProjection) {
        int target = ground.depthProgram();
        glUseProgram(target);
        ground.bindTextures(COLOR_UNIT, NORMAL_UNIT, SURFACE_UNIT, EMISSIVE_UNIT, SCENE_UNIT);
        ground.setUniforms(target, from, viewProjection);
        glUniform1f(location(target, "uCutout"), 0.0f);

        ground.draw(which, count);
        drawCalls++;
        triangles += ground.triangles(count);
    }

    public int drawCalls() {
        return drawCalls;
    }

    public long triangles() {
        return triangles;
    }

    public Profiler gpuTimes() {
        return profiler;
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
                + String.format("%-14s %s%n", "Texturen", textures.report())
                + (feedback == null ? "" : String.format("%-14s %d Stoffe gemeldet, %.1f MB nicht geladen%n",
                        "Rueckmeldung", feedback.reports(), textures.savedBytes() / 1048576.0))
                + String.format("%-14s %.2f ms Grafikkarte, Aufloesung %.0f%%%s%n", "Bild", clock.smooth(),
                        currentScale() * 100.0f, frameBudget > 0.0f ? " (dynamisch)" : "")
                + String.format("%-14s %6d%n", "Lichter", grid.lightCount())
                + String.format("%-14s %6d%n", "Aufkleber", grid.decalCount())
                + String.format("%-14s %6d (%d neu, %d offen%s)%n", "Lichtproben", volume.probes(), volume.updated(),
                        volume.pending(), volume.follows() ? ", folgt der Kamera" : "")
                + shaderReport()
                + String.format("%-14s %s", "GPU", gpuReport());
    }

    private String shaderReport() {
        ShaderCache cache = shader.cache();

        if (cache == null) {
            return "";
        }
        return String.format("%-14s %6d aus dem Speicher, %d neu uebersetzt%n", "Shader", cache.hits(), cache.misses());
    }

    private String gpuReport() {
        if (culler == null || gpuTested == 0) {
            return gpu.tier();
        }
        if (gpuShown < 0) {
            gpuShown = culler.survivors();
        }
        return gpu.tier() + ", Gelaende verdeckt " + (gpuTested - gpuShown) + " von " + gpuTested;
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
        clock.begin();
        adaptResolution();
        GlError.check("vor dem Bild (Laden oder Spielcode)");
        drawFrame(scene, camera, width, height, dt);
        clock.end();
        guard();
        GpuGuard.stage("Spielablauf");
    }

    private void adaptResolution() {
        if (frameBudget <= 0.0f || ++budgetFrames < 20) {
            return;
        }

        budgetFrames = 0;
        float gpu = clock.smooth();

        if (gpu > frameBudget * 1.05f && dynamicScale > MIN_SCALE) {
            dynamicScale = Math.max(MIN_SCALE, dynamicScale - 0.05f);
        } else if (gpu < frameBudget * 0.8f && dynamicScale < renderScale) {
            dynamicScale = Math.min(renderScale, dynamicScale + 0.05f);
        }
    }

    private void drawFrame(Scene scene, Camera camera, int width, int height, float dt) {
        int outputWidth = width;
        int outputHeight = height;
        float scale = frameBudget > 0.0f ? Math.min(dynamicScale, renderScale) : renderScale;

        width = Math.max(1, Math.round(width * scale));
        height = Math.max(1, Math.round(height * scale));
        boolean upscale = smooth && (width != outputWidth || height != outputHeight);
        int phases = upscale ? Temporal.phases(scale) : Temporal.PHASES;
        int finalWidth = upscale ? outputWidth : width;
        int finalHeight = upscale ? outputHeight : height;
        this.scene = scene;
        this.width = width;
        this.height = height;
        frame++;
        GlError.frame(frame);

        if (frame == 300 && gpu.debug && !Boolean.getBoolean("agej.debug")) {
            Modern.quiet();
        }
        textures.update(frame);

        if (culler != null) {
            culler.forget();
        }

        post.resize(width, height, smooth ? 0 : multisample);
        ssao.resize(width, height);
        gi.resize(width, height);

        if (width != radianceWidth || height != radianceHeight) {
            radiance = 0;
            radianceWidth = width;
            radianceHeight = height;
        }
        shafts.resize(width, height);
        temporal.resize(width, height, finalWidth, finalHeight, ssao.depthTexture());
        dof.resize(finalWidth, finalHeight);

        far = Math.max(scene.view * viewScale, 10.0f);
        Matrix projection = Matrix.perspective(
                camera.fieldOfView, (float) width / height, NEAR_PLANE, far);
        Matrix view = camera.viewMatrix();
        Matrix viewProjection = projection.multiply(view);
        Matrix lens = smooth ? Temporal.jittered(projection, frame, width, height, phases) : projection;
        Matrix lensViewProjection = lens.multiply(view);

        if (frame % 600 == 0) {
            boneBuffers.keepOnly(scene);
        }

        boolean cut = lastEye == null || camera.position.subtract(lastEye).length() > CUT_DISTANCE;

        if (cut) {
            temporal.reset();
            gi.reset();
            radiance = 0;
        }
        lastEye = new Vertex(camera.position.x, camera.position.y, camera.position.z);

        particles.update(dt, scene);
        drawCalls = 0;
        triangles = 0;

        long start = System.nanoTime();
        eye = camera.position;
        pixelsPerUnit = height * projection.m[5] * 0.5f;
        cells.update(scene.nodes());
        frustum.update(viewProjection);
        ground.prepare(scene.terrain);
        ground.selectCamera(camera.position, frustum, far);
        selectVisible(viewProjection);
        grass.update(scene.terrain, scene.waters(), camera.position);
        grass.select(camera.position, frustum, occlusion, occluding);
        rank(camera.position, frustum);
        cullTime = (System.nanoTime() - start) / 1e6f;

        atlas.assign(ranked, Math.min(scene.pointShadows, pointShadowLimit));
        decals.prepare(scene.decals());

        profiler.collect();
        resetState();

        profiler.begin("Schatten");
        drawSunShadows(camera.position, camera.forward());
        done("Schatten");

        profiler.begin("Lampenschatten");
        drawLocalShadows(atlas.due(frame));
        grid.build(ranked, scene.decals(), decals::layer, camera.position, frustum, view, lens,
                NEAR_PLANE, far, atlas, false);
        lightBuffers.upload(grid, atlas);
        done("Lampenschatten");

        profiler.begin("Indirektes Licht");
        if (scene.atmosphere) {
            sky.update(scene, camera.position);
        }
        updateLight(camera.position);
        done("Indirektes Licht");

        post.begin();
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        profiler.begin("Tiefe");
        drawDepth(view, lens);
        done("Tiefe");

        profiler.begin("Verdeckung");
        ssao.copyDepth(post.sceneFbo());
        if (ambientOcclusion) {
            ssao.drawOcclusion(lens, view, scene.sun.negate());
        } else {
            ssao.blank();
        }
        done("Verdeckung");

        Matrix reproject = (previousViewProjection == null ? viewProjection : previousViewProjection)
                .multiply(Matrix.inverse(lensViewProjection));
        useGi = globalIllumination && radiance != 0;

        if (useGi) {
            profiler.begin("Streulicht");
            gi.trace(ssao.depthTexture(), radiance, lens, reproject);
            useGi = gi.ready();
            done("Streulicht");
        }

        if (smooth && !movers.isEmpty()) {
            profiler.begin("Bewegung");
            drawVelocity(view, lens, projection.multiply(view));
            done("Bewegung");
        }

        boolean volumetric = volumetrics && Volumetric.wanted(scene);

        if (volumetric) {
            profiler.begin("Lichtstrahlen");
            shafts.march(scene, view, lens, camera.position, ssao.depthTexture(), lightInputs(width, height));
            done("Lichtstrahlen");
        }

        post.begin();

        profiler.begin("Szene");
        boolean reflecting = mirrors && scene.reflection > 0.0f;
        post.surfaces(reflecting);
        glDepthFunc(GL_LEQUAL);
        glDepthMask(false);
        setFrameUniforms(camera.position, lens, view, true, width, height);

        if (feedback != null) {
            textures.feedbackFrame(frame);
            feedback.collect(textures);
            feedback.begin(frame);
            setInt("uWantedPhase", feedback.phase());
        }

        watching = feedback != null;
        drawBatches(solid);
        watching = false;

        if (feedback != null) {
            feedback.end();
        }

        if (ground.cameraCount() > 0) {
            setFrameUniforms(ground.litProgram(), camera.position, lens, view, true, width, height);
            drawGround(0, ground.cameraCount(), camera.position, lensViewProjection);
        }

        if (grass.blades() > 0) {
            drawGrass(camera.position, lens, view, lensViewProjection);
        }
        post.surfaces(false);
        done("Szene");

        profiler.begin("Himmel");
        sky.draw(scene, Matrix.inverse(lensViewProjection), camera.position, true);
        done("Himmel");

        if (reflecting) {
            profiler.begin("Spiegelungen");
            post.resolveSurfaces();
            post.grab();
            reflections.apply(post, ssao.depthTexture(), lens, view);
            post.begin();
            done("Spiegelungen");
        }

        if (!scene.waters().isEmpty()) {
            profiler.begin("Wasser");
            drawWaters(camera.position, lens, view, lensViewProjection);
            done("Wasser");
        }

        profiler.begin("Teilchen");
        particles.draw(scene, camera.position, view, lens, ssao.depthTexture(), width, height, lightInputs(width, height), volume);
        done("Teilchen");

        if (scene.rain > 0.001f) {
            profiler.begin("Regen");
            rain.draw(scene, camera.position, view, lens, ssao.depthTexture(), width, height, ambientUp());
            done("Regen");
        }

        profiler.begin("Durchsichtiges");
        drawTransparent(camera.position, lens, view);
        done("Durchsichtiges");

        profiler.begin("Post");
        int color = post.resolve(volumetric ? shafts : null);
        Water diving = scene.waterAt(camera.position);

        if (diving != null) {
            color = post.underwater(color, ssao.depthTexture(), lens, diving, diving.depth(camera.position),
                    ambientUp(), scene.clock);
        }

        if (smooth) {
            color = temporal.resolve(color, reproject, !movers.isEmpty(), Temporal.jitterX(frame, phases),
                    Temporal.jitterY(frame, phases));
        }
        radiance = color;
        previousViewProjection = viewProjection;

        if (motionBlur && scene.motionBlur > 0.0f && !cut) {
            color = blur.apply(color, ssao.depthTexture(), temporal.velocityTexture(), smooth && !movers.isEmpty(),
                    reproject, lens, finalWidth, finalHeight, scene.motionBlur);
        }

        if (DepthOfField.wanted(scene)) {
            color = dof.apply(scene, color, ssao.depthTexture(), lens, dt);
        }

        if (scene.autoExposure) {
            exposure.measure(color, dt, scene.adaptBrighter, scene.adaptDarker);
        }

        boolean graded = !ColorGrade.neutral(scene.saturation, scene.contrast, scene.warmth, scene.tint, scene.lut);
        post.camera(exposure.texture(), scene.autoExposure,
                graded ? grade.update(scene.saturation, scene.contrast, scene.warmth, scene.tint, scene.lut) : 0);

        post.output(outputWidth, outputHeight);
        post.source(finalWidth, finalHeight);
        post.finish(scene, color, smooth ? Math.min(1.0f, sharpen + (upscale ? (1.0f - scale) * 0.8f : 0.0f)) : 0.0f);

        if (ring != null) {
            ring.endFrame();
        }
        resetState();
        done("Post");
    }

    private void drawWaters(Vertex from, Matrix lens, Matrix view, Matrix viewProjection) {
        post.grab();

        int target = waters.program();
        glUseProgram(target);
        bind(COLOR_UNIT, GL_TEXTURE_2D, post.grabTexture());
        bind(NORMAL_UNIT, GL_TEXTURE_2D, ssao.depthTexture());
        bind(SURFACE_UNIT, GL_TEXTURE_2D, waters.ripples());
        bind(PREFILTER_UNIT, GL_TEXTURE_CUBE_MAP, env.prefilterMap(probeNear(from)));
        bind(SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());

        setMatrix(target, "uView", view);
        setMatrix(target, "uProj", lens);
        setMatrix(target, "uViewProj", viewProjection);
        setVertex(target, "uViewPos", from);
        setVertex(target, "uEye", from);
        glUniform2f(location(target, "uScreenSize"), width, height);
        glUniform2f(location(target, "uDepthParams"), lens.m[10], lens.m[14]);
        setFloat(target, "uPrefilterMaxLod", env.maxLod());
        setVertex(target, "uLightDir", scene.sun.negate().normalize());
        setVertex(target, "uLightColor", scene.sunColor);
        glUniform1i(location(target, "uCascadeCount"), cascades.count());

        for (int i = 0; i < cascades.count(); i++) {
            setMatrix(target, CASCADE_MATRIX[i], cascades.matrix(i));
            setVertex(target, CASCADE_CENTRE[i], cascades.centre(i));
            setFloat(target, CASCADE_END[i], cascades.end(i));
        }

        float[] up = ambientUp();
        glUniform3f(location(target, "uAmbient"), up[0], up[1], up[2]);
        setFloat(target, "uFog", scene.fog);
        setVertex(target, "uFogColor", scene.fogColor());
        setVertex(target, "uFogSun", scene.atmosphere ? scene.fogSun : ZERO);
        setFloat(target, "uRainFall", scene.rain);
        setFloat(target, "uFlash", scene.lightning);
        setFloat(target, "uOvercast", scene.overcast);

        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LESS);
        glDepthMask(true);
        glDisable(GL_CULL_FACE);
        glDisable(GL_BLEND);

        for (Water water : scene.waters()) {
            int count = waters.select(water, from, frustum);
            waters.setWaves(water, scene.wind, scene.clock);
            waters.draw(count);
            drawCalls++;
            triangles += waters.triangles(count);
        }

        glEnable(GL_CULL_FACE);
        glDepthMask(false);
        glDepthFunc(GL_LEQUAL);
        ssao.copyDepth(post.sceneFbo());
        post.begin();
    }

    private float[] ambientUp() {
        if (scene.atmosphere && scene.skyLight != null) {
            float[] l = scene.skyLight;
            return new float[] { l[0] + l[6], l[1] + l[7], l[2] + l[8] };
        }

        Vertex fog = scene.fogColor();
        return new float[] { (float) Math.pow(fog.x, 2.2) * 0.6f, (float) Math.pow(fog.y, 2.2) * 0.6f,
                (float) Math.pow(fog.z, 2.2) * 0.6f };
    }

    private int probeNear(Vertex position) {
        return probesReady() ? env.nearest(position) : 0;
    }

    private void updateLight(Vertex eye) {
        boolean turned = skyDirection == null
                || skyDirection.normalize().dot(scene.sun.normalize()) < (float) Math.cos(Math.toRadians(1.0));
        boolean tinted = skyLight == null || scene.sunColor.subtract(skyLight).length()
                > 0.03f * Math.max(skyLight.length(), 0.05f);

        if (turned || tinted) {
            skyDirection = scene.sun;
            skyLight = scene.sunColor;
            volume.markAll();
            java.util.Arrays.fill(mirrorsDirty, true);
        }

        volume.fallback(fallbackLight());
        watch.watch(scene.nodes(), scene.lights(), this::changed);
        volume.follow(eye);
        volume.update(this, eye, (long) (giBudget * 1_000_000L));

        if (frame % 4 == 0) {
            for (int i = 0; i < Math.min(env.probeCount(), mirrorsDirty.length); i++) {
                if (mirrorsDirty[i]) {
                    mirrorsDirty[i] = false;
                    env.refresh(this, i);
                    break;
                }
            }
        }

        resetState();
        backToScreen();
    }

    private void changed(Vertex center, float radius) {
        volume.markAround(center, radius);

        for (int i = 0; i < Math.min(env.probeCount(), mirrorsDirty.length); i++) {
            if (env.position(i).subtract(center).length() < radius + 20.0f) {
                mirrorsDirty[i] = true;
            }
        }
    }

    private float[] fallbackLight() {
        if (scene.atmosphere && scene.skyLight != null) {
            return scene.skyLight;
        }

        float[] up = ambientUp();
        return new float[] { up[0] * 0.5f, up[1] * 0.5f, up[2] * 0.5f, 0, 0, 0, 0, 0, 0, 0, 0, 0 };
    }

    public void frameBudget(float milliseconds) {
        frameBudget = Math.max(milliseconds, 0.0f);
        dynamicScale = renderScale;
    }

    public float frameBudget() {
        return frameBudget;
    }

    public float currentScale() {
        return frameBudget > 0.0f ? Math.min(dynamicScale, renderScale) : renderScale;
    }

    public float gpuMilliseconds() {
        return clock.smooth();
    }

    public void toneMapping(int curve) {
        post.tonemap(curve);
        toneCurve = curve;
    }

    public int toneMapping() {
        return toneCurve;
    }

    public void sharpen(float amount) {
        sharpen = Math.min(Math.max(amount, 0.0f), 1.0f);
    }

    public float sharpen() {
        return sharpen;
    }

    public void globalIllumination(boolean on) {
        globalIllumination = on;

        if (!on) {
            radiance = 0;
        }
    }

    public boolean globalIllumination() {
        return globalIllumination;
    }

    public void renderScale(float scale) {
        renderScale = Math.min(Math.max(scale, 0.5f), 1.0f);
    }

    public float renderScale() {
        return renderScale;
    }

    public void shadowResolution(int texels) {
        int size = Math.min(Math.max(texels, 512), 4096);

        if (size == cascades.map().size()) {
            return;
        }

        int count = cascades.count();
        float reach = cascades.reach();

        if (count > 0) {
            cascades.destroy();
        }
        cascades.map().size(size);

        if (count > 0) {
            cascades.create(count, reach, SHADOW_RANGE);
            shadowSun = null;
        }
    }

    public int shadowResolution() {
        return cascades.map().size();
    }

    public void shadowCascades(int most) {
        cascadeLimit = Math.min(Math.max(most, 1), Cascades.MAX);
    }

    public void pointShadows(int most) {
        pointShadowLimit = Math.min(Math.max(most, 0), ShadowAtlas.POINT_SLOTS);
    }

    public void ambientOcclusion(boolean on) {
        ambientOcclusion = on;
    }

    public void volumetrics(boolean on) {
        volumetrics = on;
    }

    public void motionBlur(boolean on) {
        motionBlur = on;
    }

    public void multisample(int samples) {
        multisample = samples <= 1 ? 0 : Math.min(samples, 8);
    }

    public void viewDistance(float scale) {
        viewScale = Math.min(Math.max(scale, 0.25f), 2.0f);
    }

    public void rainAmount(float share) {
        rain.amount(share);
    }

    public void grassDensity(float share) {
        grass.density = Math.min(Math.max(share, 0.0f), 2.0f);
    }

    public boolean temporalAntialiasing() {
        return smooth;
    }

    private int cascadesWanted(Scene scene) {
        return Math.min(scene.cascades, cascadeLimit);
    }

    public void contactShadows(float meters) {
        ssao.contact(meters);
    }

    public void screenReflections(boolean on) {
        mirrors = on;
    }

    public void textureBudget(int megabytes) {
        if (streamer != null) {
            streamer.budget(megabytes * TextureStreamer.MB);
        }
    }

    public boolean texturesCompressed() {
        return streamer != null && streamer.compressing();
    }

    public void lightBudget(float milliseconds) {
        giBudget = Math.max(milliseconds, 0.0f);
    }

    public int lightProbesUpdated() {
        return volume.updated();
    }

    public int lightProbesWaiting() {
        return volume.pending();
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
            glActiveTexture(GL_TEXTURE0 + PREVIOUS_BONE_UNIT);
            glBindTexture(GL_TEXTURE_BUFFER, batch.node.skinned()
                    ? boneBuffers.previous(batch.node.skeleton, frame) : boneBuffers.empty());
            submit(moving, batch);
        }

        glBindVertexArray(0);
        glEnable(GL_CULL_FACE);
        temporal.endVelocity();
        post.begin();
    }

    public void shadowLevels(int count) {
        float view = scene != null ? scene.view : FAR_PLANE;
        int wanted = Cascades.levels(Math.min(count, cascadeLimit), view);
        float reach = Cascades.reach(view, FAR_PLANE);

        if (wanted == cascades.count() && Math.abs(reach - cascades.reach()) < 1.0f) {
            return;
        }

        cascades.destroy();
        cascades.create(wanted, reach, SHADOW_RANGE);
        shadowSun = null;

        if (scene != null) {
            scene.cascades = Math.min(count, Cascades.MAX - 1);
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
        ground.destroy();
        waters.destroy();
        grass.destroy();
        reflections.destroy();
        exposure.destroy();
        grade.destroy();
        blur.destroy();

        if (culler != null) {
            culler.destroy();
        }
        if (ring != null) {
            ring.destroy();
        }
        Modern.silence();
        Modern.labels(false);

        particles.destroy();
        rain.destroy();
        profiler.destroy();
        sky.destroy();
        ssao.destroy();
        gi.destroy();
        clock.destroy();

        if (feedback != null) {
            feedback.destroy();
            feedback = null;
        }
        post.destroy();

        glDeleteSamplers(rawSampler);
        glDeleteProgram(program);
        glDeleteProgram(depthProgram);
        glDeleteProgram(shadowProgram);
        glDeleteProgram(velocityProgram);
    }

    private void assignUnits() {
        assignLitUnits(program);
        assignLitUnits(grass.litProgram());
        assignLitUnits(ground.litProgram());

        setInt("uGround", COLOR_UNIT);
        setInt("uSplat", NORMAL_UNIT);
        setInt("uLayerColor", SURFACE_UNIT);
        setInt("uLayerNormal", EMISSIVE_UNIT);
        setInt("uLayerSurface", SCENE_UNIT);

        int water = waters.program();
        glUseProgram(water);
        glUniform1i(location(water, "uScene"), COLOR_UNIT);
        glUniform1i(location(water, "uDepth"), NORMAL_UNIT);
        glUniform1i(location(water, "uRipples"), SURFACE_UNIT);
        glUniform1i(location(water, "uPrefilter"), PREFILTER_UNIT);
        glUniform1i(location(water, "uShadowMap"), SHADOW_UNIT);

        for (int depth : new int[] { depthProgram, shadowProgram, velocityProgram, ground.depthProgram(),
                grass.depthProgram() }) {
            glUseProgram(depth);
            glUniform1i(location(depth, "uColorMap"), COLOR_UNIT);
            glUniform1i(location(depth, "uBones"), BONE_UNIT);
            glUniform1i(location(depth, "uBonesBefore"), PREVIOUS_BONE_UNIT);
            glUniform1i(location(depth, "uMorphs"), MORPH_UNIT);
            glUniform1i(location(depth, "uGround"), COLOR_UNIT);
        }

        for (int target : new int[] { grass.litProgram(), grass.depthProgram() }) {
            glUseProgram(target);
            glUniform1i(location(target, "uGround"), GRASS_GROUND_UNIT);
            glUniform1i(location(target, "uSplat"), GRASS_SPLAT_UNIT);
        }
        glUseProgram(0);
    }

    private void assignLitUnits(int target) {
        active = target;
        glUseProgram(target);

        setInt("uShadowMap", SHADOW_UNIT);
        setInt("uShadowDepth", RAW_SHADOW_UNIT);
        glBindSampler(RAW_SHADOW_UNIT, rawSampler);

        setInt("uColorMap", COLOR_UNIT);
        setInt("uNormalMap", NORMAL_UNIT);
        setInt("uSurfaceMap", SURFACE_UNIT);
        setInt("uEmissiveMap", EMISSIVE_UNIT);
        setInt("uBones", BONE_UNIT);
        setInt("uMorphs", MORPH_UNIT);

        setInt("uLights", LIGHTS_UNIT);
        setInt("uClusters", CLUSTERS_UNIT);
        setInt("uLocalShadow", LOCAL_SHADOW_UNIT);
        setInt("uSSAO", SSAO_UNIT);
        setInt("uGI", GI_UNIT);
        setInt("uVolume", VOLUME_UNIT);
        setInt("uPrefilter", PREFILTER_UNIT);
        setInt("uBrdfLut", BRDF_UNIT);
        setInt("uSceneColor", SCENE_UNIT);
        setInt("uDecalMaps", DECAL_UNIT);
        setInt("uDecalNormals", DECAL_NORMAL_UNIT);
    }

    private void done(String where) {
        profiler.end();

        if (frame < GpuGuard.WATCHED_FRAMES || frame % 240 == 1) {
            GlError.check(where);
        }
    }

    private void guard() {
        GpuGuard.Step next = GpuGuard.review();

        if (next == null || next.ordinal() < GpuGuard.Step.SIMPLE.ordinal()) {
            return;
        }

        if (culler != null) {
            culler.destroy();
            culler = null;
        }
        if (feedback != null) {
            feedback.destroy();
            feedback = null;
            int plain = shader.load("default");
            glDeleteProgram(program);
            program = plain;
            locations.remove(plain);
            assignUnits();
        }
        if (ring != null) {
            for (Batches batches : new Batches[] { solid, transparent, shadows, captured, moving }) {
                batches.stream(null);
            }
            ring.destroy();
            ring = null;
        }
        if (next.ordinal() >= GpuGuard.Step.SAFE.ordinal()) {
            GpuGuard.log("Texturkompression und Shaderspeicher sind ab dem naechsten Start aus.");
        }
        resetState();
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

        if (occluding) {
            if (covered.length < nearby.size()) {
                covered = new boolean[nearby.size() * 2];
            }
            Jobs.parallel(nearby.size(), 128, testSome);
        }

        for (int i = 0; i < nearby.size(); i++) {
            Node node = nearby.get(i);

            if (occluding && covered[i]) {
                hidden++;
            } else if (node.material.transparent()) {
                glassy.add(node);
            } else {
                solid.add(node, level(node, eye, pixelsPerUnit, detail), probeOf(node));

                if (smooth && (node.moving(frame) || node.skinned() && boneBuffers.changing(node.skeleton))) {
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

    private void testSome(int from, int to) {
        for (int i = from; i < to; i++) {
            covered[i] = !occlusion.visible(nearby.get(i).box());
        }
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
        return probesReady() ? env.nearest(node.center()) : 0;
    }

    private boolean probesReady() {
        return env.probeCount() > 1 && env.probeCount() == scene.probes().size();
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

    private void drawSunShadows(Vertex eye, Vertex forward) {
        if (Cascades.levels(cascadesWanted(scene), scene.view) != cascades.count()
                || Math.abs(Cascades.reach(scene.view, FAR_PLANE) - cascades.reach()) >= 1.0f) {
            shadowLevels(scene.cascades);
        }

        boolean sunMoved = shadowSun == null || shadowSun.normalize().dot(scene.sun.normalize()) < 0.9999985f;

        for (int level = 0; level < cascades.count(); level++) {
            if (sunMoved || cascades.due(level, frame)) {
                cascades.aim(level, scene.sun, eye, forward);
                drawCascade(level);
            }
        }

        if (sunMoved) {
            shadowSun = new Vertex(scene.sun.x, scene.sun.y, scene.sun.z);
        }
    }

    private void drawCascade(int level) {
        Matrix light = cascades.matrix(level);
        float texel = cascades.span(level) / cascades.map().size();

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

        if (ground.terrain() != null) {
            drawGroundDepth(1, ground.selectOther(eye, lightFrustum, cascades.radius(level) * 2.0f), eye, light);
        }

        endShadowState();
        backToScreen();
    }

    private void drawLocalShadows(List<ShadowAtlas.Slot> slots) {
        if (slots.isEmpty()) {
            return;
        }
        if (atlas.texture() == 0) {
            atlas.create();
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

    private void checkCulling(Matrix view, Matrix projection) {
        cullChecks++;
        culler.cull(solid, view, projection, NEAR_PLANE, false);
        int tested = culler.tested();
        int inView = culler.survivors();
        culler.cull(solid, view, projection, NEAR_PLANE, true);
        int kept = culler.survivors();

        if (tested >= 20 && inView == 0) {
            GpuGuard.fault("Selbsttest GPU-Verdeckung", "Sichtpruefung auf der Grafikkarte behaelt 0 von " + tested + " Teilen");
        } else if (inView >= 50 && kept == 0) {
            GpuGuard.fault("Selbsttest GPU-Verdeckung", "Verdeckung versteckt alle " + inView + " sichtbaren Teile");
        } else if (cullChecks == CULL_CHECKS) {
            GpuGuard.log("Selbsttest GPU-Verdeckung bestanden: " + kept + " von " + inView + " im Bild sichtbar, " + tested
                    + " geprueft");
        }
    }

    private void drawDepth(Matrix view, Matrix projection) {
        glUseProgram(depthProgram);
        glColorMask(false, false, false, false);
        setMatrix(depthProgram, "uView", view);
        setMatrix(depthProgram, "uProj", projection);

        gpuTested = 0;
        gpuShown = -1;
        boolean early = culler != null && gpuCulling && ground.cameraCount() > 0 && solid.instances() > 0;

        if (early) {
            glEnable(GL_CULL_FACE);
            drawGroundDepth(0, ground.cameraCount(), eye, projection.multiply(view));

            solid.upload();
            ssao.copyDepth(post.sceneFbo());
            culler.pyramid(ssao.depthTexture(), width, height);

            if (cullChecks < CULL_CHECKS) {
                checkCulling(view, projection);
            }
            culler.cull(solid, view, projection, NEAR_PLANE, true);
            gpuTested = culler.tested();
            post.begin();

            glUseProgram(depthProgram);
            drawDepthBatches(depthProgram, solid);
        } else {
            drawDepthBatches(depthProgram, solid);

            if (ground.cameraCount() > 0) {
                glEnable(GL_CULL_FACE);
                drawGroundDepth(0, ground.cameraCount(), eye, projection.multiply(view));
            }
        }

        if (grass.blades() > 0) {
            int target = grass.depthProgram();
            glUseProgram(target);
            prepareGrass(target, eye, projection.multiply(view));
            glUniform1f(location(target, "uCutout"), 0.0f);
            glDisable(GL_CULL_FACE);
            drawCalls += grass.draw(target);
            triangles += grass.triangles();
            glEnable(GL_CULL_FACE);
        }
        glColorMask(true, true, true, true);
    }

    private void drawDepthBatches(int target, Batches batches) {
        if (batches.instances() == 0) {
            return;
        }

        glUniform1f(location(target, "uTime"), scene.clock);
        glUniform3f(location(target, "uWind"), scene.wind.x, scene.wind.y, scene.wind.z);

        batches.upload();

        for (Batches.Batch batch : batches.list()) {
            Material material = batch.material;

            if (material.cutout > 0.0f) {
                bind(COLOR_UNIT, GL_TEXTURE_2D, textures.color(material));
                glUniform2f(location(target, "uTiling"), material.tilingU, material.tilingV);
            }
            glUniform1f(location(target, "uCutout"), material.cutout);
            glUniform1f(location(target, "uSway"), material.wind);
            cullFor(material, target == depthProgram);
            bindBones(target, batch.node);
            submit(batches, batch);
        }
        glBindVertexArray(0);
    }

    private void submit(Batches batches, Batches.Batch batch) {
        if (culler != null && culler.ready(batches)) {
            culler.draw(batch, batch.index);
        } else {
            batch.mesh.drawAt(batch.level, batch.count, batches.buffer(), batches.offset(batch));
        }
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
        setFrameUniforms(program, eye, projection, view, useSsao, viewWidth, viewHeight);
    }

    private void setFrameUniforms(int target, Vertex eye, Matrix projection, Matrix view, boolean useSsao,
                                  int viewWidth, int viewHeight) {
        active = target;
        glUseProgram(target);
        bindTextures();

        setMatrix(target, "uProj", projection);
        setMatrix(target, "uView", view);
        setVertex("uViewPos", eye);

        setVertex("uLightDir", scene.sun.negate());
        setVertex("uLightColor", scene.sunColor);
        setFloat("uSunAngularRadius", SUN_ANGULAR_RADIUS);

        setInt("uCascadeCount", cascades.count());

        for (int i = 0; i < cascades.count(); i++) {
            setMatrix(target, CASCADE_MATRIX[i], cascades.matrix(i));
            setVertex(CASCADE_CENTRE[i], cascades.centre(i));
            setFloat(CASCADE_END[i], cascades.end(i));
            setFloat(CASCADE_TEXEL[i], cascades.span(i) / cascades.map().size());
            setFloat(CASCADE_DEPTH[i], cascades.depthRange(i));
        }

        LightInputs light = lightInputs(viewWidth, viewHeight);
        setInt("uShadowBase", light.shadowBase);
        setInt("uDecalBase", grid.decalBase());
        glUniform4f(location(target, "uClusterParams"), light.cluster[0], light.cluster[1],
                light.cluster[2], light.cluster[3]);

        setVertex("uVolumeMin", volume.min());
        setVertex("uVolumeStep", volume.step());
        setVertex("uVolumeCount", volume.count());
        setInt("uLightCount", grid.lightCount());

        setFloat("uPrefilterMaxLod", env.maxLod());
        setFloat("uReflection", scene.reflection);
        setInt("uProbeBox", scene.probeBox ? 1 : 0);
        setVertex("uProbeMin", scene.probeMin);
        setVertex("uProbeMax", scene.probeMax);
        setVertex("uProbePos", scene.probes().get(0));

        setFloat("uFog", scene.fog);
        setVertex("uFogColor", scene.fogColor());
        setVertex("uFogSun", scene.atmosphere ? scene.fogSun : ZERO);
        setInt("uSkyAmbient", scene.atmosphere && scene.skyLight != null ? 1 : 0);

        if (scene.skyLight != null) {
            for (int i = 0; i < 4; i++) {
                glUniform3f(location(target, SKY_LIGHT[i]), scene.skyLight[i * 3], scene.skyLight[i * 3 + 1],
                        scene.skyLight[i * 3 + 2]);
            }
        }

        setFloat("uClouds", scene.atmosphere ? scene.clouds : 0.0f);
        setFloat("uTime", scene.clock);
        setVertex("uWind", scene.wind);
        setFloat("uRain", scene.wetness);
        setFloat("uRainFall", scene.rain);
        setFloat("uFlash", scene.lightning);
        setFloat("uOvercast", scene.overcast);

        if (!scene.waters().isEmpty()) {
            Water first = scene.waters().get(0);
            setFloat("uCaustics", 1.0f);
            setFloat("uWaterLevel", first.height);
            glUniform4f(location(target, "uWaterArea"), first.x1, first.z1, first.x2, first.z2);
        } else {
            setFloat("uCaustics", 0.0f);
        }
        glUniform2f(location(target, "uCloudOffset"), -scene.wind.x * scene.clock, -scene.wind.z * scene.clock);

        setInt("uNoiseFrame", smooth ? (int) (frame % 16) : -1);
        setInt("uUseSSAO", useSsao ? 1 : 0);
        setInt("uUseGI", useGi && useSsao ? 1 : 0);
        glUniform2f(location(target, "uScreenSize"), viewWidth, viewHeight);
    }

    private void bindTextures() {
        bind(SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());
        bind(RAW_SHADOW_UNIT, GL_TEXTURE_2D_ARRAY, cascades.map().texture());

        bind(SSAO_UNIT, GL_TEXTURE_2D, ssao.texture());
        bind(GI_UNIT, GL_TEXTURE_2D, gi.texture());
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
        if (active == program) {
            setInt("uWantedSlot", watching ? feedback.index(batch.material) : -1);
        }

        if (probesReady()) {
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
        setFloat("uSway", material.wind);
        setFloat("uTranslucency", material.translucency);
        setFloat("uWetness", material.wetness);
        setInt("uModel", material.model);
        setVertex("uModelColor", material.modelColor);
        setFloat("uModelAmount", material.modelAmount);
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
        bindMorphs(target, node);
    }

    private void bindMorphs(int target, Node node) {
        int count = node.morphing() ? pickMorphs(node.morphWeights, node.mesh.morphCount()) : 0;
        glUniform1i(location(target, "uMorphCount"), count);

        if (count == 0) {
            return;
        }

        glUniform1i(location(target, "uMorphVertices"), node.mesh.vertexCount());

        for (int i = 0; i < count; i++) {
            glUniform1i(location(target, MORPH_TARGET[i]), morphPick[i]);
            glUniform1f(location(target, MORPH_WEIGHT[i]), node.morphWeights[morphPick[i]]);
        }
        glActiveTexture(GL_TEXTURE0 + MORPH_UNIT);
        glBindTexture(GL_TEXTURE_BUFFER, node.mesh.morphTexture());
    }

    private int pickMorphs(float[] weights, int targets) {
        int count = 0;

        for (int t = 0; t < Math.min(targets, weights.length); t++) {
            float w = Math.abs(weights[t]);

            if (w < 0.001f) {
                continue;
            }
            if (count < MOST_MORPHS) {
                morphPick[count++] = t;
                continue;
            }
            int weakest = 0;

            for (int k = 1; k < MOST_MORPHS; k++) {
                if (Math.abs(weights[morphPick[k]]) < Math.abs(weights[morphPick[weakest]])) {
                    weakest = k;
                }
            }
            if (w > Math.abs(weights[morphPick[weakest]])) {
                morphPick[weakest] = t;
            }
        }
        return count;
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
        glUniform2f(location(active, "uTiling"), material.tilingU, material.tilingV);
        setFloat("uTriplanar", material.triplanar);
        setFloat("uNormalStrength", material.normalStrength);
        setFloat("uCutout", material.cutout);
    }

    private static void bind(int unit, int type, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(type, texture);
    }

    private int location(int target, String name) {
        if (target != lastTarget || lastLocations == null) {
            lastLocations = locations.get(target);

            if (lastLocations == null) {
                lastLocations = new HashMap<>();
                locations.put(target, lastLocations);
            }
            lastTarget = target;
        }

        Integer known = lastLocations.get(name);

        if (known == null) {
            known = glGetUniformLocation(target, name);
            lastLocations.put(name, known);
        }
        return known;
    }

    public int reloadShader(String file) {
        int count = shader.reload(file);

        if (count > 0) {
            forgetLocations();
        }
        return count;
    }

    public int reloadTexture(String resource) {
        return textures.forget(resource);
    }

    public void forgetLocations() {
        locations.clear();
        lastLocations = null;
        lastTarget = -1;
    }

    private void setMatrix(int target, String name, Matrix value) {
        glUniformMatrix4fv(location(target, name), false, value.toArray());
    }

    private void setVertex(String name, Vertex value) {
        setVertex(active, name, value);
    }

    private void setVertex(int target, String name, Vertex value) {
        glUniform3f(location(target, name), value.x, value.y, value.z);
    }

    private void setFloat(String name, float value) {
        setFloat(active, name, value);
    }

    private void setFloat(int target, String name, float value) {
        glUniform1f(location(target, name), value);
    }

    private void setInt(String name, int value) {
        glUniform1i(location(active, name), value);
    }
}
