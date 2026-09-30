package com.example.engine.online;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

import com.example.engine.database.Database;
import com.example.engine.database.Row;
import com.example.engine.database.Table;
import com.example.engine.netcode.Transport;
import com.example.engine.netcode.UdpTransport;

public final class MasterServer {
    public static final int PORT = 7800;
    public static final String VERSION = "1";

    public static final class Mode {
        public final String name;
        public final int teams;
        public final int size;
        public final int minimum;
        public final boolean playerHost;

        public Mode(String name, int teams, int size, int minimum, boolean playerHost) {
            this.name = name;
            this.teams = Math.max(1, teams);
            this.size = Math.max(1, size);
            this.minimum = Math.max(1, Math.min(minimum, this.teams * this.size));
            this.playerHost = playerHost;
        }

        int players() {
            return teams * size;
        }
    }

    public float queueStep = 0.5f;
    public float ticketSeconds = 120.0f;
    public float reserveTimeout = 6.0f;
    public float hostTimeout = 15.0f;
    public float regionWait = 30.0f;
    public float fillWait = 20.0f;
    public float windowStart = 100.0f;
    public float windowGrowth = 25.0f;
    public float windowMax = 1000.0f;

    private final Identity identity;
    private final Relay relay;
    private final SecureTransport secure;
    private final Messenger messenger;
    private final Map<SocketAddress, Client> clients = new HashMap<>();
    private final Map<String, Listing> listings = new LinkedHashMap<>();
    private final List<Queued> queue = new ArrayList<>();
    private final Map<String, Match> matches = new HashMap<>();
    private final Map<String, Mode> modes = new LinkedHashMap<>();
    private final Database database = new Database();
    private final Map<String, Row> byId = new HashMap<>();
    private Table players;

    private Path databaseFile;
    private DoubleSupplier clock = () -> System.nanoTime() / 1.0e9;
    private double time;
    private double queueTimer;
    private double waitTimer;
    private double saveTimer;
    private boolean dirty;
    private int formed;

    private static final class Client {
        SocketAddress address;
        String id;
        byte[] key;
        String name;
        List<SocketAddress> locals = new ArrayList<>();
        Row row;
        Listing listing;
    }

    private static final class Listing {
        String id;
        Client owner;
        String name;
        String mode;
        String map;
        String region;
        int players;
        int max;
        boolean password;
        boolean dedicated;
        boolean pool;
        Match match;
    }

    private static final class Queued {
        Client client;
        String mode;
        String region;
        String party;
        int partySize;
        double since;
    }

    private static final class Unit {
        final List<Queued> members = new ArrayList<>();
        float rating;
        double since;
        String region;
        int team = -1;

        int size() {
            return members.size();
        }
    }

    private static final class Match {
        String id;
        Mode mode;
        final List<Queued> players = new ArrayList<>();
        final Map<String, Integer> teams = new HashMap<>();
        Listing server;
        Client host;
        boolean placed;
        double started;
    }

    public MasterServer(Transport raw, Identity identity) {
        this.identity = identity;
        this.relay = new Relay(raw);
        this.secure = new SecureTransport(relay, identity).serving(true);
        this.messenger = new Messenger(secure, Mux.MASTER);
        table();
        mode(new Mode("arena", 1, 4, 1, true));
        mode(new Mode("duell", 2, 1, 2, true));
        mode(new Mode("team", 2, 2, 4, true));
    }

    public MasterServer clock(DoubleSupplier clock) {
        this.clock = clock;
        relay.clock(clock);
        secure.clock(clock);
        return this;
    }

    public MasterServer mode(Mode mode) {
        modes.put(mode.name, mode);
        return this;
    }

    public MasterServer clearModes() {
        modes.clear();
        return this;
    }

    public MasterServer database(Path file) {
        databaseFile = file;

        if (file != null && Files.isRegularFile(file)) {
            database.load(file);
            table();
        }
        return this;
    }

    private void table() {
        players = database.table("spieler", "id", "name", "wertung", "abweichung", "spiele", "siege", "zuletzt");
        byId.clear();

        for (Row row : players.rows()) {
            byId.put(row.text("id"), row);
        }
    }

    public Identity identity() {
        return identity;
    }

    public int clients() {
        return clients.size();
    }

    public int listings() {
        return listings.size();
    }

    public int queued() {
        return queue.size();
    }

    public int matchesFormed() {
        return formed;
    }

    public int relays() {
        return relay.pairs();
    }

    public long relayed() {
        return relay.forwarded();
    }

    public Rating rating(String playerId) {
        Row row = byId.get(playerId);
        return row == null ? new Rating() : new Rating(row.number("wertung"), row.number("abweichung"));
    }

    public void update() {
        time = clock.getAsDouble();

        for (SocketAddress gone : messenger.update(time, this::message)) {
            leave(clients.remove(gone));
            secure.forget(gone);
        }

        if (time - queueTimer >= queueStep) {
            queueTimer = time;
            timeouts();
            matchmake();
        }
        if (time - waitTimer >= 2.0) {
            waitTimer = time;

            for (Queued q : queue) {
                send(q.client, Fields.join("warte", (int) (time - q.since), count(q.mode)));
            }
        }
        if (dirty && time - saveTimer >= 30.0) {
            save();
        }
    }

    public void save() {
        saveTimer = time;
        dirty = false;

        if (databaseFile != null) {
            database.save(databaseFile);
        }
    }

    public void close() {
        save();
        secure.close();
    }

    private void send(Client client, String text) {
        if (client != null) {
            messenger.send(client.address, text, time);
        }
    }

    private void message(SocketAddress from, String text) {
        String[] f = Fields.split(text, 10);
        Client client = clients.get(from);

        if (!f[0].equals("hallo") && client == null) {
            messenger.send(from, Fields.join("fehler", "zuerst anmelden"), time);
            return;
        }

        switch (f[0]) {
            case "hallo" -> hello(from, f);
            case "liste" -> list(client, f[1], f[2]);
            case "anbieten" -> offer(client, f);
            case "stand" -> {
                if (client.listing != null) {
                    client.listing.players = Math.max(0, Fields.whole(f[1], 0));
                }
            }
            case "zurueckziehen" -> withdraw(client);
            case "beitreten" -> join(client, f[1]);
            case "suche" -> search(client, f);
            case "abbrechen" -> {
                queue.removeIf(q -> q.client == client);
                send(client, "abgebrochen");
            }
            case "reserviert" -> reserved(client, f[1]);
            case "ergebnis" -> result(client, f[1], f[2]);
            default -> send(client, Fields.join("fehler", "unbekannt: " + f[0]));
        }
    }

    private void hello(SocketAddress from, String[] f) {
        if (!f[2].equals(VERSION)) {
            messenger.send(from, Fields.join("fehler", "Version " + f[2] + " passt nicht, Vermittlung hat " + VERSION), time);
            return;
        }

        byte[] key = secure.peerKey(from);

        if (key == null) {
            return;
        }

        String id = Identity.id(key);

        for (Client other : new ArrayList<>(clients.values())) {
            if (other.id.equals(id) && !other.address.equals(from)) {
                leave(clients.remove(other.address));
                messenger.forget(other.address);
            }
        }

        Client client = clients.get(from);

        if (client == null) {
            client = new Client();
            client.address = from;
            clients.put(from, client);
        }

        client.id = id;
        client.key = key;
        client.name = Fields.name(f[1], "Spieler", 24);
        client.locals = Fields.addresses(f[3]);
        client.row = byId.get(id);

        long today = System.currentTimeMillis() / 86_400_000L;

        if (client.row == null) {
            client.row = players.insert(id, client.name, Rating.START, Rating.START_DEVIATION, 0, 0, today);
            byId.put(id, client.row);
        } else {
            Rating aged = new Rating(client.row.number("wertung"), client.row.number("abweichung"))
                    .age(today - client.row.whole("zuletzt"));
            client.row.set("abweichung", aged.deviation).set("name", client.name).set("zuletzt", today);
        }
        dirty = true;

        send(client, Fields.join("willkommen", id, Math.round(client.row.number("wertung")), client.row.whole("spiele"),
                Fields.address(secure.real(from))));
    }

    private void list(Client client, String mode, String region) {
        int count = 0;

        for (Listing listing : listings.values()) {
            if (listing.pool || listing.match != null && !listing.dedicated) {
                continue;
            }
            if (!mode.isEmpty() && !mode.equals(listing.mode) || !region.isEmpty() && !region.equals(listing.region)) {
                continue;
            }
            if (count++ >= 60) {
                break;
            }

            send(client, Fields.join("server", listing.id, listing.name, listing.mode, listing.map, listing.players,
                    listing.max, listing.region, Fields.address(secure.real(listing.owner.address)),
                    Crypto.hex(listing.owner.key), listing.password ? 1 : 0, listing.dedicated ? 1 : 0));
        }
        send(client, Fields.join("liste-ende", Math.min(count, 60)));
    }

    private void offer(Client client, String[] f) {
        Listing listing = client.listing;

        if (listing == null) {
            listing = new Listing();

            do {
                listing.id = Crypto.hex(Crypto.random(4));
            } while (listings.containsKey(listing.id));

            listing.owner = client;
            client.listing = listing;
            listings.put(listing.id, listing);
        }

        listing.name = Fields.name(f[1], client.name, 40);
        listing.mode = Fields.name(f[2], "spiel", 24);
        listing.map = Fields.name(f[3], "-", 40);
        listing.max = Math.max(1, Math.min(Fields.whole(f[4], 8), 256));
        listing.region = Fields.name(f[5], "-", 12);
        listing.password = f[6].equals("1");
        listing.dedicated = f[7].equals("1");
        listing.pool = f[8].equals("1");
        send(client, Fields.join("angeboten", listing.id));

        Match match = matches.get(f[9]);

        if (match != null && match.host == client && !match.placed) {
            match.server = listing;
            listing.match = match;
            dispatch(match);
        }
    }

    private void withdraw(Client client) {
        Listing listing = client.listing;

        if (listing != null) {
            listings.remove(listing.id);
            client.listing = null;

            if (listing.match != null && !listing.match.placed) {
                requeue(listing.match);
            }
        }
    }

    private void join(Client client, String id) {
        Listing listing = listings.get(id);

        if (listing == null || listing.pool) {
            send(client, Fields.join("fehler", "Server nicht mehr da"));
            return;
        }
        if (listing.players >= listing.max) {
            send(client, Fields.join("fehler", "Server ist voll"));
            return;
        }
        if (listing.owner == client) {
            send(client, Fields.join("fehler", "das ist dein eigener Server"));
            return;
        }
        introduce(client, listing, listing.id, -1, "verbinde");
    }

    private void introduce(Client player, Listing listing, String matchId, int team, String kind) {
        Client owner = listing.owner;
        long token = Crypto.randomLong();
        SocketAddress playerReal = secure.real(player.address);
        SocketAddress ownerReal = secure.real(owner.address);

        relay.open(token, playerReal, ownerReal);

        Ticket ticket = new Ticket(matchId, player.id, player.name, team, Math.round(player.row.number("wertung")),
                player.key, owner.key, System.currentTimeMillis() / 1000L + (long) ticketSeconds);

        List<SocketAddress> ownerCandidates = new ArrayList<>(owner.locals);
        ownerCandidates.add(0, ownerReal);
        List<SocketAddress> playerCandidates = new ArrayList<>(player.locals);
        playerCandidates.add(0, playerReal);

        send(player, Fields.join(kind, matchId, Fields.address(ownerReal), Crypto.hex(owner.key), token,
                Fields.addresses(ownerCandidates), Crypto.hex(ticket.sign(identity)), team));
        send(owner, Fields.join("gast", Fields.address(playerReal), token, Fields.addresses(playerCandidates),
                player.id, player.name, team));
    }

    private void search(Client client, String[] f) {
        Mode mode = modes.get(f[1]);

        if (mode == null) {
            send(client, Fields.join("fehler", "Spielart '" + f[1] + "' gibt es hier nicht"));
            return;
        }

        queue.removeIf(q -> q.client == client);

        Queued q = new Queued();
        q.client = client;
        q.mode = mode.name;
        q.region = Fields.name(f[2], "-", 12);
        q.party = f[3].isEmpty() ? "-" : Fields.name(f[3], "-", 24);
        q.partySize = Math.max(1, Math.min(Fields.whole(f[4], 1), mode.size));
        q.since = time;
        queue.add(q);
        send(client, Fields.join("warte", 0, count(mode.name)));
    }

    private int count(String mode) {
        int n = 0;

        for (Queued q : queue) {
            if (q.mode.equals(mode)) {
                n++;
            }
        }
        return n;
    }

    private void matchmake() {
        for (Mode mode : modes.values()) {
            List<Unit> units = units(mode);

            if (units.isEmpty()) {
                continue;
            }

            units.sort(Comparator.comparingDouble(u -> u.since));
            List<Unit> used = new ArrayList<>();

            for (Unit anchor : units) {
                if (used.contains(anchor)) {
                    continue;
                }

                List<Unit> chosen = choose(mode, anchor, units, used);

                if (chosen != null && teams(mode, chosen)) {
                    used.addAll(chosen);
                    form(mode, chosen);
                }
            }
        }
    }

    private List<Unit> units(Mode mode) {
        List<Unit> units = new ArrayList<>();
        Map<String, Unit> parties = new HashMap<>();

        for (Queued q : queue) {
            if (!q.mode.equals(mode.name)) {
                continue;
            }

            Unit unit;

            if (q.partySize <= 1 || q.party.equals("-")) {
                unit = new Unit();
                units.add(unit);
            } else {
                unit = parties.get(q.party);

                if (unit == null) {
                    unit = new Unit();
                    parties.put(q.party, unit);
                }
                if (unit.size() >= q.partySize) {
                    continue;
                }
            }

            if (unit.members.isEmpty()) {
                unit.since = q.since;
                unit.region = q.region;
            }
            unit.members.add(q);
            unit.since = Math.min(unit.since, q.since);
        }

        for (Unit party : parties.values()) {
            if (party.size() >= party.members.get(0).partySize) {
                units.add(party);
            }
        }

        for (Unit unit : units) {
            float sum = 0.0f;

            for (Queued q : unit.members) {
                sum += q.client.row.number("wertung");
            }
            unit.rating = sum / unit.size();
        }
        return units;
    }

    private List<Unit> choose(Mode mode, Unit anchor, List<Unit> units, List<Unit> used) {
        double waited = time - anchor.since;
        float window = (float) Math.min(windowMax, windowStart + windowGrowth * waited);
        List<Unit> candidates = new ArrayList<>();

        for (Unit unit : units) {
            if (unit == anchor || used.contains(unit) || Math.abs(unit.rating - anchor.rating) > window) {
                continue;
            }

            boolean sameRegion = unit.region.equals(anchor.region);
            boolean patient = waited >= regionWait && time - unit.since >= regionWait;

            if (sameRegion || patient) {
                candidates.add(unit);
            }
        }

        candidates.sort(Comparator.comparingDouble(u -> Math.abs(u.rating - anchor.rating)));

        List<Unit> chosen = new ArrayList<>();
        chosen.add(anchor);
        int total = anchor.size();

        for (Unit unit : candidates) {
            if (total + unit.size() <= mode.players()) {
                chosen.add(unit);
                total += unit.size();
            }
            if (total == mode.players()) {
                return chosen;
            }
        }

        if (total >= mode.minimum && total < mode.players() && waited >= fillWait) {
            return chosen;
        }
        return total == mode.players() ? chosen : null;
    }

    private boolean teams(Mode mode, List<Unit> chosen) {
        List<Unit> order = new ArrayList<>(chosen);
        order.sort((a, b) -> a.size() != b.size() ? b.size() - a.size() : Float.compare(b.rating, a.rating));

        int[] filled = new int[mode.teams];
        float[] strength = new float[mode.teams];

        for (Unit unit : order) {
            int best = -1;

            for (int t = 0; t < mode.teams; t++) {
                if (filled[t] + unit.size() <= mode.size && (best < 0 || strength[t] < strength[best])) {
                    best = t;
                }
            }
            if (best < 0) {
                return false;
            }

            unit.team = best;
            filled[best] += unit.size();
            strength[best] += unit.rating * unit.size();
        }
        return true;
    }

    private void form(Mode mode, List<Unit> chosen) {
        Match match = new Match();
        match.id = "m" + Crypto.hex(Crypto.random(4));
        match.mode = mode;
        match.started = time;

        for (Unit unit : chosen) {
            for (Queued q : unit.members) {
                match.players.add(q);
                match.teams.put(q.client.id, unit.team);
                queue.remove(q);
            }
        }

        Listing server = freeServer(mode.name, chosen.get(0).region);

        if (server != null) {
            match.server = server;
            server.match = match;
            matches.put(match.id, match);
            formed++;
            send(server.owner, Fields.join("reservieren", match.id, mode.name, match.players.size()));
            return;
        }

        if (mode.playerHost) {
            Client host = chosen.get(0).members.get(0).client;
            match.host = host;
            matches.put(match.id, match);
            formed++;
            send(host, Fields.join("gastgeber", match.id, mode.name, match.players.size(), match.teams.get(host.id)));
            return;
        }

        for (Queued q : match.players) {
            queue.add(q);
            send(q.client, Fields.join("hinweis", "warte auf einen freien Server"));
        }
    }

    private Listing freeServer(String mode, String region) {
        Listing fallback = null;

        for (Listing listing : listings.values()) {
            if (!listing.pool || listing.match != null || listing.players > 0 || !listing.mode.equals(mode)) {
                continue;
            }
            if (listing.region.equals(region)) {
                return listing;
            }
            if (fallback == null) {
                fallback = listing;
            }
        }
        return fallback;
    }

    private void reserved(Client client, String id) {
        Match match = matches.get(id);

        if (match != null && match.server != null && match.server.owner == client && !match.placed) {
            dispatch(match);
        }
    }

    private void dispatch(Match match) {
        match.placed = true;

        for (Queued q : match.players) {
            int team = match.teams.getOrDefault(q.client.id, 0);

            if (q.client == match.server.owner) {
                send(q.client, Fields.join("spiel", match.id, "lokal", Crypto.hex(q.client.key), 0, "-", "-", team));
            } else {
                introduce(q.client, match.server, match.id, team, "spiel");
            }
        }
    }

    private void timeouts() {
        Iterator<Match> all = matches.values().iterator();
        List<Match> failed = new ArrayList<>();

        while (all.hasNext()) {
            Match match = all.next();
            double age = time - match.started;

            if (!match.placed && age > (match.host != null ? hostTimeout : reserveTimeout)) {
                failed.add(match);
                all.remove();
            } else if (match.placed && age > 4 * 3600.0) {
                if (match.server != null && match.server.match == match) {
                    match.server.match = null;
                }
                all.remove();
            }
        }

        for (Match match : failed) {
            if (match.server != null && match.server.match == match) {
                match.server.match = null;
            }
            requeue(match);
        }
    }

    private void requeue(Match match) {
        matches.remove(match.id);

        for (Queued q : match.players) {
            if (clients.containsValue(q.client) && !queue.contains(q)) {
                queue.add(q);
            }
        }
    }

    private void result(Client client, String id, String scores) {
        Match match = matches.get(id);

        if (match == null || match.server == null || match.server.owner != client) {
            send(client, Fields.join("fehler", "Ergebnis passt zu keinem Spiel"));
            return;
        }

        matches.remove(id);
        match.server.match = null;

        String[] part = scores.split(",");
        float[] score = new float[match.mode.teams];

        for (int i = 0; i < score.length && i < part.length; i++) {
            score[i] = Fields.whole(part[i], 0);
        }

        Map<Integer, List<Rating>> byTeam = new HashMap<>();

        for (Queued q : match.players) {
            byTeam.computeIfAbsent(match.teams.getOrDefault(q.client.id, 0), key -> new ArrayList<>())
                    .add(new Rating(q.client.row.number("wertung"), q.client.row.number("abweichung")));
        }

        for (Queued q : match.players) {
            Row row = q.client.row;
            int team = match.teams.getOrDefault(q.client.id, 0);
            row.set("spiele", row.whole("spiele") + 1);

            if (match.mode.teams < 2) {
                continue;
            }

            List<Rating> others = new ArrayList<>();
            float best = -Float.MAX_VALUE;

            for (Map.Entry<Integer, List<Rating>> entry : byTeam.entrySet()) {
                if (entry.getKey() != team) {
                    others.addAll(entry.getValue());
                    best = Math.max(best, score[Math.min(entry.getKey(), score.length - 1)]);
                }
            }

            float own = score[Math.min(team, score.length - 1)];
            float outcome = own > best ? 1.0f : own < best ? 0.0f : 0.5f;
            Rating updated = new Rating(row.number("wertung"), row.number("abweichung"))
                    .after(Rating.team(others.toArray(new Rating[0])), outcome);

            row.set("wertung", updated.value).set("abweichung", updated.deviation);

            if (outcome == 1.0f) {
                row.set("siege", row.whole("siege") + 1);
            }
            send(q.client, Fields.join("wertung", updated.shown(), row.whole("spiele")));
        }
        dirty = true;
    }

    private void leave(Client client) {
        if (client == null) {
            return;
        }

        queue.removeIf(q -> q.client == client);
        withdraw(client);
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Fields.whole(args[0], PORT) : PORT;
        Path folder = Paths.get(args.length > 1 ? args[1] : "vermittlung");
        Files.createDirectories(folder);

        Identity identity = Identity.load(folder.resolve("vermittlung.key"));
        UdpTransport udp = UdpTransport.open(port);

        if (udp == null) {
            System.err.println("Port " + port + " ist belegt");
            return;
        }

        MasterServer master = new MasterServer(udp, identity).database(folder.resolve("spieler.db"));
        Path config = folder.resolve("vermittlung.cfg");

        if (Files.isRegularFile(config)) {
            master.clearModes();

            for (String line : Files.readAllLines(config, StandardCharsets.UTF_8)) {
                String[] w = line.trim().split("\\s+");

                if (w.length >= 4 && w[0].equals("spielart")) {
                    int minimum = w.length >= 6 && w[4].equals("mindestens") ? Fields.whole(w[5], 1)
                            : Fields.whole(w[2], 1) * Fields.whole(w[3], 1);
                    master.mode(new Mode(w[1], Fields.whole(w[2], 1), Fields.whole(w[3], 1), minimum, line.contains("gastgeber")));
                }
            }
        }

        System.out.println("Vermittlung laeuft auf UDP-Port " + port);
        System.out.println("Fuer online.cfg im Spiel:");
        System.out.println("  vermittlung <oeffentliche-adresse>:" + port);
        System.out.println("  schluessel " + Crypto.hex(identity.publicKey()));
        System.out.println("  signatur " + Crypto.hex(identity.signKey()));
        System.out.println("Befehle: status, ende");

        Runtime.getRuntime().addShutdownHook(new Thread(master::save));

        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        boolean running = true;

        while (running) {
            master.update();

            if (console.ready()) {
                String command = console.readLine();

                if (command == null || command.trim().equals("ende")) {
                    running = false;
                } else if (command.trim().equals("status")) {
                    System.out.println(master.clients() + " verbunden, " + master.listings() + " Server, "
                            + master.queued() + " suchen, " + master.matchesFormed() + " Spiele vermittelt, "
                            + master.relays() + " Weiterleitungen");
                }
            }

            try {
                Thread.sleep(2);
            } catch (InterruptedException stop) {
                running = false;
            }
        }
        master.close();
    }
}
