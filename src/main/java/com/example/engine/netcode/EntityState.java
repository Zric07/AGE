package com.example.engine.netcode;

public final class EntityState {
    public static final int GROUND = 1;
    public static final int CROUCHED = 2;
    public static final int SPRINTING = 4;
    public static final int FIRING = 8;
    public static final int DEAD = 16;
    public static final int HIDDEN = 32;

    static final float POSITION = 512.0f;
    static final float SPEED = 256.0f;

    private static final int M_POSITION = 1;
    private static final int M_VELOCITY = 2;
    private static final int M_YAW = 4;
    private static final int M_PITCH = 8;
    private static final int M_HEALTH = 16;
    private static final int M_FLAGS = 32;
    private static final int M_KIND = 64;
    private static final int M_EXTRA = 128;

    private static final EntityState ZERO = new EntityState();

    public int id;
    public int kind;
    public float x;
    public float y;
    public float z;
    public float vx;
    public float vy;
    public float vz;
    public float yaw;
    public float pitch;
    public int health;
    public int flags;
    public int extra;

    public EntityState set(EntityState o) {
        id = o.id;
        kind = o.kind;
        x = o.x;
        y = o.y;
        z = o.z;
        vx = o.vx;
        vy = o.vy;
        vz = o.vz;
        yaw = o.yaw;
        pitch = o.pitch;
        health = o.health;
        flags = o.flags;
        extra = o.extra;
        return this;
    }

    public EntityState copy() {
        return new EntityState().set(this);
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    public EntityState position(float px, float py, float pz) {
        x = px;
        y = py;
        z = pz;
        return this;
    }

    public EntityState quantize() {
        x = q(x, POSITION) / POSITION;
        y = q(y, POSITION) / POSITION;
        z = q(z, POSITION) / POSITION;
        vx = q(vx, SPEED) / SPEED;
        vy = q(vy, SPEED) / SPEED;
        vz = q(vz, SPEED) / SPEED;
        yaw = Command.angleValue(Command.angleCode(yaw));
        pitch = Command.pitchValue(Command.pitchCode(pitch));
        flags &= 0xFFFF;
        return this;
    }

    public float distance(EntityState o) {
        float dx = x - o.x;
        float dy = y - o.y;
        float dz = z - o.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    int changes(EntityState base) {
        EntityState b = base == null ? ZERO : base;
        int mask = 0;

        if (q(x, POSITION) != q(b.x, POSITION) || q(y, POSITION) != q(b.y, POSITION) || q(z, POSITION) != q(b.z, POSITION)) {
            mask |= M_POSITION;
        }
        if (q(vx, SPEED) != q(b.vx, SPEED) || q(vy, SPEED) != q(b.vy, SPEED) || q(vz, SPEED) != q(b.vz, SPEED)) {
            mask |= M_VELOCITY;
        }
        if (Command.angleCode(yaw) != Command.angleCode(b.yaw)) {
            mask |= M_YAW;
        }
        if (Command.pitchCode(pitch) != Command.pitchCode(b.pitch)) {
            mask |= M_PITCH;
        }
        if (health != b.health) {
            mask |= M_HEALTH;
        }
        if ((flags & 0xFFFF) != (b.flags & 0xFFFF)) {
            mask |= M_FLAGS;
        }
        if (kind != b.kind || base == null) {
            mask |= M_KIND;
        }
        if (extra != b.extra) {
            mask |= M_EXTRA;
        }
        return mask;
    }

    void write(BitWriter out, EntityState base, int mask) {
        EntityState b = base == null ? ZERO : base;

        out.bits(mask, 8);

        if ((mask & M_POSITION) != 0) {
            out.small(q(x, POSITION) - q(b.x, POSITION));
            out.small(q(y, POSITION) - q(b.y, POSITION));
            out.small(q(z, POSITION) - q(b.z, POSITION));
        }
        if ((mask & M_VELOCITY) != 0) {
            out.small(q(vx, SPEED) - q(b.vx, SPEED));
            out.small(q(vy, SPEED) - q(b.vy, SPEED));
            out.small(q(vz, SPEED) - q(b.vz, SPEED));
        }
        if ((mask & M_YAW) != 0) {
            out.bits(Command.angleCode(yaw), 16);
        }
        if ((mask & M_PITCH) != 0) {
            out.bits(Command.pitchCode(pitch) + 32767, 16);
        }
        if ((mask & M_HEALTH) != 0) {
            out.signed(health);
        }
        if ((mask & M_FLAGS) != 0) {
            out.bits(flags & 0xFFFF, 16);
        }
        if ((mask & M_KIND) != 0) {
            out.varint(kind);
        }
        if ((mask & M_EXTRA) != 0) {
            out.signed(extra);
        }
    }

    void read(BitReader in, EntityState base) {
        EntityState b = base == null ? ZERO : base;
        int mask = in.bits(8);

        if ((mask & M_POSITION) != 0) {
            x = (q(b.x, POSITION) + in.small()) / POSITION;
            y = (q(b.y, POSITION) + in.small()) / POSITION;
            z = (q(b.z, POSITION) + in.small()) / POSITION;
        } else {
            x = b.x;
            y = b.y;
            z = b.z;
        }
        if ((mask & M_VELOCITY) != 0) {
            vx = (q(b.vx, SPEED) + in.small()) / SPEED;
            vy = (q(b.vy, SPEED) + in.small()) / SPEED;
            vz = (q(b.vz, SPEED) + in.small()) / SPEED;
        } else {
            vx = b.vx;
            vy = b.vy;
            vz = b.vz;
        }
        yaw = (mask & M_YAW) != 0 ? Command.angleValue(in.bits(16)) : b.yaw;
        pitch = (mask & M_PITCH) != 0 ? Command.pitchValue(in.bits(16) - 32767) : b.pitch;
        health = (mask & M_HEALTH) != 0 ? in.signed() : b.health;
        flags = (mask & M_FLAGS) != 0 ? in.bits(16) : b.flags;
        kind = (mask & M_KIND) != 0 ? in.varint() : b.kind;
        extra = (mask & M_EXTRA) != 0 ? in.signed() : b.extra;
    }

    static int q(float value, float scale) {
        if (!Float.isFinite(value)) {
            return 0;
        }
        return Math.round(Math.max(-4.0e6f, Math.min(4.0e6f, value * scale)));
    }
}
