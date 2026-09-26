package com.example.engine.model;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

final class FbxFile {
    static final String MAGIC = "Kaydara FBX Binary  ";

    static final class Node {
        final String name;
        final List<Object> values = new ArrayList<>();
        final List<Node> children = new ArrayList<>();

        Node(String name) {
            this.name = name;
        }

        Node child(String wanted) {
            for (Node child : children) {
                if (child.name.equals(wanted)) {
                    return child;
                }
            }
            return null;
        }

        List<Node> all(String wanted) {
            List<Node> found = new ArrayList<>();

            for (Node child : children) {
                if (child.name.equals(wanted)) {
                    found.add(child);
                }
            }
            return found;
        }

        Object value(int index) {
            return index < values.size() ? values.get(index) : null;
        }

        String text(int index) {
            Object value = value(index);
            return value == null ? "" : String.valueOf(value);
        }

        long id() {
            Object value = value(0);
            return value instanceof Number ? ((Number) value).longValue() : 0L;
        }

        double number(int index, double fallback) {
            Object value = value(index);
            return value instanceof Number ? ((Number) value).doubleValue() : fallback;
        }

        double[] doubles(String wanted) {
            Node child = child(wanted);
            return child == null ? null : toDoubles(child);
        }

        int[] ints(String wanted) {
            Node child = child(wanted);
            return child == null ? null : toInts(child);
        }

        long[] longs(String wanted) {
            Node child = child(wanted);

            if (child == null) {
                return null;
            }

            Object value = child.value(0);

            if (value instanceof long[]) {
                return (long[]) value;
            }

            double[] numbers = toDoubles(child);
            long[] out = new long[numbers.length];

            for (int i = 0; i < out.length; i++) {
                out[i] = (long) numbers[i];
            }
            return out;
        }

        String string(String wanted, String fallback) {
            Node child = child(wanted);
            return child == null ? fallback : child.text(0);
        }
    }

    final int version;
    final boolean binary;
    final Node root;

    private FbxFile(int version, boolean binary, Node root) {
        this.version = version;
        this.binary = binary;
        this.root = root;
    }

    static FbxFile parse(byte[] data) {
        if (data.length > 27 && new String(data, 0, 20, StandardCharsets.ISO_8859_1).equals(MAGIC)) {
            return binary(data);
        }
        return ascii(new String(data, StandardCharsets.UTF_8));
    }

    static double[] toDoubles(Node node) {
        if (node.values.size() == 1) {
            Object only = node.values.get(0);

            if (only instanceof double[]) {
                return (double[]) only;
            }
            if (only instanceof float[]) {
                float[] f = (float[]) only;
                double[] out = new double[f.length];

                for (int i = 0; i < f.length; i++) {
                    out[i] = f[i];
                }
                return out;
            }
            if (only instanceof int[]) {
                int[] n = (int[]) only;
                double[] out = new double[n.length];

                for (int i = 0; i < n.length; i++) {
                    out[i] = n[i];
                }
                return out;
            }
            if (only instanceof long[]) {
                long[] n = (long[]) only;
                double[] out = new double[n.length];

                for (int i = 0; i < n.length; i++) {
                    out[i] = n[i];
                }
                return out;
            }
        }

        Node list = node.child("a");
        List<Object> source = list != null ? list.values : node.values;
        double[] out = new double[source.size()];

        for (int i = 0; i < out.length; i++) {
            Object value = source.get(i);
            out[i] = value instanceof Number ? ((Number) value).doubleValue() : 0.0;
        }
        return out;
    }

    static int[] toInts(Node node) {
        if (node.values.size() == 1 && node.values.get(0) instanceof int[]) {
            return (int[]) node.values.get(0);
        }

        double[] numbers = toDoubles(node);
        int[] out = new int[numbers.length];

        for (int i = 0; i < out.length; i++) {
            out[i] = (int) numbers[i];
        }
        return out;
    }

    private static FbxFile binary(byte[] data) {
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int version = in.getInt(23);
        boolean wide = version >= 7500;
        Node root = new Node("");
        int at = 27;

        while (at < data.length) {
            long[] next = new long[1];
            Node node = record(in, at, wide, next);

            if (node == null) {
                break;
            }
            root.children.add(node);
            at = (int) next[0];
        }
        return new FbxFile(version, true, root);
    }

    private static Node record(ByteBuffer in, int at, boolean wide, long[] next) {
        if (at + (wide ? 25 : 13) > in.capacity()) {
            return null;
        }

        long end = wide ? in.getLong(at) : in.getInt(at) & 0xFFFFFFFFL;
        long count = wide ? in.getLong(at + 8) : in.getInt(at + 4) & 0xFFFFFFFFL;
        int length = in.get(at + (wide ? 24 : 12)) & 0xFF;
        int pos = at + (wide ? 25 : 13);

        if (end == 0) {
            next[0] = pos;
            return null;
        }

        String name = new String(bytes(in, pos, length), StandardCharsets.ISO_8859_1);
        pos += length;
        Node node = new Node(name);

        for (long i = 0; i < count; i++) {
            pos = property(in, pos, node.values);
        }

        while (pos < end) {
            long[] after = new long[1];
            Node child = record(in, pos, wide, after);
            pos = (int) after[0];

            if (child == null) {
                break;
            }
            node.children.add(child);
        }

        next[0] = end;
        return node;
    }

    private static int property(ByteBuffer in, int pos, List<Object> into) {
        char type = (char) in.get(pos);
        pos++;

        switch (type) {
            case 'Y' -> {
                into.add((int) in.getShort(pos));
                return pos + 2;
            }
            case 'C' -> {
                into.add(in.get(pos) != 0);
                return pos + 1;
            }
            case 'I' -> {
                into.add(in.getInt(pos));
                return pos + 4;
            }
            case 'F' -> {
                into.add((double) in.getFloat(pos));
                return pos + 4;
            }
            case 'D' -> {
                into.add(in.getDouble(pos));
                return pos + 8;
            }
            case 'L' -> {
                into.add(in.getLong(pos));
                return pos + 8;
            }
            case 'S' -> {
                int length = in.getInt(pos);
                String text = new String(bytes(in, pos + 4, length), StandardCharsets.UTF_8);
                int split = text.indexOf("\u0000\u0001");
                into.add(split < 0 ? text : text.substring(split + 2) + "::" + text.substring(0, split));
                return pos + 4 + length;
            }
            case 'R' -> {
                int length = in.getInt(pos);
                into.add(bytes(in, pos + 4, length));
                return pos + 4 + length;
            }
            case 'f', 'd', 'l', 'i', 'b' -> {
                int count = in.getInt(pos);
                int encoding = in.getInt(pos + 4);
                int length = in.getInt(pos + 8);
                byte[] raw = bytes(in, pos + 12, length);

                if (encoding == 1) {
                    raw = inflate(raw, count * width(type));
                }

                ByteBuffer array = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
                into.add(array(array, type, count));
                return pos + 12 + length;
            }
            default -> throw new IllegalArgumentException("unbekannter FBX-Wert '" + type + "'");
        }
    }

    private static Object array(ByteBuffer array, char type, int count) {
        switch (type) {
            case 'f' -> {
                float[] out = new float[count];
                array.asFloatBuffer().get(out);
                return out;
            }
            case 'd' -> {
                double[] out = new double[count];
                array.asDoubleBuffer().get(out);
                return out;
            }
            case 'l' -> {
                long[] out = new long[count];
                array.asLongBuffer().get(out);
                return out;
            }
            case 'i' -> {
                int[] out = new int[count];
                array.asIntBuffer().get(out);
                return out;
            }
            default -> {
                int[] out = new int[count];

                for (int i = 0; i < count; i++) {
                    out[i] = array.get(i) != 0 ? 1 : 0;
                }
                return out;
            }
        }
    }

    private static int width(char type) {
        return type == 'd' || type == 'l' ? 8 : type == 'b' ? 1 : 4;
    }

    private static byte[] bytes(ByteBuffer in, int pos, int length) {
        byte[] out = new byte[length];
        ByteBuffer view = in.duplicate();
        view.position(pos);
        view.get(out);
        return out;
    }

    private static byte[] inflate(byte[] packed, int expected) {
        Inflater inflater = new Inflater();
        inflater.setInput(packed);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(expected, 16));
        byte[] buffer = new byte[Math.max(Math.min(expected, 1 << 20), 1024)];

        try {
            while (!inflater.finished()) {
                int got = inflater.inflate(buffer);

                if (got == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                out.write(buffer, 0, got);
            }
        } catch (DataFormatException broken) {
            throw new IllegalArgumentException("FBX-Daten beschaedigt: " + broken.getMessage());
        } finally {
            inflater.end();
        }
        return out.toByteArray();
    }

    private static FbxFile ascii(String text) {
        Ascii reader = new Ascii(text);
        Node root = new Node("");
        reader.children(root, false);
        Node header = root.child("FBXHeaderExtension");
        int version = 7400;

        if (header != null && header.child("FBXVersion") != null) {
            version = (int) header.child("FBXVersion").number(0, 7400);
        }
        return new FbxFile(version, false, root);
    }

    private static final class Ascii {
        private final String text;
        private int at;

        Ascii(String text) {
            this.text = text;
        }

        void children(Node parent, boolean closed) {
            while (true) {
                skip();

                if (at >= text.length()) {
                    return;
                }
                if (text.charAt(at) == '}') {
                    at++;
                    return;
                }

                String name = word();
                skip();

                if (at >= text.length() || text.charAt(at) != ':') {
                    throw new IllegalArgumentException("FBX-Text: ':' erwartet nach '" + name + "'");
                }
                at++;

                Node node = new Node(name);
                values(node);
                skip();

                if (at < text.length() && text.charAt(at) == '{') {
                    at++;
                    children(node, true);
                }
                parent.children.add(node);
            }
        }

        private void values(Node node) {
            while (true) {
                skipInline();

                if (at >= text.length()) {
                    return;
                }

                char c = text.charAt(at);

                if (c == '\n' || c == '{' || c == '}') {
                    return;
                }
                if (c == ',') {
                    at++;
                    continue;
                }
                if (c == '"') {
                    int end = text.indexOf('"', at + 1);
                    node.values.add(text.substring(at + 1, end));
                    at = end + 1;
                    continue;
                }
                if (c == '*') {
                    at++;
                    word();
                    continue;
                }

                String token = word();

                if (token.isEmpty()) {
                    at++;
                    continue;
                }
                node.values.add(number(token));
            }
        }

        private static Object number(String token) {
            try {
                if (token.indexOf('.') < 0 && token.indexOf('e') < 0 && token.indexOf('E') < 0) {
                    long value = Long.parseLong(token);
                    return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE ? (Object) (int) value : (Object) value;
                }
                return Double.parseDouble(token);
            } catch (NumberFormatException word) {
                return token;
            }
        }

        private String word() {
            int start = at;

            while (at < text.length()) {
                char c = text.charAt(at);

                if (Character.isWhitespace(c) || c == ':' || c == ',' || c == '{' || c == '}' || c == '"') {
                    break;
                }
                at++;
            }
            return text.substring(start, at);
        }

        private void skip() {
            while (at < text.length()) {
                char c = text.charAt(at);

                if (c == ';') {
                    while (at < text.length() && text.charAt(at) != '\n') {
                        at++;
                    }
                } else if (Character.isWhitespace(c) || c == ',') {
                    at++;
                } else {
                    return;
                }
            }
        }

        private void skipInline() {
            while (at < text.length()) {
                char c = text.charAt(at);

                if (c == ';') {
                    while (at < text.length() && text.charAt(at) != '\n') {
                        at++;
                    }
                } else if (c == ' ' || c == '\t' || c == '\r') {
                    at++;
                } else if (c == '\n' && continues()) {
                    at++;
                } else {
                    return;
                }
            }
        }

        private boolean continues() {
            int back = at - 1;

            while (back >= 0 && (text.charAt(back) == ' ' || text.charAt(back) == '\t' || text.charAt(back) == '\r')) {
                back--;
            }
            return back >= 0 && text.charAt(back) == ',';
        }
    }
}
