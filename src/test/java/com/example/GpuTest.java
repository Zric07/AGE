package com.example;

import java.nio.file.Paths;
import java.util.List;

import com.example.engine.mesh.Mesh;
import com.example.engine.render.Batches;
import com.example.engine.render.Gpu;
import com.example.engine.render.GpuCulling;
import com.example.engine.render.ShaderCache;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;

import static com.example.Check.*;

public class GpuTest {
    public static void run() {
        stufen();
        pyramide();
        befehle();
        shaderspeicher();
    }

    static void shaderspeicher() {
        ShaderCache one = new ShaderCache(Paths.get("egal"), "NVIDIA|RTX|4.6.0 551.23");
        ShaderCache other = new ShaderCache(Paths.get("egal"), "NVIDIA|RTX|4.6.0 555.10");
        String key = one.key("void main() {}", "void main() { }");
        check("Shaderspeicher: gleicher Quelltext, gleicher Schluessel", key.equals(one.key("void main() {}", "void main() { }"))
              && key.length() == 40, key);
        check("Shaderspeicher: anderer Quelltext oder Treiber, neuer Schluessel",
              !key.equals(one.key("void main() {}", "void main() {  }")) && !key.equals(other.key("void main() {}", "void main() { }"))
              && !one.key("ab", "c").equals(one.key("a", "bc")), "");

        byte[] packed = ShaderCache.pack(0x8E21, new byte[] { 1, 2, 3 });
        check("Shaderspeicher: Format bleibt erhalten", ShaderCache.format(packed) == 0x8E21 && packed.length == 15, "");
        byte[] broken = java.util.Arrays.copyOf(packed, 14);
        check("Shaderspeicher: kaputte Datei wird ignoriert", ShaderCache.format(broken) < 0
              && ShaderCache.format(new byte[3]) < 0, "");
    }

    static void stufen() {
        int[] nvidia = Gpu.parse("4.6.0 NVIDIA 551.23");
        int[] mesa = Gpu.parse("3.3 (Core Profile) Mesa 23.0.4");
        int[] broken = Gpu.parse("unbekannt");
        check("Grafikkarte: Version aus dem Text", nvidia[0] == 4 && nvidia[1] == 6 && mesa[0] == 3 && mesa[1] == 3,
              nvidia[0] + "." + nvidia[1] + " / " + mesa[0] + "." + mesa[1]);
        check("Grafikkarte: unlesbare Version gilt als 3.3", broken[0] == 3 && broken[1] == 3, "");

        Gpu basic = Gpu.basic();
        check("Grafikkarte: Grundstufe ohne Rechenshader", !basic.gpuDriven() && !basic.bufferStorage
              && basic.tier().contains("3.3"), basic.tier());
        check("Grafikkarte: Beschreibung fuer die Konsole", basic.describe().startsWith("Grafik:")
              && basic.describe().contains("Stufe"), basic.describe());
    }

    static void pyramide() {
        check("Tiefenpyramide: Stufen bis 1 Pixel", GpuCulling.levels(1280, 720) == 11 && GpuCulling.levels(1, 1) == 1
              && GpuCulling.levels(1920, 1080) == 11 && GpuCulling.levels(2048, 2048) == 12, "");
        check("Tiefenpyramide: Stufe passt zur Groesse auf dem Bild", GpuCulling.level(1.0f, 11) == 0
              && GpuCulling.level(2.0f, 11) == 1 && GpuCulling.level(5.0f, 11) == 3
              && GpuCulling.level(100000.0f, 11) == 10, "");
    }

    static void befehle() {
        Mesh sphere = Mesh.sphere(24, 32);
        Mesh cube = Mesh.cube();
        Material stone = Material.matt(0.5f, 0.5f, 0.5f);
        Batches batches = new Batches();

        for (int i = 0; i < 5; i++) {
            batches.add(new Node(sphere, stone).position(i, 0, 0), 1, 0);
        }
        for (int i = 0; i < 3; i++) {
            batches.add(new Node(cube, stone).position(0, i, 0), 0, 0);
        }

        List<Batches.Batch> list = batches.build(true, false);
        int[] commands = GpuCulling.commands(list, new int[0]);
        boolean right = list.size() == 2;

        for (Batches.Batch batch : list) {
            int at = batch.index * GpuCulling.COMMAND_INTS;
            right &= commands[at] == batch.mesh.triangles(batch.level) * 3
                    && commands[at + 1] == 0
                    && commands[at + 2] == batch.mesh.firstIndex(batch.level)
                    && commands[at + 3] == 0 && commands[at + 4] == 0;
        }
        check("Indirektes Zeichnen: ein Befehl je Buendel, Anzahl fuellt die Grafikkarte", right, list.size() + " Buendel");

        int sum = 0;
        for (Batches.Batch batch : list) sum += batch.count;
        check("Indirektes Zeichnen: Buendel sind durchnummeriert", list.get(0).index == 0 && list.get(1).index == 1
              && sum == 8, "");
    }
}
