package com.example;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.net.Client;
import com.example.engine.net.GameServer;
import com.example.engine.net.LanGame;
import com.example.engine.net.Multiplayer;
import com.example.engine.net.Peer;
import com.example.engine.net.Room;

import static com.example.Check.*;

public class NetTest {
    public static void run() {
        handshake();
        lanGame();
        rooms();
        singleRoom();
        serverLogic();
        search();
    }

    static void handshake() {
        GameServer server = new GameServer("Probe");
        Client client = new Client();

        check("Netz: Server startet", server.start(0), "");
        check("Netz: Server kennt seinen Port", server.port() > 0, server.port() + "");
        check("Netz: Mitspieler verbindet sich", client.connect("127.0.0.1", server.port()), "");

        client.send("hallo abc123 Anna");
        List<String> heard = new ArrayList<>();

        for (int i = 0; i < 200 && heard.size() < 2; i++) {
            server.update();
            heard.addAll(client.take());
            sleep(5);
        }

        check("Netz: Server begruesst", !heard.isEmpty() && heard.get(0).equals("welcome Probe 1"), heard + "");
        check("Netz: Server schickt die Raumliste", heard.size() > 1 && heard.get(1).equals("rooms"), heard + "");
        check("Netz: Server zaehlt den Mitspieler", server.players() == 1, server.players() + "");

        Client twin = new Client();
        twin.connect("127.0.0.1", server.port());
        twin.send("hallo abc123 Falsch");

        for (int i = 0; i < 100 && twin.connected(); i++) {
            server.update();
            twin.take();
            sleep(5);
        }

        check("Netz: doppelte Kennung wird abgewiesen", !twin.connected() && server.players() == 1, "");

        client.close();

        for (int i = 0; i < 200 && server.players() > 0; i++) {
            server.update();
            sleep(5);
        }

        check("Netz: Server merkt das Trennen", server.players() == 0, server.players() + "");

        server.stop();
        check("Netz: Server ist aus", !server.running(), "");
        check("Netz: ohne Server keine Verbindung", !new Client().connect("127.0.0.1", 1), "");
    }

    static void lanGame() {
        Multiplayer host = new Multiplayer().name("Gastgeber");
        Multiplayer guest = new Multiplayer().name("Gast");

        check("LAN: eigener Server startet", host.host(0), "");
        check("LAN: Gast verbindet sich", guest.join("127.0.0.1", host.port()), "");
        check("LAN: nur einer ist Server", host.hosting() && !guest.hosting(), "");
        check("LAN: Kennungen sind eindeutig", !host.id().equals(guest.id()), "");

        host.enter("Halle");
        pump(40, null, host, guest);
        guest.enter("Halle");

        host.position(new Vertex(1, 2, 3));
        guest.position(new Vertex(-4, 0, 5));
        pump(80, null, host, guest);

        check("LAN: beide im Raum", "Halle".equals(host.room()) && "Halle".equals(guest.room()), "");
        check("LAN: wer zuerst kam, leitet", host.leader() && !guest.leader(), "");
        check("LAN: Gastgeber sieht den Gast", host.count() == 1, host.count() + "");
        check("LAN: Gast sieht den Gastgeber", guest.count() == 1, guest.count() + "");

        Peer seen = guest.peers().isEmpty() ? null : guest.peers().get(0);

        check("LAN: Name kommt an", seen != null && seen.name.equals("Gastgeber"), seen == null ? "-" : seen.name);
        check("LAN: Ort kommt an",
              seen != null && near(seen.position.x, 1.0f) && near(seen.position.z, 3.0f),
              seen == null ? "-" : seen.position.x + " / " + seen.position.z);

        String[] heard = { "" };
        host.onMessage((from, message) -> heard[0] = from.name + ": " + message);

        guest.send("Kristall ist weg");
        pump(40, null, host, guest);

        check("LAN: Nachricht kommt an", heard[0].equals("Gast: Kristall ist weg"), heard[0]);

        guest.leave();
        check("LAN: Gast ist weg", !guest.running() && guest.count() == 0, "");
        pump(60, null, host);

        check("LAN: Gastgeber vergisst den Gast", host.count() == 0, host.count() + "");

        host.leave();
        check("LAN: Server ist aus", !host.running() && !host.hosting(), "");
    }

    static void rooms() {
        GameServer server = new GameServer("Online").maxPlayers(2);
        server.start(0);

        Multiplayer anna = new Multiplayer().name("Anna");
        Multiplayer ben = new Multiplayer().name("Ben");
        Multiplayer cem = new Multiplayer().name("Cem");
        Multiplayer dora = new Multiplayer().name("Dora");

        for (Multiplayer one : List.of(anna, ben, cem, dora)) {
            one.join("127.0.0.1", server.port());
        }

        anna.enter("Halle");
        pump(30, server, anna, ben, cem, dora);
        ben.enter("Halle");
        cem.enter("Keller");
        pump(30, server, anna, ben, cem, dora);
        dora.enter("Halle");
        dora.refreshRooms();
        pump(60, server, anna, ben, cem, dora);

        check("Raum: Server hat Raeume", !anna.singleRoom() && anna.serverName().equals("Online"), anna.serverName());
        check("Raum: Server kennt zwei Raeume", server.rooms().size() == 2, server.rooms() + "");
        check("Raum: voller Raum weist ab", !dora.inRoom(), dora.room() + "");
        check("Raum: Grund kommt an", dora.takeNotice().contains("voll"), "");

        List<Room> list = dora.rooms();
        check("Raum: Liste kommt beim Spieler an", list.size() == 2 && list.get(0).full(), list + "");

        check("Raum: Anna sieht nur Ben", anna.count() == 1 && anna.peers().get(0).name.equals("Ben"), anna.count() + "");
        check("Raum: Cem ist allein", cem.count() == 0, cem.count() + "");

        String[] heard = { "", "" };
        anna.onMessage((from, message) -> heard[0] = from.name + ": " + message);
        cem.onMessage((from, message) -> heard[1] = from.name + ": " + message);

        ben.send("hier ist der Kristall");
        pump(40, server, anna, ben, cem, dora);

        check("Raum: Nachricht bleibt im Raum", heard[0].equals("Ben: hier ist der Kristall"), heard[0]);
        check("Raum: anderer Raum hoert nichts", heard[1].isEmpty(), heard[1]);

        anna.leave();
        pump(40, server, ben, cem, dora);

        check("Raum: Leitung geht weiter", ben.leader() && ben.count() == 0, ben.leaderId());

        dora.enter("Halle");
        pump(40, server, ben, cem, dora);
        check("Raum: jetzt ist Platz", "Halle".equals(dora.room()), dora.room() + "");

        cem.exit();
        pump(40, server, ben, cem, dora);
        check("Raum: leerer Raum verschwindet", server.rooms().size() == 1, server.rooms() + "");

        for (Multiplayer one : List.of(ben, cem, dora)) {
            one.leave();
        }
        server.stop();
    }

    static void singleRoom() {
        GameServer server = new GameServer("Einzel").rooms(false);
        server.start(0);

        Multiplayer anna = new Multiplayer().name("Anna");
        Multiplayer ben = new Multiplayer().name("Ben");

        anna.join("127.0.0.1", server.port());
        pump(30, server, anna, ben);
        ben.join("127.0.0.1", server.port());
        pump(60, server, anna, ben);

        check("Ein Raum: alle sind sofort drin",
              anna.singleRoom() && GameServer.ONLY_ROOM.equals(anna.room()) && ben.inRoom(), anna.room() + "");
        check("Ein Raum: beide sehen sich", anna.count() == 1 && ben.count() == 1, "");
        check("Ein Raum: erster leitet", anna.leader() && !ben.leader(), "");

        ben.enter("Anderswo");
        pump(30, server, anna, ben);
        check("Ein Raum: kein Raumwechsel", GameServer.ONLY_ROOM.equals(ben.room()) && !ben.takeNotice().isEmpty(), "");

        anna.leave();
        ben.leave();
        server.stop();
    }

    static void serverLogic() {
        List<String> log = new ArrayList<>();
        GameServer server = new GameServer("Regeln");

        server.onJoin(member -> log.add("da " + member.name))
              .onLeave(member -> log.add("weg " + member.name))
              .onMessage((member, message) -> {
                  log.add(member.name + " " + message);
                  server.send(member.room, "gesehen " + message);
              });
        server.start(0);

        Multiplayer anna = new Multiplayer().name("Anna");
        String[] heard = { "" };
        anna.onMessage((from, message) -> heard[0] = from.id + " " + message);

        anna.join("127.0.0.1", server.port());
        anna.enter("Halle");
        pump(30, server, anna);
        anna.send("hallo Welt");
        pump(30, server, anna);

        check("Server: merkt Beitritt", log.contains("da Anna"), log + "");
        check("Server: hoert Nachrichten", log.contains("Anna hallo Welt"), log + "");
        check("Server: antwortet im Raum", heard[0].equals("server gesehen hallo Welt"), heard[0]);

        anna.leave();
        pump(60, server);
        check("Server: merkt Abschied", log.contains("weg Anna"), log + "");

        server.stop();
    }

    static void search() {
        GameServer server = new GameServer("Suchspiel").lan(true);
        Multiplayer finder = new Multiplayer();

        if (!finder.search()) {
            check("Suche: Netzsuche ueberspringen, Port belegt", true, "");
            return;
        }

        server.start(0);
        List<LanGame> found = List.of();

        for (int i = 0; i < 300 && found.isEmpty(); i++) {
            sleep(10);
            found = finder.found();
        }

        LanGame game = found.isEmpty() ? null : found.get(0);
        check("Suche: Spiel im Netzwerk gefunden",
              game != null && game.name.equals("Suchspiel") && game.port == server.port(), found + "");

        finder.stopSearch();
        server.stop();
    }

    static void pump(int rounds, GameServer server, Multiplayer... all) {
        for (int i = 0; i < rounds; i++) {
            if (server != null) {
                server.update();
            }
            for (Multiplayer one : all) {
                one.update(0.06f);
            }
            sleep(5);
        }
    }
}
