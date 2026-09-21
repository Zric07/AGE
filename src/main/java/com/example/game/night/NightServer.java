package com.example.game.night;

import com.example.engine.net.GameServer;

public class NightServer {
    public static void main(String[] args) {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 7777;
        boolean oneRoom = args.length > 1 && args[1].equals("einraum");

        GameServer server = new GameServer("Nacht-Server")
                .rooms(!oneRoom)
                .maxPlayers(Match.MAX_PLAYERS)
                .lan(true)
                .onJoin(member -> System.out.println(member.name + " ist da"))
                .onLeave(member -> System.out.println(member.name + " ist weg"));

        if (!server.start(port)) {
            System.err.println("Port " + port + " ist belegt.");
            return;
        }

        System.out.println("Nacht-Server laeuft auf Port " + port
                + (oneRoom ? " mit einem Raum." : " mit Raeumen."));
        server.run();
    }
}
