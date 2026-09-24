package com.example.engine.ui;

import static org.lwjgl.glfw.GLFW.*;

public final class Input {
    public static final int MOUSE_LEFT = GLFW_MOUSE_BUTTON_LEFT;
    public static final int MOUSE_RIGHT = GLFW_MOUSE_BUTTON_RIGHT;
    public static final int MOUSE_MIDDLE = GLFW_MOUSE_BUTTON_MIDDLE;
    public static final int KEYS = GLFW_KEY_LAST + 1;
    public static final int MOUSE_BUTTONS = 8;

    private final long window;
    private final boolean[] keys = new boolean[KEYS];
    private final boolean[] buttons = new boolean[MOUSE_BUTTONS];

    private boolean cursorFree;
    private boolean firstMouse = true;

    private final StringBuilder typed = new StringBuilder();
    private boolean backspace;
    private int lastKey = -1;
    private int lastButton = -1;
    private float scroll;
    private boolean moved;

    private double lastX;
    private double lastY;
    private float deltaX;
    private float deltaY;

    public Input(long window) {
        this.window = window;

        if (window == 0L) {
            cursorFree = true;
            return;
        }

        cursorFree(false);

        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> key(key, action != GLFW_RELEASE));
        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> button(button, action == GLFW_PRESS));
        glfwSetCursorPosCallback(window, (win, x, y) -> onCursorPos(x, y));
        glfwSetScrollCallback(window, (win, x, y) -> scroll += (float) y);
        glfwSetCharCallback(window, (win, codepoint) -> {
            if (codepoint < 0x10000) {
                typed.append((char) codepoint);
            }
        });
    }

    public static Input detached() {
        return new Input(0L);
    }

    public boolean key(int key) {
        return key >= 0 && key < keys.length && keys[key];
    }

    public boolean mouseDown() {
        return buttons[MOUSE_LEFT];
    }

    public boolean mouseDown(int button) {
        return button >= 0 && button < MOUSE_BUTTONS && buttons[button];
    }

    public float deltaX() {
        return deltaX;
    }

    public float deltaY() {
        return deltaY;
    }

    public float scroll() {
        return scroll;
    }

    public boolean moved() {
        return moved;
    }

    public int lastKey() {
        return lastKey;
    }

    public int lastButton() {
        return lastButton;
    }

    public boolean cursorFree() {
        return cursorFree;
    }

    public void cursorFree(boolean free) {
        cursorFree = free;
        firstMouse = true;

        if (window != 0L) {
            glfwSetInputMode(window, GLFW_CURSOR, free ? GLFW_CURSOR_NORMAL : GLFW_CURSOR_DISABLED);
        }
    }

    public String typed() {
        return typed.toString();
    }

    public boolean backspacePressed() {
        return backspace;
    }

    public float mouseX() {
        return (float) lastX;
    }

    public float mouseY() {
        return (float) lastY;
    }

    public void endFrame() {
        deltaX = 0.0f;
        deltaY = 0.0f;
        scroll = 0.0f;
        typed.setLength(0);
        backspace = false;
        lastKey = -1;
        lastButton = -1;
        moved = false;
    }

    public void key(int key, boolean down) {
        if (key < 0 || key >= keys.length) {
            return;
        }
        if (down && !keys[key]) {
            lastKey = key;
        }
        keys[key] = down;

        if (key == GLFW_KEY_BACKSPACE && down) {
            backspace = true;
        }
    }

    public void button(int button, boolean down) {
        if (button < 0 || button >= MOUSE_BUTTONS) {
            return;
        }
        if (down && !buttons[button]) {
            lastButton = button;
        }
        buttons[button] = down;
    }

    public void cursor(double x, double y) {
        onCursorPos(x, y);
    }

    private void onCursorPos(double x, double y) {
        if (firstMouse) {
            lastX = x;
            lastY = y;
            firstMouse = false;
        }
        if (!cursorFree) {
            deltaX += (float) (x - lastX);
            deltaY += (float) (y - lastY);
        } else if (x != lastX || y != lastY) {
            moved = true;
        }
        lastX = x;
        lastY = y;
    }
}
