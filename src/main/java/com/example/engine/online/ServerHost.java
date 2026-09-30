package com.example.engine.online;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.example.engine.netcode.NetPlayer;
import com.example.engine.netcode.NetServer;
import com.example.engine.voice.VoiceRelay;

public final class ServerHost {
    public interface Rules {
        void start(ServerHost host, NetServer server);

        default void reserved(ServerHost host, String match, String mode, int players) {
        }

        default void update(ServerHost host, float dt) {
        }

        default String status(ServerHost host) {
            return "";
        }

        default boolean command(ServerHost host, String line) {
            return false;
        }

        default void stop(ServerHost host) {
        }
    }

    public static final class Config {
        public String name = "AGEJ-Server";
        public int port = 7790;
        public int maxPlayers = 16;
        public String mode = "arena";
        public String map = "default";
        public String region = "";
        public boolean listed = true;
        public boolean pool;
        public boolean open = true;
        public String password = "";
        public boolean upnp;
        public int tickRate = 60;
        public String keyFile = "server.key";
        public final Map<String, String> values = new LinkedHashMap<>();

        public static Config load(Path file, String... args) {
            Config config = new Config();

            if (file != null && Files.isRegularFile(file)) {
                try {
                    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                        String trimmed = line.trim();

                        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                            int space = trimmed.indexOf(' ');
                            config.set(space < 0 ? trimmed : trimmed.substring(0, space),
                                    space < 0 ? "" : trimmed.substring(space + 1).trim());
                        }
                    }
                } catch (IOException failure) {
                    System.err.println("Serverdatei nicht lesbar: " + failure.getMessage());
                }
            }

            for (int i = 0; i < args.length; i++) {
                String arg = args[i];

                if (arg.startsWith("--")) {
                    String key = arg.substring(2);
                    int equals = key.indexOf('=');

                    if (equals > 0) {
                        config.set(key.substring(0, equals), key.substring(equals + 1));
                    } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        config.set(key, args[++i]);
                    } else {
                        config.set(key, "ja");
                    }
                }
            }
            return config;
        }

        public void set(String key, String value) {
            values.put(key, value);

            switch (key) {
                case "name" -> name = value;
                case "port" -> port = Fields.whole(value, port);
                case "spieler" -> maxPlayers = Math.max(1, Fields.whole(value, maxPlayers));
                case "spielart" -> mode = value;
                case "karte" -> map = value;
                case "region" -> region = value;
                case "liste" -> listed = yes(value);
                case "pool" -> pool = yes(value);
                case "offen" -> open = yes(value);
                case "passwort" -> password = value;
                case "upnp" -> upnp = yes(value);
                case "takt" -> tickRate = Math.max(10, Math.min(Fields.whole(value, tickRate), 240));
                case "schluessel" -> keyFile = value;
                default -> {
                }
            }
        }

        public String get(String key, String fallback) {
            return values.getOrDefault(key, fallback);
        }

        private static boolean yes(String value) {
            String v = value.toLowerCase(Locale.ROOT);
            return v.equals("ja") || v.equals("true") || v.equals("1") || v.equals("an");
        }
    }

    private final Config config;
    private final OnlineConfig online;
    private NetStack stack;
    private NetServer server;
    private VoiceRelay voice;
    private Gate gate;
    private Matchmaker matchmaker;
    private PortMapping mapping;
    private Rules rules;
    private String match;
    private volatile boolean running;
    private double uptime;

    public ServerHost(Config config, OnlineConfig online) {
        this.config = config;
        this.online = online;
    }

    public Config config() {
        return config;
    }

    public NetStack stack() {
        return stack;
    }

    public NetServer server() {
        return server;
    }

    public VoiceRelay voice() {
        return voice;
    }

    public Gate gate() {
        return gate;
    }

    public Matchmaker matchmaker() {
        return matchmaker;
    }

    public String match() {
        return match;
    }

    public Ticket ticket(NetPlayer player) {
        return gate == null ? null : gate.ticket(player.link.address);
    }

    public boolean start(Rules rules) {
        Identity identity = Identity.load(Paths.get(config.keyFile));
        return start(rules, NetStack.open(config.port, identity));
    }

    public boolean start(Rules rules, NetStack opened) {
        if (opened == null) {
            System.err.println("Port " + config.port + " ist belegt");
            return false;
        }

        this.rules = rules;
        this.stack = opened;
        gate = new Gate(online.masterSignKey, stack.identity());
        gate.open = config.open && !config.pool;
        gate.password = config.password;
        stack.secure.serving(true).admission(gate);
        stack.nat.info(this::info);

        server = new NetServer(stack.game());
        server.tickRate = config.tickRate;
        server.maxPlayers = config.maxPlayers;
        voice = new VoiceRelay(stack.voice(), server);
        rules.start(this, server);

        if (!config.region.isEmpty()) {
            online.region = config.region;
        }
        if (online.usable() && (config.listed || config.pool)) {
            matchmaker = new Matchmaker(stack, online, config.name).events(new Matchmaker.Events() {
                @Override
                public void reserve(Matchmaker m, String id, String mode, int players) {
                    match = id;
                    gate.match = id;
                    rules.reserved(ServerHost.this, id, mode, players);
                    m.reserved(id);
                    System.out.println("Reserviert fuer Spiel " + id + " (" + players + " Spieler)");
                }

                @Override
                public void problem(Matchmaker m, String text) {
                    System.out.println("Vermittlung: " + text);
                }
            });
            matchmaker.host(config.name, config.mode, config.map, config.maxPlayers, !config.password.isEmpty(), true,
                    config.pool, null);
        }

        if (config.upnp) {
            mapping = PortMapping.open(stack.port(), config.name);
        }

        running = true;
        System.out.println("Server '" + config.name + "' laeuft auf UDP-Port " + stack.port() + " (Schluessel "
                + Crypto.hex(stack.identity().publicKey()) + ")");
        return true;
    }

    public void update(float dt) {
        uptime += dt;
        server.update(dt);
        voice.update();
        rules.update(this, dt);

        if (matchmaker != null) {
            matchmaker.players(server.players().size());
            matchmaker.update(dt);
        }
    }

    public void finish(int... teamScores) {
        if (matchmaker != null && match != null) {
            matchmaker.result(match, teamScores);
        }
        match = null;
        gate.match = null;
    }

    public void stop() {
        if (!running) {
            return;
        }

        running = false;
        rules.stop(this);

        if (matchmaker != null) {
            matchmaker.unhost();
            matchmaker.update(0.05f);
        }
        if (mapping != null) {
            mapping.close();
        }
        server.close();
    }

    public String status() {
        StringBuilder text = new StringBuilder();
        text.append(config.name).append(": ").append(server.players().size()).append('/').append(config.maxPlayers)
                .append(" Spieler, Laufzeit ").append((int) uptime).append(" s");

        if (matchmaker != null) {
            text.append(", Vermittlung ").append(matchmaker.state());
        }
        if (mapping != null) {
            text.append(", Router ").append(mapping.state()).append(' ').append(mapping.externalAddress());
        }
        if (match != null) {
            text.append(", Spiel ").append(match);
        }

        for (NetPlayer player : server.players()) {
            text.append("\n  ").append(player.id).append(' ').append(player.name).append("  ")
                    .append(Math.round(player.link.rtt() * 1000.0)).append(" ms");
        }

        String extra = rules.status(this);
        return extra.isEmpty() ? text.toString() : text + "\n" + extra;
    }

    public void command(String line) {
        String trimmed = line.trim();
        String[] word = trimmed.split("\\s+", 2);

        switch (word[0]) {
            case "status" -> System.out.println(status());
            case "ende", "stop" -> running = false;
            case "sage" -> {
                if (word.length > 1) {
                    server.broadcast("nachricht|" + word[1]);
                }
            }
            case "raus" -> {
                for (NetPlayer player : server.players()) {
                    if (word.length > 1 && (player.name.equalsIgnoreCase(word[1]) || String.valueOf(player.id).equals(word[1]))) {
                        server.kick(player, "vom Server entfernt");
                        break;
                    }
                }
            }
            default -> {
                if (!rules.command(this, trimmed) && !trimmed.isEmpty()) {
                    System.out.println("Befehle: status, sage <text>, raus <name>, ende");
                }
            }
        }
    }

    public void run(Rules rules) {
        if (!start(rules)) {
            return;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        float step = 1.0f / config.tickRate;
        long next = System.nanoTime();
        long last = next;

        while (running) {
            long now = System.nanoTime();
            float dt = Math.min((now - last) / 1.0e9f, 0.25f);
            last = now;
            update(dt);

            try {
                if (console.ready()) {
                    String line = console.readLine();

                    if (line == null) {
                        running = false;
                    } else {
                        command(line);
                    }
                }
            } catch (IOException ignored) {
                running = false;
            }

            next += (long) (step * 1.0e9);
            long wait = next - System.nanoTime();

            if (wait > 0) {
                try {
                    Thread.sleep(wait / 1_000_000L, (int) (wait % 1_000_000L));
                } catch (InterruptedException stop) {
                    running = false;
                }
            } else if (wait < -500_000_000L) {
                next = System.nanoTime();
            }
        }
        stop();
    }

    private byte[] info() {
        return Fields.join(config.name, config.mode, config.map, server.players().size(), config.maxPlayers,
                config.password.isEmpty() ? 0 : 1).getBytes(StandardCharsets.UTF_8);
    }

    public boolean running() {
        return running;
    }
}
