package com.example.night;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class Match {
    public enum Phase { LOBBY, HUNT, WIPED, SURVIVED, OVER }

    public static final float NIGHT_SECONDS = 15.0f * 60.0f;
    public static final int ATTEMPTS = 3;
    public static final int MAX_PLAYERS = 4;
    public static final float PAUSE_SECONDS = 6.0f;

    private final Map<String, Participant> players = new LinkedHashMap<>();
    private final Random random;

    private Phase phase = Phase.LOBBY;
    private String monsterId = "";
    private String mapName = "dorf";
    private float left = NIGHT_SECONDS;
    private float pause;
    private int attempt = 1;
    private String lastMonster = "";

    public Match() {
        this(new Random());
    }

    public Match(Random random) {
        this.random = random;
    }

    public Participant join(String id, String name) {
        Participant known = players.get(id);

        if (known != null) {
            known.name = name;
            return known;
        }

        if (players.size() >= MAX_PLAYERS) {
            return null;
        }

        Participant fresh = new Participant(id, name);

        players.put(id, fresh);
        return fresh;
    }

    public void leave(String id) {
        players.remove(id);

        if (id.equals(monsterId) && phase == Phase.HUNT) {
            pickMonster();
        }
    }

    public void keepOnly(List<String> ids) {
        players.keySet().removeIf(id -> !ids.contains(id));

        if (!monsterId.isEmpty() && !players.containsKey(monsterId) && phase == Phase.HUNT) {
            pickMonster();
        }
    }

    public List<Participant> players() {
        return new ArrayList<>(players.values());
    }

    public Participant player(String id) {
        return players.get(id);
    }

    public int count() {
        return players.size();
    }

    public boolean full() {
        return players.size() >= MAX_PLAYERS;
    }

    public List<Participant> survivors() {
        List<Participant> found = new ArrayList<>();

        for (Participant player : players.values()) {
            if (!player.monster()) {
                found.add(player);
            }
        }

        return found;
    }

    public int aliveCount() {
        int alive = 0;

        for (Participant player : survivors()) {
            if (player.alive) {
                alive++;
            }
        }

        return alive;
    }

    public Phase phase() {
        return phase;
    }

    public float left() {
        return Math.max(left, 0.0f);
    }

    public float pause() {
        return Math.max(pause, 0.0f);
    }

    public int attempt() {
        return attempt;
    }

    public String monsterId() {
        return monsterId;
    }

    public boolean isMonster(String id) {
        return !monsterId.isEmpty() && monsterId.equals(id);
    }

    public boolean huntedByComputer() {
        return monsterId.isEmpty();
    }

    public String map() {
        return mapName;
    }

    public Match map(String name) {
        if (phase == Phase.LOBBY && name != null && !name.isBlank()) {
            mapName = name.trim();
        }
        return this;
    }

    public boolean start() {
        if (phase != Phase.LOBBY || players.isEmpty()) {
            return false;
        }

        attempt = 1;
        beginNight();
        return true;
    }

    public void kill(String id) {
        Participant player = players.get(id);

        if (phase != Phase.HUNT || player == null || player.monster() || !player.alive) {
            return;
        }

        player.alive = false;

        if (aliveCount() == 0) {
            phase = Phase.WIPED;
            pause = PAUSE_SECONDS;
        }
    }

    public void update(float dt) {
        switch (phase) {
            case HUNT:
                left -= dt;

                if (left <= 0.0f) {
                    left = 0.0f;
                    phase = Phase.SURVIVED;
                    pause = PAUSE_SECONDS;
                }
                break;

            case WIPED:
                pause -= dt;

                if (pause <= 0.0f) {
                    if (attempt >= ATTEMPTS) {
                        phase = Phase.OVER;
                    } else {
                        attempt++;
                        beginNight();
                    }
                }
                break;

            case SURVIVED:
                pause -= dt;

                if (pause <= 0.0f) {
                    phase = Phase.OVER;
                }
                break;

            default:
                break;
        }
    }

    public void toLobby() {
        phase = Phase.LOBBY;
        monsterId = "";
        lastMonster = "";
        attempt = 1;
        left = NIGHT_SECONDS;
        pause = 0.0f;

        for (Participant player : players.values()) {
            player.alive = true;
            player.role = Role.SURVIVOR;
        }
    }

    public String write() {
        StringBuilder dead = new StringBuilder();

        for (Participant player : players.values()) {
            if (!player.alive) {
                dead.append(dead.length() == 0 ? "" : ",").append(player.id);
            }
        }

        return String.format(Locale.ROOT, "n %s %.1f %d %s %s %s %.1f",
                phase, left, attempt,
                monsterId.isEmpty() ? "-" : monsterId,
                mapName,
                dead.length() == 0 ? "-" : dead.toString(),
                pause);
    }

    public boolean read(String line) {
        String[] word = line.trim().split("\\s+");

        if (word.length < 7 || !word[0].equals("n")) {
            return false;
        }

        try {
            phase = Phase.valueOf(word[1]);
        } catch (IllegalArgumentException failure) {
            return false;
        }

        left = number(word[2]);
        attempt = (int) number(word[3]);
        monsterId = word[4].equals("-") ? "" : word[4];
        mapName = word[5];

        pause = word.length >= 8 ? number(word[7]) : 0.0f;

        List<String> dead = word[6].equals("-") ? List.of() : List.of(word[6].split(","));

        for (Participant player : players.values()) {
            player.alive = !dead.contains(player.id);
            player.role = isMonster(player.id) ? Role.MONSTER : Role.SURVIVOR;
        }

        return true;
    }

    private void beginNight() {
        left = NIGHT_SECONDS;
        pause = 0.0f;
        phase = Phase.HUNT;

        for (Participant player : players.values()) {
            player.alive = true;
            player.role = Role.SURVIVOR;
        }

        pickMonster();
    }

    private void pickMonster() {
        monsterId = "";

        List<Participant> all = players();

        for (Participant player : all) {
            player.role = Role.SURVIVOR;
        }

        if (all.size() < 2) {
            return;
        }

        List<Participant> pool = new ArrayList<>();

        for (Participant player : all) {
            if (!player.id.equals(lastMonster)) {
                pool.add(player);
            }
        }

        if (pool.isEmpty()) {
            pool = all;
        }

        Participant chosen = pool.get(random.nextInt(pool.size()));

        chosen.role = Role.MONSTER;
        chosen.alive = true;
        monsterId = chosen.id;
        lastMonster = chosen.id;
    }

    private static float number(String text) {
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException failure) {
            return 0.0f;
        }
    }
}
