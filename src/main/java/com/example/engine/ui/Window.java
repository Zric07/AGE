package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.system.MemoryUtil.NULL;

public class Window {
    private final long[] pointers = new long[Pointer.values().length];
    private Pointer shownPointer = Pointer.ARROW;

    public enum Mode { WINDOW, BORDERLESS, FULLSCREEN }

    public static final class VideoMode {
        public final int width;
        public final int height;
        public final int refresh;

        public VideoMode(int width, int height, int refresh) {
            this.width = width;
            this.height = height;
            this.refresh = refresh;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof VideoMode && ((VideoMode) other).width == width
                    && ((VideoMode) other).height == height && ((VideoMode) other).refresh == refresh;
        }

        @Override
        public int hashCode() {
            return (width * 31 + height) * 31 + refresh;
        }

        @Override
        public String toString() {
            return width + " x " + height + " (" + refresh + " Hz)";
        }
    }

    private static final int[][] VERSIONS = { { 4, 6 }, { 4, 5 }, { 4, 4 }, { 4, 3 }, { 4, 1 }, { 3, 3 } };

    private final long handle;
    private final int[] frameWidth = new int[1];
    private final int[] frameHeight = new int[1];
    private final int[] windowWidth = new int[1];
    private final int[] windowHeight = new int[1];
    private final int[] savedX = { 100 };
    private final int[] savedY = { 100 };
    private int savedWidth;
    private int savedHeight;
    private Mode mode = Mode.WINDOW;
    private boolean vsync = true;

    public Window(int width, int height, String title) {
        if (!glfwInit()) {
            throw new IllegalStateException("GLFW konnte nicht initialisiert werden.");
        }

        long made = NULL;

        for (int[] version : VERSIONS) {
            glfwDefaultWindowHints();
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, version[0]);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, version[1]);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
            glfwWindowHint(GLFW_OPENGL_DEBUG_CONTEXT, Boolean.getBoolean("agej.debug") ? GLFW_TRUE : GLFW_FALSE);
            glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);

            made = glfwCreateWindow(width, height, title, NULL, NULL);

            if (made != NULL) {
                break;
            }
        }

        handle = made;

        if (handle == NULL) {
            glfwTerminate();
            throw new RuntimeException("Fenster konnte nicht erstellt werden.");
        }

        savedWidth = width;
        savedHeight = height;

        glfwMakeContextCurrent(handle);
        glfwSwapInterval(1);
        glfwShowWindow(handle);

        GL.createCapabilities();
    }

    public long handle() {
        return handle;
    }

    public boolean shouldClose() {
        return glfwWindowShouldClose(handle);
    }

    public void close() {
        glfwSetWindowShouldClose(handle, true);
    }

    public int width() {
        glfwGetFramebufferSize(handle, frameWidth, frameHeight);
        return Math.max(frameWidth[0], 1);
    }

    public int height() {
        glfwGetFramebufferSize(handle, frameWidth, frameHeight);
        return Math.max(frameHeight[0], 1);
    }

    public float pixelRatio() {
        glfwGetWindowSize(handle, windowWidth, windowHeight);
        return windowWidth[0] > 0 ? (float) width() / windowWidth[0] : 1.0f;
    }

    public boolean focused() {
        return glfwGetWindowAttrib(handle, GLFW_FOCUSED) == GLFW_TRUE;
    }

    public boolean minimised() {
        return glfwGetWindowAttrib(handle, GLFW_ICONIFIED) == GLFW_TRUE;
    }

    public Mode mode() {
        return mode;
    }

    public boolean vsync() {
        return vsync;
    }

    public void vsync(boolean on) {
        vsync = on;
        glfwSwapInterval(on ? 1 : 0);
    }

    public List<VideoMode> modes() {
        List<VideoMode> found = new ArrayList<>();
        GLFWVidMode.Buffer all = glfwGetVideoModes(monitor());

        if (all != null) {
            for (int i = 0; i < all.limit(); i++) {
                GLFWVidMode one = all.get(i);
                VideoMode made = new VideoMode(one.width(), one.height(), one.refreshRate());

                if (made.width >= 800 && made.height >= 600 && !found.contains(made)) {
                    found.add(made);
                }
            }
        }

        found.sort((a, b) -> a.width != b.width ? Integer.compare(b.width, a.width)
                : a.height != b.height ? Integer.compare(b.height, a.height) : Integer.compare(b.refresh, a.refresh));

        if (found.isEmpty()) {
            found.add(desktop());
        }
        return found;
    }

    public VideoMode desktop() {
        GLFWVidMode now = glfwGetVideoMode(monitor());
        return now == null ? new VideoMode(1280, 720, 60) : new VideoMode(now.width(), now.height(), now.refreshRate());
    }

    public void display(Mode wanted, int width, int height, int refresh) {
        long monitor = monitor();

        if (mode == Mode.WINDOW) {
            glfwGetWindowPos(handle, savedX, savedY);
        }

        switch (wanted) {
            case FULLSCREEN:
                glfwSetWindowMonitor(handle, monitor, 0, 0, width, height, refresh > 0 ? refresh : GLFW_DONT_CARE);
                break;
            case BORDERLESS:
                VideoMode desk = desktop();
                glfwSetWindowMonitor(handle, monitor, 0, 0, desk.width, desk.height, desk.refresh);
                break;
            default:
                savedWidth = width > 0 ? width : savedWidth;
                savedHeight = height > 0 ? height : savedHeight;
                glfwSetWindowMonitor(handle, NULL, savedX[0], savedY[0], savedWidth, savedHeight, GLFW_DONT_CARE);
                break;
        }

        mode = wanted;
        vsync(vsync);
    }

    public void pointer(Pointer shape) {
        if (shape == shownPointer) {
            return;
        }

        shownPointer = shape;
        int ordinal = shape.ordinal();

        if (pointers[ordinal] == 0L && shape != Pointer.ARROW) {
            int standard = switch (shape) {
                case TEXT -> GLFW_IBEAM_CURSOR;
                case HAND -> GLFW_HAND_CURSOR;
                case ACROSS -> GLFW_HRESIZE_CURSOR;
                case UPDOWN -> GLFW_VRESIZE_CURSOR;
                default -> GLFW_ARROW_CURSOR;
            };
            pointers[ordinal] = glfwCreateStandardCursor(standard);
        }
        glfwSetCursor(handle, pointers[ordinal]);
    }

    public void swap() {
        glfwSwapBuffers(handle);
        glfwPollEvents();
    }

    public void destroy() {
        for (long pointer : pointers) {
            if (pointer != 0L) {
                glfwDestroyCursor(pointer);
            }
        }
        glfwDestroyWindow(handle);
        glfwTerminate();
    }

    private long monitor() {
        long current = glfwGetWindowMonitor(handle);

        if (current != NULL) {
            return current;
        }

        PointerBuffer monitors = glfwGetMonitors();

        if (monitors == null || monitors.limit() <= 1) {
            return glfwGetPrimaryMonitor();
        }

        int[] x = new int[1];
        int[] y = new int[1];
        glfwGetWindowPos(handle, x, y);
        glfwGetWindowSize(handle, windowWidth, windowHeight);

        int centreX = x[0] + windowWidth[0] / 2;
        int centreY = y[0] + windowHeight[0] / 2;

        for (int i = 0; i < monitors.limit(); i++) {
            long candidate = monitors.get(i);
            int[] mx = new int[1];
            int[] my = new int[1];
            GLFWVidMode size = glfwGetVideoMode(candidate);

            glfwGetMonitorPos(candidate, mx, my);

            if (size != null && centreX >= mx[0] && centreX < mx[0] + size.width()
                    && centreY >= my[0] && centreY < my[0] + size.height()) {
                return candidate;
            }
        }
        return glfwGetPrimaryMonitor();
    }
}
