package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;

public class Inventory {
    public interface Change {
        void changed(Inventory inventory);
    }

    public int capacity;

    private final List<Item> items = new ArrayList<>();

    private int selected;
    private Change change;

    public Inventory() {
        this(8);
    }

    public Inventory(int capacity) {
        this.capacity = capacity;
    }

    public Inventory onChange(Change change) {
        this.change = change;
        return this;
    }

    public List<Item> items() {
        return items;
    }

    public int size() {
        return items.size();
    }

    public boolean empty() {
        return items.isEmpty();
    }

    public boolean full() {
        return items.size() >= capacity;
    }

    public boolean has(String name) {
        return find(name) != null;
    }

    public Item find(String name) {
        for (Item item : items) {
            if (item.name.equals(name)) {
                return item;
            }
        }
        return null;
    }

    public int selected() {
        return selected;
    }

    public Item current() {
        return selected >= 0 && selected < items.size() ? items.get(selected) : null;
    }

    public void select(int slot) {
        if (!items.isEmpty()) {
            selected = Math.floorMod(slot, items.size());
            changed();
        }
    }

    public void next() {
        select(selected + 1);
    }

    public boolean take(World world, Item item) {
        if (item == null || full() || items.contains(item)) {
            return false;
        }

        world.remove(item);
        items.add(item);
        selected = items.size() - 1;

        changed();
        return true;
    }

    public Item drop(World world, Vertex where) {
        Item item = current();

        if (item == null) {
            return null;
        }

        forget(item);

        item.position = new Vertex(where.x, where.y, where.z);
        item.follow();
        world.add(item);

        changed();
        return item;
    }

    public boolean use(World world) {
        Item item = current();

        if (item == null) {
            return false;
        }

        item.use(world);

        if (item.consumable) {
            forget(item);
        }

        changed();
        return true;
    }

    public void clear() {
        items.clear();
        selected = 0;
        changed();
    }

    public String line() {
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < items.size(); i++) {
            text.append(i == selected ? "[" : " ")
                .append(items.get(i).name)
                .append(i == selected ? "]" : " ");
        }

        return text.length() == 0 ? "leer" : text.toString().trim();
    }

    private void forget(Item item) {
        items.remove(item);
        selected = Math.max(0, Math.min(selected, items.size() - 1));
    }

    private void changed() {
        if (change != null) {
            change.changed(this);
        }
    }
}
