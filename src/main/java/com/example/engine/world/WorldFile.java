package com.example.engine.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.example.engine.audio.ReverbZone;
import com.example.engine.audio.SoundSpot;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.mesh.Plants;
import com.example.engine.model.Actor;
import com.example.engine.model.Model;
import com.example.engine.scene.Decal;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.ParticleKind;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.Planting;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;

public class WorldFile {
    private final Map<String, Mesh> meshes = new HashMap<>();
    private final Map<String, Material> materials = new HashMap<>();
    private final List<Mesh> created = new ArrayList<>();
    private final List<Actor> actors = new ArrayList<>();
    private List<float[]> planted = new ArrayList<>();
    private Water water;
    private long terrainSeed;
    private boolean unpainted;

    private World world;
    private Node current;
    private Material lastMaterial;
    private Actor actor;
    private Decal decal;
    private Vertex start = new Vertex(0.0f, 0.0f, 3.0f);
    private int line;

    public WorldFile() {
    }

    WorldFile(Map<String, Mesh> meshes, Map<String, Material> materials) {
        this.meshes.putAll(meshes);
        this.materials.putAll(materials);
    }

    public Vertex playerStart() {
        return start;
    }

    List<Mesh> createdMeshes() {
        return created;
    }

    void freezeModels() {
        for (Actor one : actors) {
            if (one.playing() == null) {
                one.freeze();
            }
        }
    }

    boolean region(World world, String name) {
        this.world = world;
        this.line = 0;
        String path = "/worlds/" + name + (name.endsWith(".world") ? "" : ".world");

        try (InputStream in = WorldFile.class.getResourceAsStream(path)) {
            if (in == null) {
                return false;
            }
            readAll(in);
            return true;
        } catch (IOException failure) {
            throw new RuntimeException("Region nicht lesbar: " + path, failure);
        }
    }

    public void load(World world, String name) {
        this.world = world;
        this.line = 0;
        this.current = null;
        this.lastMaterial = null;
        this.actor = null;
        this.decal = null;
        this.water = null;
        this.unpainted = false;
        this.planted = new ArrayList<>();
        this.start = new Vertex(0.0f, 0.0f, 3.0f);

        meshes.clear();
        materials.clear();
        created.clear();
        actors.clear();
        world.clear();
        world.scene.copySettings(new Scene());
        world.physics.gravity = new Physics().gravity;

        String path = "/worlds/" + name + (name.endsWith(".world") ? "" : ".world");

        try (InputStream in = WorldFile.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new RuntimeException("Welt nicht gefunden: " + path);
            }

            readAll(in);
        } catch (IOException failure) {
            throw new RuntimeException("Welt nicht lesbar: " + path, failure);
        }

        paintTerrain();
    }

    private void readAll(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String text;

        while ((text = reader.readLine()) != null) {
            line++;
            read(text);
        }
    }

    private void read(String text) {
        String trimmed = text.trim();

        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return;
        }

        String[] word = trimmed.split("\\s+");

        switch (word[0]) {
            case "sky": sky(word); break;
            case "sun": sun(word, false); break;
            case "moon": sun(word, true); break;
            case "fog": fog(word); break;
            case "volumetric": world.scene.volumetric = number(word, 1); break;
            case "view": world.scene.view = number(word, 1); break;
            case "dof": dof(word); break;
            case "decal": decal(word); break;
            case "decalnormal": decalNormal(word); break;
            case "probe": probe(word); break;
            case "player": start = vertex(word, 1); break;
            case "cascades": world.scene.cascades = (int) number(word, 1); break;
            case "shadows": world.scene.pointShadows = (int) number(word, 1); break;
            case "reflection": world.scene.reflection = number(word, 1); break;
            case "clearcoat": clearcoat(word); break;
            case "specular": material().specular(number(word, 1)); break;
            case "glass": glass(word); break;
            case "texture": texture(word); break;
            case "tiling": tiling(word); break;
            case "triplanar": material().triplanar(number(word, 1)); break;
            case "cutout": material().cutout(number(word, 1)); break;
            case "probebox": probeBox(word); break;
            case "exposure": world.scene.exposure = number(word, 1); break;
            case "bloom": world.scene.bloomStrength = number(word, 1); break;
            case "gravity": world.physics.gravity = number(word, 1); break;
            case "material": material(word); break;
            case "mesh": mesh(word); break;
            case "object": object(word); break;
            case "scatter": scatter(word); break;
            case "model": model(word); break;
            case "play": play(word); break;
            case "rotate": rotate(word); break;
            case "scale": scale(word); break;
            case "collider": collider(word); break;
            case "zone": zone(word); break;
            case "light": light(word); break;
            case "spot": spot(word); break;
            case "particles": particles(word); break;
            case "fire": fire(word); break;
            case "smoke": smoke(word); break;
            case "sparks": sparks(word); break;
            case "item": item(word); break;
            case "spawn": world.addSpawn(vertex(word, 1)); break;
            case "terrain": terrain(word); break;
            case "terrainlayer": terrainLayer(word); break;
            case "grass": grass(word); break;
            case "grasscolor": need(word, 4); ground().grassColor = vertex(word, 1); break;
            case "water": water(word); break;
            case "watercolor": need(word, 4); lastWater().color = vertex(word, 1); break;
            case "time": world.scene.time(number(word, 1)); break;
            case "daylength": world.scene.dayLength = number(word, 1) * 60.0f; break;
            case "clouds": world.scene.clouds = number(word, 1); break;
            case "wind": need(word, 4); world.scene.wind = vertex(word, 1); break;
            case "sway": material().wind(number(word, 1)); break;
            case "translucency": material().translucency(number(word, 1)); break;
            case "wet": material().wet(number(word, 1)); break;
            case "rain": world.scene.wetness = number(word, 1); break;
            case "autoexposure": autoExposure(word); break;
            case "grade": grade(word); break;
            case "lut": need(word, 2); world.scene.lut = word[1].startsWith("/") ? word[1] : "/textures/" + word[1]; break;
            case "motionblur": world.scene.motionBlur = number(word, 1); break;
            case "plant": plant(word); break;
            case "with": with(word); break;
            case "solid": solid(word); break;
            case "stream": stream(word); break;
            case "sound": sound(word); break;
            case "ambience": need(word, 3); world.add(new SoundSpot(word[1], null, number(word, 2), 0.0f)); break;
            case "reverb": reverb(word); break;
            case "acoustics": need(word, 4); world.acoustics = new ReverbZone(null, null, number(word, 1), number(word, 2), number(word, 3)); break;
            default: throw fail("unbekanntes Schluesselwort '" + word[0] + "'");
        }
    }

    private void probe(String[] word) {
        need(word, 4);
        world.scene.addProbe(number(word, 1), number(word, 2), number(word, 3));
    }

    private void fog(String[] word) {
        need(word, 2);
        world.scene.fog = number(word, 1);
        world.scene.fogColor = word.length > 4 ? vertex(word, 2) : null;
    }

    private void clearcoat(String[] word) {
        need(word, 3);
        material().clearcoat(number(word, 1), number(word, 2));
    }

    private void texture(String[] word) {
        need(word, 2);
        material().textures(word[1]);
    }

    private void tiling(String[] word) {
        need(word, 2);
        material().tiling(number(word, 1), word.length > 2 ? number(word, 2) : number(word, 1));
    }

    private void glass(String[] word) {
        need(word, 3);

        Material material = material();
        Vertex absorption = word.length > 5 ? vertex(word, 3) : new Vertex(0.2f, 0.1f, 0.05f);

        material.glass(number(word, 1), number(word, 2), absorption);
    }

    private Material material() {
        if (lastMaterial == null) {
            throw fail("kein material davor");
        }
        return lastMaterial;
    }

    private void probeBox(String[] word) {
        need(word, 7);
        world.scene.probeBox(vertex(word, 1), vertex(word, 4));
    }

    private void sky(String[] word) {
        need(word, 10);
        world.scene.skyHorizon = vertex(word, 1);
        world.scene.skyZenith = vertex(word, 4);
        world.scene.skyGround = vertex(word, 7);
    }

    private void sun(String[] word, boolean moon) {
        need(word, 5);
        Vertex dir = vertex(word, 1);

        if (moon) {
            world.scene.moon(dir.x, dir.y, dir.z, number(word, 4));
        } else {
            world.scene.sun(dir.x, dir.y, dir.z, number(word, 4));
        }
    }

    private void material(String[] word) {
        need(word, 7);

        Material material = new Material(vertex(word, 2), number(word, 5), number(word, 6));

        if (word.length > 9) {
            material.emissive = vertex(word, 7);
        }

        materials.put(word[1], material);
        lastMaterial = material;
    }

    private void mesh(String[] word) {
        need(word, 3);

        Mesh built;

        switch (word[2]) {
            case "plane": built = Mesh.plane(count(word, 4), number(word, 3)); break;
            case "cube": built = Mesh.cube(); break;
            case "rounded": built = Mesh.roundedCube(number(word, 3), number(word, 4), count(word, 5)); break;
            case "sphere": built = Mesh.sphere(count(word, 3), count(word, 4)); break;
            case "obj": need(word, 4); built = Mesh.loadObj(word[3]); break;
            case "trunk": built = Plants.trunk(word.length > 3 ? (long) number(word, 3) : 1L); break;
            case "crown": built = Plants.crown(word.length > 3 ? (long) number(word, 3) : 1L); break;
            case "rock": built = Plants.rock(word.length > 3 ? (long) number(word, 3) : 1L); break;
            default: throw fail("unbekannte Form '" + word[2] + "'");
        }

        meshes.put(word[1], built);
        created.add(built);
    }

    private void object(String[] word) {
        need(word, 6);

        Mesh mesh = meshes.get(word[1]);
        Material material = materials.get(word[2]);

        if (mesh == null) throw fail("Form '" + word[1] + "' gibt es nicht");
        if (material == null) throw fail("Material '" + word[2] + "' gibt es nicht");

        current = world.scene.add(mesh, material);
        actor = null;
        current.position(number(word, 3), number(word, 4), number(word, 5));

        if (word.length > 6) {
            current.name(word[6]);
        }
    }

    private void dof(String[] word) {
        need(word, 2);
        world.scene.dof = number(word, 1);
        world.scene.focus = word.length > 2 ? number(word, 2) : 0.0f;
    }

    private void decal(String[] word) {
        need(word, 8);
        decal = world.scene.addDecal(word[1]);
        decal.position(number(word, 2), number(word, 3), number(word, 4));
        decal.size(number(word, 5), number(word, 6), number(word, 7));

        if (word.length > 10) {
            decal.rotation(number(word, 8), number(word, 9), number(word, 10));
        }
        if (word.length > 11) {
            decal.opacity(number(word, 11));
        }
        if (word.length > 12) {
            decal.roughness(number(word, 12));
        }
    }

    private void decalNormal(String[] word) {
        need(word, 2);

        if (decal == null) {
            throw fail("kein decal davor");
        }
        decal.normal(word[1]);
    }

    private void scatter(String[] word) {
        need(word, 8);

        Mesh mesh = meshes.get(word[1]);
        Material material = materials.get(word[2]);

        if (mesh == null) throw fail("Form '" + word[1] + "' gibt es nicht");
        if (material == null) throw fail("Material '" + word[2] + "' gibt es nicht");

        int count = count(word, 3);
        float x1 = number(word, 4), z1 = number(word, 5), x2 = number(word, 6), z2 = number(word, 7);
        float y = word.length > 8 ? number(word, 8) : 0.0f;
        float small = word.length > 10 ? number(word, 9) : 1.0f;
        float big = word.length > 10 ? number(word, 10) : small;
        Random random = new Random(line * 7919L + count);

        for (int i = 0; i < count; i++) {
            float x = x1 + (x2 - x1) * random.nextFloat();
            float z = z1 + (z2 - z1) * random.nextFloat();
            float size = small + (big - small) * random.nextFloat();

            world.scene.add(mesh, material).position(x, y, z)
                    .rotation(0.0f, random.nextFloat() * 360.0f, 0.0f).scale(size);
        }

        current = null;
        actor = null;
    }

    private void terrain(String[] word) {
        need(word, 4);

        Heightmap map;

        try {
            if (word[1].matches("[0-9]+")) {
                need(word, 5);
                terrainSeed = (long) number(word, 4);
                map = Heightmap.generate(count(word, 1), number(word, 2), number(word, 3), terrainSeed);
            } else {
                String image = word[1].startsWith("/") ? word[1] : "/worlds/" + word[1];
                terrainSeed = line;
                map = Heightmap.load(image, number(word, 2), number(word, 3));
            }
            world.scene.terrain = new Terrain(map);
        } catch (IllegalArgumentException failure) {
            throw fail(failure.getMessage());
        }

        world.scene.terrain.light();
        unpainted = true;
    }

    private Terrain ground() {
        if (world.scene.terrain == null) {
            throw fail("kein terrain davor");
        }
        return world.scene.terrain;
    }

    private Terrain paintTerrain() {
        Terrain terrain = world.scene.terrain;

        if (terrain != null && unpainted) {
            terrain.paint(terrainSeed);
            unpainted = false;
        }
        return terrain;
    }

    private void terrainLayer(String[] word) {
        need(word, 3);

        Material material = materials.get(word[1]);

        if (material == null) throw fail("Material '" + word[1] + "' gibt es nicht");

        Terrain.Layer layer;

        try {
            layer = ground().layer(material).size(number(word, 2));
        } catch (IllegalStateException failure) {
            throw fail(failure.getMessage());
        }

        if (word.length > 4) layer.heights(number(word, 3), number(word, 4));
        if (word.length > 6) layer.slopes(number(word, 5), number(word, 6));
        unpainted = true;
    }

    private void grass(String[] word) {
        need(word, 3);

        Terrain terrain = ground();
        terrain.grass((int) number(word, 1), number(word, 2));

        if (word.length > 3) terrain.grassHeight = number(word, 3);
        if (word.length > 4) terrain.grassReach = number(word, 4);
    }

    private void water(String[] word) {
        need(word, 6);
        water = world.scene.addWater(number(word, 1), number(word, 2), number(word, 3), number(word, 4), number(word, 5));

        if (word.length > 6) water.clarity(number(word, 6));
        if (word.length > 7) water.waves(number(word, 7));
    }

    private Water lastWater() {
        if (water == null) {
            throw fail("kein water davor");
        }
        return water;
    }

    private void plant(String[] word) {
        need(word, 8);
        ground();
        paintTerrain();

        Mesh mesh = meshes.get(word[1]);
        Material material = materials.get(word[2]);

        if (mesh == null) throw fail("Form '" + word[1] + "' gibt es nicht");
        if (material == null) throw fail("Material '" + word[2] + "' gibt es nicht");

        int count = count(word, 3);
        float x1 = number(word, 4), z1 = number(word, 5), x2 = number(word, 6), z2 = number(word, 7);
        Planting planting = new Planting(world.scene.terrain, world.scene.waters()).area(x1, z1, x2, z2);

        if (word.length > 8) planting.on((int) number(word, 8));
        if (word.length > 10) planting.size(number(word, 9), number(word, 10));
        if (word.length > 11) planting.spacing(number(word, 11));
        if (word.length > 12) planting.steepest(number(word, 12));

        long seed = line * 7919L + count + Float.floatToIntBits(x1) * 31L + Float.floatToIntBits(z1);
        planted = planting.spots(count, seed);

        for (float[] spot : planted) {
            Planting.place(world.scene, spot, mesh, material);
        }

        current = null;
        actor = null;
    }

    private void with(String[] word) {
        need(word, 3);

        Mesh mesh = meshes.get(word[1]);
        Material material = materials.get(word[2]);

        if (mesh == null) throw fail("Form '" + word[1] + "' gibt es nicht");
        if (material == null) throw fail("Material '" + word[2] + "' gibt es nicht");

        for (float[] spot : planted) {
            Planting.place(world.scene, spot, mesh, material);
        }
    }

    private void solid(String[] word) {
        need(word, 3);

        float radius = number(word, 1);
        float height = number(word, 2);

        for (float[] spot : planted) {
            float s = spot[Planting.SIZE];
            Vertex centre = new Vertex(spot[Planting.X], spot[Planting.Y] + height * s * 0.5f, spot[Planting.Z]);
            world.add(Collider.box(centre, new Vertex(radius * s, height * s * 0.5f, radius * s)));
        }
    }

    private void sound(String[] word) {
        need(word, 6);
        float range = word.length > 6 ? number(word, 6) : 25.0f;
        world.add(new SoundSpot(word[1], vertex(word, 2), number(word, 5), range));
    }

    private void reverb(String[] word) {
        need(word, 8);
        float damping = word.length > 8 ? number(word, 8) : 0.5f;
        float wet = word.length > 9 ? number(word, 9) : 0.3f;
        world.add(new ReverbZone(vertex(word, 1), vertex(word, 4), number(word, 7), damping, wet));
    }

    private void autoExposure(String[] word) {
        world.scene.autoExposure = word.length < 2 || !List.of("off", "aus", "0").contains(word[1]);

        if (word.length > 1 && !List.of("on", "an", "off", "aus").contains(word[1])) {
            number(word, 1);
        }

        if (word.length > 2) world.scene.adaptBrighter = number(word, 2);
        if (word.length > 3) world.scene.adaptDarker = number(word, 3);
    }

    private void grade(String[] word) {
        need(word, 3);
        world.scene.saturation = number(word, 1);
        world.scene.contrast = number(word, 2);

        if (word.length > 3) world.scene.warmth = number(word, 3);
        if (word.length > 4) world.scene.tint = number(word, 4);
    }

    private void stream(String[] word) {
        need(word, 3);
        paintTerrain();

        float size = number(word, 2);
        float radius = word.length > 3 ? number(word, 3) : size * 1.5f;

        if (size <= 0.0f) throw fail("Regionsgroesse muss groesser als 0 sein");

        world.streaming(new Streaming(word[1], size, radius, meshes, materials));
    }

    private void item(String[] word) {
        need(word, 2);

        Node node = object();
        Item item = new Item(word[1], node.position.x, node.position.y, node.position.z);

        if (word.length > 2) item.radius = number(word, 2);
        if (word.length > 3) item.range = number(word, 3);

        item.show(node);
        world.add(item);
    }

    private void rotate(String[] word) {
        need(word, 4);

        if (actor != null) {
            actor.rotation(number(word, 1), number(word, 2), number(word, 3));
            return;
        }
        object().rotation(number(word, 1), number(word, 2), number(word, 3));
    }

    private void model(String[] word) {
        need(word, 5);

        try {
            actor = Model.load(word[1]).spawn(world.scene);
            actors.add(actor);
        } catch (IllegalArgumentException failure) {
            throw fail(failure.getMessage());
        }

        actor.position(number(word, 2), number(word, 3), number(word, 4));
        current = null;

        if (word.length > 5) {
            actor.name(word[5]);
        }
    }

    private void play(String[] word) {
        need(word, 2);

        if (actor == null) {
            throw fail("kein model davor");
        }
        actor.play(word[1], word.length < 3 || !word[2].equals("einmal"), 0.0f);
    }

    private void scale(String[] word) {
        if (actor != null) {
            if (word.length == 2) {
                actor.scale(number(word, 1));
            } else {
                need(word, 4);
                actor.scale(number(word, 1), number(word, 2), number(word, 3));
            }
            return;
        }

        if (word.length == 2) {
            object().scale(number(word, 1));
            return;
        }

        need(word, 4);
        object().scale(number(word, 1), number(word, 2), number(word, 3));
    }

    private void collider(String[] word) {
        need(word, 2);

        Vertex centre;

        if (actor != null) {
            Vertex bottom = actor.model.bottom();
            Vertex half = actor.size().mul(0.5f);
            centre = new Vertex(actor.position.x + bottom.x * actor.size.x,
                    actor.position.y + bottom.y * actor.size.y + half.y, actor.position.z + bottom.z * actor.size.z);

            if (word[1].equals("auto")) {
                world.add(Collider.box(centre, half));
                return;
            }
        } else {
            Node node = object();
            centre = new Vertex(node.position.x, node.position.y, node.position.z);
        }

        need(word, 3);

        if (word[1].equals("box")) {
            need(word, 5);
            Vertex half = vertex(word, 2);

            if (word.length > 7) {
                centre = centre.add(vertex(word, 5));
            }
            world.add(Collider.box(centre, half));
            return;
        }

        if (word[1].equals("sphere")) {
            float radius = number(word, 2);

            if (word.length > 5) {
                centre = centre.add(vertex(word, 3));
            }
            world.add(Collider.sphere(centre, radius));
            return;
        }

        throw fail("unbekannte Koerperform '" + word[1] + "'");
    }

    private void zone(String[] word) {
        need(word, 8);
        world.add(Collider.zone(vertex(word, 2), vertex(word, 5))).name = word[1];
    }

    private void light(String[] word) {
        need(word, 8);
        Light light = world.scene.addLight(number(word, 1), number(word, 2), number(word, 3),
                number(word, 4), number(word, 5), number(word, 6), number(word, 7));

        if (word.length > 8 && word[8].equals("schattenlos")) {
            light.shadows(false);
        }
    }

    private void spot(String[] word) {
        need(word, 12);
        Light light = world.scene.addSpot(number(word, 1), number(word, 2), number(word, 3),
                number(word, 4), number(word, 5), number(word, 6),
                number(word, 7), number(word, 8), number(word, 9), number(word, 10), number(word, 11));

        if (word.length > 12 && word[12].equals("schattenlos")) {
            light.shadows(false);
        }
    }

    private void particles(String[] word) {
        need(word, 12);

        Emitter emitter = new Emitter();

        emitter.position = vertex(word, 1);
        emitter.direction = vertex(word, 4);
        emitter.spread = number(word, 7);
        emitter.color = vertex(word, 8);
        emitter.size = number(word, 11);

        int end = word.length;
        ParticleKind kind = ParticleKind.named(word[end - 1]);

        if (kind != null) {
            emitter.kind = kind;
            end--;
        }
        if (end > 12) emitter.life = number(word, 12);
        if (end > 13) emitter.rate = number(word, 13);

        world.add(emitter);
    }

    private void fire(String[] word) {
        need(word, 4);
        Vertex at = vertex(word, 1);
        float size = word.length > 4 ? number(word, 4) : 1.0f;
        float strength = word.length > 5 ? number(word, 5) : 1.0f;

        world.add(Emitter.fire(at, size));
        world.add(Emitter.smoke(at.add(new Vertex(0.0f, size * 0.9f, 0.0f)), size));

        if (strength > 0.0f) {
            Emitter glow = new Emitter();
            glow.rate = 0.0f;
            glow.position = at;
            glow.brightness = strength * 3.0f;
            glow.light = world.scene.addLight(at.x, at.y + size * 0.5f, at.z, 1.0f, 0.5f, 0.18f, 7.0f * size);
            glow.light.intensity = glow.brightness;
            world.add(glow);
        }
    }

    private void smoke(String[] word) {
        need(word, 4);
        Emitter smoke = Emitter.smoke(vertex(word, 1), word.length > 4 ? number(word, 4) : 1.0f);

        if (word.length > 5) smoke.rate = number(word, 5);
        if (word.length > 8) smoke.color = vertex(word, 6);

        world.add(smoke);
    }

    private void sparks(String[] word) {
        need(word, 4);
        Vertex direction = word.length > 6 ? vertex(word, 4) : new Vertex(0.0f, 3.0f, 0.0f);
        world.add(Emitter.sparks(vertex(word, 1), direction, word.length > 7 ? number(word, 7) : 20.0f));
    }

    private Node object() {
        if (current == null) {
            throw fail("kein object davor");
        }
        return current;
    }

    private Vertex vertex(String[] word, int at) {
        return new Vertex(number(word, at), number(word, at + 1), number(word, at + 2));
    }

    private float number(String[] word, int at) {
        if (at >= word.length) {
            throw fail("zu wenige Werte");
        }

        try {
            return Float.parseFloat(word[at]);
        } catch (NumberFormatException failure) {
            throw fail("'" + word[at] + "' ist keine Zahl");
        }
    }

    private int count(String[] word, int at) {
        int count = (int) number(word, at);

        if (count < 1) {
            throw fail("'" + word[at] + "' muss mindestens 1 sein");
        }
        return count;
    }

    private void need(String[] word, int count) {
        if (word.length < count) {
            throw fail("braucht " + (count - 1) + " Werte, hat " + (word.length - 1));
        }
    }

    private RuntimeException fail(String message) {
        return new RuntimeException("Weltdatei Zeile " + line + ": " + message);
    }
}
