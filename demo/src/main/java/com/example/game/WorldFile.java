package com.example.game;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.example.math.Vertex;
import com.example.mesh.Mesh;
import com.example.scene.Material;
import com.example.scene.Node;

public class WorldFile {
    public static final String FOLDER = "/worlds/";

    private final Map<String, Mesh> meshes = new HashMap<>();
    private final Map<String, Material> materials = new HashMap<>();

    private World world;
    private Node current;
    private Material lastMaterial;
    private Vertex start = new Vertex(0.0f, 0.0f, 3.0f);
    private int line;
    private int probes;

    public Vertex playerStart() {
        return start;
    }

    public void load(World world, String name) {
        this.world = world;
        this.line = 0;
        this.current = null;
        this.probes = 0;
        this.lastMaterial = null;

        meshes.clear();
        materials.clear();
        world.clear();

        String path = FOLDER + name + (name.endsWith(".world") ? "" : ".world");

        try (InputStream in = WorldFile.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new RuntimeException("Welt nicht gefunden: " + path);
            }

            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String text;

            while ((text = reader.readLine()) != null) {
                line++;
                read(text);
            }
        } catch (IOException failure) {
            throw new RuntimeException("Welt nicht lesbar: " + path, failure);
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
            case "sun": sun(word); break;
            case "probe": probe(word); break;
            case "player": start = vertex(word, 1); break;
            case "cascades": world.scene.cascades = (int) number(word, 1); break;
            case "shadows": world.scene.pointShadows = (int) number(word, 1); break;
            case "reflection": world.scene.reflection = number(word, 1); break;
            case "ssr": world.scene.ssr = number(word, 1); break;
            case "atmosphere": atmosphere(word); break;
            case "clearcoat": clearcoat(word); break;
            case "smooth": material().smooth(); break;
            case "pattern": material().pattern(com.example.render.Texture.Pattern.of(word[1])); break;
            case "parallax": material().parallax = number(word, 1); break;
            case "specular": material().specular(number(word, 1)); break;
            case "detail": material().detail(number(word, 1), number(word, 2)); break;
            case "glass": glass(word); break;
            case "probebox": probeBox(word); break;
            case "exposure": world.scene.exposure = number(word, 1); break;
            case "bloom": world.scene.bloomStrength = number(word, 1); break;
            case "gravity": world.physics.gravity = number(word, 1); break;
            case "material": material(word); break;
            case "mesh": mesh(word); break;
            case "object": object(word); break;
            case "rotate": rotate(word); break;
            case "scale": scale(word); break;
            case "collider": collider(word); break;
            case "zone": zone(word); break;
            case "light": light(word); break;
            case "particles": particles(word); break;
            case "item": item(word); break;
            case "spawn": world.addSpawn(vertex(word, 1)); break;
            default: throw fail("unbekanntes Schluesselwort '" + word[0] + "'");
        }
    }

    private void probe(String[] word) {
        need(word, 4);

        Vertex at = vertex(word, 1);

        if (probes == 0) {
            world.scene.probes().set(0, at);
        } else {
            world.scene.addProbe(at.x, at.y, at.z);
        }

        probes++;
    }

    private void atmosphere(String[] word) {
        need(word, 2);
        world.scene.atmosphere = number(word, 1);

        if (word.length > 2) {
            world.scene.turbidity = number(word, 2);
        }
    }

    private void clearcoat(String[] word) {
        need(word, 3);
        material().clearcoat(number(word, 1), number(word, 2));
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

    private void sun(String[] word) {
        need(word, 5);
        world.scene.sun = vertex(word, 1);

        float strength = number(word, 4);
        world.scene.sunColor = new Vertex(strength, strength * 0.95f, strength * 0.87f);
    }

    private void material(String[] word) {
        need(word, 8);

        Material material = new Material(vertex(word, 3), number(word, 6), number(word, 7));
        material.seed = (int) number(word, 2);

        if (word.length > 8) {
            material.uvScale = number(word, 8);
        }
        if (word.length > 11) {
            material.emissive = vertex(word, 9);
        }

        materials.put(word[1], material);
        lastMaterial = material;
    }

    private void mesh(String[] word) {
        need(word, 3);

        Mesh built;

        switch (word[2]) {
            case "plane": built = Mesh.plane((int) number(word, 4), number(word, 3)); break;
            case "cube": built = Mesh.cube(); break;
            case "rounded": built = Mesh.roundedCube(number(word, 3), number(word, 4), (int) number(word, 5)); break;
            case "sphere": built = Mesh.sphere((int) number(word, 3), (int) number(word, 4)); break;
            case "obj": built = Mesh.loadObj(word[3]); break;
            default: throw fail("unbekannte Form '" + word[2] + "'");
        }

        meshes.put(word[1], built);
    }

    private void object(String[] word) {
        need(word, 6);

        Mesh mesh = meshes.get(word[1]);
        Material material = materials.get(word[2]);

        if (mesh == null) throw fail("Form '" + word[1] + "' gibt es nicht");
        if (material == null) throw fail("Material '" + word[2] + "' gibt es nicht");

        current = world.scene.add(mesh, material);
        current.position(number(word, 3), number(word, 4), number(word, 5));

        if (word.length > 6) {
            current.name(word[6]);
        }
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
        object().rotation(number(word, 1), number(word, 2), number(word, 3));
    }

    private void scale(String[] word) {
        if (word.length == 2) {
            object().scale(number(word, 1));
            return;
        }

        need(word, 4);
        object().scale(number(word, 1), number(word, 2), number(word, 3));
    }

    private void collider(String[] word) {
        need(word, 3);

        Node node = object();
        Vertex centre = new Vertex(node.position.x, node.position.y, node.position.z);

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
        world.scene.addLight(number(word, 1), number(word, 2), number(word, 3),
                number(word, 4), number(word, 5), number(word, 6), number(word, 7));
    }

    private void particles(String[] word) {
        need(word, 12);

        Emitter emitter = new Emitter();

        emitter.position = vertex(word, 1);
        emitter.direction = vertex(word, 4);
        emitter.spread = number(word, 7);
        emitter.color = vertex(word, 8);
        emitter.size = number(word, 11);

        if (word.length > 12) emitter.life = number(word, 12);
        if (word.length > 13) emitter.rate = number(word, 13);

        world.add(emitter);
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

    private void need(String[] word, int count) {
        if (word.length < count) {
            throw fail("braucht " + (count - 1) + " Werte, hat " + (word.length - 1));
        }
    }

    private RuntimeException fail(String message) {
        return new RuntimeException("Weltdatei Zeile " + line + ": " + message);
    }
}
