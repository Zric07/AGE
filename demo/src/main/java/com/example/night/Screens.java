package com.example.night;

import java.util.List;
import java.util.Locale;

import com.example.ui.Bar;
import com.example.ui.Button;
import com.example.ui.Frame;
import com.example.ui.Gui;
import com.example.ui.Label;
import com.example.ui.TextField;
import com.example.ui.Widget;

public class Screens {
    public interface Actions {
        void solo();

        void createRoom();

        void connect();

        void enterRoom();

        void startNight();

        void chooseMap(String file);

        void leaveRoom();

        void backToMenu();

        void resume();

        void quit();
    }

    private static final int LOBBY_ROWS = Match.MAX_PLAYERS;

    private final Gui gui;

    private final Frame backdrop;
    private final Frame menu;
    private final Frame maps;
    private final Frame lobby;
    private final Frame hud;
    private final Frame banner;
    private final Frame pause;

    private final TextField nameField;
    private final TextField roomField;
    private final TextField hostField;

    private final Label menuNote;
    private final Label lobbyTitle;
    private final Label lobbyNote;
    private final Label[] lobbyRows = new Label[LOBBY_ROWS];
    private final Button startButton;
    private final Button[] mapButtons;
    private final List<GameMap> mapList = GameMap.all();

    private final Label clock;
    private final Label roleLine;
    private final Label attemptLine;
    private final Bar health;
    private final Bar stamina;
    private final Frame crosshair;
    private final Frame flash;
    private final Frame loading;
    private final Label loadingNote;
    private final Label bannerLines;

    private final Label bannerBig;
    private final Label bannerSmall;

    public Screens(Gui gui, Actions actions) {
        this.gui = gui;

        backdrop = gui.add(new Frame("").bare());
        backdrop.fullscreen = true;
        backdrop.colour(gui.theme.backdrop[0], gui.theme.backdrop[1],
                gui.theme.backdrop[2], 1.0f);

        menu = gui.add(new Frame("").bare());
        menu.fullscreen = true;
        menu.colour(0.0f, 0.0f, 0.0f, 0.0f);
        menu.column(460.0f, 0.30f);

        menu.stack(new Label("UEBERLEBE DIE NACHT").centred(true).size(2.10f));
        menuNote = menu.stack(new Label("15 Minuten. Einer von euch jagt.")
                .centred(true).tint(gui.theme.textOff));

        menu.gap(30.0f);
        nameField = row(menu, new TextField().placeholder("Spielername").text("Spieler"));
        menu.gap(10.0f);
        roomField = row(menu, new TextField().placeholder("Raumname").text("Halle"));
        hostField = row(menu, new TextField().placeholder("Adresse des Gastgebers")
                .text("localhost"));

        menu.gap(24.0f);
        button(menu, "Alleine spielen", actions::solo);
        button(menu, "Raum erstellen", actions::createRoom);
        button(menu, "Mit Gastgeber verbinden", actions::connect);
        button(menu, "Raum betreten", actions::enterRoom);
        menu.gap(12.0f);
        button(menu, "Beenden", actions::quit);

        maps = gui.add(new Frame("Karte"));
        maps.anchor(0.80f, 0.5f);
        maps.size(320.0f, 0.0f);
        maps.draggable = false;
        mapButtons = new Button[mapList.size()];

        for (int i = 0; i < mapList.size(); i++) {
            GameMap map = mapList.get(i);

            mapButtons[i] = button(maps, map.title, () -> actions.chooseMap(map.file));
            maps.stack(new Label(map.hint).tint(gui.theme.textOff));
            maps.gap(6.0f);
        }

        maps.fitHeight();

        lobby = gui.add(new Frame("").bare());
        lobby.fullscreen = true;
        lobby.colour(0.0f, 0.0f, 0.0f, 0.0f);
        lobby.column(460.0f, 0.30f);

        lobbyTitle = lobby.stack(new Label("Raum").centred(true).size(1.70f));
        lobbyNote = lobby.stack(new Label("Warte auf Mitspieler")
                .centred(true).tint(gui.theme.textOff));
        lobby.gap(24.0f);

        for (int i = 0; i < LOBBY_ROWS; i++) {
            lobbyRows[i] = row(lobby, new Label("frei").tint(gui.theme.textOff));
        }

        lobby.gap(24.0f);
        startButton = button(lobby, "Nacht starten", actions::startNight);
        button(lobby, "Raum verlassen", actions::leaveRoom);
        lobby.visible = false;

        hud = gui.add(new Frame("Nacht"));
        hud.at(28.0f, 28.0f);
        hud.size(290.0f, 0.0f);
        hud.draggable = false;

        clock = hud.stack(new Label("15:00").size(1.05f));
        roleLine = hud.stack(new Label("Ueberlebender"));
        attemptLine = hud.stack(new Label("Versuch 1 von 3"));
        health = hud.stack(new Bar("Leben"));
        stamina = hud.stack(new Bar("Ausdauer").color(0.35f, 0.62f, 0.85f));
        hud.fitHeight();
        hud.visible = false;

        crosshair = gui.add(new Frame("").bare());
        crosshair.size(5.0f, 5.0f);
        crosshair.centred = true;
        crosshair.colour(0.92f, 0.93f, 0.95f, 0.55f);
        crosshair.visible = false;

        flash = gui.add(new Frame("").bare());
        flash.fullscreen = true;
        flash.colour(0.75f, 0.05f, 0.05f, 0.0f);
        flash.visible = false;

        loading = gui.add(new Frame("").bare());
        loading.fullscreen = true;
        loading.colour(0.0f, 0.0f, 0.0f, 0.0f);
        loading.column(520.0f);
        loadingNote = loading.stack(new Label("Karte wird geladen ...").centred(true).size(1.30f));
        loading.visible = false;

        banner = gui.add(new Frame("").bare());
        banner.fullscreen = true;
        banner.colour(0.0f, 0.0f, 0.0f, 0.0f);
        banner.column(560.0f);

        bannerBig = banner.stack(new Label("").centred(true).size(2.10f));
        bannerSmall = banner.stack(new Label("").centred(true));
        bannerLines = banner.stack(new Label("").centred(true).tint(gui.theme.textOff));
        banner.gap(26.0f);
        button(banner, "Zurueck zum Menue", actions::backToMenu);
        banner.visible = false;

        pause = gui.add(new Frame("").bare());
        pause.fullscreen = true;
        pause.colour(0.02f, 0.022f, 0.028f, 0.82f);
        pause.column(340.0f);

        pause.stack(new Label("PAUSE").centred(true).size(1.70f));
        pause.gap(26.0f);
        button(pause, "Weiter", actions::resume);
        button(pause, "Zurueck zum Menue", actions::backToMenu);
        button(pause, "Beenden", actions::quit);
        pause.visible = false;
    }

    private static Button button(Frame frame, String caption, Button.Action action) {
        Button made = new Button(caption);

        made.height = 46.0f;
        return frame.stack(made.onPress(action));
    }

    private static <T extends Widget> T row(Frame frame, T widget) {
        widget.height = 40.0f;
        return frame.stack(widget);
    }

    public String playerName() {
        return nameField.text().isBlank() ? "Spieler" : nameField.text();
    }

    public String roomName() {
        return roomField.text().isBlank() ? "Halle" : roomField.text();
    }

    public String hostName() {
        return hostField.text().isBlank() ? "localhost" : hostField.text();
    }

    public void note(String text) {
        menuNote.caption = text;
    }

    public void showLoading(String mapTitle) {
        backdrop.visible = true;
        menu.visible = false;
        maps.visible = false;
        lobby.visible = false;
        hud.visible = false;
        banner.visible = false;
        crosshair.visible = false;
        loading.visible = true;
        loadingNote.caption = mapTitle + " wird geladen ...";
    }

    public void flash(float strength) {
        flash.visible = strength > 0.01f;
        flash.colour[3] = Math.min(Math.max(strength, 0.0f), 0.55f);
    }

    public void showMenu(String chosenMap) {
        backdrop.visible = true;
        loading.visible = false;
        crosshair.visible = false;
        menu.visible = true;
        maps.visible = true;
        lobby.visible = false;
        hud.visible = false;
        banner.visible = false;
        pause.visible = false;

        markMap(chosenMap);
    }

    public void showLobby(Match match, boolean hosting, String roomTitle) {
        backdrop.visible = true;
        loading.visible = false;
        crosshair.visible = false;
        menu.visible = false;
        maps.visible = hosting;
        lobby.visible = true;
        hud.visible = false;
        banner.visible = false;
        pause.visible = false;

        lobbyTitle.caption = roomTitle;
        lobbyNote.caption = hosting
                ? "Du bist Gastgeber - " + GameMap.byFile(match.map()).title
                : "Warte auf den Gastgeber - " + GameMap.byFile(match.map()).title;

        List<Participant> players = match.players();

        for (int i = 0; i < lobbyRows.length; i++) {
            boolean used = i < players.size();

            lobbyRows[i].caption = used
                    ? (i + 1) + ". " + players.get(i).name
                    : (i + 1) + ". frei";
            lobbyRows[i].tint(used ? gui.theme.text : gui.theme.textOff);
        }

        startButton.enabled = hosting;
        startButton.caption = hosting ? "Nacht starten" : "Der Gastgeber startet";

        markMap(match.map());
    }

    public void showHunt(boolean aiming) {
        loading.visible = false;
        crosshair.visible = aiming;
        backdrop.visible = false;
        menu.visible = false;
        maps.visible = false;
        lobby.visible = false;
        hud.visible = true;
        banner.visible = false;
    }

    public void showPause(boolean on) {
        pause.visible = on;
    }

    public void showBanner(String big, String small, String lines, boolean closable) {
        backdrop.visible = true;
        loading.visible = false;
        crosshair.visible = false;
        banner.visible = true;
        bannerBig.caption = big;
        bannerSmall.caption = small;
        bannerLines.caption = lines;
        banner.children().get(banner.children().size() - 1).visible = closable;
    }

    public void hideBanner() {
        banner.visible = false;
    }

    public void hunt(float secondsLeft, Role role, int attempt, int alive,
                     float healthFraction, float staminaFraction, String watching) {
        int minutes = (int) (secondsLeft / 60.0f);
        int seconds = (int) (secondsLeft % 60.0f);

        clock.caption = String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
        clock.tint(secondsLeft < 60.0f ? gui.theme.accent : gui.theme.text);

        roleLine.caption = watching.isEmpty()
                ? role.label() + "   noch " + alive + " am Leben"
                : "Zuschauer bei " + watching;
        roleLine.tint(role == Role.MONSTER ? gui.theme.accent : gui.theme.text);

        attemptLine.caption = "Versuch " + attempt + " von " + Match.ATTEMPTS;

        health.fraction(healthFraction);
        health.caption = String.format(Locale.ROOT, "Leben %.0f%%", healthFraction * 100.0f);
        health.visible = watching.isEmpty();

        stamina.fraction(staminaFraction);
        stamina.caption = String.format(Locale.ROOT, "Ausdauer %.0f%%", staminaFraction * 100.0f);
        stamina.visible = watching.isEmpty();
    }

    private void markMap(String chosen) {
        for (int i = 0; i < mapButtons.length; i++) {
            GameMap map = mapList.get(i);

            mapButtons[i].caption = (map.file.equals(chosen) ? "> " : "") + map.title;
        }
    }
}
