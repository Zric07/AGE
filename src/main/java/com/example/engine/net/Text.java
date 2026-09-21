package com.example.engine.net;

final class Text {
    private Text() {
    }

    static String word(String text, String fallback) {
        if (text == null || text.isBlank()) {
            return fallback;
        }

        String clean = text.trim().replaceAll("[\\s:]+", "_");
        return clean.length() > 24 ? clean.substring(0, 24) : clean;
    }

    static String line(String text) {
        return text.replaceAll("[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]", " ");
    }

    static float number(String text) {
        try {
            float value = Float.parseFloat(text);
            return Float.isFinite(value) ? value : Float.NaN;
        } catch (NumberFormatException failure) {
            return Float.NaN;
        }
    }

    static int whole(String text, int fallback) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException failure) {
            return fallback;
        }
    }
}
