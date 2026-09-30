package com.example.engine.online;

import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;

public final class Matchmaker {
    public enum State { OFFLINE, CONNECTING, ONLINE, FAILED }

    public interface Events {
        default void found(Matchmaker matchmaker, Found found) {
        }

        default void reserve(Matchmaker matchmaker, String match, String mode, int players) {
        }

        default void hostMatch(Matchmaker matchmaker, String match, String mode, int players, int team) {
        }

        default void guest(Matchmaker matchmaker, SocketAddress guest, String playerId, String name, int team) {
        }

        default void problem(Matchmaker matchmaker, String text) {
        }
    }

    public static final class Found {
        public final String match;
        public final SocketAddress address;
        public final byte[] key;
        public final byte[] ticket;
        public final int team;
        public final boolean local;
        final long token;
        final List<SocketAddress> candidates;

        Found(String match, SocketAddress address, byte[] key, byte[] ticket, int team, boolean local, long token,
              List<SocketAddress> candidates) {
            this.match = match;
            this.address = address;
            this.key = key;
            this.ticket = ticket;
            this.team = team;
            this.local = local;
            this.token = token;
            this.candidates = candidates;
        }
    }

    public static final class Entry {
        public final String id;
        public final String name;
        public final String mode;
        public final String map;
        public final int players;
        public final int max;
        public final String region;
        public final SocketAddress address;
        public final byte[] key;
        public final boolean password;
        public final boolean dedicated;
        float ping = -1.0f;

        Entry(String[] f) {
            id = f[1];
            name = f[2];
            mode = f[3];
            map = f[4];
            players = Fields.whole(f[5], 0);
            max = Fields.whole(f[6], 0);
            region = f[7];
            address = Fields.address(f[8]);
            key = Crypto.unhex(f[9]);
            password = f[10].equals("1");
            dedicated = f[11].equals("1");
        }

        public float ping() {
            return ping;
        }

        public boolean full() {
            return players >= max;
        }
    }

    public float retry = 5.0f;

    private final NetStack stack;
    private final OnlineConfig config;
    private final Messenger messenger;
    private final SocketAddress master;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> incoming = new ArrayList<>();
    private final List<Found> founds = new ArrayList<>();

    private Events events = new Events() {
    };
    private String name;
    private State state = State.OFFLINE;
    private String message = "";
    private String playerId = "";
    private int rating;
    private int games;
    private String publicAddress = "";
    private double time;
    private double failedAt = -100.0;
    private boolean listed;
    private boolean listing;
    private String listingId = "";
    private String offer;
    private int players;
    private int sentPlayers = -1;
    private double heartbeat;
    private boolean searching;
    private int waited;
    private int queuedPlayers;

    public Matchmaker(NetStack stack, OnlineConfig config, String name) {
        this(stack, config, name, config.usable() ? config.masterAddress() : null);
    }

    public Matchmaker(NetStack stack, OnlineConfig config, String name, SocketAddress master) {
        this.stack = stack;
        this.config = config;
        this.name = Fields.name(name, "Spieler", 24);
        this.messenger = new Messenger(stack.master(), Mux.MASTER);
        this.master = master;

        if (master == null) {
            message = config.usable() ? "Vermittlung nicht erreichbar: " + config.master : "keine Vermittlung eingestellt";
        } else {
            stack.secure.trust(master, config.masterKey);
        }
    }

    public Matchmaker events(Events events) {
        this.events = events == null ? new Events() {
        } : events;
        return this;
    }

    public NetStack stack() {
        return stack;
    }

    public SocketAddress master() {
        return master;
    }

    public State state() {
        return state;
    }

    public boolean online() {
        return state == State.ONLINE;
    }

    public String message() {
        return message;
    }

    public String playerId() {
        return playerId;
    }

    public int rating() {
        return rating;
    }

    public int games() {
        return games;
    }

    public String publicAddress() {
        return publicAddress;
    }

    public boolean searching() {
        return searching;
    }

    public int waited() {
        return waited;
    }

    public int queued() {
        return queuedPlayers;
    }

    public String listingId() {
        return listingId;
    }

    public List<Entry> servers() {
        return entries;
    }

    public void connect() {
        if (master == null || state == State.CONNECTING || state == State.ONLINE) {
            return;
        }

        state = State.CONNECTING;
        message = "verbinde mit der Vermittlung ...";
        messenger.forget(master);
        stack.secure.forget(master);
        send(Fields.join("hallo", name, MasterServer.VERSION, Fields.addresses(stack.locals())));
    }

    public void disconnect() {
        state = State.OFFLINE;
        messenger.forget(master);
        searching = false;
        listing = false;
    }

    public void refresh(String mode, String region) {
        incoming.clear();
        send(Fields.join("liste", mode == null ? "" : mode, region == null ? "" : region));
    }

    public void join(Entry entry) {
        send(Fields.join("beitreten", entry.id));
    }

    public void search(String mode, String party, int partySize) {
        searching = true;
        waited = 0;
        send(Fields.join("suche", mode, config.region, party == null || party.isBlank() ? "-" : party, Math.max(1, partySize)));
    }

    public void cancel() {
        if (searching) {
            searching = false;
            send("abbrechen");
        }
    }

    public void host(String serverName, String mode, String map, int max, boolean password, boolean dedicated,
                     boolean pool, String match) {
        offer = Fields.join("anbieten", serverName, mode, map, max, config.region, password ? 1 : 0, dedicated ? 1 : 0,
                pool ? 1 : 0, match == null ? "-" : match);
        listing = true;
        sentPlayers = -1;
        send(offer);
    }

    public void players(int count) {
        players = count;
    }

    public void unhost() {
        if (listing) {
            listing = false;
            listed = false;
            listingId = "";
            send("zurueckziehen");
        }
    }

    public void reserved(String match) {
        send(Fields.join("reserviert", match));
    }

    public void result(String match, int... teamScores) {
        StringBuilder scores = new StringBuilder();

        for (int i = 0; i < teamScores.length; i++) {
            scores.append(i > 0 ? "," : "").append(teamScores[i]);
        }
        send(Fields.join("ergebnis", match, scores));
    }

    public SocketAddress connect(Found found) {
        return found.local ? null : stack.prepare(found, master);
    }

    public Found takeFound() {
        return founds.isEmpty() ? null : founds.remove(0);
    }

    public void update(float dt) {
        time += dt;

        if (master == null) {
            return;
        }

        if (state == State.FAILED && time - failedAt > retry && (listing || searching)) {
            state = State.OFFLINE;
            connect();
        }

        List<SocketAddress> lost = messenger.update(time, this::message);

        if (lost.contains(master) && state != State.OFFLINE) {
            fail("Verbindung zur Vermittlung verloren");
        }
        if (state == State.CONNECTING && stack.secure.state(master) == SecureTransport.State.FAILED) {
            fail("Vermittlung antwortet nicht (" + stack.secure.reason(master) + ")");
            messenger.forget(master);
        }

        if (listing && listed && (players != sentPlayers || time - heartbeat > 5.0)) {
            heartbeat = time;
            sentPlayers = players;
            send(Fields.join("stand", players));
        }

        for (Entry entry : entries) {
            if (entry.ping < 0.0f && entry.address != null) {
                NatTransport.Answer answer = stack.nat.answer(entry.address);

                if (answer != null) {
                    entry.ping = answer.ping;
                }
            }
        }
    }

    private void send(String text) {
        if (master != null) {
            if (state == State.OFFLINE && !text.startsWith("hallo")) {
                connect();
            }
            messenger.send(master, text, time);
        }
    }

    private void fail(String reason) {
        state = State.FAILED;
        message = reason;
        failedAt = time;
        listed = false;
        events.problem(this, reason);
    }

    private void message(SocketAddress from, String text) {
        if (!from.equals(master)) {
            return;
        }

        String[] f = Fields.split(text, 12);

        switch (f[0]) {
            case "willkommen" -> {
                state = State.ONLINE;
                playerId = f[1];
                rating = Fields.whole(f[2], 1500);
                games = Fields.whole(f[3], 0);
                publicAddress = f[4];
                message = "online";

                if (listing && offer != null) {
                    messenger.send(master, offer, time);
                }
            }
            case "server" -> incoming.add(new Entry(f));
            case "liste-ende" -> {
                entries.clear();
                entries.addAll(incoming);
                incoming.clear();

                for (Entry entry : entries) {
                    if (entry.address != null && entry.dedicated) {
                        stack.nat.query(entry.address);
                    }
                }
            }
            case "angeboten" -> {
                listed = true;
                listingId = f[1];
            }
            case "warte" -> {
                waited = Fields.whole(f[1], 0);
                queuedPlayers = Fields.whole(f[2], 0);
            }
            case "abgebrochen" -> searching = false;
            case "verbinde", "spiel" -> found(f);
            case "gast" -> guest(f);
            case "reservieren" -> events.reserve(this, f[1], f[2], Fields.whole(f[3], 0));
            case "gastgeber" -> {
                searching = false;
                events.hostMatch(this, f[1], f[2], Fields.whole(f[3], 0), Fields.whole(f[4], 0));
            }
            case "wertung" -> {
                rating = Fields.whole(f[1], rating);
                games = Fields.whole(f[2], games);
            }
            case "fehler", "hinweis" -> {
                message = f[1];
                events.problem(this, f[1]);
            }
            default -> {
            }
        }
    }

    private void found(String[] f) {
        searching = false;
        boolean local = f[2].equals("lokal");
        Found found = new Found(f[1], local ? null : Fields.address(f[2]), Crypto.unhex(f[3]),
                f[6].equals("-") ? null : Crypto.unhex(f[6]), Fields.whole(f[7], -1), local,
                Fields.wholeLong(f[4], 0L), Fields.addresses(f[5]));
        founds.add(found);
        events.found(this, found);
    }

    private void guest(String[] f) {
        SocketAddress guest = Fields.address(f[1]);
        long token = Fields.wholeLong(f[2], 0L);

        if (guest == null || token == 0L) {
            return;
        }

        stack.nat.introduce(guest, Fields.addresses(f[3]), master, token);
        events.guest(this, guest, f[4], f[5], Fields.whole(f[6], -1));
    }
}
