package com.example.engine.ui;

import java.util.Arrays;

import org.lwjgl.glfw.GLFWGamepadState;

import static org.lwjgl.glfw.GLFW.*;

public final class Gamepad {
    public static final int A = 0;
    public static final int B = 1;
    public static final int X = 2;
    public static final int Y = 3;
    public static final int LB = 4;
    public static final int RB = 5;
    public static final int BACK = 6;
    public static final int START = 7;
    public static final int GUIDE = 8;
    public static final int LEFT_STICK = 9;
    public static final int RIGHT_STICK = 10;
    public static final int UP = 11;
    public static final int RIGHT = 12;
    public static final int DOWN = 13;
    public static final int LEFT = 14;
    public static final int BUTTONS = 15;

    public static final int LEFT_X = 0;
    public static final int LEFT_Y = 1;
    public static final int RIGHT_X = 2;
    public static final int RIGHT_Y = 3;
    public static final int LEFT_TRIGGER = 4;
    public static final int RIGHT_TRIGGER = 5;
    public static final int AXES = 6;

    private static final String[] BUTTON_KEYS = { "A", "B", "X", "Y", "LB", "RB", "pad.zurueck", "pad.start",
            "pad.guide", "pad.lstick.druck", "pad.rstick.druck", "pad.kreuz.hoch", "pad.kreuz.rechts",
            "pad.kreuz.runter", "pad.kreuz.links" };

    public float deadzone = 0.18f;
    public float triggerDeadzone = 0.06f;
    public float curve = 1.5f;

    private final float[] raw = new float[AXES];
    private final float[] shaped = new float[AXES];
    private final boolean[] down = new boolean[BUTTONS];
    private final boolean[] before = new boolean[BUTTONS];
    private final boolean[] buttons = new boolean[BUTTONS];
    private GLFWGamepadState state;
    private int joystick = -1;
    private String name = "";
    private float rescan;
    private boolean used;

    public static String buttonName(int button) {
        if (button < 0 || button >= BUTTON_KEYS.length) {
            return "?";
        }
        String key = BUTTON_KEYS[button];
        return key.startsWith("pad.") ? Language.text(key) : key;
    }

    public static String axisName(int axis, int sign) {
        switch (axis) {
            case LEFT_TRIGGER: return "LT";
            case RIGHT_TRIGGER: return "RT";
            case LEFT_X: return Language.text(sign < 0 ? "pad.lstick.links" : "pad.lstick.rechts");
            case LEFT_Y: return Language.text(sign < 0 ? "pad.lstick.hoch" : "pad.lstick.runter");
            case RIGHT_X: return Language.text(sign < 0 ? "pad.rstick.links" : "pad.rstick.rechts");
            case RIGHT_Y: return Language.text(sign < 0 ? "pad.rstick.hoch" : "pad.rstick.runter");
            default: return "?";
        }
    }

    public void poll(float dt) {
        rescan -= dt;

        if (joystick >= 0 && !glfwJoystickIsGamepad(joystick)) {
            joystick = -1;
            name = "";
        }

        if (joystick < 0 && rescan <= 0.0f) {
            rescan = 1.0f;

            for (int jid = GLFW_JOYSTICK_1; jid <= GLFW_JOYSTICK_LAST; jid++) {
                if (glfwJoystickIsGamepad(jid)) {
                    joystick = jid;
                    String found = glfwGetGamepadName(jid);
                    name = found == null ? "Gamepad" : found;
                    break;
                }
            }
        }

        if (joystick < 0) {
            clear();
            return;
        }

        if (state == null) {
            state = GLFWGamepadState.create();
        }

        if (!glfwGetGamepadState(joystick, state)) {
            clear();
            return;
        }

        for (int i = 0; i < BUTTONS; i++) {
            buttons[i] = state.buttons(i) == GLFW_PRESS;
        }
        for (int i = 0; i < AXES; i++) {
            raw[i] = state.axes(i);
        }
        apply(raw, buttons);
    }

    public void apply(float[] axes, boolean[] pressed) {
        System.arraycopy(down, 0, before, 0, BUTTONS);
        used = false;

        for (int i = 0; i < BUTTONS; i++) {
            down[i] = i < pressed.length && pressed[i];
            used |= down[i];
        }

        stick(axes, LEFT_X, LEFT_Y);
        stick(axes, RIGHT_X, RIGHT_Y);
        shaped[LEFT_TRIGGER] = trigger(axes[LEFT_TRIGGER]);
        shaped[RIGHT_TRIGGER] = trigger(axes[RIGHT_TRIGGER]);

        for (float value : shaped) {
            used |= Math.abs(value) > 0.3f;
        }
    }

    public void clear() {
        System.arraycopy(down, 0, before, 0, BUTTONS);
        Arrays.fill(down, false);
        Arrays.fill(shaped, 0.0f);
        used = false;
    }

    public boolean connected() {
        return joystick >= 0;
    }

    public String name() {
        return name;
    }

    public boolean used() {
        return used;
    }

    public boolean down(int button) {
        return button >= 0 && button < BUTTONS && down[button];
    }

    public boolean pressed(int button) {
        return down(button) && !before[button];
    }

    public boolean released(int button) {
        return button >= 0 && button < BUTTONS && !down[button] && before[button];
    }

    public float axis(int axis) {
        return axis >= 0 && axis < AXES ? shaped[axis] : 0.0f;
    }

    private void stick(float[] axes, int ax, int ay) {
        float x = axes[ax];
        float y = axes[ay];
        float length = (float) Math.sqrt(x * x + y * y);

        if (length <= deadzone) {
            shaped[ax] = 0.0f;
            shaped[ay] = 0.0f;
            return;
        }

        float amount = Math.min((length - deadzone) / (1.0f - deadzone), 1.0f);
        float scale = (float) Math.pow(amount, curve) / length;

        shaped[ax] = x * scale;
        shaped[ay] = y * scale;
    }

    private float trigger(float value) {
        float amount = (value + 1.0f) * 0.5f;
        return amount <= triggerDeadzone ? 0.0f : Math.min((amount - triggerDeadzone) / (1.0f - triggerDeadzone), 1.0f);
    }
}
