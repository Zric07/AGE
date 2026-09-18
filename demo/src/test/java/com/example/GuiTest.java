package com.example;

import com.example.ui.*;

public class GuiTest {
    public static int failures;
    static int ok, bad;

    public static void run() {
        Frame panel = new Frame("Test").at(100, 50);
        panel.size(200, 0);

        int[] pressed = {0};
        Button button = panel.stack(new Button("Klick").onPress(() -> pressed[0]++));
        TextField field = panel.stack(new TextField().placeholder("Name"));
        Checkbox box = panel.stack(new Checkbox("An"));
        RadioGroup group = new RadioGroup();
        Radio r0 = panel.stack(new Radio("A", group, 0));
        Radio r1 = panel.stack(new Radio("B", group, 1));
        panel.fitHeight();

        Gui gui = new Gui();
        gui.add(panel);

        float bx = 100 + button.x + button.width / 2;
        float by = 50 + button.y + button.height / 2;

        spalte();

        check("Rahmen umschliesst Knopf", panel.contains(bx, by), "");
        check("pick findet den Knopf", panel.pick(bx, by) == button, "");
        check("pick daneben findet nichts", panel.pick(5, 5) == null, "");

        gui.update(bx, by, false);
        gui.update(bx, by, true);
        gui.update(bx, by, false);
        check("Knopf loest einmal aus", pressed[0] == 1, "ausgeloest " + pressed[0] + "x");

        gui.update(bx, by, true);
        gui.update(5, 5, false);
        check("ausserhalb losgelassen zaehlt nicht", pressed[0] == 1, "ausgeloest " + pressed[0] + "x");

        float fx = 100 + field.x + 10;
        float fy = 50 + field.y + field.height / 2;
        gui.update(fx, fy, true);
        gui.update(fx, fy, false);
        check("Textfeld bekommt Fokus", field.focused, "");

        for (char c : "Keks".toCharArray()) gui.type(c);
        check("Tippen landet im Feld", field.value.toString().equals("Keks"), "'" + field.value + "'");
        gui.backspace();
        check("Backspace loescht", field.value.toString().equals("Kek"), "'" + field.value + "'");
        gui.type('\u00e4');
        check("Umlaut wird angenommen", field.value.toString().equals("Kek\u00e4"), "'" + field.value + "'");
        gui.type('\u2603');
        check("unbekanntes Zeichen abgelehnt", field.value.toString().equals("Kek\u00e4"), "'" + field.value + "'");

        float cx = 100 + box.x + 5;
        float cy = 50 + box.y + box.height / 2;
        gui.update(cx, cy, true);
        gui.update(cx, cy, false);
        check("Haken setzt sich", box.checked, "");
        gui.update(cx, cy, true);
        gui.update(cx, cy, false);
        check("Haken geht wieder weg", !box.checked, "");

        int[] changed = {-1};
        group.onChange(v -> changed[0] = v);
        float rx = 100 + r1.x + 5;
        float ry = 50 + r1.y + r1.height / 2;
        gui.update(rx, ry, true);
        gui.update(rx, ry, false);
        check("Auswahlknopf B gewaehlt", r1.selected() && !r0.selected(), "selected=" + group.selected);
        check("Aenderung gemeldet", changed[0] == 1, "gemeldet " + changed[0]);

        check("Rahmen meldet Mausbedarf", gui.wantsMouse(bx, by), "");
        check("daneben kein Mausbedarf", !gui.wantsMouse(5, 5), "");

        panel.startDrag(100 + 20, 50 + 10);
        panel.drag(160, 90);
        check("Rahmen laesst sich ziehen", panel.x == 140 && panel.y == 80,
              String.format("x=%.0f y=%.0f", panel.x, panel.y));
        panel.endDrag();

        String chars = FontAtlas.CHARS;
        boolean twice = false;

        for (int i = 0; i < chars.length(); i++) {
            if (chars.indexOf(chars.charAt(i)) != i) twice = true;
        }

        boolean ascii = true;
        for (char c = 32; c < 127; c++) {
            if (chars.indexOf(c) < 0) ascii = false;
        }

        check("Schrift: kein Zeichen doppelt", !twice, chars.length() + " Zeichen");
        check("Schrift: deckt ASCII 32 bis 126 ab", ascii, "");
        check("Schrift: deutsche Umlaute dabei",
              chars.indexOf('Ä') >= 0 && chars.indexOf('ö') >= 0 && chars.indexOf('ß') >= 0, "");

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-44s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }

    static void spalte() {
        Frame screen = new Frame("");

        screen.bare();
        screen.fullscreen = true;
        screen.column(400.0f, 0.30f);

        Button first = screen.stack(new Button("Eins"));
        Button last = screen.stack(new Button("Zwei"));

        Gui gui = new Gui();

        gui.add(screen);
        gui.screen(1280, 720);

        check("Vollbild: Rahmen fuellt den Schirm",
              screen.width == 1280.0f && screen.height == 720.0f,
              screen.width + "x" + screen.height);
        check("Spalte: Breite gesetzt", first.width == 400.0f, first.width + "");
        check("Spalte: links bei 30 Prozent", Math.abs(first.x - (1280 - 400) * 0.30f) < 0.5f,
              first.x + "");
        check("Spalte: senkrecht mittig",
              first.y > 300.0f && last.y + last.height < 420.0f,
              first.y + " bis " + (last.y + last.height));
        check("Spalte: bleibt im Rahmen",
              first.x >= 0.0f && first.x + first.width <= screen.width, "");

        gui.screen(1920, 1080);
        check("Spalte: rueckt bei anderer Groesse mit",
              Math.abs(first.x - (1920 - 400) * 0.30f) < 0.5f, first.x + "");
    }
}
