package com.example.engine.netcode;

public final class AntiCheat {
    public float maxBurst = 12.0f;
    public int maxQueue = 30;
    public int maxPackets = 240;
    public float maxRewind = 0.3f;
    public float rewindSlack = 0.7f;
    public float kickScore = 100.0f;
    public float forgive = 8.0f;

    public float invalidInput = 20.0f;
    public float overflow = 4.0f;
    public float flood = 2.0f;
    public float farRewind = 5.0f;
    public float broken = 25.0f;

    boolean sanitize(Command c) {
        boolean clean = Float.isFinite(c.forward) && Float.isFinite(c.right) && Float.isFinite(c.yaw)
                && Float.isFinite(c.pitch) && Float.isFinite(c.viewTick)
                && Math.abs(c.forward) <= 1.001f && Math.abs(c.right) <= 1.001f && Math.abs(c.pitch) <= 90.0f
                && (c.buttons & ~Command.ALL_BUTTONS) == 0;

        if (!clean) {
            c.forward = Float.isFinite(c.forward) ? Math.max(-1.0f, Math.min(1.0f, c.forward)) : 0.0f;
            c.right = Float.isFinite(c.right) ? Math.max(-1.0f, Math.min(1.0f, c.right)) : 0.0f;
            c.yaw = Float.isFinite(c.yaw) ? c.yaw : 0.0f;
            c.pitch = Float.isFinite(c.pitch) ? Math.max(-89.0f, Math.min(89.0f, c.pitch)) : 0.0f;
            c.viewTick = Float.isFinite(c.viewTick) ? c.viewTick : 0.0f;
            c.buttons &= Command.ALL_BUTTONS;
        }

        float length = (float) Math.sqrt(c.forward * c.forward + c.right * c.right);

        if (length > 1.0f) {
            c.forward /= length;
            c.right /= length;
        }
        return clean;
    }
}
