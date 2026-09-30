package com.example.engine.addon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Addons {
    private static final Map<String, AddonType> TYPES = new LinkedHashMap<>();

    static {
        register(Scatter.TYPE);
        register(Emit.TYPE);
    }

    private Addons() {
    }

    public static synchronized AddonType register(AddonType type) {
        TYPES.put(type.name, type);
        return type;
    }

    public static synchronized AddonType find(String name) {
        return TYPES.get(name);
    }

    public static synchronized List<AddonType> all() {
        return new ArrayList<>(TYPES.values());
    }
}
