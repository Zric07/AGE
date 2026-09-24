package com.example.engine.editor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.example.engine.math.Vertex;

public final class WorldDocument {
    private static final Pattern WORD = Pattern.compile("\\S+");
    private static final int MOST_UNDO = 200;

    private static final Map<String, Integer> PLACE = Map.ofEntries(
            Map.entry("object", 3), Map.entry("model", 2), Map.entry("light", 1), Map.entry("spot", 1),
            Map.entry("spawn", 1), Map.entry("player", 1), Map.entry("probe", 1), Map.entry("fire", 1),
            Map.entry("smoke", 1), Map.entry("sparks", 1), Map.entry("particles", 1), Map.entry("vehicle", 1),
            Map.entry("ragdoll", 1), Map.entry("zone", 2), Map.entry("sound", 2), Map.entry("decal", 2));

    private static final Set<String> ATTACHED = Set.of("rotate", "scale", "collider", "item", "body", "play", "feet",
            "look", "face", "adopt", "decalnormal");

    private static final Set<String> TURNS = Set.of("object", "model");

    public static final class Entry {
        public final int line;
        public final int end;
        public final String keyword;

        Entry(int line, int end, String keyword) {
            this.line = line;
            this.end = end;
            this.keyword = keyword;
        }

        public boolean turns() {
            return TURNS.contains(keyword);
        }

        @Override
        public String toString() {
            return keyword + "@" + (line + 1);
        }
    }

    private static final class Change {
        final int line;
        final String before;
        final String after;

        Change(int line, String before, String after) {
            this.line = line;
            this.before = before;
            this.after = after;
        }
    }

    private final List<String> lines = new ArrayList<>();
    private final Deque<List<Change>> undo = new ArrayDeque<>();
    private final Deque<List<Change>> redo = new ArrayDeque<>();
    private List<Change> open;
    private int depth;
    private int version;
    private int savedVersion;
    private List<Entry> entries;
    private int entriesVersion = -1;

    public static WorldDocument parse(String text) {
        WorldDocument document = new WorldDocument();
        String[] rows = text.split("\r?\n", -1);
        int count = rows.length;

        if (count > 0 && rows[count - 1].isEmpty()) {
            count--;
        }
        for (int i = 0; i < count; i++) {
            document.lines.add(rows[i]);
        }
        return document;
    }

    public String text() {
        StringBuilder text = new StringBuilder();

        for (String line : lines) {
            text.append(line).append('\n');
        }
        return text.toString();
    }

    public int size() {
        return lines.size();
    }

    public String line(int index) {
        return lines.get(index);
    }

    public int version() {
        return version;
    }

    public boolean changed() {
        return version != savedVersion;
    }

    public void saved() {
        savedVersion = version;
    }

    public static boolean placeable(String keyword) {
        return PLACE.containsKey(keyword);
    }

    public static int positionIndex(String keyword) {
        Integer index = PLACE.get(keyword);
        return index == null ? -1 : index;
    }

    public List<Entry> entries() {
        if (entriesVersion == version) {
            return entries;
        }

        List<Entry> found = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String keyword = keyword(lines.get(i));

            if (!PLACE.containsKey(keyword)) {
                continue;
            }

            int end = i + 1;

            while (end < lines.size() && ATTACHED.contains(keyword(lines.get(end)))) {
                end++;
            }
            found.add(new Entry(i, end, keyword));
        }

        entries = found;
        entriesVersion = version;
        return found;
    }

    public Entry entryAt(int line) {
        for (Entry entry : entries()) {
            if (line >= entry.line && line < entry.end) {
                return entry;
            }
        }
        return null;
    }

    public void begin() {
        if (depth++ == 0) {
            open = new ArrayList<>();
        }
    }

    public void commit() {
        if (depth == 0 || --depth > 0) {
            return;
        }

        if (!open.isEmpty()) {
            undo.push(open);
            redo.clear();

            while (undo.size() > MOST_UNDO) {
                undo.removeLast();
            }
        }
        open = null;
    }

    public void rollback() {
        if (depth == 0) {
            return;
        }

        for (int i = open.size() - 1; i >= 0; i--) {
            apply(open.get(i), true);
        }
        open = null;
        depth = 0;
    }

    public void set(int index, String text) {
        String before = lines.get(index);

        if (before.equals(text)) {
            return;
        }
        record(new Change(index, before, text));
        lines.set(index, text);
        version++;
    }

    public void insert(int index, String text) {
        record(new Change(index, null, text));
        lines.add(index, text);
        version++;
    }

    public void delete(int index) {
        record(new Change(index, lines.get(index), null));
        lines.remove(index);
        version++;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public boolean undo() {
        if (undo.isEmpty() || depth > 0) {
            return false;
        }

        List<Change> group = undo.pop();

        for (int i = group.size() - 1; i >= 0; i--) {
            apply(group.get(i), true);
        }
        redo.push(group);
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty() || depth > 0) {
            return false;
        }

        List<Change> group = redo.pop();

        for (Change change : group) {
            apply(change, false);
        }
        undo.push(group);
        return true;
    }

    public Vertex position(Entry entry) {
        int at = positionIndex(entry.keyword);
        return at < 0 ? null : vertex(lines.get(entry.line), at, 0.0f);
    }

    public void move(Entry entry, float x, float y, float z) {
        int at = positionIndex(entry.keyword);

        if (at >= 0) {
            set(entry.line, replace(lines.get(entry.line), at, x, y, z));
        }
    }

    public Vertex rotation(Entry entry) {
        int line = find(entry, "rotate");
        return line < 0 ? new Vertex() : vertex(lines.get(line), 1, 0.0f);
    }

    public void rotate(Entry entry, float x, float y, float z) {
        if (!entry.turns()) {
            return;
        }

        int line = find(entry, "rotate");
        String text = "rotate " + format(x) + " " + format(y) + " " + format(z);

        if (line < 0) {
            insert(entry.line + 1, text);
        } else {
            set(line, text);
        }
    }

    public Vertex scale(Entry entry) {
        int line = find(entry, "scale");

        if (line < 0) {
            return new Vertex(1.0f, 1.0f, 1.0f);
        }

        String[] word = words(lines.get(line));

        if (word.length < 4) {
            float s = number(word, 1, 1.0f);
            return new Vertex(s, s, s);
        }
        return vertex(lines.get(line), 1, 1.0f);
    }

    public void scale(Entry entry, float x, float y, float z) {
        if (!entry.turns()) {
            return;
        }

        int line = find(entry, "scale");
        String text = x == y && y == z ? "scale " + format(x)
                : "scale " + format(x) + " " + format(y) + " " + format(z);

        if (line < 0) {
            insert(entry.line + 1, text);
        } else {
            set(line, text);
        }
    }

    public String name(Entry entry) {
        String[] word = words(lines.get(entry.line));

        switch (entry.keyword) {
            case "object":
                return word.length > 6 ? word[6] : word.length > 1 ? word[1] : "object";
            case "model":
                return word.length > 5 ? word[5] : word.length > 1 ? shortName(word[1]) : "model";
            case "zone":
            case "sound":
            case "decal":
                return entry.keyword + " " + (word.length > 1 ? shortName(word[1]) : "");
            default:
                return entry.keyword;
        }
    }

    public int duplicate(Entry entry, float dx, float dz) {
        begin();
        int at = entry.end;

        for (int i = entry.line; i < entry.end; i++) {
            insert(at + i - entry.line, lines.get(i));
        }

        Entry copy = entryAt(at);
        Vertex p = position(copy);

        if (p != null) {
            move(copy, p.x + dx, p.y, p.z + dz);
        }
        commit();
        return at;
    }

    public void remove(Entry entry) {
        begin();

        for (int i = entry.end - 1; i >= entry.line; i--) {
            delete(i);
        }
        commit();
    }

    public int append(String... newLines) {
        begin();
        int at = lines.size();

        for (int i = 0; i < newLines.length; i++) {
            insert(at + i, newLines[i]);
        }
        commit();
        return at;
    }

    public void replaceEntry(Entry entry, List<String> replacement) {
        begin();

        for (int i = entry.end - 1; i >= entry.line; i--) {
            if (i - entry.line >= replacement.size()) {
                delete(i);
            }
        }
        for (int i = 0; i < replacement.size(); i++) {
            if (entry.line + i < entry.end) {
                set(entry.line + i, replacement.get(i));
            } else {
                insert(entry.line + i, replacement.get(i));
            }
        }
        commit();
    }

    public List<String> materials() {
        List<String> names = new ArrayList<>();

        for (String line : lines) {
            String[] word = words(line);

            if (word.length > 1 && word[0].equals("material")) {
                names.add(word[1]);
            }
        }
        return names;
    }

    public List<String> meshes() {
        List<String> names = new ArrayList<>();

        for (String line : lines) {
            String[] word = words(line);

            if (word.length > 1 && word[0].equals("mesh")) {
                names.add(word[1]);
            }
        }
        return names;
    }

    public static String format(float value) {
        if (Math.abs(value) < 0.0005f) {
            return "0.0";
        }

        String text = String.format(Locale.ROOT, "%.3f", value);

        while (text.endsWith("0") && !text.endsWith(".0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    static String keyword(String line) {
        String trimmed = line.trim();

        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return "";
        }

        int space = 0;

        while (space < trimmed.length() && !Character.isWhitespace(trimmed.charAt(space))) {
            space++;
        }
        return trimmed.substring(0, space);
    }

    static String replace(String line, int at, float x, float y, float z) {
        Matcher matcher = WORD.matcher(line);
        StringBuilder out = new StringBuilder();
        int index = 0;
        int last = 0;
        float[] values = { x, y, z };

        while (matcher.find()) {
            if (index >= at && index < at + 3) {
                out.append(line, last, matcher.start()).append(format(values[index - at]));
                last = matcher.end();
            }
            index++;
        }
        return out.append(line.substring(last)).toString();
    }

    private int find(Entry entry, String keyword) {
        for (int i = entry.line + 1; i < entry.end; i++) {
            if (keyword(lines.get(i)).equals(keyword)) {
                return i;
            }
        }
        return -1;
    }

    private void record(Change change) {
        if (open != null) {
            open.add(change);
            return;
        }

        List<Change> alone = new ArrayList<>();
        alone.add(change);
        undo.push(alone);
        redo.clear();

        while (undo.size() > MOST_UNDO) {
            undo.removeLast();
        }
    }

    private void apply(Change change, boolean backwards) {
        String from = backwards ? change.after : change.before;
        String to = backwards ? change.before : change.after;

        if (from == null) {
            lines.add(change.line, to);
        } else if (to == null) {
            lines.remove(change.line);
        } else {
            lines.set(change.line, to);
        }
        version++;
    }

    private static Vertex vertex(String line, int at, float missing) {
        String[] word = words(line);
        return new Vertex(number(word, at, missing), number(word, at + 1, missing), number(word, at + 2, missing));
    }

    private static float number(String[] word, int at, float missing) {
        if (at >= word.length) {
            return missing;
        }

        try {
            return Float.parseFloat(word[at]);
        } catch (NumberFormatException broken) {
            return missing;
        }
    }

    private static String[] words(String line) {
        String trimmed = line.trim();
        return trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
    }

    private static String shortName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }
}
