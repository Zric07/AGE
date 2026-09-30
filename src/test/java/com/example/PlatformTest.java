package com.example;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

import com.example.engine.assets.Resources;
import com.example.engine.platform.Achievements;
import com.example.engine.platform.Cloud;
import com.example.engine.platform.LocalPlatform;
import com.example.engine.platform.Platform;
import com.example.engine.platform.Saves;
import com.example.engine.platform.SteamPlatform;
import com.example.engine.platform.Workshop;
import com.example.engine.world.SaveGame;

import static com.example.Check.*;

public class PlatformTest {
    public static void run() throws IOException {
        lokal();
        steam();
    }

    static void lokal() throws IOException {
        Path folder = Files.createTempDirectory("agej-plattform");
        LocalPlatform platform = new LocalPlatform(folder);
        Achievements achievements = platform.achievements();
        List<String> shown = new ArrayList<>();
        achievements.onUnlock(shown::add);

        achievements.add("wellen", 1);
        achievements.add("gegner", 49);
        check("Erfolge: Wert erreicht Ziel und schaltet frei", achievements.unlocked("ERSTE_WELLE") && !achievements.unlocked("JAEGER")
                && shown.equals(List.of("ERSTE_WELLE")), shown.toString());
        achievements.add("gegner", 1);
        check("Erfolge: zaehlt weiter", achievements.unlocked("JAEGER") && achievements.statInt("gegner") == 50, "");
        check("Erfolge: nur einmal freischalten", !achievements.unlock("JAEGER"), "");
        platform.close();

        LocalPlatform again = new LocalPlatform(folder);
        check("Erfolge: bleiben nach Neustart", again.achievements().unlocked("JAEGER") && again.achievements().statInt("gegner") == 50
                && again.achievements().all().contains("WELLE_5"), again.achievements().all().toString());

        Cloud cloud = platform.cloud();
        check("Cloud: schreiben, lesen, auflisten", cloud.write("a.sav", "eins".getBytes(StandardCharsets.UTF_8))
                && "eins".equals(new String(cloud.read("a.sav"), StandardCharsets.UTF_8)) && cloud.files().equals(List.of("a.sav")), "");
        check("Cloud: keine Pfade aus dem Ordner heraus", !cloud.write("../boese", new byte[1]), "");

        Platform.use(platform);
        SaveGame save = new SaveGame();
        save.world = "insel";
        save.playTime = 12.5f;
        check("Spielstand: gespeichert, lokal und in der Cloud", save.save("platz1") && cloud.exists("platz1.sav")
                && Files.isRegularFile(Saves.file(platform, "platz1")), "");

        SaveGame newer = new SaveGame();
        newer.world = "berg";
        cloud.write("platz1.sav", newer.write().getBytes(StandardCharsets.UTF_8));
        Files.setLastModifiedTime(Saves.file(platform, "platz1"), FileTime.fromMillis(1000L));
        SaveGame loaded = new SaveGame();
        check("Spielstand: neuerer Stand aus der Cloud gewinnt", loaded.load("platz1") && loaded.world.equals("berg"), loaded.world);

        Path mod = Files.createTempDirectory("agej-mod");
        Files.createDirectories(mod.resolve("worlds"));
        Files.writeString(mod.resolve("worlds/modwelt.world"), "sky 0.1 0.2 0.3\n", StandardCharsets.UTF_8);
        Workshop.Publish what = new Workshop.Publish();
        what.folder = mod;
        what.title = "Meine Welt";
        what.description = "eine Testwelt";
        Workshop.Upload upload = platform.workshop().publish(what);
        List<Workshop.Item> items = platform.workshop().installed();
        check("Workshop (lokal): veroeffentlicht und installiert", upload.state == Workshop.Upload.State.DONE && items.size() == 1
                && items.get(0).title.equals("Meine Welt"), upload.message);
        int mounted = platform.workshop().mount();
        check("Workshop: Inhalte werden wie eigene Dateien gefunden", mounted == 1 && Resources.exists("/worlds/modwelt.world")
                && Resources.list("/worlds").contains("modwelt.world"), Resources.list("/worlds").toString());
        Resources.unmount(items.get(0).folder);
        check("Workshop: wieder ausgehaengt", !Resources.exists("/worlds/modwelt.world"), "");
        Platform.use(null);
    }

    static void steam() throws IOException {
        String library = System.getProperty("agej.steam.bibliothek");

        if (library == null) {
            System.out.println("  Steam: uebersprungen (keine Test-Bibliothek, -Dagej.steam.bibliothek=...)");
            return;
        }

        Path folder = Files.createTempDirectory("agej-steam");
        SteamPlatform steam = SteamPlatform.start(480, folder);
        check("Steam: verbunden ueber die Flat-API", steam != null && steam.user().equals("Testspieler")
                && steam.userId().equals("steam:76561197960287930") && steam.language().equals("de"),
                steam == null ? "-" : steam.user() + " " + steam.userId());

        if (steam == null) {
            return;
        }

        Achievements achievements = steam.achievements();
        achievements.unlock("ERSTE_WELLE");
        steam.update(1.5f);
        steam.update(1.5f);
        check("Steam: Erfolg nach Laden der Werte gesetzt", achievements.unlocked("ERSTE_WELLE"), "");
        achievements.stat("gegner", 42);
        check("Steam: Werte", achievements.statInt("gegner") == 42, achievements.statInt("gegner") + "");

        Cloud cloud = steam.cloud();
        check("Steam Cloud: schreiben und lesen", cloud.enabled() && cloud.write("s.sav", "hallo".getBytes(StandardCharsets.UTF_8))
                && "hallo".equals(new String(cloud.read("s.sav"), StandardCharsets.UTF_8)) && cloud.files().contains("s.sav")
                && cloud.modified("s.sav") == 1700000000L, cloud.files().toString());

        Path mod = Files.createTempDirectory("agej-steammod");
        Files.writeString(mod.resolve("mod.txt"), "Abo-Welt\n", StandardCharsets.UTF_8);
        List<Workshop.Item> items = steam.workshop().installed();
        check("Steam Workshop: abonnierte Inhalte", items.size() == 1 && items.get(0).id == 1111,
                items.size() + "");

        Workshop.Publish what = new Workshop.Publish();
        what.folder = mod;
        what.title = "Neue Karte";
        what.tags = List.of("Karte", "Arena");
        Workshop.Upload upload = steam.workshop().publish(what);

        for (int i = 0; i < 20 && !upload.finished(); i++) {
            steam.update(0.1f);
        }
        check("Steam Workshop: anlegen und hochladen", upload.state == Workshop.Upload.State.DONE && upload.id == 777
                && upload.agreementNeeded, upload.state + " " + upload.message);
        steam.close();
    }
}
