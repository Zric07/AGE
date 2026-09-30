package com.example.engine.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.glfw.GLFW.*;

public final class Controls {
    public enum Kind { KEY, MOUSE, BUTTON, AXIS }

    public interface Done {
        void bound(Action action, Binding binding);
    }

    public static final class Binding {
        public final Kind kind;
        public final int code;
        public final int sign;

        public Binding(Kind kind, int code, int sign) {
            this.kind = kind;
            this.code = code;
            this.sign = sign;
        }

        public boolean pad() {
            return kind == Kind.BUTTON || kind == Kind.AXIS;
        }

        public String write() {
            switch (kind) {
                case KEY: return "taste:" + code;
                case MOUSE: return "maus:" + code;
                case BUTTON: return "knopf:" + code;
                default: return "achse:" + code + ":" + sign;
            }
        }

        public static Binding parse(String text) {
            String[] part = text.split(":");

            try {
                switch (part[0]) {
                    case "taste": return key(Integer.parseInt(part[1]));
                    case "maus": return mouse(Integer.parseInt(part[1]));
                    case "knopf": return button(Integer.parseInt(part[1]));
                    case "achse": return axis(Integer.parseInt(part[1]), Integer.parseInt(part[2]));
                    default: return null;
                }
            } catch (RuntimeException broken) {
                return null;
            }
        }

        @Override
        public String toString() {
            switch (kind) {
                case KEY: return keyName(code);
                case MOUSE: return mouseName(code);
                case BUTTON: return Gamepad.buttonName(code);
                default: return Gamepad.axisName(code, sign);
            }
        }
    }

    public static final class Action {
        public final String name;
        public final List<Binding> bindings = new ArrayList<>();
        public final List<Binding> defaults = new ArrayList<>();

        float value;
        float before;

        Action(String name) {
            this.name = name;
        }

        public boolean down() {
            return value > 0.5f;
        }

        public boolean pressed() {
            return value > 0.5f && before <= 0.5f;
        }

        public boolean released() {
            return value <= 0.5f && before > 0.5f;
        }

        public float value() {
            return value;
        }

        public Binding first(boolean pad) {
            for (Binding binding : bindings) {
                if (binding.pad() == pad) {
                    return binding;
                }
            }
            return null;
        }

        public String label() {
            return Language.text("aktion." + name);
        }
    }

    public static final float AXIS_PRESS = 0.5f;

    private final Input input;
    private final Gamepad pad;
    private final Map<String, Action> actions = new LinkedHashMap<>();

    private Action listening;
    private boolean listenPad;
    private Done done;
    private boolean settle;
    private boolean padUsed;

    public Controls(Input input, Gamepad pad) {
        this.input = input;
        this.pad = pad;
    }

    public static Binding key(int key) {
        return new Binding(Kind.KEY, key, 1);
    }

    public static Binding mouse(int button) {
        return new Binding(Kind.MOUSE, button, 1);
    }

    public static Binding button(int button) {
        return new Binding(Kind.BUTTON, button, 1);
    }

    public static Binding axis(int axis, int sign) {
        return new Binding(Kind.AXIS, axis, sign < 0 ? -1 : 1);
    }

    public Controls standard() {
        define("vor", key(GLFW_KEY_W), axis(Gamepad.LEFT_Y, -1));
        define("zurueck", key(GLFW_KEY_S), axis(Gamepad.LEFT_Y, 1));
        define("links", key(GLFW_KEY_A), axis(Gamepad.LEFT_X, -1));
        define("rechts", key(GLFW_KEY_D), axis(Gamepad.LEFT_X, 1));
        define("springen", key(GLFW_KEY_SPACE), button(Gamepad.A));
        define("rennen", key(GLFW_KEY_LEFT_SHIFT), button(Gamepad.LEFT_STICK));
        define("ducken", key(GLFW_KEY_LEFT_CONTROL), button(Gamepad.B));
        define("benutzen", key(GLFW_KEY_E), button(Gamepad.X));
        define("angriff", mouse(Input.MOUSE_LEFT), axis(Gamepad.RIGHT_TRIGGER, 1));
        define("zielen", mouse(Input.MOUSE_RIGHT), axis(Gamepad.LEFT_TRIGGER, 1));
        define("licht", key(GLFW_KEY_F), button(Gamepad.Y));
        define("pause", key(GLFW_KEY_ESCAPE), button(Gamepad.START));
        define("leistung", key(GLFW_KEY_F3));
        define("sprechen", key(GLFW_KEY_V), button(Gamepad.BACK));
        define("blick_links", axis(Gamepad.RIGHT_X, -1));
        define("blick_rechts", axis(Gamepad.RIGHT_X, 1));
        define("blick_hoch", axis(Gamepad.RIGHT_Y, -1));
        define("blick_runter", axis(Gamepad.RIGHT_Y, 1));
        define("menue_hoch", key(GLFW_KEY_UP), button(Gamepad.UP), axis(Gamepad.LEFT_Y, -1));
        define("menue_runter", key(GLFW_KEY_DOWN), button(Gamepad.DOWN), axis(Gamepad.LEFT_Y, 1));
        define("menue_links", key(GLFW_KEY_LEFT), button(Gamepad.LEFT), axis(Gamepad.LEFT_X, -1));
        define("menue_rechts", key(GLFW_KEY_RIGHT), button(Gamepad.RIGHT), axis(Gamepad.LEFT_X, 1));
        define("menue_ok", key(GLFW_KEY_ENTER), button(Gamepad.A));
        define("menue_zurueck", key(GLFW_KEY_ESCAPE), button(Gamepad.B));
        define("reiter_links", key(GLFW_KEY_PAGE_UP), button(Gamepad.LB));
        define("reiter_rechts", key(GLFW_KEY_PAGE_DOWN), button(Gamepad.RB));
        return this;
    }

    public Action define(String name, Binding... bindings) {
        Action action = actions.computeIfAbsent(name, Action::new);

        action.bindings.clear();
        action.defaults.clear();

        for (Binding binding : bindings) {
            action.bindings.add(binding);
            action.defaults.add(binding);
        }
        return action;
    }

    public Action action(String name) {
        Action action = actions.get(name);

        if (action == null) {
            throw new IllegalArgumentException("Unbekannte Aktion: " + name);
        }
        return action;
    }

    public List<Action> actions() {
        return new ArrayList<>(actions.values());
    }

    public boolean has(String name) {
        return actions.containsKey(name);
    }

    public boolean down(String name) {
        Action action = actions.get(name);
        return action != null && action.down();
    }

    public boolean pressed(String name) {
        Action action = actions.get(name);
        return action != null && action.pressed();
    }

    public float value(String name) {
        Action action = actions.get(name);
        return action == null ? 0.0f : action.value;
    }

    public float axis(String negative, String positive) {
        return value(positive) - value(negative);
    }

    public Gamepad pad() {
        return pad;
    }

    public boolean padUsed() {
        return padUsed;
    }

    public void update() {
        if (pad.used()) {
            padUsed = true;
        } else if (input.lastKey() >= 0 || input.lastButton() >= 0 || input.moved()) {
            padUsed = false;
        }

        if (listening != null) {
            listen();
        }

        for (Action action : actions.values()) {
            action.before = action.value;
            action.value = settle ? 0.0f : measure(action);
        }

        if (settle && !anythingHeld()) {
            settle = false;
        }
    }

    public boolean listening() {
        return listening != null;
    }

    public void listen(String name, boolean forPad, Done done) {
        listening = action(name);
        listenPad = forPad;
        this.done = done;
    }

    public void stopListening() {
        listening = null;
        done = null;
        settle = true;
    }

    public void rebind(String name, Binding binding) {
        Action action = action(name);

        for (int i = 0; i < action.bindings.size(); i++) {
            if (action.bindings.get(i).pad() == binding.pad()) {
                action.bindings.set(i, binding);
                return;
            }
        }
        action.bindings.add(binding);
    }

    public void reset() {
        for (Action action : actions.values()) {
            action.bindings.clear();
            action.bindings.addAll(action.defaults);
        }
    }

    public String write(Action action) {
        StringBuilder text = new StringBuilder();

        for (Binding binding : action.bindings) {
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(binding.write());
        }
        return text.toString();
    }

    public void read(Action action, String text) {
        List<Binding> read = new ArrayList<>();

        for (String word : text.trim().split("\\s+")) {
            Binding binding = word.isEmpty() ? null : Binding.parse(word);

            if (binding != null) {
                read.add(binding);
            }
        }

        if (!read.isEmpty()) {
            action.bindings.clear();
            action.bindings.addAll(read);
        }
    }

    public String describe(String name, boolean forPad) {
        Binding binding = action(name).first(forPad);
        return binding == null ? "-" : binding.toString();
    }

    private float measure(Action action) {
        float best = 0.0f;

        for (Binding binding : action.bindings) {
            best = Math.max(best, read(binding));
        }
        return best;
    }

    private float read(Binding binding) {
        switch (binding.kind) {
            case KEY: return input.key(binding.code) ? 1.0f : 0.0f;
            case MOUSE: return input.mouseDown(binding.code) ? 1.0f : 0.0f;
            case BUTTON: return pad.down(binding.code) ? 1.0f : 0.0f;
            default: return Math.max(0.0f, pad.axis(binding.code) * binding.sign);
        }
    }

    private boolean anythingHeld() {
        for (Action action : actions.values()) {
            if (measure(action) > 0.3f) {
                return true;
            }
        }
        return false;
    }

    private void listen() {
        Binding found = null;

        if (!listenPad) {
            if (input.lastKey() == GLFW_KEY_ESCAPE) {
                stopListening();
                return;
            }
            if (input.lastKey() >= 0) {
                found = key(input.lastKey());
            } else if (input.lastButton() >= 0) {
                found = mouse(input.lastButton());
            }
        } else {
            if (input.lastKey() == GLFW_KEY_ESCAPE || pad.pressed(Gamepad.BACK)) {
                stopListening();
                return;
            }
            for (int b = 0; b < Gamepad.BUTTONS && found == null; b++) {
                if (b != Gamepad.BACK && pad.pressed(b)) {
                    found = button(b);
                }
            }
            for (int a = 0; a < Gamepad.AXES && found == null; a++) {
                float value = pad.axis(a);

                if (Math.abs(value) > 0.7f) {
                    found = axis(a, value < 0.0f ? -1 : 1);
                }
            }
        }

        if (found != null) {
            Action action = listening;
            Done callback = done;

            rebind(action.name, found);
            stopListening();

            if (callback != null) {
                callback.bound(action, found);
            }
        }
    }

    public static String keyName(int key) {
        if (key >= GLFW_KEY_A && key <= GLFW_KEY_Z) {
            return String.valueOf((char) key);
        }
        if (key >= GLFW_KEY_0 && key <= GLFW_KEY_9) {
            return String.valueOf((char) key);
        }
        if (key >= GLFW_KEY_F1 && key <= GLFW_KEY_F25) {
            return "F" + (key - GLFW_KEY_F1 + 1);
        }
        if (key >= GLFW_KEY_KP_0 && key <= GLFW_KEY_KP_9) {
            return Language.text("taste.ziffernblock") + " " + (key - GLFW_KEY_KP_0);
        }

        switch (key) {
            case GLFW_KEY_SPACE: return Language.text("taste.leertaste");
            case GLFW_KEY_ENTER: return Language.text("taste.eingabe");
            case GLFW_KEY_ESCAPE: return "Esc";
            case GLFW_KEY_TAB: return "Tab";
            case GLFW_KEY_BACKSPACE: return Language.text("taste.ruecktaste");
            case GLFW_KEY_LEFT_SHIFT: return Language.text("taste.umschalt");
            case GLFW_KEY_RIGHT_SHIFT: return Language.text("taste.umschalt") + " R";
            case GLFW_KEY_LEFT_CONTROL: return Language.text("taste.strg");
            case GLFW_KEY_RIGHT_CONTROL: return Language.text("taste.strg") + " R";
            case GLFW_KEY_LEFT_ALT: return "Alt";
            case GLFW_KEY_RIGHT_ALT: return "Alt Gr";
            case GLFW_KEY_UP: return Language.text("taste.hoch");
            case GLFW_KEY_DOWN: return Language.text("taste.runter");
            case GLFW_KEY_LEFT: return Language.text("taste.links");
            case GLFW_KEY_RIGHT: return Language.text("taste.rechts");
            case GLFW_KEY_PAGE_UP: return Language.text("taste.bildhoch");
            case GLFW_KEY_PAGE_DOWN: return Language.text("taste.bildrunter");
            case GLFW_KEY_CAPS_LOCK: return Language.text("taste.feststell");
            case GLFW_KEY_COMMA: return ",";
            case GLFW_KEY_PERIOD: return ".";
            case GLFW_KEY_MINUS: return "-";
            default: return Language.text("taste.nummer", key);
        }
    }

    public static String mouseName(int button) {
        switch (button) {
            case Input.MOUSE_LEFT: return Language.text("maus.links");
            case Input.MOUSE_RIGHT: return Language.text("maus.rechts");
            case Input.MOUSE_MIDDLE: return Language.text("maus.mitte");
            default: return Language.text("maus.taste", button + 1);
        }
    }
}
