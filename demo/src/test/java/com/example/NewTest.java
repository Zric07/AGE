package com.example;

import com.example.game.*;
import com.example.math.Vertex;
import com.example.scene.*;
import com.example.ui.*;

public class NewTest {
    public static int failures;
    static int ok, bad;

    public static void run() {
        slider();
        dropdown();
        scrolling();
        animation();
        mob();
        gameState();

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static void slider() {
        float[] seen = {-1};
        Slider s = new Slider("Sichtfeld", 40, 110).step(1).onChange(v -> seen[0] = v);
        s.size(200, 30);

        s.value(75);
        check("Regler: Wert gesetzt", near(s.value(), 75), s.value() + "");
        check("Regler: Aenderung gemeldet", near(seen[0], 75), seen[0] + "");
        check("Regler: Anteil stimmt", near(s.fraction(), 0.5f), s.fraction() + "");

        s.value(500);
        check("Regler: obere Grenze", near(s.value(), 110), s.value() + "");
        s.value(-99);
        check("Regler: untere Grenze", near(s.value(), 40), s.value() + "");

        Slider grob = new Slider("Stufen", 0, 1).step(0.25f);
        grob.value(0.6f);
        check("Regler: rastet auf Schritt", near(grob.value(), 0.5f), grob.value() + "");

        Gui gui = new Gui();
        Frame f = gui.add(new Frame("T"));
        f.at(0, 0);
        f.size(220, 200);
        Slider inFrame = f.stack(new Slider("X", 0, 100));
        f.fitHeight();

        gui.update(inFrame.x + inFrame.width, inFrame.y + inFrame.height - 4, true);
        check("Regler: Klick rechts setzt Maximum", inFrame.value() > 90, inFrame.value() + "");
        gui.update(0, 0, false);
    }

    static void dropdown() {
        int[] chosen = {-1};
        Dropdown d = new Dropdown("Stufen").add("eine").add("zwei").add("drei")
                .onChange((i, name) -> chosen[0] = i);
        d.size(200, 26);

        check("Liste: zu ist niedrig", near(d.openHeight(), 26), d.openHeight() + "");
        check("Liste: Startwert", d.value().equals("eine"), d.value());

        Gui gui = new Gui();
        Frame f = gui.add(new Frame(""));
        f.at(0, 0);
        f.size(220, 300);
        f.add(d);
        d.at(0, 0);

        gui.update(10, 13, true);
        gui.update(10, 13, false);
        check("Liste: oeffnet", d.open(), "");
        check("Liste: offen ist hoeher", near(d.openHeight(), 26 * 4), d.openHeight() + "");

        gui.update(10, 26 + 26 + 13, true);
        gui.update(10, 26 + 26 + 13, false);
        check("Liste: waehlt zweiten Eintrag", d.selected() == 1 && chosen[0] == 1,
              d.selected() + ", gemeldet " + chosen[0]);
        check("Liste: schliesst wieder", !d.open(), "");
    }

    static void scrolling() {
        Gui gui = new Gui();
        Frame f = gui.add(new Frame("Lang"));
        f.at(0, 0);
        f.size(200, 120);
        f.scrollable = true;

        for (int i = 0; i < 10; i++) f.stack(new Label("Zeile " + i));

        check("Scrollen: Ueberhang erkannt", f.overflow() > 0, String.format("%.0f px", f.overflow()));

        gui.update(100, 60, false);
        gui.scroll(-3);
        check("Scrollen: bewegt sich", f.scroll > 0, String.format("%.0f", f.scroll));

        gui.scroll(-100);
        check("Scrollen: stoppt am Ende", near(f.scroll, f.overflow()), f.scroll + " / " + f.overflow());

        gui.scroll(100);
        check("Scrollen: stoppt oben", near(f.scroll, 0), f.scroll + "");
    }

    static void animation() {
        Node node = new Scene().add(null, Material.matt(1, 1, 1));

        Animation a = new Animation()
                .key(0.0f, new Vertex(0, 0, 0))
                .key(2.0f, new Vertex(0, 10, 0));
        a.loop = false;

        check("Animation: Laenge", near(a.length(), 2.0f), a.length() + "");

        a.update(node, 1.0f);
        check("Animation: Mitte ist zwischen den Punkten",
              node.position.y > 3.0f && node.position.y < 7.0f,
              String.format("y = %.2f", node.position.y));

        a.update(node, 1.5f);
        check("Animation: endet am letzten Punkt", near(node.position.y, 10.0f),
              String.format("y = %.2f", node.position.y));
        check("Animation: stoppt ohne Schleife", !a.running(), "");

        Animation loop = new Animation().key(0, new Vertex(0,0,0)).key(1, new Vertex(0,5,0));
        loop.update(node, 2.4f);
        check("Animation: Schleife laeuft weiter", loop.running() && loop.time() < 1.0f,
              String.format("t = %.2f", loop.time()));
    }

    static void mob() {
        Scene scene = new Scene();
        World world = new World(scene);
        world.ground(30);

        Mob m = world.spawn(new Mob(0, 0, 0).name("W"));
        m.sightRange = 10;
        m.sightAngle = 60;
        m.facing = 0;

        check("Mob: sieht geradeaus", m.sees(new Vertex(0, 0, -5)), "");
        check("Mob: sieht nicht nach hinten", !m.sees(new Vertex(0, 0, 5)), "");
        check("Mob: sieht nicht zu weit", !m.sees(new Vertex(0, 0, -50)), "");

        m.state = Mob.State.IDLE;
        m.think(world, new Vertex(0, 0, -5), 0.016f);
        check("Mob: wechselt zu Verfolgen", m.state == Mob.State.CHASE, m.state + "");

        m.think(world, new Vertex(0, 0, -1), 0.016f);
        check("Mob: wechselt zu Angriff", m.state == Mob.State.ATTACK, m.state + "");

        m.think(world, new Vertex(0, 0, -40), 0.016f);
        check("Mob: verliert das Ziel", m.state == Mob.State.CHASE, m.state + "");

        m.hurt(99);
        m.think(world, new Vertex(0, 0, -1), 0.016f);
        check("Mob: tot bleibt tot", m.state == Mob.State.DEAD, m.state + "");

        Mob p = world.spawn(new Mob(0, 0, 0));
        p.patrol(new Vertex(5, 0, 0), new Vertex(-5, 0, 0));
        check("Mob: Patrouille startet", p.state == Mob.State.PATROL, p.state + "");

        p.sightRange = 0.1f;
        for (int i = 0; i < 200; i++) p.think(world, new Vertex(99, 0, 99), 1f / 60f);
        check("Mob: Patrouille bewegt sich", Math.abs(p.body.velocity.x) > 0.1f,
              String.format("vx = %.2f", p.body.velocity.x));
    }

    static void gameState() {
        check("Zustand: im Spiel kein Zeiger", !GameState.PLAYING.showsCursor(), "");
        check("Zustand: Pause zeigt Zeiger", GameState.PAUSED.showsCursor(), "");
        check("Zustand: nur im Spiel laeuft die Welt",
              GameState.PLAYING.runsWorld() && !GameState.PAUSED.runsWorld()
              && !GameState.MENU.runsWorld(), "");
    }

    static boolean near(float a, float b) { return Math.abs(a - b) < 0.01f; }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-42s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }
}
