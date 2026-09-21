package com.example.game.night;

import java.util.List;
import java.util.Locale;

import com.example.engine.ui.Bar;
import com.example.engine.ui.Button;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.ui.Menus;
import com.example.engine.ui.TextField;
import com.example.engine.ui.Theme;
import com.example.engine.ui.Widget;

public class Screens {
    public interface Actions {
        void solo();

        void createRoom();

        void connect();

        void searchLan();

        void enterRoom();

        void startNight();

        void chooseMap(String file);

        void leaveRoom();

        void backToMenu();

        void resume();

        void quit();
    }

    private static final int LOBBY_ROWS = Match.MAX_PLAYERS;

    private final Theme theme;
    private final Menus menus;

    private final Frame maps;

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
    private final Frame flash;
    private final Label loadingNote;
    private final Label bannerBig;
    private final Label bannerSmall;
    private final Label bannerLines;
    private final Button bannerBack;

    public Screens(Menus menus, Theme theme, Actions actions) {
        this.menus = menus;
        this.theme = theme;

        Frame menu = menus.page("start").column(460.0f, 0.30f);

        menu.stack(new Label("UEBERLEBE DIE NACHT").centred(true).size(2.10f));
        menuNote = menu.stack(new Label("15 Minuten. Einer von euch jagt.")
                .centred(true).tint(theme.textOff));

        menu.gap(30.0f);
        nameField = row(menu, new TextField().placeholder("Spielername").text("Spieler"));
        menu.gap(10.0f);
        roomField = row(menu, new TextField().placeholder("Raumname").text("Halle"));
        hostField = row(menu, new TextField().placeholder("Adresse des Servers")
                .text("localhost"));

        menu.gap(24.0f);
        button(menu, "Alleine spielen", actions::solo);
        button(menu, "Raum erstellen", actions::createRoom);
        button(menu, "Im Netzwerk suchen", actions::searchLan);
        button(menu, "Verbinden", actions::connect);
        button(menu, "Raum betreten", actions::enterRoom);
        menu.gap(12.0f);
        button(menu, "Beenden", actions::quit);

        Frame lobby = menus.page("lobby").column(460.0f, 0.30f);

        lobbyTitle = lobby.stack(new Label("Raum").centred(true).size(1.70f));
        lobbyNote = lobby.stack(new Label("Warte auf Mitspieler")
                .centred(true).tint(theme.textOff));
        lobby.gap(24.0f);

        for (int i = 0; i < LOBBY_ROWS; i++) {
            lobbyRows[i] = row(lobby, new Label("frei").tint(theme.textOff));
        }

        lobby.gap(24.0f);
        startButton = button(lobby, "Nacht starten", actions::startNight);
        button(lobby, "Raum verlassen", actions::leaveRoom);

        maps = new Frame("Karte");
        maps.anchor(0.80f, 0.5f);
        maps.size(320.0f, 0.0f);
        mapButtons = new Button[mapList.size()];

        for (int i = 0; i < mapList.size(); i++) {
            GameMap map = mapList.get(i);

            mapButtons[i] = button(maps, map.title, () -> actions.chooseMap(map.file));
            maps.stack(new Label(map.hint).tint(theme.textOff));
            maps.gap(6.0f);
        }

        maps.fitHeight();
        menus.panel("start", maps);
        menus.panel("lobby", maps);

        Frame loading = menus.page("loading").column(520.0f);
        loadingNote = loading.stack(new Label("Karte wird geladen ...").centred(true).size(1.30f));

        Frame banner = menus.page("banner").column(560.0f);
        bannerBig = banner.stack(new Label("").centred(true).size(2.10f));
        bannerSmall = banner.stack(new Label("").centred(true));
        bannerLines = banner.stack(new Label("").centred(true).tint(theme.textOff));
        banner.gap(26.0f);
        bannerBack = button(banner, "Zurueck zum Menue", actions::backToMenu);

        Frame pause = menus.page("pause").column(340.0f).colour(0.02f, 0.022f, 0.028f, 0.82f);
        pause.stack(new Label("PAUSE").centred(true).size(1.70f));
        pause.gap(26.0f);
        button(pause, "Weiter", actions::resume);
        button(pause, "Zurueck zum Menue", actions::backToMenu);
        button(pause, "Beenden", actions::quit);

        Frame hud = menus.overlay("hud", new Frame("Nacht"));
        hud.at(28.0f, 28.0f);
        hud.size(290.0f, 0.0f);

        clock = hud.stack(new Label("15:00").size(1.05f));
        roleLine = hud.stack(new Label("Ueberlebender"));
        attemptLine = hud.stack(new Label("Versuch 1 von 3"));
        health = hud.stack(new Bar("Leben"));
        stamina = hud.stack(new Bar("Ausdauer").color(0.35f, 0.62f, 0.85f));
        hud.fitHeight();

        Frame crosshair = menus.overlay("crosshair");
        crosshair.size(5.0f, 5.0f);
        crosshair.centred();
        crosshair.colour(0.92f, 0.93f, 0.95f, 0.55f);

        flash = menus.overlay("flash");
        flash.fullscreen = true;
        flash.colour(0.75f, 0.05f, 0.05f, 0.0f);

        menus.open("hud");
        menus.show("start");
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

    public void hostName(String address) {
        hostField.text(address);
    }

    public void note(String text) {
        menuNote.caption = text;
    }

    public void showLoading(String mapTitle) {
        menus.show("loading");
        loadingNote.caption = mapTitle + " wird geladen ...";
    }

    public void flash(float strength) {
        menus.showOverlay("flash", strength > 0.01f);
        flash.colour[3] = Math.min(Math.max(strength, 0.0f), 0.55f);
    }

    public void showMenu(String chosenMap) {
        menus.show("start");
        markMap(chosenMap);
    }

    public void showLobby(Match match, boolean hosting, String roomTitle) {
        menus.show("lobby");
        maps.visible = hosting;

        lobbyTitle.caption = roomTitle;
        lobbyNote.caption = (hosting ? "Du bist Gastgeber - " : "Warte auf den Gastgeber - ")
                + GameMap.byFile(match.map()).title;

        List<Participant> players = match.players();

        for (int i = 0; i < lobbyRows.length; i++) {
            boolean used = i < players.size();

            lobbyRows[i].caption = used
                    ? (i + 1) + ". " + players.get(i).name
                    : (i + 1) + ". frei";
            lobbyRows[i].tint(used ? theme.text : theme.textOff);
        }

        startButton.enabled = hosting;
        startButton.caption = hosting ? "Nacht starten" : "Der Gastgeber startet";

        markMap(match.map());
    }

    public void showHunt(boolean aiming, boolean paused) {
        if (paused) {
            menus.show("pause");
        } else {
            menus.close();
        }
        menus.showOverlay("crosshair", aiming);
    }

    public void showBanner(String big, String small, String lines, boolean closable) {
        menus.show("banner");
        bannerBig.caption = big;
        bannerSmall.caption = small;
        bannerLines.caption = lines;
        bannerBack.visible = closable;
    }

    public void hunt(float secondsLeft, Role role, int attempt, int alive,
                     float healthFraction, float staminaFraction, String watching) {
        int minutes = (int) (secondsLeft / 60.0f);
        int seconds = (int) (secondsLeft % 60.0f);

        clock.caption = String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
        clock.tint(secondsLeft < 60.0f ? theme.accent : theme.text);

        roleLine.caption = watching.isEmpty()
                ? role.label() + "   noch " + alive + " am Leben"
                : "Zuschauer bei " + watching;
        roleLine.tint(role == Role.MONSTER ? theme.accent : theme.text);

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
