package com.example.game.arena;

import java.nio.file.Paths;

import com.example.engine.ai.Tree;
import com.example.engine.math.Vertex;
import com.example.engine.netcode.NetServer;
import com.example.engine.online.OnlineConfig;
import com.example.engine.online.ServerHost;
import com.example.engine.scene.Scene;
import com.example.engine.world.MobTasks;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.engine.ai.Tree.priority;
import static com.example.engine.ai.Tree.sequence;

public final class ArenaServer implements ServerHost.Rules {
    static final Tree HUNTER = new Tree(priority(
            sequence(MobTasks.inReach(), MobTasks.attack()).named("Angreifen"),
            MobTasks.chase().named("Jagen")));

    private World world;
    private ArenaRules rules;
    private boolean busy;

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        ServerHost.Config config = ServerHost.Config.load(Paths.get("server.cfg"), args);

        if (!config.values.containsKey("port")) {
            config.port = Online.PORT;
        }
        if (!config.values.containsKey("spieler")) {
            config.maxPlayers = 8;
        }
        new ServerHost(config, OnlineConfig.load()).run(new ArenaServer());
    }

    @Override
    public void start(ServerHost host, NetServer server) {
        world = new World(new Scene());
        WorldFile file = new WorldFile();
        file.load(world, host.config().map);
        world.bakeNav(20.0f);
        Vertex start = file.playerStart();
        rules = new ArenaRules(world, HUNTER, start);
        rules.attach(server);
    }

    @Override
    public void reserved(ServerHost host, String match, String mode, int players) {
        rules.reset(host.server());
        busy = false;
    }

    @Override
    public void update(ServerHost host, float dt) {
        int players = host.server().players().size();

        if (players > 0) {
            busy = true;
        } else if (busy) {
            busy = false;
            System.out.println("Runde vorbei, beste Welle " + rules.best());
            host.finish(rules.best());
            rules.reset(host.server());
        }
    }

    @Override
    public String status(ServerHost host) {
        return "Welle " + rules.wave() + ", beste " + rules.best();
    }
}
