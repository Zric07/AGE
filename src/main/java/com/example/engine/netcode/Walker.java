package com.example.engine.netcode;

public final class Walker implements Simulation {
    public float walkSpeed = 4.2f;
    public float sprintSpeed = 7.0f;
    public float crouchFactor = 0.45f;
    public float acceleration = 60.0f;
    public float airControl = 0.25f;
    public float gravity = -18.0f;
    public float jumpHeight = 1.05f;
    public float radius = 0.35f;
    public float height = 1.75f;
    public float stepHeight = 0.35f;
    public float fallLimit = 55.0f;

    private final Solids solids;
    private final float[] spot = new float[3];

    public Walker(Solids solids) {
        this.solids = solids == null ? Solids.NONE : solids;
    }

    @Override
    public void step(EntityState s, Command c, float dt) {
        if (s.has(EntityState.DEAD)) {
            s.vx = 0.0f;
            s.vz = 0.0f;
            return;
        }

        boolean ground = s.has(EntityState.GROUND);
        boolean crouch = c.has(Command.CROUCH);
        boolean sprint = c.has(Command.SPRINT) && !crouch;
        double turn = StrictMath.toRadians(c.yaw);
        float fx = (float) StrictMath.cos(turn);
        float fz = (float) StrictMath.sin(turn);
        float wishX = fx * c.forward - fz * c.right;
        float wishZ = fz * c.forward + fx * c.right;
        float length = (float) Math.sqrt(wishX * wishX + wishZ * wishZ);

        if (length > 1.0f) {
            wishX /= length;
            wishZ /= length;
        }

        float speed = (sprint ? sprintSpeed : walkSpeed) * (crouch ? crouchFactor : 1.0f);
        float blend = Math.min(acceleration * (ground ? 1.0f : airControl) * dt, 1.0f);

        s.vx += (wishX * speed - s.vx) * blend;
        s.vz += (wishZ * speed - s.vz) * blend;

        if (c.has(Command.JUMP) && ground) {
            s.vy = (float) Math.sqrt(2.0 * -gravity * jumpHeight);
            ground = false;
        }

        s.vy = Math.max(s.vy + gravity * dt, -fallLimit);

        spot[0] = s.x + s.vx * dt;
        spot[1] = s.y + s.vy * dt;
        spot[2] = s.z + s.vz * dt;

        float tall = crouch ? height * 0.6f : height;
        solids.push(spot, radius, tall);

        float floor = solids.floor(spot[0], Math.max(spot[1], s.y), spot[2], stepHeight);

        if (!Float.isNaN(floor) && spot[1] <= floor + 0.02f && s.vy <= 0.0f) {
            spot[1] = floor;
            s.vy = 0.0f;
            ground = true;
        } else if (!Float.isNaN(floor) && spot[1] < floor) {
            spot[1] = floor;
            ground = true;
        } else {
            ground = false;
        }

        if (dt > 0.0f) {
            s.vx = (spot[0] - s.x) / dt;
            s.vz = (spot[2] - s.z) / dt;
        }

        s.x = spot[0];
        s.y = spot[1];
        s.z = spot[2];
        s.yaw = c.yaw;
        s.pitch = c.pitch;
        s.flags = (s.flags & ~(EntityState.GROUND | EntityState.CROUCHED | EntityState.SPRINTING | EntityState.FIRING))
                | (ground ? EntityState.GROUND : 0) | (crouch ? EntityState.CROUCHED : 0)
                | (sprint && length > 0.1f ? EntityState.SPRINTING : 0) | (c.has(Command.FIRE) ? EntityState.FIRING : 0);
    }
}
