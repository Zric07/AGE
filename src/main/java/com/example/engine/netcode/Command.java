package com.example.engine.netcode;

public final class Command {
    public static final int JUMP = 1;
    public static final int SPRINT = 2;
    public static final int CROUCH = 4;
    public static final int FIRE = 8;
    public static final int AIM = 16;
    public static final int USE = 32;
    public static final int RELOAD = 64;
    public static final int SPECIAL = 128;
    public static final int ALL_BUTTONS = 255;

    public int sequence;
    public float forward;
    public float right;
    public float yaw;
    public float pitch;
    public int buttons;
    public float viewTick;

    public Command set(Command o) {
        sequence = o.sequence;
        forward = o.forward;
        right = o.right;
        yaw = o.yaw;
        pitch = o.pitch;
        buttons = o.buttons;
        viewTick = o.viewTick;
        return this;
    }

    public boolean has(int button) {
        return (buttons & button) != 0;
    }

    public Command quantize() {
        forward = axisValue(axisCode(forward));
        right = axisValue(axisCode(right));
        yaw = angleValue(angleCode(yaw));
        pitch = pitchValue(pitchCode(pitch));
        buttons &= ALL_BUTTONS;
        viewTick = Math.round(viewTick * 16.0f) / 16.0f;
        return this;
    }

    void write(BitWriter out, Command before) {
        boolean move = before == null || axisCode(forward) != axisCode(before.forward)
                || axisCode(right) != axisCode(before.right);
        boolean look = before == null || angleCode(yaw) != angleCode(before.yaw)
                || pitchCode(pitch) != pitchCode(before.pitch);
        boolean press = before == null || (buttons & ALL_BUTTONS) != (before.buttons & ALL_BUTTONS);

        out.flag(move);
        if (move) {
            out.bits(axisCode(forward) + 127, 8);
            out.bits(axisCode(right) + 127, 8);
        }
        out.flag(look);
        if (look) {
            out.bits(angleCode(yaw), 16);
            out.bits(pitchCode(pitch) + 32767, 16);
        }
        out.flag(press);
        if (press) {
            out.bits(buttons & ALL_BUTTONS, 8);
        }
        int view = Math.round(viewTick * 16.0f);
        out.signed(before == null ? view : view - Math.round(before.viewTick * 16.0f));
    }

    void read(BitReader in, Command before) {
        if (in.flag()) {
            forward = axisValue(in.bits(8) - 127);
            right = axisValue(in.bits(8) - 127);
        } else if (before != null) {
            forward = before.forward;
            right = before.right;
        }
        if (in.flag()) {
            yaw = angleValue(in.bits(16));
            pitch = pitchValue(in.bits(16) - 32767);
        } else if (before != null) {
            yaw = before.yaw;
            pitch = before.pitch;
        }
        if (in.flag()) {
            buttons = in.bits(8);
        } else if (before != null) {
            buttons = before.buttons;
        }
        int view = in.signed();
        viewTick = (before == null ? view : view + Math.round(before.viewTick * 16.0f)) / 16.0f;
    }

    static int axisCode(float value) {
        if (!Float.isFinite(value)) {
            return 0;
        }
        return Math.round(Math.max(-1.0f, Math.min(1.0f, value)) * 127.0f);
    }

    static float axisValue(int code) {
        return Math.max(-127, Math.min(127, code)) / 127.0f;
    }

    static int angleCode(float degrees) {
        if (!Float.isFinite(degrees)) {
            return 0;
        }
        double turns = degrees / 360.0;
        turns -= Math.floor(turns);
        return (int) Math.round(turns * 65536.0) & 0xFFFF;
    }

    static float angleValue(int code) {
        return (code & 0xFFFF) * 360.0f / 65536.0f;
    }

    static int pitchCode(float degrees) {
        if (!Float.isFinite(degrees)) {
            return 0;
        }
        return Math.round(Math.max(-89.0f, Math.min(89.0f, degrees)) / 90.0f * 32767.0f);
    }

    static float pitchValue(int code) {
        return Math.max(-32767, Math.min(32767, code)) * 90.0f / 32767.0f;
    }
}
