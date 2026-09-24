package com.example;

import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.example.engine.netcode.BitReader;
import com.example.engine.netcode.BitWriter;
import com.example.engine.netcode.Command;
import com.example.engine.netcode.EntityState;
import com.example.engine.netcode.Forge;
import com.example.engine.netcode.Link;
import com.example.engine.netcode.NetClient;
import com.example.engine.netcode.NetPlayer;
import com.example.engine.netcode.NetServer;
import com.example.engine.netcode.Shot;
import com.example.engine.netcode.SimulatedNetwork;
import com.example.engine.netcode.Snapshot;
import com.example.engine.netcode.Solids;
import com.example.engine.netcode.Transport;
import com.example.engine.netcode.UdpTransport;
import com.example.engine.netcode.Walker;

import static com.example.Check.*;

public class NetcodeTest {
    static final float DT = 1 / 60f;

    public static void run() {
        bits();
        befehle();
        deltas();
        verbindung();
        stuecke();
        handschlag();
        vorhersage();
        abgleich();
        interpolation();
        ausgleich();
        datenmenge();
        tempohack();
        eingaben();
        faelschung();
        flut();
        rueckspulen();
        muell();
        zeitueberschreitung();
        udp();
        tempo();
    }

    static final class Rig {
        final SimulatedNetwork net;
        final Transport serverPort;
        final NetServer server;
        final List<NetClient> clients = new ArrayList<>();
        final List<Command> inputs = new ArrayList<>();
        final List<Transport> ports = new ArrayList<>();
        final List<String> left = new ArrayList<>();
        final List<String> cheats = new ArrayList<>();
        float clientSpeed = 1.0f;

        Rig(long seed, float latency, float jitter, float loss) {
            net = new SimulatedNetwork(seed);
            net.latency = latency;
            net.jitter = jitter;
            net.loss = loss;
            serverPort = net.open("server", 1);
            server = new NetServer(serverPort).simulation(new Walker(Solids.NONE));
            server.hitboxes.add(1, 0.4f, 1.8f);
            server.events(new NetServer.Events() {
                @Override
                public void left(NetServer s, NetPlayer p, String reason) {
                    left.add(p.name + ": " + reason);
                }

                @Override
                public void cheat(NetServer s, NetPlayer p, String what, float score) {
                    cheats.add(what);
                }
            });
        }

        NetClient join(String name) {
            Transport port = net.open(name, 2 + clients.size());
            NetClient client = new NetClient(port, serverPort.local(), name).simulation(new Walker(Solids.NONE));
            clients.add(client);
            inputs.add(new Command());
            ports.add(port);
            return client;
        }

        void run(float seconds) {
            for (float t = 0; t < seconds; t += DT) {
                frame();
            }
        }

        void frame() {
            net.advance(DT);
            server.update(DT);

            for (int i = 0; i < clients.size(); i++) {
                clients.get(i).update(DT * clientSpeed, inputs.get(i));
            }
        }

        boolean connect() {
            for (int i = 0; i < 300; i++) {
                frame();

                if (clients.stream().allMatch(NetClient::connected) && clients.stream().allMatch(c -> c.own() != null)) {
                    return true;
                }
            }
            return false;
        }
    }

    static void bits() {
        BitWriter out = new BitWriter(4);
        out.bits(5, 3).flag(true).varint(300).signed(-77).small(-3).small(1000).text("Grüße").bits(0xDEADBEEF, 32);
        byte[] data = out.finish();
        BitReader in = new BitReader(data, 0, data.length);
        boolean same = in.bits(3) == 5 && in.flag() && in.varint() == 300 && in.signed() == -77 && in.small() == -3
                && in.small() == 1000 && in.text().equals("Grüße") && in.bits(32) == 0xDEADBEEF && !in.broken();

        BitReader cut = new BitReader(data, 0, 3);
        cut.bits(3);
        cut.flag();
        cut.varint();
        cut.signed();
        cut.text();

        check("Netzcode: Bits hin und zurueck", same, data.length + " Bytes");
        check("Netzcode: abgeschnittenes Paket wird erkannt", cut.broken(), "");
    }

    static void befehle() {
        Command a = new Command();
        a.forward = 0.7f;
        a.right = -1.0f;
        a.yaw = 123.456f;
        a.pitch = -33.3f;
        a.buttons = Command.JUMP | Command.FIRE;
        a.viewTick = 1234.5f;
        a.quantize();

        Command b = new Command().set(a);
        b.viewTick += 1.0f;
        b.quantize();

        Command full = Forge.roundtrip(a, null);
        Command delta = Forge.roundtrip(b, a);


        check("Netzcode: Befehl bleibt gleich", near(full.forward, a.forward, 1e-6f) && near(full.yaw, a.yaw, 1e-4f)
                && near(full.pitch, a.pitch, 1e-4f) && full.buttons == a.buttons && near(full.viewTick, a.viewTick, 1e-4f), "");
        check("Netzcode: Befehl als Delta", near(delta.yaw, b.yaw, 1e-4f) && near(delta.viewTick, b.viewTick, 1e-4f)
                && delta.buttons == b.buttons, "");
    }

    static Snapshot crowd(int count, int tick, float shift) {
        Snapshot snap = new Snapshot();
        snap.tick = tick;

        for (int i = 0; i < count; i++) {
            EntityState e = new EntityState();
            e.id = i + 1;
            e.kind = i % 3;
            e.position(i * 1.5f + (i < 5 ? shift : 0.0f), 0.0f, i * 0.7f);
            e.vx = i < 5 ? 4.0f : 0.0f;
            e.health = 100;
            e.yaw = i * 10.0f;
            e.quantize();
            snap.entities.add(e);
        }
        return snap;
    }

    static void deltas() {
        Snapshot base = crowd(50, 10, 0.0f);
        Snapshot now = crowd(50, 12, 0.13f);
        now.entities.remove(20);
        EntityState fresh = new EntityState();
        fresh.id = 99;
        fresh.kind = 7;
        fresh.position(3, 4, 5);
        fresh.health = 42;
        now.entities.add(fresh);

        int full = Forge.encode(now, null);
        int delta = Forge.encode(now, base);
        Snapshot decoded = Forge.roundtrip(now, base);
        boolean same = decoded.entities.size() == now.entities.size();

        for (int i = 0; same && i < now.entities.size(); i++) {
            EntityState a = now.entities.get(i);
            EntityState b = decoded.entities.get(i);
            same = a.id == b.id && near(a.x, b.x, 0.002f) && near(a.z, b.z, 0.002f) && a.health == b.health && a.kind == b.kind;
        }

        check("Netzcode: Snapshot-Delta stimmt", same && decoded.find(21) == null && decoded.find(99).health == 42, "");
        check("Netzcode: Delta viel kleiner als voll", delta * 5 < full, delta + " statt " + full + " Bytes");
        check("Netzcode: nichts geaendert kostet fast nichts", Forge.encode(base, base) <= 1, Forge.encode(base, base) + " Byte");
    }

    static void verbindung() {
        Random random = new Random(1);
        Link a = Forge.link(0.0);
        Link b = Forge.link(0.0);
        List<byte[]> air = new ArrayList<>();
        List<String> got = new ArrayList<>();

        for (int i = 0; i < 40; i++) {
            a.reliable(("Nachricht " + i).getBytes());
        }

        double now = 0.0;

        for (int frame = 0; frame < 400; frame++) {
            now += 0.02;

            for (byte[] packet : air) {
                Forge.open(b, packet, now);
            }
            air.clear();

            byte[] payload = new byte[0];
            byte[] ab = Forge.packet(a, now, payload);
            byte[] ba = Forge.packet(b, now, payload);

            if (random.nextFloat() > 0.3f) {
                air.add(ab);
            }
            if (random.nextFloat() > 0.3f) {
                Forge.open(a, ba, now + 0.01);
            }

            byte[] message;

            while ((message = b.takeMessage()) != null) {
                got.add(new String(message));
            }
        }

        boolean ordered = got.size() == 40;

        for (int i = 0; ordered && i < 40; i++) {
            ordered = got.get(i).equals("Nachricht " + i);
        }

        check("Netzcode: zuverlaessige Nachrichten trotz 30 % Verlust", ordered && a.pending() == 0, got.size() + " von 40");
        check("Netzcode: Verlust wird geschaetzt", a.loss() > 0.1f && a.loss() < 0.6f, String.format(Locale.ROOT, "%.2f", a.loss()));
    }

    static void stuecke() {
        byte[] big = new byte[5000];
        new Random(2).nextBytes(big);
        List<byte[]> parts = Forge.split(big);
        byte[] whole = Forge.backwards(parts);

        check("Netzcode: grosse Pakete in Stuecken", parts.size() == 5 && whole != null && java.util.Arrays.equals(whole, big),
                parts.size() + " Stuecke");
    }

    static void handschlag() {
        Rig rig = new Rig(3, 0.1f, 0.0f, 0.2f);
        NetClient anna = rig.join("Anna");
        boolean up = rig.connect();

        rig.server.maxPlayers = 1;
        NetClient ben = rig.join("Ben");
        rig.run(1.0f);

        check("Netzcode: Verbindung trotz 20 % Verlust", up && anna.connected() && rig.server.players().size() == 1,
                anna.state() + ", Ping " + anna.ping() + " ms");
        check("Netzcode: voller Server lehnt ab", ben.state() == NetClient.State.DENIED && ben.reason().contains("voll"), ben.reason());
        check("Netzcode: Name kommt an", rig.server.players().get(0).name.equals("Anna"), "");
        check("Netzcode: Ping gemessen", anna.ping() > 80 && anna.ping() < 140, anna.ping() + " ms");
    }

    static void vorhersage() {
        Rig rig = new Rig(4, 0.15f, 0.0f, 0.0f);
        NetClient anna = rig.join("Anna");
        rig.connect();
        rig.run(0.5f);

        float startX = anna.own().x;
        rig.inputs.get(0).forward = 1.0f;
        rig.inputs.get(0).yaw = 0.0f;
        rig.frame();
        rig.frame();
        rig.frame();
        float moved = anna.own().x - startX;
        EntityState onServer = rig.server.entity(anna.ownId());
        float serverMoved = onServer.x - startX;

        rig.run(2.0f);
        rig.inputs.get(0).forward = 0.0f;
        rig.run(1.0f);

        EntityState confirmed = anna.confirmed();

        check("Netzcode: eigene Figur reagiert sofort", moved > 0.05f && serverMoved < 0.001f,
                String.format(Locale.ROOT, "Client %.3f m, Server %.3f m", moved, serverMoved));
        check("Netzcode: Vorhersage stimmt ohne Korrektur", anna.corrections() == 0,
                anna.corrections() + " Korrekturen");
        check("Netzcode: Server und Client sind gleich", near(confirmed.x, anna.own().x, 0.01f)
                && near(onServer.x, anna.own().x, 0.01f), confirmed.x + " / " + anna.own().x);
    }

    static void abgleich() {
        Rig rig = new Rig(5, 0.12f, 0.03f, 0.05f);
        NetClient anna = rig.join("Anna");
        rig.connect();
        rig.inputs.get(0).forward = 1.0f;
        rig.run(1.0f);

        EntityState body = rig.server.entity(anna.ownId());
        body.x += 2.0f;

        float biggest = 0.0f;
        float last = anna.own().x;

        for (int i = 0; i < 90; i++) {
            rig.frame();
            float x = anna.own().x;
            biggest = Math.max(biggest, x - last);
            last = x;
        }

        float gap = Math.abs(rig.server.entity(anna.ownId()).x - anna.own().x);
        float lag = anna.ping() / 1000.0f;

        check("Netzcode: Stoss vom Server wird uebernommen", anna.corrections() >= 1 && gap < 4.2f * lag + 0.3f,
                anna.corrections() + " Korrekturen, Abstand " + String.format(Locale.ROOT, "%.2f m", gap));
        check("Netzcode: Korrektur wird weich eingeblendet", biggest < 0.6f,
                String.format(Locale.ROOT, "groesster Schritt %.2f m je Bild", biggest));
    }

    static void interpolation() {
        Rig rig = new Rig(6, 0.1f, 0.03f, 0.05f);
        NetClient anna = rig.join("Anna");
        NetClient ben = rig.join("Ben");
        rig.connect();

        rig.inputs.get(0).forward = 1.0f;
        rig.run(1.0f);

        float worst = 0.0f;
        float last = Float.NaN;
        int seen = 0;

        for (int i = 0; i < 180; i++) {
            rig.frame();
            EntityState other = ben.view(anna.ownId());

            if (other != null) {
                if (!Float.isNaN(last)) {
                    worst = Math.max(worst, Math.abs(other.x - last));
                }
                last = other.x;
                seen++;
            }
        }

        float expected = 4.2f * DT;
        float delay = ben.delay();

        rig.net.loss = 1.0f;
        rig.run(0.2f);
        int guessing = ben.guessed();
        float before = ben.view(anna.ownId()).x;
        rig.run(0.5f);
        float after = ben.view(anna.ownId()).x;

        check("Netzcode: fremde Spieler gleiten ohne Ruckeln", seen == 180 && worst < expected * 1.6f,
                String.format(Locale.ROOT, "groesster Schritt %.3f m (Soll %.3f)", worst, expected));
        check("Netzcode: Puffer passt sich an", delay >= 0.05f && delay <= 0.25f,
                String.format(Locale.ROOT, "%.0f ms", delay * 1000.0f));
        check("Netzcode: bei Paketausfall kurz weiterrechnen, dann stehen", guessing >= 1 && after - before < 4.2f * 0.3f,
                String.format(Locale.ROOT, "%.2f m", after - before));
    }

    static void ausgleich() {
        Rig rig = new Rig(7, 0.2f, 0.0f, 0.0f);
        NetClient shooter = rig.join("Schuetze");
        NetClient target = rig.join("Ziel");
        rig.connect();

        EntityState moving = rig.server.entity(target.ownId());
        moving.position(10, 0, 0);
        EntityState gunman = rig.server.entity(shooter.ownId());
        gunman.position(0, 0, 0);
        rig.run(0.5f);

        rig.inputs.get(1).forward = 1.0f;
        rig.inputs.get(1).yaw = 90.0f;
        rig.run(1.0f);

        EntityState seen = shooter.view(target.ownId());
        EntityState me = shooter.own();
        float ex = me.x;
        float ey = me.y + 1.6f;
        float ez = me.z;
        float dx = seen.x - ex;
        float dy = seen.y + 1.0f - ey;
        float dz = seen.z - ez;

        Command fire = rig.inputs.get(0);
        fire.yaw = (float) Math.toDegrees(Math.atan2(dz, dx));
        fire.pitch = (float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        fire.buttons = Command.FIRE;

        Shot[] shots = new Shot[2];
        rig.server.events(new NetServer.Events() {
            @Override
            public void command(NetServer s, NetPlayer p, Command c) {
                if (p.id == shooter.ownId() && c.has(Command.FIRE) && shots[0] == null) {
                    double yaw = Math.toRadians(c.yaw);
                    double pitch = Math.toRadians(c.pitch);
                    float fx = (float) (Math.cos(yaw) * Math.cos(pitch));
                    float fy = (float) Math.sin(pitch);
                    float fz = (float) (Math.sin(yaw) * Math.cos(pitch));
                    EntityState body = p.entity;

                    shots[0] = s.hitscan(p, body.x, body.y + 1.6f, body.z, fx, fy, fz, 100.0f);
                    shots[1] = s.hitscanAt(p, s.tick(), body.x, body.y + 1.6f, body.z, fx, fy, fz, 100.0f);
                }
            }
        });

        rig.frame();
        fire.buttons = 0;
        rig.run(0.5f);

        check("Netzcode: Treffer mit Zeitausgleich", shots[0] != null && shots[0].entity == target.ownId(),
                shots[0] == null ? "kein Schuss" : String.format(Locale.ROOT, "zurueckgespult %.0f ms", shots[0].rewound * 1000.0f));
        check("Netzcode: ohne Ausgleich waere es vorbei", shots[1] != null && !shots[1].hit(), "");
    }

    static void datenmenge() {
        Rig rig = new Rig(8, 0.05f, 0.0f, 0.0f);

        for (int i = 0; i < 12; i++) {
            rig.join("P" + i);
        }
        rig.connect();

        for (int i = 0; i < 40; i++) {
            EntityState crate = rig.server.spawn(5);
            crate.position(i, 0, 20);
        }

        for (int i = 0; i < 12; i++) {
            rig.inputs.get(i).forward = i % 2 == 0 ? 1.0f : 0.0f;
            rig.inputs.get(i).yaw = i * 30.0f;
        }
        rig.run(3.0f);

        NetClient one = rig.clients.get(0);
        float perSecond = one.kilobytesIn();
        float upload = one.kilobytesOut();
        Snapshot all = new Snapshot();

        for (EntityState state : rig.server.entities()) {
            all.entities.add(state.copy());
        }
        int full = Forge.encode(all, null);

        check("Netzcode: Deltas sparen Daten", rig.server.averageSnapshot() * 3 < full,
                String.format(Locale.ROOT, "%.0f statt %d Bytes je Snapshot", rig.server.averageSnapshot(), full));
        check("Netzcode: Datenrate klein", perSecond < 12.0f && upload < 6.0f,
                String.format(Locale.ROOT, "%.1f KB/s herunter, %.1f KB/s hoch (52 Dinge, 30 Hz)", perSecond, upload));
    }

    static void tempohack() {
        Rig rig = new Rig(9, 0.05f, 0.0f, 0.0f);
        NetClient honest = rig.join("Ehrlich");
        NetClient cheat = rig.join("Schummler");
        rig.connect();

        rig.server.entity(honest.ownId()).position(0, 0, 0);
        rig.server.entity(cheat.ownId()).position(0, 0, 10);
        rig.run(0.5f);

        for (Command c : rig.inputs) {
            c.forward = 1.0f;
            c.yaw = 0.0f;
        }

        float honestStart = rig.server.entity(honest.ownId()).x;
        float cheatStart = rig.server.entity(cheat.ownId()).x;
        float honestRun = 0.0f;
        float cheatRun = 0.0f;

        for (float t = 0; t < 3.0f; t += DT) {
            rig.net.advance(DT);
            rig.server.update(DT);
            honest.update(DT, rig.inputs.get(0));
            cheat.update(DT * 2.0f, rig.inputs.get(1));

            EntityState body = rig.server.entity(cheat.ownId());

            if (body != null) {
                honestRun = rig.server.entity(honest.ownId()).x - honestStart;
                cheatRun = body.x - cheatStart;
            }
        }

        float burst = rig.server.antiCheat.maxBurst * 7.0f * DT;

        check("Netzcode: doppelte Geschwindigkeit bringt nichts", cheatRun < honestRun + burst,
                String.format(Locale.ROOT, "ehrlich %.1f m, Schummler %.1f m", honestRun, cheatRun));
        check("Netzcode: Tempo-Schummeln wird bemerkt", rig.cheats.contains("zu viele Befehle"), rig.cheats.size() + " Verwarnungen");
    }

    static void eingaben() {
        Rig rig = new Rig(10, 0.05f, 0.0f, 0.0f);
        NetClient anna = rig.join("Anna");
        rig.connect();

        int token = Forge.token(rig.server, anna.ownId());
        Forge evil = new Forge(rig.ports.get(0), rig.serverPort.local(), token).ahead(rig.server, anna.ownId());
        Command bad = new Command();
        bad.forward = Float.NaN;
        bad.right = 5.0f;
        bad.yaw = 10.0f;

        EntityState body = rig.server.entity(anna.ownId());
        float x = body.x;

        for (int i = 0; i < 12; i++) {
            Command c = new Command();
            c.forward = 1.0f;
            c.right = 1.0f;
            evil.commands(rig.net.time(), anna.sequence() + 1000 + i, c);
            rig.frame();
        }

        float step = Math.abs(rig.server.entity(anna.ownId()).x - x);

        check("Netzcode: schraege Eingabe wird begrenzt", step < 4.3f * 12 * DT + 0.2f, String.format(Locale.ROOT, "%.2f m", step));

        for (int i = 0; i < 40 && anna.connected(); i++) {
            evil.raw(badPacket(token, i));
            rig.frame();
        }

        check("Netzcode: kaputte Pakete fuehren zum Rauswurf", !anna.connected() && anna.reason().contains("Betrug"),
                anna.state() + " " + anna.reason());
    }

    static byte[] badPacket(int token, int salt) {
        BitWriter out = new BitWriter();
        out.bits(0xA6E9, 16).bits(5, 3).bits(token, 32);
        out.bits(salt + 5000, 16).bits(0xFFFF, 16).bits(0, 32).bits(0xFFFF, 16).varint(0);
        out.varint(0).bits(15, 4);
        return out.finish();
    }

    static void faelschung() {
        Rig rig = new Rig(11, 0.05f, 0.0f, 0.0f);
        NetClient anna = rig.join("Anna");
        rig.connect();

        Transport stranger = rig.net.open("fremd", 99);
        Forge spoof = new Forge(stranger, rig.serverPort.local(), 12345);
        Command push = new Command();
        push.forward = 1.0f;

        float x = rig.server.entity(anna.ownId()).x;

        for (int i = 0; i < 30; i++) {
            spoof.commands(rig.net.time(), 5000 + i, push);
            rig.frame();
        }

        check("Netzcode: fremde Pakete bewegen niemanden", near(rig.server.entity(anna.ownId()).x, x, 0.001f)
                && anna.connected() && rig.cheats.isEmpty(), "");
    }

    static void flut() {
        Rig rig = new Rig(12, 0.05f, 0.0f, 0.0f);
        NetClient anna = rig.join("Anna");
        rig.connect();

        int token = Forge.token(rig.server, anna.ownId());
        Forge evil = new Forge(rig.ports.get(0), rig.serverPort.local(), token).ahead(rig.server, anna.ownId());
        Command idle = new Command();

        for (int frame = 0; frame < 30; frame++) {
            for (int i = 0; i < 20; i++) {
                evil.commands(rig.net.time(), anna.sequence(), idle);
            }
            rig.frame();
        }

        check("Netzcode: Paketflut wird bemerkt", rig.cheats.contains("zu viele Pakete"), rig.cheats.size() + " Verwarnungen");
    }

    static void rueckspulen() {
        Rig rig = new Rig(13, 0.05f, 0.0f, 0.0f);
        NetClient anna = rig.join("Anna");
        rig.connect();
        rig.run(2.5f);

        int token = Forge.token(rig.server, anna.ownId());
        Forge evil = new Forge(rig.ports.get(0), rig.serverPort.local(), token).ahead(rig.server, anna.ownId());
        Command old = new Command();
        old.viewTick = rig.server.tick() - 100;

        int sent = rig.server.tick();
        evil.commands(rig.net.time(), anna.sequence() + 50, old);
        NetPlayer player = rig.server.player(anna.ownId());
        rig.run(0.2f);
        float worst = sent - player.viewTick();

        check("Netzcode: Rueckspulen ist begrenzt", rig.cheats.contains("Blick zu weit zurueck")
                && worst <= rig.server.antiCheat.maxRewind * 60 + 1, worst + " Ticks");
    }

    static void muell() {
        Rig rig = new Rig(14, 0.05f, 0.0f, 0.0f);
        rig.join("Anna");
        rig.connect();

        Transport noise = rig.net.open("laerm", 77);
        Random random = new Random(3);
        boolean survived = true;

        try {
            for (int i = 0; i < 2000; i++) {
                byte[] junk = new byte[2 + random.nextInt(1400)];
                random.nextBytes(junk);

                if (i % 3 == 0) {
                    junk[0] = (byte) 0xE9;
                    junk[1] = (byte) 0xA6;
                }
                noise.send(rig.serverPort.local(), junk, junk.length);

                if (i % 50 == 0) {
                    rig.frame();
                }
            }
            rig.run(0.5f);
        } catch (RuntimeException failure) {
            survived = false;
            failure.printStackTrace();
        }

        check("Netzcode: Server uebersteht 2000 Muellpakete", survived && rig.clients.get(0).connected()
                && rig.server.players().size() == 1, "");
    }

    static void zeitueberschreitung() {
        Rig rig = new Rig(15, 0.05f, 0.0f, 0.0f);
        NetClient anna = rig.join("Anna");
        rig.connect();
        rig.net.slow(rig.ports.get(0), 0.0f, 1.0f);
        rig.run(7.0f);

        check("Netzcode: stumme Spieler werden entfernt", rig.server.players().isEmpty()
                && rig.left.size() == 1 && rig.left.get(0).contains("Zeit"), rig.left.toString());
        check("Netzcode: Client merkt den Abbruch", anna.state() == NetClient.State.CLOSED, anna.reason());
    }

    static void udp() {
        UdpTransport port = UdpTransport.open(0);
        UdpTransport mine = UdpTransport.open(0);

        if (port == null || mine == null) {
            check("Netzcode: echtes UDP", false, "kein Anschluss");
            return;
        }

        NetServer server = new NetServer(port).simulation(new Walker(Solids.NONE));
        SocketAddress address = new java.net.InetSocketAddress("127.0.0.1", port.port());
        NetClient client = new NetClient(mine, address, "Echt").simulation(new Walker(Solids.NONE));
        Command walk = new Command();
        walk.forward = 1.0f;

        for (int i = 0; i < 200 && (client.own() == null || client.serverTick() < 60); i++) {
            server.update(DT);
            client.update(DT, walk);
            sleep(2);
        }

        boolean ok = client.connected() && client.own() != null;
        client.close();

        for (int i = 0; i < 20; i++) {
            server.update(DT);
            sleep(2);
        }

        check("Netzcode: echtes UDP auf dem Rechner", ok && server.players().isEmpty(),
                client.state() + ", " + client.serverTick() + " Ticks");
        server.close();
        mine.close();
    }

    static void tempo() {
        Rig rig = new Rig(16, 0.05f, 0.01f, 0.01f);

        for (int i = 0; i < 32; i++) {
            rig.join("P" + i);
        }
        rig.connect();

        for (int i = 0; i < 100; i++) {
            rig.server.spawn(5).position(i, 0, 30);
        }
        for (int i = 0; i < 32; i++) {
            rig.inputs.get(i).forward = 1.0f;
            rig.inputs.get(i).yaw = i * 11.0f;
        }
        rig.run(1.0f);

        long serverTime = 0;
        long clientTime = 0;

        for (int f = 0; f < 120; f++) {
            rig.net.advance(DT);
            long a = System.nanoTime();
            rig.server.update(DT);
            long b = System.nanoTime();

            for (int i = 0; i < 32; i++) {
                rig.clients.get(i).update(DT, rig.inputs.get(i));
            }
            long c = System.nanoTime();
            serverTime += b - a;
            clientTime += c - b;
        }

        float serverMs = serverTime / 120.0f / 1_000_000.0f;
        float clientMs = clientTime / 120.0f / 32.0f / 1_000_000.0f;

        check("Netzcode: Server mit 32 Spielern und 100 Dingen", serverMs < 3.0f,
                String.format(Locale.ROOT, "%.2f ms je Bild", serverMs));
        check("Netzcode: Client je Bild", clientMs < 0.5f, String.format(Locale.ROOT, "%.3f ms", clientMs));
    }
}
