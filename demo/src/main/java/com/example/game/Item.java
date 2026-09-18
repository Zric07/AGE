package com.example.game;

import com.example.math.Vertex;
import com.example.scene.Node;

public class Item {
    public interface Action {
        void happened(Item item, World world);
    }

    public String name;
    public Vertex position;
    public Node node;

    public float radius = 0.4f;
    public float range = 3.0f;
    public boolean raycast = true;
    public boolean active = true;
    public boolean consumable;
    public float value;

    private Action action;

    public Item(String name, float x, float y, float z) {
        this.name = name;
        this.position = new Vertex(x, y, z);
    }

    public Item at(float x, float y, float z) {
        position = new Vertex(x, y, z);
        return this;
    }

    public Item radius(float radius) {
        this.radius = radius;
        return this;
    }

    public Item range(float range) {
        this.range = range;
        return this;
    }

    public Item raycast(boolean on) {
        this.raycast = on;
        return this;
    }

    public Item show(Node node) {
        this.node = node;
        return this;
    }

    public Item consumable(boolean consumable) {
        this.consumable = consumable;
        return this;
    }

    public Item value(float value) {
        this.value = value;
        return this;
    }

    public Item onUse(Action action) {
        this.action = action;
        return this;
    }

    public boolean usable() {
        return active && raycast;
    }

    public void use(World world) {
        if (action != null) {
            action.happened(this, world);
        }
    }

    public Collider shape() {
        return Collider.sphere(position, radius);
    }

    public void follow() {
        if (node != null) {
            node.position(position.x, position.y, position.z);
        }
    }
}
