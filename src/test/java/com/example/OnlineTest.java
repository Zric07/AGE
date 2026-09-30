package com.example;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.example.engine.netcode.Command;
import com.example.engine.netcode.NetClient;
import com.example.engine.netcode.NetServer;
import com.example.engine.netcode.SimulatedNetwork;
import com.example.engine.netcode.Solids;
import com.example.engine.netcode.Transport;
import com.example.engine.netcode.Walker;
import com.example.engine.online.Crypto;
import com.example.engine.online.Gate;
import com.example.engine.online.Identity;
import com.example.engine.online.Matchmaker;
import com.example.engine.online.MasterServer;
import com.example.engine.online.NatTransport;
import com.example.engine.online.NetStack;
import com.example.engine.online.OnlineConfig;
import com.example.engine.online.PortMapping;
import com.example.engine.online.Rating;
import com.example.engine.online.SecureTransport;
import com.example.engine.online.Ticket;

import com.sun.net.httpserver.HttpServer;

import static com.example.Check.*;

public class OnlineTest {
    public static void run() {
        schluessel();
        verschluesselt();
        wertung();
        vermittlung(false);
        vermittlung(true);
        suche();
        pool();
        router();
    }

    static void router() {
        try {
            HttpServer http = HttpServer.create(
                    new InetSocketAddress("127.0.0.1", 0), 0);
            int httpPort = http.getAddress().getPort();
            List<String> calls = new ArrayList<>();
            String description = "<root><device><serviceList><service><serviceType>urn:schemas-upnp-org:service:"
                    + "WANIPConnection:1</serviceType><controlURL>/steuern</controlURL></service></serviceList></device></root>";

            http.createContext("/geraet.xml", exchange -> {
                byte[] body = description.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            http.createContext("/steuern", exchange -> {
                String action = exchange.getRequestHeaders().getFirst("SOAPAction");
                String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                calls.add(action + (request.contains("<NewExternalPort>7790</NewExternalPort>") ? " 7790" : ""));
                byte[] body = ("<r><NewExternalIPAddress>203.0.113.7</NewExternalIPAddress></r>").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            http.start();

            DatagramSocket ssdp = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"));
            Thread answer = new Thread(() -> {
                try {
                    byte[] buffer = new byte[1024];
                    DatagramPacket asked = new DatagramPacket(buffer, buffer.length);
                    ssdp.receive(asked);
                    byte[] reply = ("HTTP/1.1 200 OK\r\nLOCATION: http://127.0.0.1:" + httpPort + "/geraet.xml\r\n\r\n")
                            .getBytes(StandardCharsets.US_ASCII);
                    ssdp.send(new DatagramPacket(reply, reply.length, asked.getSocketAddress()));
                } catch (IOException ignored) {
                    return;
                }
            });
            answer.setDaemon(true);
            answer.start();

            PortMapping mapping = PortMapping.open(7790, "Test",
                    (InetSocketAddress) ssdp.getLocalSocketAddress());

            for (int i = 0; i < 100 && mapping.state() == PortMapping.State.SEARCHING; i++) {
                sleep(50);
            }
            check("Router (UPnP): Port freigegeben, aeussere Adresse bekannt",
                    mapping.state() == PortMapping.State.OPEN
                            && mapping.externalAddress().equals("203.0.113.7:7790") && calls.get(0).endsWith("AddPortMapping\" 7790"),
                    mapping.state() + " " + mapping.reason() + " " + calls);
            mapping.close();
            sleep(300);
            check("Router (UPnP): Freigabe beim Beenden entfernt", calls.stream().anyMatch(c -> c.contains("DeletePortMapping")),
                    calls.toString());
            http.stop(0);
            ssdp.close();
        } catch (IOException failure) {
            check("Router (UPnP): Testaufbau", false, failure.getMessage());
        }
    }

    static void schluessel() {
        Identity a = Identity.create();
        byte[] message = "hallo".getBytes(StandardCharsets.UTF_8);
        byte[] signature = a.sign(message);
        check("Schluessel: Unterschrift stimmt", Crypto.verify(a.signKey(), message, signature), "");
        message[0] = 'H';
        check("Schluessel: geaenderte Nachricht faellt auf", !Crypto.verify(a.signKey(), message, signature), "");

        Identity master = Identity.create();
        Identity player = Identity.create();
        Identity server = Identity.create();
        byte[] ticket = new Ticket("m1", player.id(), "Anna", 1, 1600, player.publicKey(), server.publicKey(),
                System.currentTimeMillis() / 1000L + 60).sign(master);
        Ticket read = Ticket.read(ticket, master.signKey());
        check("Eintrittskarte: gelesen und geprueft", read != null && read.name.equals("Anna") && read.team == 1
                && read.check(player.publicKey(), server.publicKey(), System.currentTimeMillis() / 1000L) == null, "");
        check("Eintrittskarte: fremder Spieler abgewiesen",
                read != null && read.check(server.publicKey(), server.publicKey(), 0) != null, "");
        ticket[70] ^= 1;
        check("Eintrittskarte: Faelschung erkannt", Ticket.read(ticket, master.signKey()) == null, "");
    }

    static void verschluesselt() {
        SimulatedNetwork net = new SimulatedNetwork(4);
        net.latency = 0.04f;
        Identity serverId = Identity.create();
        SecureTransport server = new SecureTransport(net.open("server", 1), serverId).serving(true).clock(net::time);
        SecureTransport client = new SecureTransport(net.open("client", 2), Identity.create()).clock(net::time);
        SocketAddress to = server.local();
        client.trust(to, serverId.publicKey()).hello(to, "Grete".getBytes(StandardCharsets.UTF_8));

        client.send(to, "eins".getBytes(StandardCharsets.UTF_8), 4);
        List<String> got = new ArrayList<>();
        byte[] buffer = new byte[2048];
        SocketAddress[] from = new SocketAddress[1];

        for (int i = 0; i < 60; i++) {
            net.advance(0.01f);
            int n;
            while ((n = server.receive(buffer, from)) >= 0) {
                got.add(new String(buffer, 0, n, StandardCharsets.UTF_8));
                server.send(from[0], buffer, n);
            }
            while ((n = client.receive(buffer, from)) >= 0) {
                got.add("zurueck:" + new String(buffer, 0, n, StandardCharsets.UTF_8));
            }
        }
        check("Verschluesselt: Handschlag und Daten in beide Richtungen", got.contains("eins") && got.contains("zurueck:eins")
                && client.ready(to), got.toString());
        check("Verschluesselt: Server kennt Schluessel und Gruss des Spielers",
                "Grete".equals(new String(server.payload(client.local()), StandardCharsets.UTF_8)), "");

        Transport spy = net.open("spion", 3);
        byte[] copy = new byte[64];
        copy[0] = (byte) 0xE3;
        spy.send(to, copy, copy.length);
        net.advance(0.1f);
        while (server.receive(buffer, from) >= 0) {
            got.add("falsch");
        }
        check("Verschluesselt: gefaelschte Pakete werden verworfen", !got.contains("falsch"), "");

        SecureTransport fooled = new SecureTransport(net.open("opfer", 4), Identity.create()).clock(net::time);
        fooled.trust(to, Identity.create().publicKey());
        fooled.send(to, buffer, 10);
        for (int i = 0; i < 1200; i++) {
            net.advance(0.01f);
            server.receive(buffer, from);
            fooled.receive(buffer, from);
        }
        check("Verschluesselt: falscher Serverschluessel scheitert (kein Mittelsmann)",
                fooled.state(to) == SecureTransport.State.FAILED, fooled.state(to) + "");

        SecureTransport strict = new SecureTransport(net.open("streng", 5), Identity.create()).serving(true).clock(net::time)
                .admission((address, key, payload) -> "nur mit Karte");
        SecureTransport knocking = new SecureTransport(net.open("klopft", 6), Identity.create()).clock(net::time);
        knocking.send(strict.local(), buffer, 10);
        for (int i = 0; i < 100; i++) {
            net.advance(0.01f);
            strict.receive(buffer, from);
            knocking.receive(buffer, from);
        }
        check("Verschluesselt: Abweisung kommt mit Grund an", knocking.reason(strict.local()).equals("nur mit Karte"),
                knocking.reason(strict.local()));

        long start = System.nanoTime();
        int rounds = 20000;
        int arrived = 0;
        byte[] payload = new byte[120];
        for (int i = 0; i < rounds; i++) {
            client.send(to, payload, payload.length);
            if ((i & 63) == 63) {
                net.advance(0.05f);
                while (server.receive(buffer, from) >= 0) {
                    arrived++;
                }
            }
        }
        net.advance(0.1f);
        while (server.receive(buffer, from) >= 0) {
            arrived++;
        }
        float micros = (System.nanoTime() - start) / 1000.0f / rounds;
        check("Verschluesselt: schnell genug", micros < 30.0f && arrived == rounds,
                micros + " us je Paket (ver- und entschluesseln), " + arrived + " angekommen");
    }

    static void wertung() {
        Rating strong = new Rating(1700, 60);
        Rating weak = new Rating(1400, 60);
        Rating win = weak.after(strong, 1.0f);
        Rating loss = strong.after(weak, 0.0f);
        check("Wertung: Sieg gegen Staerkere bringt viel", win.value - weak.value > 15.0f, win.value + "");
        check("Wertung: Niederlage gegen Schwaechere kostet", loss.value < strong.value, loss.value + "");
        Rating fresh = new Rating().after(new Rating(), 1.0f);
        check("Wertung: neue Spieler bewegen sich schnell, Unsicherheit sinkt",
                fresh.value > 1600 && fresh.deviation < Rating.START_DEVIATION, fresh.value + " +- " + fresh.deviation);
    }

    static final class Player {
        final String name;
        final NetStack stack;
        final Matchmaker matchmaker;
        final List<Matchmaker.Found> found = new ArrayList<>();
        final List<String> problems = new ArrayList<>();
        NetServer server;
        Gate gate;
        NetClient client;
        NetStack home;
        String hosted;

        Player(SimulatedNetwork net, Transport raw, String name, OnlineConfig config, SocketAddress master) {
            this.name = name;
            this.stack = new NetStack(raw, Identity.create()).clock(net::time);
            this.matchmaker = new Matchmaker(stack, config, name, master).events(new Matchmaker.Events() {
                @Override
                public void found(Matchmaker m, Matchmaker.Found f) {
                    found.add(f);
                }

                @Override
                public void problem(Matchmaker m, String text) {
                    problems.add(text);
                }

                @Override
                public void hostMatch(Matchmaker m, String match, String mode, int players, int team) {
                    hosted = match;
                }

                @Override
                public void reserve(Matchmaker m, String match, String mode, int players) {
                    gate.match = match;
                    m.reserved(match);
                }
            });
        }

        void serve(OnlineConfig config, boolean open) {
            gate = new Gate(config.masterSignKey, stack.identity());
            gate.open = open;
            stack.secure.serving(true).admission(gate);
            server = new NetServer(stack.game()).simulation(new Walker(Solids.NONE));
        }

        void join(SimulatedNetwork net, SocketAddress address) {
            client = new NetClient(stack.game(), address, name).simulation(new Walker(Solids.NONE));
        }

        void joinOwn(SimulatedNetwork net, String host, String router) {
            home = new NetStack(net.behindNat(host, 9, router, false), stack.identity()).clock(net::time);
            home.secure.trust(stack.raw.local(), stack.identity().publicKey());
            client = new NetClient(home.game(), stack.raw.local(), name).simulation(new Walker(Solids.NONE));
        }

        void update(float dt) {
            matchmaker.update(dt);
            if (server != null) {
                server.update(dt);
            }
            if (client != null) {
                client.update(dt, new Command());
            }
        }
    }

    static final class World {
        final SimulatedNetwork net = new SimulatedNetwork(9);
        final Identity masterId = Identity.create();
        final MasterServer master;
        final OnlineConfig config = new OnlineConfig();
        final SocketAddress masterAddress;
        final List<Player> players = new ArrayList<>();

        World() {
            net.latency = 0.06f;
            Transport raw = net.open("vermittlung", 7800);
            master = new MasterServer(raw, masterId).clock(net::time);
            masterAddress = raw.local();
            config.master = "vermittlung:7800";
            config.masterKey = masterId.publicKey();
            config.masterSignKey = masterId.signKey();
        }

        Player add(String name, String inside, String router, boolean symmetric) {
            Transport raw = router == null ? net.open(inside, 5000) : net.behindNat(inside, 5000, router, symmetric);
            Player player = new Player(net, raw, name, config, masterAddress);
            players.add(player);
            player.matchmaker.connect();
            return player;
        }

        void run(float seconds) {
            for (int i = 0; i < Math.round(seconds / 0.02f); i++) {
                net.advance(0.02f);
                master.update();
                for (Player player : new ArrayList<>(players)) {
                    player.update(0.02f);
                }
            }
        }
    }

    static void vermittlung(boolean symmetric) {
        World world = new World();
        String kind = symmetric ? "symmetrisches NAT" : "Heimrouter";
        Player host = world.add("Gastgeber", "192.168.1.10", "router-a", symmetric);
        Player guest = world.add("Gast", "192.168.2.20", "router-b", symmetric);
        world.run(1.0f);

        check("Vermittlung (" + kind + "): beide online", host.matchmaker.online() && guest.matchmaker.online(),
                host.matchmaker.message() + " / " + guest.matchmaker.message());

        host.serve(world.config, false);
        host.matchmaker.host("Abendrunde", "arena", "halle", 4, false, false, false, null);
        world.run(0.5f);
        guest.matchmaker.refresh("arena", "");
        world.run(0.5f);

        List<Matchmaker.Entry> list = guest.matchmaker.servers();
        check("Vermittlung (" + kind + "): Serverliste zeigt den Server", list.size() == 1 && list.get(0).name.equals("Abendrunde"),
                list.size() + "");

        if (list.isEmpty()) {
            return;
        }

        guest.matchmaker.join(list.get(0));
        world.run(0.5f);

        Matchmaker.Found found = guest.matchmaker.takeFound();

        if (found == null) {
            check("Vermittlung (" + kind + "): Verbindungsdaten erhalten", false, guest.problems.toString());
            return;
        }

        SocketAddress address = guest.matchmaker.connect(found);
        guest.join(world.net, address);
        world.run(5.0f);

        NatTransport.Route route = guest.stack.nat.route(address);
        check("Vermittlung (" + kind + "): verbunden " + (symmetric ? "ueber Weiterleitung" : "direkt durch den Router"),
                guest.client.connected() && route == (symmetric ? NatTransport.Route.RELAY : NatTransport.Route.DIRECT),
                guest.client.state() + ", Weg " + route + ", " + guest.stack.secure.state(address) + " " + guest.stack.secure.reason(address)
                + " Host: hs " + host.stack.secure.handshakes() + " ab " + host.stack.secure.refused() + " kaputt " + host.stack.secure.broken()
                + " Gast kaputt " + guest.stack.secure.broken());
        check("Vermittlung (" + kind + "): Server kennt den Spieler aus der Eintrittskarte",
                host.server.players().size() == 1 && host.gate.ticket(host.server.players().get(0).link.address) != null,
                host.server.players().size() + "");

        Player intruder = world.add("Ohne Karte", "192.168.3.30", null, false);
        intruder.join(world.net, found.address);
        world.run(3.0f);
        check("Vermittlung (" + kind + "): ohne Eintrittskarte kein Zutritt", !intruder.client.connected()
                && host.server.players().size() == 1, intruder.stack.secure.reason(found.address));
    }

    static void suche() {
        World world = new World();
        Player a = world.add("Ada", "10.0.0.1", "router-a", false);
        Player b = world.add("Bo", "10.0.0.2", "router-b", false);
        world.run(1.0f);

        a.matchmaker.search("duell", "", 1);
        b.matchmaker.search("duell", "", 1);
        world.run(1.5f);

        Player host = a.hosted != null ? a : b.hosted != null ? b : null;
        check("Spielersuche: Spiel gefunden, einer wird Gastgeber", host != null, a.problems + " " + b.problems);

        if (host == null) {
            return;
        }

        Player other = host == a ? b : a;
        host.serve(world.config, false);
        host.gate.match = host.hosted;
        host.matchmaker.host("Duell", "duell", "-", 2, false, false, false, host.hosted);
        world.run(1.0f);

        Matchmaker.Found own = host.matchmaker.takeFound();
        Matchmaker.Found theirs = other.matchmaker.takeFound();
        check("Spielersuche: beide bekommen ihr Spiel", own != null && own.local && theirs != null && theirs.match.equals(host.hosted),
                own + " " + theirs);

        if (theirs == null) {
            return;
        }

        host.joinOwn(world.net, host == a ? "10.0.0.1" : "10.0.0.2", host == a ? "router-a" : "router-b");
        other.join(world.net, other.matchmaker.connect(theirs));
        world.run(4.0f);
        check("Spielersuche: beide im Spiel", host.client.connected() && other.client.connected()
                && host.server.players().size() == 2, host.server.players().size() + "");

        int before = other.matchmaker.rating();
        int winnerTeam = theirs.team;
        int[] scores = new int[2];
        scores[winnerTeam] = 3;
        host.matchmaker.result(host.hosted, scores);
        world.run(1.0f);
        check("Spielersuche: Ergebnis aendert die Wertung", other.matchmaker.rating() > before
                && host.matchmaker.rating() < before, before + " -> " + other.matchmaker.rating() + " / " + host.matchmaker.rating());
    }

    static void pool() {
        World world = new World();
        Player dedicated = world.add("Rechenzentrum", "server-1", null, false);
        world.run(0.5f);
        dedicated.serve(world.config, false);
        dedicated.matchmaker.host("Pool 1", "team", "halle", 4, false, true, true, null);

        List<Player> team = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            team.add(world.add("P" + i, "10.1.0." + i, "router-" + i, false));
        }
        world.run(1.0f);

        for (Player p : team) {
            p.matchmaker.search("team", "", 1);
        }
        world.run(1.5f);

        int connected = 0;
        List<Integer> teams = new ArrayList<>();

        for (Player p : team) {
            Matchmaker.Found f = p.matchmaker.takeFound();
            if (f != null) {
                teams.add(f.team);
                p.join(world.net, p.matchmaker.connect(f));
            }
        }
        world.run(4.0f);

        for (Player p : team) {
            if (p.client != null && p.client.connected()) {
                connected++;
            }
        }
        check("Pool-Server: reserviert, alle vier verbunden", connected == 4 && dedicated.server.players().size() == 4
                && dedicated.gate.match != null, connected + " / " + teams);
        check("Pool-Server: zwei Teams zu je zwei", teams.stream().filter(t -> t == 0).count() == 2
                && teams.stream().filter(t -> t == 1).count() == 2, teams.toString());
    }
}
