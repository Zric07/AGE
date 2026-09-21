package com.example.engine.world;

public class Health {
    public interface Change {
        void changed(Health health, float amount);
    }

    public float max;
    public float current;
    public float armour;
    public float regeneration;
    public float regenerationDelay = 3.0f;

    private float sinceHurt;
    private Change hurt;
    private Change death;

    public Health(float max) {
        this.max = max;
        this.current = max;
    }

    public Health max(float max) {
        this.max = max;
        this.current = Math.min(current, max);
        return this;
    }

    public Health armour(float armour) {
        this.armour = Math.min(Math.max(armour, 0.0f), 0.95f);
        return this;
    }

    public Health regeneration(float perSecond) {
        this.regeneration = perSecond;
        return this;
    }

    public Health onHurt(Change hurt) {
        this.hurt = hurt;
        return this;
    }

    public Health onDeath(Change death) {
        this.death = death;
        return this;
    }

    public boolean alive() {
        return current > 0.0f;
    }

    public float fraction() {
        return max <= 0.0f ? 0.0f : Math.min(Math.max(current / max, 0.0f), 1.0f);
    }

    public void full() {
        current = max;
        sinceHurt = 0.0f;
    }

    public void damage(float amount) {
        if (amount <= 0.0f || !alive()) {
            return;
        }

        float taken = amount * (1.0f - armour);

        current = Math.max(current - taken, 0.0f);
        sinceHurt = 0.0f;

        if (hurt != null) {
            hurt.changed(this, taken);
        }
        if (!alive() && death != null) {
            death.changed(this, taken);
        }
    }

    public void heal(float amount) {
        if (amount <= 0.0f) {
            return;
        }
        current = Math.min(current + amount, max);
    }

    public void update(float dt) {
        if (!alive() || regeneration <= 0.0f) {
            return;
        }

        sinceHurt += dt;

        if (sinceHurt >= regenerationDelay) {
            heal(regeneration * dt);
        }
    }
}
