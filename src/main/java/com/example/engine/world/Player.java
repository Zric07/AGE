package com.example.engine.world;

import com.example.engine.math.Vertex;
import com.example.engine.render.Camera;

public class Player {
    public final Body body = new Body();
    public final Health health = new Health(100.0f);
    public final Inventory inventory = new Inventory();

    public float walkSpeed = 4.2f;
    public float sprintSpeed = 7.0f;
    public float acceleration = 60.0f;
    public float airControl = 0.25f;
    public float jumpHeight = 1.05f;
    public float eyeHeight = 1.62f;
    public float crouchEyeHeight = 1.05f;

    public float stamina = 100.0f;
    public float staminaMax = 100.0f;
    public float staminaDrain = 22.0f;
    public float staminaRegen = 14.0f;
    public float staminaDelay = 1.2f;

    public boolean forward;
    public boolean back;
    public boolean left;
    public boolean right;
    public boolean sprinting;
    public boolean crouching;
    public float moveForward;
    public float moveRight;

    private boolean jumpWanted;
    private float eye;
    private float rested;
    private Vertex aimForward = new Vertex(0, 0, -1);
    private Vertex aimRight = new Vertex(1, 0, 0);

    public Player(float x, float y, float z) {
        body.position = new Vertex(x, y, z);
        eye = eyeHeight;
    }

    public float staminaFraction() {
        return staminaMax <= 0.0f ? 0.0f : Math.min(Math.max(stamina / staminaMax, 0.0f), 1.0f);
    }

    public boolean running() {
        return sprinting && stamina > 0.0f;
    }

    public Player size(float radius, float height) {
        body.radius = radius;
        body.height = height;
        return this;
    }

    public void jump() {
        jumpWanted = true;
    }

    public void update(World world, float dt) {
        Vertex wish = wishDirection();
        boolean running = running() && wish.length() > 0.01f;
        float speed = running ? sprintSpeed : walkSpeed;

        if (running) {
            stamina = Math.max(stamina - staminaDrain * dt, 0.0f);
            rested = 0.0f;
        } else {
            rested += dt;

            if (rested >= staminaDelay) {
                stamina = Math.min(stamina + staminaRegen * dt, staminaMax);
            }
        }

        if (crouching) {
            speed *= 0.45f;
        }

        boolean swimming = body.submerged > 0.45f;

        if (swimming) {
            speed *= 0.55f;
        }

        float control = body.onGround || swimming ? 1.0f : airControl;
        Vertex target = wish.mul(speed);

        float blend = Math.min(acceleration * control * dt, 1.0f);

        body.velocity.x += (target.x - body.velocity.x) * blend;
        body.velocity.z += (target.z - body.velocity.z) * blend;

        if (jumpWanted && swimming) {
            body.velocity.y = Math.max(body.velocity.y, 2.2f);
        } else if (jumpWanted && body.onGround) {
            float pull = Math.max(-world.physics.gravity, 0.0f);

            body.velocity.y = (float) Math.sqrt(2.0 * pull * jumpHeight);
            body.onGround = false;
        }
        jumpWanted = false;

        world.physics.step(body, world.colliders(), dt);
        health.update(dt);

        float wanted = crouching ? crouchEyeHeight : eyeHeight;
        eye += (wanted - eye) * Math.min(dt * 12.0f, 1.0f);
    }

    public void apply(Camera camera) {
        camera.position = body.eye(eye);
    }

    public void look(Camera camera) {
        Vertex forwardDirection = camera.forward();
        Vertex rightDirection = camera.right();

        aimForward = new Vertex(forwardDirection.x, 0.0f, forwardDirection.z).normalize();
        aimRight = new Vertex(rightDirection.x, 0.0f, rightDirection.z).normalize();
    }

    private Vertex wishDirection() {
        float ahead = moveForward + (forward ? 1.0f : 0.0f) - (back ? 1.0f : 0.0f);
        float side = moveRight + (right ? 1.0f : 0.0f) - (left ? 1.0f : 0.0f);
        Vertex wish = aimForward.mul(ahead).add(aimRight.mul(side));

        return wish.length() > 1.0f ? wish.normalize() : wish;
    }
}
