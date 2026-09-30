package com.example.engine.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Layout {
    public static final float TEXT_UNIT = 34.0f;

    private final String name;
    private UiDocument document;
    private final Frame frame = new Frame("").bare();
    private Box root;
    private final Map<String, Widget> widgets = new LinkedHashMap<>();
    private final Map<String, Box> holders = new HashMap<>();
    private final Map<String, Button.Action> presses = new HashMap<>();
    private final Map<String, Slider.Change> slides = new HashMap<>();
    private final Map<String, Checkbox.Change> toggles = new HashMap<>();
    private final Map<String, Dropdown.Change> picks = new HashMap<>();
    private final Map<String, TextField.Done> entries = new HashMap<>();
    private Gui gui;

    private Layout(String name, UiDocument document) {
        this.name = name;
        this.document = document;
        frame.fullscreen = true;
        frame.draggable = false;
        frame.colour(0.0f, 0.0f, 0.0f, 0.0f);
        frame.inset(0.0f, 0.0f);
        rebuild();
    }

    public static Layout load(String name) {
        return new Layout(name, UiDocument.load(name));
    }

    public static Layout of(UiDocument document) {
        return new Layout(document.name, document);
    }

    public String name() {
        return name;
    }

    public UiDocument document() {
        return document;
    }

    public Frame frame() {
        return frame;
    }

    public Box root() {
        return root;
    }

    public Layout attach(Gui wanted) {
        if (gui != null) {
            gui.remove(frame);
        }
        gui = wanted;
        gui.add(frame);
        return this;
    }

    public void detach() {
        if (gui != null) {
            gui.remove(frame);
            gui = null;
        }
    }

    public boolean visible() {
        return frame.visible;
    }

    public Layout visible(boolean shown) {
        frame.visible = shown;
        return this;
    }

    public Layout show() {
        return visible(true);
    }

    public Layout hide() {
        return visible(false);
    }

    public Layout toggle() {
        return visible(!frame.visible);
    }

    public boolean has(String element) {
        return widgets.containsKey(element);
    }

    public List<String> names() {
        return new ArrayList<>(widgets.keySet());
    }

    public Widget find(String element) {
        Widget widget = widgets.get(element);

        if (widget == null) {
            throw new IllegalArgumentException("Oberfläche " + name + " hat kein Teil '" + element + "' (" + String.join(", ", widgets.keySet()) + ")");
        }
        return widget;
    }

    public Button button(String element) {
        return typed(element, Button.class);
    }

    public Label text(String element) {
        return typed(element, Label.class);
    }

    public Slider slider(String element) {
        return typed(element, Slider.class);
    }

    public Checkbox checkbox(String element) {
        return typed(element, Checkbox.class);
    }

    public TextField field(String element) {
        return typed(element, TextField.class);
    }

    public Dropdown dropdown(String element) {
        return typed(element, Dropdown.class);
    }

    public Box box(String element) {
        return typed(element, Box.class);
    }

    public Picture picture(String element) {
        return typed(element, Picture.class);
    }

    private <T extends Widget> T typed(String element, Class<T> wanted) {
        Widget widget = find(element);

        if (!wanted.isInstance(widget)) {
            throw new IllegalArgumentException("Teil '" + element + "' in " + name + " ist kein " + wanted.getSimpleName());
        }
        return wanted.cast(widget);
    }

    public Layout onPress(String element, Button.Action action) {
        button(element);
        presses.put(element, action);
        wire();
        return this;
    }

    public Layout onChange(String element, Slider.Change change) {
        slider(element);
        slides.put(element, change);
        wire();
        return this;
    }

    public Layout onToggle(String element, Checkbox.Change change) {
        checkbox(element);
        toggles.put(element, change);
        wire();
        return this;
    }

    public Layout onSelect(String element, Dropdown.Change change) {
        dropdown(element);
        picks.put(element, change);
        wire();
        return this;
    }

    public Layout onEnter(String element, TextField.Done done) {
        field(element);
        entries.put(element, done);
        wire();
        return this;
    }

    public Layout text(String element, String caption) {
        Widget widget = find(element);

        if (widget instanceof TextField field) {
            field.text(caption);
        } else {
            widget.key = null;
            widget.caption = caption;
        }
        return this;
    }

    public Layout move(String element, float x, float y) {
        UiDocument.Element e = element(element);
        e.x = x;
        e.y = y;
        return replace(e);
    }

    public Layout size(String element, float w, float h) {
        UiDocument.Element e = element(element);
        e.w = Math.max(w, 0.0f);
        e.h = Math.max(h, 0.0f);
        return replace(e);
    }

    private UiDocument.Element element(String element) {
        find(element);
        return document.find(element);
    }

    private Layout replace(UiDocument.Element e) {
        Widget widget = widgets.get(e.name);
        Box holder = holders.get(e.name);

        if (holder != null && widget != null) {
            holder.place(widget, e.x, e.y, e.w, e.h, e.horizontal, e.vertical);
        }
        return this;
    }

    public Layout show(String element, boolean shown) {
        find(element).visible = shown;
        return this;
    }

    public Layout enable(String element, boolean on) {
        find(element).enabled = on;
        return this;
    }

    public void reload() {
        reload(UiDocument.load(name));
    }

    public void reload(UiDocument fresh) {
        document = fresh;
        rebuild();
    }

    private void rebuild() {
        widgets.clear();
        holders.clear();
        root = build(document, widgets, holders, true);
        frame.clearLoose();
        frame.add(root);
        wire();
    }

    private void wire() {
        presses.forEach((key, action) -> {
            if (widgets.get(key) instanceof Button button) {
                button.onPress(action);
            }
        });
        slides.forEach((key, change) -> {
            if (widgets.get(key) instanceof Slider slider) {
                slider.onChange(change);
            }
        });
        toggles.forEach((key, change) -> {
            if (widgets.get(key) instanceof Checkbox box) {
                box.onChange(change);
            }
        });
        picks.forEach((key, change) -> {
            if (widgets.get(key) instanceof Dropdown list) {
                list.onChange(change);
            }
        });
        entries.forEach((key, done) -> {
            if (widgets.get(key) instanceof TextField field) {
                field.onDone(done);
            }
        });
    }

    public static Box build(UiDocument document, Map<String, Widget> into, boolean fillFrame) {
        return build(document, into, new HashMap<>(), fillFrame);
    }

    public static Box build(UiDocument document, Map<String, Widget> into, Map<String, Box> holders, boolean fillFrame) {
        Box root = new Box();
        root.designWidth = document.width;
        root.designHeight = document.height;
        root.fillsFrame = fillFrame;
        Map<String, Box> boxes = new HashMap<>();

        for (UiDocument.Element element : document.elements) {
            Widget widget = widget(element);
            Box parent = element.parent.isEmpty() ? root : boxes.getOrDefault(element.parent, root);
            parent.place(widget, element.x, element.y, element.w, element.h, element.horizontal, element.vertical);
            into.put(element.name, widget);
            holders.put(element.name, parent);

            if (widget instanceof Box box) {
                boxes.put(element.name, box);
            }
        }
        return root;
    }

    public static Widget widget(UiDocument.Element e) {
        String text = e.get("text", "");
        Widget made;

        switch (e.type) {
            case "rahmen" -> {
                Box box = new Box();
                box.designWidth = e.w;
                box.designHeight = e.h;
                box.fill = e.color("farbe", null);
                box.edge = e.color("rand", null);
                box.edgeWidth = e.number("randbreite", 1.0f);
                box.clip = e.on("beschneiden", false);
                made = box;
            }
            case "text" -> {
                Label label = new Label(text);
                float size = e.number("schrift", 0.0f);

                if (size > 0.0f) {
                    label.size = size / TEXT_UNIT;
                }
                label.tint = e.color("farbe", null);
                String align = e.get("ausrichtung", "links");
                label.centred = align.equals("mitte");
                label.right = align.equals("rechts");
                label.wrap = e.on("umbruch", false);
                made = label;
            }
            case "knopf" -> {
                Button button = new Button(text);
                button.tint = e.color("farbe", null);
                button.textColor = e.color("textfarbe", null);
                button.edge = e.color("rand", null);
                button.edgeWidth = e.number("randbreite", 1.0f);
                float size = e.number("schrift", 0.0f);

                if (size > 0.0f) {
                    button.textSize = size / TEXT_UNIT;
                }
                made = button;
            }
            case "bild" -> {
                Picture picture = new Picture(e.get("bild", ""));
                float[] tint = e.color("farbe", null);

                if (tint != null) {
                    picture.tint = tint;
                }
                picture.keepShape = !e.on("strecken", false);
                made = picture;
            }
            case "haken" -> made = new Checkbox(text).checked(e.on("an", false));
            case "regler" -> {
                Slider slider = new Slider(text, e.number("min", 0.0f), e.number("max", 1.0f));
                float step = e.number("schritt", 0.0f);

                if (step > 0.0f) {
                    slider.step(step);
                }
                slider.show(e.number("wert", slider.minimum));
                made = slider;
            }
            case "eingabe" -> {
                TextField field = new TextField().text(text);
                field.placeholder(e.get("platzhalter", ""));
                field.maxLength = (int) e.number("laenge", 64.0f);
                made = field;
            }
            case "auswahl" -> {
                Dropdown list = new Dropdown(text);

                for (String option : e.get("optionen", "").split("\\|")) {
                    if (!option.isBlank()) {
                        list.add(option.trim());
                    }
                }
                if (list.count() > 0) {
                    list.choose(Math.max(0, Math.min((int) e.number("wert", 0.0f), list.count() - 1)));
                }
                made = list;
            }
            default -> made = new Label(text);
        }

        if (text.startsWith("@") && !(made instanceof TextField)) {
            made.key(text.substring(1));
        }
        made.visible = e.on("sichtbar", true);
        made.enabled = e.on("aktiv", true);
        made.tip(e.get("tipp", ""));
        return made;
    }
}
