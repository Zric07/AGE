package com.example.engine.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Menus {
    private static final int HISTORY = 16;

    private final Gui gui;
    private final Map<String, List<Frame>> pages = new LinkedHashMap<>();
    private final Map<String, Frame> overlays = new LinkedHashMap<>();
    private final Set<String> shown = new HashSet<>();
    private final Set<Frame> added = new HashSet<>();
    private final Deque<String> history = new ArrayDeque<>();
    private String current;

    public Menus(Gui gui) {
        this.gui = gui;
    }

    public Frame page(String name) {
        Frame frame = new Frame("").bare();
        frame.fullscreen = true;
        frame.column(460.0f);
        frame.colour(gui.theme.backdrop[0], gui.theme.backdrop[1], gui.theme.backdrop[2], 1.0f);
        return panel(name, frame);
    }

    public Frame panel(String page, Frame frame) {
        pages.computeIfAbsent(page, key -> new ArrayList<>()).add(frame);

        if (added.add(frame)) {
            gui.add(frame);
        }
        frame.visible = page.equals(current);
        frame.draggable = false;
        return frame;
    }

    public Frame overlay(String name) {
        return overlay(name, new Frame("").bare().colour(0.0f, 0.0f, 0.0f, 0.0f));
    }

    public Frame overlay(String name, Frame frame) {
        overlays.put(name, gui.add(frame));
        frame.draggable = false;
        refreshOverlays();
        return frame;
    }

    public void show(String page) {
        if (page.equals(current)) {
            return;
        }
        if (!pages.containsKey(page)) {
            throw new IllegalArgumentException("Unbekanntes Menue: " + page);
        }
        if (current != null) {
            history.push(current);

            if (history.size() > HISTORY) {
                history.removeLast();
            }
        }

        current = page;
        refresh();
    }

    public void back() {
        current = history.poll();
        refresh();
    }

    public void close() {
        current = null;
        history.clear();
        refresh();
    }

    public String current() {
        return current;
    }

    public boolean canGoBack() {
        return !history.isEmpty();
    }

    public boolean has(String page) {
        return pages.containsKey(page);
    }

    public boolean isOpen() {
        return current != null;
    }

    public boolean used() {
        return !pages.isEmpty();
    }

    public void open(String overlay) {
        shown.add(overlay);
        refreshOverlays();
    }

    public void hide(String overlay) {
        shown.remove(overlay);
        refreshOverlays();
    }

    public void toggle(String overlay) {
        if (shown.contains(overlay)) {
            hide(overlay);
        } else {
            open(overlay);
        }
    }

    public void showOverlay(String overlay, boolean visible) {
        if (visible) {
            open(overlay);
        } else {
            hide(overlay);
        }
    }

    public boolean isShown(String overlay) {
        return shown.contains(overlay);
    }

    private void refresh() {
        for (List<Frame> frames : pages.values()) {
            for (Frame frame : frames) {
                frame.visible = false;
            }
        }
        for (Frame frame : pages.getOrDefault(current, List.of())) {
            frame.visible = true;
        }
        refreshOverlays();
    }

    private void refreshOverlays() {
        for (Map.Entry<String, Frame> overlay : overlays.entrySet()) {
            overlay.getValue().visible = current == null && shown.contains(overlay.getKey());
        }
    }
}
