package com.example.engine.netcode;

import java.util.ArrayList;
import java.util.List;

public final class Snapshot {
    public int tick = -1;
    public final List<EntityState> entities = new ArrayList<>();

    public EntityState find(int id) {
        int low = 0;
        int high = entities.size() - 1;

        while (low <= high) {
            int middle = (low + high) >>> 1;
            int at = entities.get(middle).id;

            if (at < id) {
                low = middle + 1;
            } else if (at > id) {
                high = middle - 1;
            } else {
                return entities.get(middle);
            }
        }
        return null;
    }

    public Snapshot copyFrom(Snapshot o) {
        tick = o.tick;
        resize(o.entities.size());

        for (int i = 0; i < o.entities.size(); i++) {
            entities.get(i).set(o.entities.get(i));
        }
        return this;
    }

    void resize(int size) {
        while (entities.size() > size) {
            entities.remove(entities.size() - 1);
        }
        while (entities.size() < size) {
            entities.add(new EntityState());
        }
    }

    static void write(BitWriter out, Snapshot now, Snapshot base) {
        int i = 0;
        int j = 0;
        int last = 0;
        List<EntityState> a = now.entities;
        List<EntityState> b = base == null ? List.of() : base.entities;

        while (i < a.size() || j < b.size()) {
            EntityState fresh = i < a.size() ? a.get(i) : null;
            EntityState old = j < b.size() ? b.get(j) : null;

            if (old == null || fresh != null && fresh.id < old.id) {
                out.flag(true).varint(fresh.id - last).flag(false);
                fresh.write(out, null, fresh.changes(null));
                last = fresh.id;
                i++;
            } else if (fresh == null || old.id < fresh.id) {
                out.flag(true).varint(old.id - last).flag(true);
                last = old.id;
                j++;
            } else {
                int mask = fresh.changes(old);

                if (mask != 0) {
                    out.flag(true).varint(fresh.id - last).flag(false);
                    fresh.write(out, old, mask);
                    last = fresh.id;
                }
                i++;
                j++;
            }
        }
        out.flag(false);
    }

    static boolean read(BitReader in, Snapshot base, Snapshot into, int limit) {
        List<EntityState> result = new ArrayList<>();

        if (base != null) {
            for (EntityState state : base.entities) {
                result.add(state.copy());
            }
        }

        int last = 0;
        int cursor = 0;
        int records = 0;

        while (in.flag()) {
            if (in.broken() || ++records > limit) {
                return false;
            }

            int id = last + in.varint();
            boolean removed = in.flag();

            if (id < last || in.broken()) {
                return false;
            }
            last = id;

            while (cursor < result.size() && result.get(cursor).id < id) {
                cursor++;
            }

            boolean present = cursor < result.size() && result.get(cursor).id == id;

            if (removed) {
                if (present) {
                    result.remove(cursor);
                }
                continue;
            }

            EntityState before = present ? result.get(cursor) : null;
            EntityState state = new EntityState();

            state.read(in, before);
            state.id = id;

            if (present) {
                result.set(cursor, state);
            } else {
                result.add(cursor, state);
            }
        }

        if (in.broken()) {
            return false;
        }

        into.entities.clear();
        into.entities.addAll(result);
        return true;
    }
}
