package com.example.engine.editor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.example.engine.ui.Button;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.TextField;

final class Outline {
    static final String[] GROUPS = { "objekte", "figuren", "lichter", "effekte", "spiel", "sonstiges" };

    private final Editor editor;
    private final Panel page;
    private final TextField search;
    private final Label count;
    private final Panel rows;
    private final Set<String> closed = new HashSet<>();
    private String shown = "";

    Outline(Editor editor, Panel page) {
        this.editor = editor;
        this.page = page;
        search = page.add(new TextField());
        search.placeholder(Language.text("editor.szene.suchen"));
        search.maxLength = 40;
        search.tip(Language.text("editor.szene.suchen.tipp"));
        count = page.add(new Label("").tint(editor.gui().theme.textOff));
        rows = page.add(Panel.column());
        rows.spacing = 3.0f;
    }

    static String group(String keyword) {
        return switch (keyword) {
            case "object", "prefab" -> "objekte";
            case "model", "ragdoll" -> "figuren";
            case "light", "spot", "fire", "probe" -> "lichter";
            case "smoke", "sparks", "particles", "decal", "sound", "cloth" -> "effekte";
            case "spawn", "player", "zone", "vehicle" -> "spiel";
            default -> "sonstiges";
        };
    }

    static String kind(String keyword) {
        String key = "editor.art." + keyword;
        String text = Language.text(key);
        return text.equals(key) ? keyword : text;
    }

    void rebuilt() {
        shown = "";
    }

    void refresh() {
        WorldDocument doc = editor.document();
        String filter = search.text().trim().toLowerCase(Locale.ROOT);
        StringBuilder key = new StringBuilder().append(doc.version()).append('|').append(filter).append('|').append(closed);

        for (WorldDocument.Entry entry : editor.selected()) {
            key.append(':').append(entry.line);
        }

        if (key.toString().equals(shown)) {
            return;
        }

        shown = key.toString();
        float scroll = page.scroll;
        rows.clear();

        Map<String, List<WorldDocument.Entry>> grouped = new LinkedHashMap<>();

        for (String group : GROUPS) {
            grouped.put(group, new ArrayList<>());
        }

        int total = 0;

        for (WorldDocument.Entry entry : doc.entries()) {
            String name = doc.name(entry);

            if (!filter.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(filter)
                    && !kind(entry.keyword).toLowerCase(Locale.ROOT).contains(filter)) {
                continue;
            }
            grouped.get(group(entry.keyword)).add(entry);
            total++;
        }

        count.caption = Language.text("editor.szene.anzahl", total);

        for (Map.Entry<String, List<WorldDocument.Entry>> group : grouped.entrySet()) {
            if (group.getValue().isEmpty()) {
                continue;
            }

            String name = group.getKey();
            boolean open = !closed.contains(name) || !filter.isEmpty();
            Button head = rows.add(new Button((open ? "- " : "+ ") + Language.text("editor.gruppe." + name)
                    + "  (" + group.getValue().size() + ")").leftAligned());
            head.tint = editor.gui().theme.section;
            head.tip(Language.text(open ? "editor.gruppe.zu" : "editor.gruppe.auf"));
            head.onPress(() -> {
                if (!closed.remove(name)) {
                    closed.add(name);
                }
            });

            if (!open) {
                continue;
            }

            for (WorldDocument.Entry entry : group.getValue()) {
                int line = entry.line;
                Button row = rows.add(new Button("    " + doc.name(entry)).leftAligned());
                row.selected = editor.isSelected(entry);
                row.tip(kind(entry.keyword) + ", " + Language.text("editor.zeile", line + 1) + ". "
                        + Language.text("editor.szene.klick"));
                row.onPress(() -> {
                    WorldDocument.Entry now = editor.document().entryAt(line);
                    boolean again = now != null && editor.isSelected(now) && editor.selected().size() == 1;
                    editor.choose(now, editor.adding());

                    if (again) {
                        editor.select(now);
                        editor.focus();
                    }
                });
            }
        }
        page.scroll = scroll;
    }
}
