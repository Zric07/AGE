package com.example.ui;

import static org.lwjgl.glfw.GLFW.*;

public final class Input {
    private final long window;
    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];

    private boolean mouseDown;
    private boolean cursorFree;
    private boolean firstMouse = true;

    private final StringBuilder typed = new StringBuilder();
    private boolean backspace;

    private double lastX;
    private double lastY;
    private float deltaX;
    private float deltaY;

    public Input(long window) {
        this.window = window;

        cursorFree(false);

        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> onKey(key, action));
        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> onMouseButton(button, action));
        glfwSetCursorPosCallback(window, (win, x, y) -> onCursorPos(x, y));
        glfwSetCharCallback(window, (win, codepoint) -> {
            if (codepoint < 0x10000) {
                typed.append((char) codepoint);
            }
        });
    }

    public boolean key(int key) {
        return key >= 0 && key < keys.length && keys[key];
    }

    public boolean mouseDown() {
        return mouseDown;
    }

    public float deltaX() {
        return deltaX;
    }

    public float deltaY() {
        return deltaY;
    }

    public boolean cursorFree() {
        return cursorFree;
    }

    public void cursorFree(boolean free) {
        cursorFree = free;
        firstMouse = true;
        glfwSetInputMode(window, GLFW_CURSOR,
                free ? GLFW_CURSOR_NORMAL : GLFW_CURSOR_DISABLED);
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
        typed.setLength(0);
        backspace = false;
    }

    private void onKey(int key, int action) {
        if (key < 0 || key >= keys.length) {
            return;
        }
        if (action == GLFW_PRESS) {
            keys[key] = true;
        } else if (action == GLFW_RELEASE) {
            keys[key] = false;
        }
        if (key == GLFW_KEY_TAB && action == GLFW_PRESS) {
            cursorFree(!cursorFree);
        }
        if (key == GLFW_KEY_BACKSPACE && action != GLFW_RELEASE) {
            backspace = true;
        }
    }

    private void onMouseButton(int button, int action) {
        if (button == GLFW_MOUSE_BUTTON_LEFT) {
            mouseDown = action == GLFW_PRESS;
        }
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
        }
        lastX = x;
        lastY = y;
    }
}
