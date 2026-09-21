package com.example;

public final class Check {
    static int passed;
    static int failed;

    private Check() {
    }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-52s %-7s %s%n", name, pass ? "ok" : "FEHLER", detail);

        if (pass) {
            passed++;
        } else {
            failed++;
        }
    }

    static boolean near(float a, float b) {
        return near(a, b, 0.01f);
    }

    static boolean near(float a, float b, float tolerance) {
        return Math.abs(a - b) <= tolerance;
    }

    static void sleep(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
