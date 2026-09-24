package com.example.engine.physics;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public final class MapCheck {
    private MapCheck() {
    }

    public static boolean agrees(int rounds, long seed) {
        LongMap<String> fast = new LongMap<>();
        Map<Long, String> plain = new HashMap<>();
        Random random = new Random(seed);

        for (int i = 0; i < rounds; i++) {
            long key = random.nextInt(500) * 4294967311L;
            int action = random.nextInt(10);

            if (action < 6) {
                fast.put(key, "w" + i);
                plain.put(key, "w" + i);
            } else if (action < 8) {
                int cut = random.nextInt(20);
                fast.removeIf(value -> Integer.parseInt(value.substring(1)) % 20 == cut);
                plain.values().removeIf(value -> Integer.parseInt(value.substring(1)) % 20 == cut);
            } else if (!String.valueOf(plain.get(key)).equals(String.valueOf(fast.get(key)))) {
                return false;
            }
        }

        if (fast.size() != plain.size()) {
            return false;
        }
        for (Map.Entry<Long, String> entry : plain.entrySet()) {
            if (!entry.getValue().equals(fast.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }
}
