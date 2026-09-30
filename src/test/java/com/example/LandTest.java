package com.example;

import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.mesh.Plants;
import com.example.engine.mesh.Trees;
import com.example.engine.render.GrassRenderer;
import com.example.engine.scene.Material;
import com.example.engine.scene.Scene;
import com.example.engine.sky.Atmosphere;
import com.example.engine.sky.Daylight;
import com.example.engine.sky.Weather;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.Planting;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;
import com.example.engine.world.Body;
import com.example.engine.world.Hit;
import com.example.engine.world.Physics;
import com.example.engine.world.Streaming;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;
import com.example.engine.world.WorldLoader;

import static com.example.Check.*;

public class LandTest {
    public static void run() {
        hoehenkarte();
        gelaende();
        malen();
        himmel();
        wasser();
        gras();
        pflanzen();
        baeume();
        wetter();
        weltdatei();
        testgebiet();
        regionen();
        laden();
    }

    static Heightmap ramp() {
        Heightmap map = new Heightmap(129, 1.0f);

        for (int j = 0; j < map.size; j++) {
            for (int i = 0; i < map.size; i++) {
                map.heights[j * map.size + i] = i * 0.5f;
            }
        }
        return map;
    }

    static void hoehenkarte() {
        check("Hoehen: gespiegelt ueber den Rand", Heightmap.mirror(-1, 5) == 0 && Heightmap.mirror(5, 5) == 4
              && Heightmap.mirror(10, 5) == 0 && Heightmap.mirror(2, 5) == 2, "");

        Heightmap map = ramp();
        float x = map.originX + 10.25f;
        check("Hoehen: zwischen Punkten weich gemischt", near(map.height(x, 0.0f), 10.25f * 0.5f, 0.001f),
              map.height(x, 0.0f) + "");

        Vertex n = map.normal(0.0f, 0.0f);
        Vertex expected = new Vertex(-0.5f, 1.0f, 0.0f).normalize();
        check("Hoehen: Normale einer Rampe", near(n.x, expected.x, 0.01f) && near(n.y, expected.y, 0.01f),
              n.toString());

        Heightmap flat = new Heightmap(65, 1.0f);
        float distance = flat.raycast(new Vertex(0, 10, 0), new Vertex(0, -1, 0), 50);
        check("Hoehen: Strahl trifft den Boden", near(distance, 10.0f, 0.02f), distance + "");
        check("Hoehen: Strahl nach oben trifft nichts", flat.raycast(new Vertex(0, 10, 0), new Vertex(0, 1, 0), 50) < 0, "");

        Heightmap a = Heightmap.generate(129, 1.0f, 40.0f, 9);
        Heightmap b = Heightmap.generate(129, 1.0f, 40.0f, 9);
        boolean same = true;

        for (int k = 0; k < a.heights.length; k++) {
            same &= a.heights[k] == b.heights[k];
        }
        check("Hoehen: gleicher Samen, gleiche Landschaft", same, "");
        check("Hoehen: Bereich 0 bis Hoehe", near(a.low(), 0.0f, 0.01f) && near(a.high(), 40.0f, 0.01f),
              a.low() + ".." + a.high());

        float before = a.heights[64 * 129 + 64];
        a.erode(2000, 1);
        boolean finite = true;

        for (float h : a.heights) {
            finite &= Float.isFinite(h);
        }
        check("Hoehen: Erosion bleibt endlich", finite, before + " -> " + a.heights[64 * 129 + 64]);
    }

    static void gelaende() {
        boolean refused = false;

        try {
            new Terrain(new Heightmap(100, 1.0f));
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        check("Gelaende: falsche Groesse abgelehnt", refused, "");

        Terrain terrain = new Terrain(new Heightmap(257, 1.0f));
        check("Gelaende: Stufen aus der Groesse", terrain.levels() == 4, terrain.levels() + "");
        check("Gelaende: Reichweite verdoppelt sich je Stufe", near(terrain.range(1), terrain.range(0) * 2.0f, 0.01f)
              && terrain.range(terrain.levels() - 1) == Float.MAX_VALUE, "");

        terrain.endless = false;
        float[] nodes = new float[4 * 4096];
        int count = terrain.select(new Vertex(0, 2, 0), null, nodes);
        float area = 0.0f;
        int nearest = 99;
        int farthest = 0;

        for (int k = 0; k < count; k++) {
            area += nodes[k * 4 + 2] * nodes[k * 4 + 2];
            int level = (int) nodes[k * 4 + 3];
            float cx = nodes[k * 4] + nodes[k * 4 + 2] * 0.5f;
            float cz = nodes[k * 4 + 1] + nodes[k * 4 + 2] * 0.5f;

            if (Math.abs(cx) < 20 && Math.abs(cz) < 20) {
                nearest = Math.min(nearest, level);
            }
            farthest = Math.max(farthest, level);
        }
        check("Gelaende: Auswahl deckt die ganze Flaeche", near(area, 256.0f * 256.0f, 1.0f), count + " Stuecke");
        check("Gelaende: fein nah, grob fern", nearest == 0 && farthest > 0, nearest + " / " + farthest);

        terrain.endless = true;
        int endless = terrain.select(new Vertex(0, 2, 0), null, nodes, 600.0f);
        check("Gelaende: endlos bis zur Sichtweite", endless > count, count + " -> " + endless);

        float[] box = new float[6];
        terrain.box(0, -1, 0, box);
        check("Gelaende: Kasten hinter dem Rand", near(box[3], terrain.map.originX, 0.001f), box[0] + ".." + box[3]);

        Terrain slope = new Terrain(ramp());
        Physics physics = new Physics();
        physics.terrain = slope;
        Body body = new Body();
        body.position = new Vertex(0, 30, 0);

        for (int i = 0; i < 400; i++) {
            physics.step(body, List.of(), 1.0f / 60.0f);
        }
        float ground = slope.height(body.position.x, body.position.z);
        check("Gelaende: Koerper landet auf dem Boden", body.position.y >= ground - 0.05f
              && body.position.y < ground + 0.5f, body.position.y + " / " + ground);

        Scene scene = new Scene();
        scene.terrain = new Terrain(new Heightmap(65, 1.0f));
        Hit hit = new World(scene).raycast(new Vertex(3, 5, 3), new Vertex(0, -1, 0), 20);
        check("Gelaende: Weltstrahl trifft das Gelaende", hit.hit && near(hit.distance, 5.0f, 0.02f), hit.distance + "");
    }

    static void malen() {
        Terrain terrain = new Terrain(ramp());
        terrain.layer(new Material(new Vertex(1, 1, 1), 0, 1));
        terrain.layer(new Material(new Vertex(1, 1, 1), 0, 1)).heights(40, 1000);
        terrain.paint(1);

        float low = terrain.weight(1, terrain.map.originX + 5, 0);
        float high = terrain.weight(1, terrain.map.originX + 120, 0);
        float sum = terrain.weight(0, 0, 0) + terrain.weight(1, 0, 0);
        check("Malen: Bodenart nach Hoehe", low < 0.1f && high > 0.9f, low + " / " + high);
        check("Malen: Anteile ergeben zusammen eins", near(sum, 1.0f, 0.02f), sum + "");
        check("Malen: gespiegelt ausserhalb", near(terrain.weight(1, terrain.map.originX - 5, 0), low, 0.05f), "");

        Heightmap pit = new Heightmap(65, 1.0f);

        for (int j = 0; j < 65; j++) {
            for (int i = 0; i < 65; i++) {
                float dx = i - 32, dz = j - 32;
                pit.heights[j * 65 + i] = (float) Math.sqrt(dx * dx + dz * dz) * 0.8f;
            }
        }
        Terrain valley = new Terrain(pit);
        valley.light();
        Terrain plain = new Terrain(new Heightmap(65, 1.0f));
        plain.light();
        check("Himmelslicht: flach sieht den ganzen Himmel", plain.skyVisibility(0, 0) > 0.97f, plain.skyVisibility(0, 0) + "");
        check("Himmelslicht: Senke sieht weniger", valley.skyVisibility(0, 0) < 0.8f, valley.skyVisibility(0, 0) + "");
    }

    static void himmel() {
        float[] noon = Atmosphere.sunColor(new Vertex(0, 1, 0), 3.0f, 200.0f);
        float[] evening = Atmosphere.sunColor(new Vertex(1, 0.03f, 0), 3.0f, 200.0f);
        check("Himmel: Mittagssonne fast weiss", noon[0] / noon[2] < 1.05f && near(noon[1], 3.0f, 0.05f),
              String.format("%.2f %.2f %.2f", noon[0], noon[1], noon[2]));
        check("Himmel: Abendsonne rot", evening[0] > evening[2] * 3.0f,
              String.format("%.2f %.2f %.2f", evening[0], evening[1], evening[2]));

        float[] zenith = Atmosphere.radiance(new Vertex(0, 1, 0), new Vertex(0.5f, 0.8f, 0).normalize(), 200.0f);
        check("Himmel: Zenit blau", zenith[2] > zenith[0] * 1.5f, String.format("%.3f %.3f", zenith[0], zenith[2]));

        Vertex up = Daylight.towardsSun(12.0f, 60.0f);
        Vertex down = Daylight.towardsSun(0.0f, 60.0f);
        check("Tageszeit: mittags oben, nachts unten", near(Daylight.elevation(up), 60.0f, 0.5f)
              && Daylight.elevation(down) < -20.0f, Daylight.elevation(up) + " / " + Daylight.elevation(down));

        Scene scene = new Scene();
        scene.time(12.0f);
        Vertex day = scene.sunColor;
        boolean dayMoon = scene.moon;
        scene.time(1.0f);
        check("Tageszeit: nachts leuchtet der Mond", !dayMoon && scene.moon && scene.sunColor.y < day.y * 0.1f,
              scene.sunColor.toString());
        check("Tageszeit: Himmelslicht fuer die Beleuchtung", scene.skyLight != null && scene.skyLight.length == 12, "");

        scene.time(23.9f);
        scene.dayLength = 240.0f;
        scene.animate(2.0f);
        check("Tageszeit: Uhr laeuft ueber Mitternacht", scene.time < 1.0f, scene.time + "");
        scene.sun(0, -1, 0);
        check("Tageszeit: feste Sonne schaltet Himmel ab", !scene.atmosphere, "");
    }

    static void wasser() {
        Water water = new Water(2.0f, -10, -10, 10, 10);
        check("Wasser: Flaeche", water.covers(0, 0) && !water.covers(11, 0), "");
        check("Wasser: Tiefe", near(water.depth(new Vertex(0, 0.5f, 0)), 1.5f) && water.below(new Vertex(0, 1, 0))
              && !water.below(new Vertex(0, 3, 0)), "");

        Physics physics = new Physics();
        physics.waters = List.of(water);
        physics.terrain = new Terrain(new Heightmap(65, 1.0f));
        Body body = new Body();
        body.position = new Vertex(0, 1.5f, 0);

        for (int i = 0; i < 600; i++) {
            physics.step(body, List.of(), 1.0f / 60.0f);
        }
        check("Wasser: Koerper treibt statt zu sinken", body.submerged > 0.0f && body.submerged < 1.0f
              && body.position.y > 0.2f, "eingetaucht " + body.submerged);

        Body dry = new Body();
        dry.position = new Vertex(20, 1.5f, 0);
        physics.step(dry, List.of(), 1.0f / 60.0f);
        check("Wasser: an Land nicht eingetaucht", dry.submerged == 0.0f, "");
    }

    static void gras() {
        check("Gras: nah alle Halme", GrassRenderer.drawn(1000, 5, 60) == 1000, "");
        int far = GrassRenderer.drawn(1000, 60, 60);
        check("Gras: fern ausgeduennt", far >= 140 && far <= 160, far + "");
        check("Gras: Halme je Zelle aus Dichte", GrassRenderer.perCell(new Terrain(new Heightmap(65, 1)).grass(0, 2.0f))
              == Math.round(2.0f * GrassRenderer.CELL * GrassRenderer.CELL), "");

        Terrain terrain = new Terrain(ramp());
        float[] box = new float[6];
        GrassRenderer.bounds(terrain, 0, 0, box);
        float highest = terrain.height(GrassRenderer.CELL, 0);
        check("Gras: Zellkasten umschliesst Boden und Halme", box[1] <= terrain.height(0, 0)
              && box[4] >= highest + terrain.grassHeight, box[1] + ".." + box[4]);
    }

    static void pflanzen() {
        Terrain terrain = new Terrain(ramp());
        terrain.layer(new Material(new Vertex(1, 1, 1), 0, 1));
        terrain.layer(new Material(new Vertex(1, 1, 1), 0, 1)).heights(-1000, 20);
        terrain.paint(1);

        Water water = new Water(5.0f, -64, -64, -50, 64);
        Planting planting = new Planting(terrain, List.of(water)).area(-64, -64, 64, 64).on(1).spacing(3.0f);
        List<float[]> spots = planting.spots(40, 5);
        boolean onLayer = true;
        boolean dry = true;
        float closest = Float.MAX_VALUE;

        for (float[] a : spots) {
            onLayer &= terrain.weight(1, a[Planting.X], a[Planting.Z]) > 0.2f;
            dry &= !(water.covers(a[Planting.X], a[Planting.Z]) && terrain.height(a[Planting.X], a[Planting.Z]) < 5.2f);

            for (float[] b : spots) {
                if (a != b) {
                    float dx = a[0] - b[0], dz = a[2] - b[2];
                    closest = Math.min(closest, (float) Math.sqrt(dx * dx + dz * dz));
                }
            }
        }
        check("Pflanzen: gesetzt", spots.size() > 10, spots.size() + " Stellen");
        check("Pflanzen: nur auf der gewuenschten Bodenart", onLayer, "");
        check("Pflanzen: nicht im Wasser", dry, "");
        check("Pflanzen: Mindestabstand", closest >= 3.0f, closest + " m");

        List<float[]> again = new Planting(terrain, List.of(water)).area(-64, -64, 64, 64).on(1).spacing(3.0f).spots(40, 5);
        check("Pflanzen: gleicher Samen, gleiche Stellen", again.size() == spots.size()
              && again.get(0)[0] == spots.get(0)[0], "");

        Mesh trunk = Plants.trunk(1);
        Mesh crown = Plants.crown(1);
        Mesh rock = Plants.rock(1);
        check("Pflanzen: Stamm steht auf dem Boden", near(trunk.low().y, 0.0f, 0.05f) && trunk.high().y > 5.0f,
              trunk.low().y + ".." + trunk.high().y);
        check("Pflanzen: Krone ueber dem Stamm", crown.low().y > 1.0f && crown.high().y < Plants.TREE_HEIGHT + 2.0f, "");
        check("Pflanzen: Stein mit Detailstufen", rock.levels() > 1 && rock.triangles(0) > 400, rock.levels() + "");
    }

    static void baeume() {
        Mesh wood = Trees.wood(Trees.Kind.BROADLEAF, 3, 14.0f);
        Mesh leaves = Trees.foliage(Trees.Kind.BROADLEAF, 3, 14.0f);
        float top = Math.max(wood.high().y, leaves.high().y);
        check("Baeume: Laubbaum so hoch wie gewuenscht", top > 12.0f && top < 17.0f, top + " m");
        check("Baeume: Laubbaum mit Aesten und vielen Blattkarten", wood.triangles(0) > 3000 && leaves.indices.length / 6 > 300,
              wood.triangles(0) + " Dreiecke, " + leaves.indices.length / 6 + " Karten");
        check("Baeume: Krone sitzt oben", leaves.low().y > 3.0f, leaves.low().y + " m");

        Mesh spruce = Trees.foliage(Trees.Kind.SPRUCE, 1, 20.0f);
        float wide = Math.max(spruce.high().x - spruce.low().x, spruce.high().z - spruce.low().z);
        check("Baeume: Fichte schlank und hoch", spruce.high().y > 18.0f && wide < 20.0f * 0.6f,
              spruce.high().y + " m hoch, " + wide + " m breit");
        check("Baeume: Stamm steckt im Boden", Trees.wood(Trees.Kind.SPRUCE, 1, 20.0f).low().y < 0.0f, "");

        Mesh again = Trees.foliage(Trees.Kind.SPRUCE, 1, 20.0f);
        Mesh other = Trees.foliage(Trees.Kind.SPRUCE, 2, 20.0f);
        check("Baeume: gleicher Samen, gleicher Baum", again.verts.length == spruce.verts.length
              && again.verts[5] == spruce.verts[5], "");
        check("Baeume: anderer Samen, anderer Baum", other.verts.length != spruce.verts.length
              || other.verts[5] != spruce.verts[5], "");

        Mesh bush = Trees.foliage(Trees.Kind.BUSH, 1, 1.5f);
        check("Baeume: Busch bleibt niedrig", bush.high().y < 2.6f && bush.indices.length > 100, bush.high().y + " m");

        Mesh boulder = Plants.boulder(4);
        double outward = 0.0;

        for (int i = 0; i < boulder.verts.length / Mesh.STRIDE; i++) {
            int o = i * Mesh.STRIDE;
            outward += boulder.verts[o] * boulder.verts[o + 3] + boulder.verts[o + 1] * boulder.verts[o + 4]
                    + boulder.verts[o + 2] * boulder.verts[o + 5];
        }
        check("Felsbrocken: Flaechen zeigen nach aussen", outward > 0.0, outward + "");
        check("Felsbrocken: flacher Boden und Detailstufen", boulder.low().y > -0.36f && boulder.levels() > 1,
              boulder.low().y + ", " + boulder.levels() + " Stufen");
    }

    static void wetter() {
        check("Wetter: Namen deutsch und englisch", Weather.Kind.named("regen") == Weather.Kind.RAIN
              && Weather.Kind.named("Storm") == Weather.Kind.STORM && Weather.Kind.named("hagel") == null, "");

        Scene scene = new Scene();
        scene.time(12.0f);
        Vertex clearSun = scene.sunColor;
        float[] clearSky = scene.skyLight.clone();
        Weather weather = new Weather(Weather.Kind.CLEAR);
        weather.change = 10.0f;
        scene.weather = weather;
        scene.animate(0.5f);
        check("Wetter: klar ohne Regen", scene.rain == 0.0f && scene.clouds < 0.1f && scene.wetness == 0.0f, "");

        weather.set(Weather.Kind.RAIN);
        scene.animate(5.0f);
        boolean between = scene.overcast > 0.2f && scene.overcast < 0.9f;

        for (int i = 0; i < 40; i++) {
            scene.animate(1.0f);
        }
        check("Wetter: wechselt langsam und kommt an", between && weather.settled() && near(scene.rain, 0.7f, 0.01f),
              scene.overcast + " / " + scene.rain);
        check("Wetter: Regen macht nass", scene.wetness > 0.3f, scene.wetness + "");
        check("Wetter: bedeckter Himmel daempft die Sonne", scene.sunColor.y < clearSun.y * 0.35f,
              scene.sunColor.y + " statt " + clearSun.y);

        float[] sky = scene.skyLight;
        float spread = Math.abs(sky[0] - sky[2]) / Math.max(sky[1], 1e-4f);
        float clearSpread = Math.abs(clearSky[0] - clearSky[2]) / Math.max(clearSky[1], 1e-4f);
        check("Wetter: Himmelslicht wird grau", spread < clearSpread * 0.6f, spread + " statt " + clearSpread);

        float wet = scene.wetness;
        weather.set(Weather.Kind.CLEAR);

        for (int i = 0; i < 200; i++) {
            scene.animate(1.0f);
        }
        check("Wetter: danach trocknet es", scene.wetness < wet && scene.rain == 0.0f, scene.wetness + "");

        Vertex calm = scene.wind;
        weather.now(Weather.Kind.STORM);
        float brightest = 0.0f;

        for (int i = 0; i < 1200; i++) {
            scene.animate(0.05f);
            brightest = Math.max(brightest, scene.lightning);
        }
        check("Wetter: Gewitter blitzt", brightest > 0.2f, brightest + "");
        check("Wetter: Gewitter bringt Sturm", scene.wind.length() > calm.length() * 1.5f, scene.wind.length() + "");

        Weather.Kind before = weather.kind();
        weather.cycle = 0.05f;
        weather.set(before);
        boolean changed = false;

        for (int i = 0; i < 40 && !changed; i++) {
            scene.animate(1.0f);
            changed = weather.kind() != before;
        }
        check("Wetter: wechselt auf Wunsch von selbst", changed, weather.kind() + "");
    }

    static void testgebiet() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "testgebiet");

        check("Testgebiet: Hoehenbild und Malbild geladen", scene.terrain != null && scene.terrain.map.size == 513
              && scene.terrain.layers().size() == 4 && scene.terrain.splat != null, "");
        check("Testgebiet: See und Wetter", scene.waters().size() == 1 && scene.weather != null
              && scene.weather.kind() == Weather.Kind.FAIR, "");
        check("Testgebiet: Wald, Buesche und Felsen", scene.nodes().size() > 300 && world.colliders().size() > 100,
              scene.nodes().size() + " Teile, " + world.colliders().size() + " Koerper");

        float lake = scene.terrain.height(-26.0f, 20.0f);
        float meadow = scene.terrain.height(12.0f, 70.0f);
        check("Testgebiet: See liegt tiefer als die Wiese", lake < scene.waters().get(0).height - 1.0f
              && meadow > scene.waters().get(0).height, lake + " / " + meadow);
    }

    static void weltdatei() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "gelaende");

        check("Weltdatei: terrain erzeugt", scene.terrain != null && scene.terrain.map.size == 129
              && near(scene.terrain.map.high(), 20.0f, 0.01f), "");
        check("Weltdatei: terrainlayer und grass", scene.terrain.layers().size() == 2 && scene.terrain.grassLayer == 0
              && near(scene.terrain.grassDensity, 50) && near(scene.terrain.grassReach, 40)
              && near(scene.terrain.grassColor.x, 0.3f), "");
        check("Weltdatei: Gelaende bemalt und beleuchtet", scene.terrain.splat != null && scene.terrain.shade != null, "");
        check("Weltdatei: water mit Klarheit und Farbe", scene.waters().size() == 1 && near(scene.waters().get(0).clarity, 5)
              && near(scene.waters().get(0).waves, 0.3f) && near(scene.waters().get(0).color.x, 0.05f), "");
        check("Weltdatei: time, daylength, clouds, wind", scene.atmosphere && near(scene.time, 17.5f)
              && near(scene.dayLength, 600) && near(scene.clouds, 0.6f) && near(scene.wind.x, 2), "");

        int trees = 0;
        int crowns = 0;

        for (var node : scene.nodes()) {
            trees += node.material.wind > 0.0f && node.material.cutout == 0.0f ? 1 : 0;
            crowns += node.material.cutout > 0.0f ? 1 : 0;
        }
        check("Weltdatei: plant mit with", trees > 5 && trees == crowns, trees + " Baeume");
        check("Weltdatei: solid gibt jedem Baum einen Koerper", world.colliders().size() == trees, "");
        check("Weltdatei: sway und translucency", crowns > 0 && scene.nodes().stream()
              .anyMatch(n -> near(n.material.translucency, 0.5f) && near(n.material.wind, 0.005f)), "");
        check("Weltdatei: stream eingerichtet", world.streaming() != null && near(world.streaming().size, 64), "");
    }

    static void regionen() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "gelaende");

        Streaming streaming = world.streaming();
        int nodes = scene.nodes().size();
        int colliders = world.colliders().size();
        int lights = scene.lights().size();

        world.stream(new Vertex(10, 5, 10));
        check("Regionen: in Reichweite angefordert", streaming.regions() == 4, streaming.regions() + "");
        streaming.finish(world);

        check("Regionen: Inhalt eingehaengt", scene.nodes().size() == nodes + 7 && scene.lights().size() == lights + 1
              && world.colliders().size() == colliders + 6, (scene.nodes().size() - nodes) + " Knoten");
        check("Regionen: fehlende Datei ist leer, kein Fehler", streaming.errors().isEmpty(), "");
        check("Regionen: Steine auf dem Gelaende", scene.nodes().stream().filter(n -> n.material.albedo.x == 0.5f
              && n.mesh.triangles(0) > 400).allMatch(n -> near(n.position.y,
              scene.terrain.height(n.position.x, n.position.z), 0.6f)), "");

        world.stream(new Vertex(500, 5, 500));
        check("Regionen: ferne Regionen wieder entfernt", scene.nodes().size() == nodes
              && world.colliders().size() == colliders && scene.lights().size() == lights, "");
        check("Regionen: neue Regionen angefordert", streaming.regions() > 0 && !streaming.attached(0, 0), "");

        world.clear();
        check("Regionen: Welt leeren stoppt das Nachladen", world.streaming() == null, "");
    }

    static void laden() {
        WorldLoader loader = new WorldLoader();
        loader.begin("gelaende");

        for (int i = 0; i < 400 && loader.loading(); i++) {
            sleep(20);
        }

        Scene scene = new Scene();
        World world = new World(scene);
        boolean done = loader.finish(world);
        check("Laden im Hintergrund: Gelaende, Wasser, Regionen", done && scene.terrain != null
              && scene.waters().size() == 1 && world.streaming() != null, String.valueOf(loader.error()));
    }
}
