package com.example.engine.online;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Identity {
    private final byte[] secret;
    private final byte[] publicKey;
    private final byte[] signSecret;
    private final byte[] signKey;

    private Identity(byte[] secret, byte[] signSecret, byte[] signKey) {
        this.secret = secret;
        this.publicKey = Crypto.x25519Public(secret);
        this.signSecret = signSecret;
        this.signKey = signKey;
    }

    public static Identity create() {
        byte[][] pair = Crypto.ed25519Pair();
        return new Identity(Crypto.x25519Private(), pair[0], pair[1]);
    }

    public static Identity load(Path file) {
        try {
            if (Files.isRegularFile(file)) {
                String[] word = Files.readString(file, StandardCharsets.UTF_8).trim().split("\\s+");

                if (word.length >= 3) {
                    byte[] secret = Crypto.unhex(word[0]);
                    byte[] signSecret = Crypto.unhex(word[1]);
                    byte[] signKey = Crypto.unhex(word[2]);

                    if (secret != null && secret.length == Crypto.KEY && signSecret != null && signKey != null) {
                        return new Identity(secret, signSecret, signKey);
                    }
                }
                System.err.println("Schluesseldatei kaputt, neuer Schluessel: " + file);
            }

            Identity made = create();

            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, Crypto.hex(made.secret) + " " + Crypto.hex(made.signSecret) + " "
                    + Crypto.hex(made.signKey) + "\n", StandardCharsets.UTF_8);
            return made;
        } catch (IOException failure) {
            System.err.println("Schluessel nicht gespeichert (" + failure.getMessage() + "), nur fuer diese Sitzung");
            return create();
        }
    }

    public byte[] publicKey() {
        return publicKey.clone();
    }

    public byte[] signKey() {
        return signKey.clone();
    }

    public String id() {
        return id(publicKey);
    }

    public static String id(byte[] publicKey) {
        return Crypto.hex(Crypto.sha256(publicKey)).substring(0, 16);
    }

    public byte[] sign(byte[] message) {
        return Crypto.sign(signSecret, message);
    }

    byte[] agree(byte[] theirs) {
        return Crypto.x25519(secret, theirs);
    }

    byte[] raw() {
        return publicKey;
    }
}
