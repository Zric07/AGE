package com.example.engine.online;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.example.engine.assets.Resources;

public final class OnlineConfig {
    public static final String FILE = "/online.cfg";

    public String master = "";
    public byte[] masterKey;
    public byte[] masterSignKey;
    public String region = "eu";
    public int port;

    public static OnlineConfig load() {
        OnlineConfig config = new OnlineConfig();

        try {
            if (Resources.exists(FILE)) {
                config.read(new String(Resources.read(FILE), StandardCharsets.UTF_8));
            }
        } catch (IOException failure) {
            System.err.println("online.cfg nicht lesbar: " + failure.getMessage());
        }

        Path local = Paths.get("online.cfg");

        try {
            if (Files.isRegularFile(local)) {
                config.read(Files.readString(local, StandardCharsets.UTF_8));
            }
        } catch (IOException failure) {
            System.err.println("online.cfg im Arbeitsordner nicht lesbar: " + failure.getMessage());
        }

        String override = System.getProperty("agej.vermittlung");

        if (override != null) {
            config.master = override;
        }
        return config;
    }

    public OnlineConfig read(String text) {
        for (String line : text.split("\\R")) {
            String[] w = line.trim().split("\\s+");

            if (w.length < 2 || w[0].startsWith("#")) {
                continue;
            }

            switch (w[0]) {
                case "vermittlung" -> master = w[1];
                case "schluessel" -> masterKey = Crypto.unhex(w[1]);
                case "signatur" -> masterSignKey = Crypto.unhex(w[1]);
                case "region" -> region = w[1];
                case "port" -> port = Fields.whole(w[1], 0);
                default -> {
                }
            }
        }
        return this;
    }

    public boolean usable() {
        return !master.isBlank() && masterKey != null && masterKey.length == Crypto.KEY
                && masterSignKey != null && masterSignKey.length == Crypto.KEY;
    }

    public InetSocketAddress masterAddress() {
        int colon = master.lastIndexOf(':');

        if (colon <= 0) {
            return null;
        }

        try {
            InetSocketAddress address = new InetSocketAddress(master.substring(0, colon), Integer.parseInt(master.substring(colon + 1)));
            return address.isUnresolved() ? null : address;
        } catch (RuntimeException failure) {
            return null;
        }
    }
}
