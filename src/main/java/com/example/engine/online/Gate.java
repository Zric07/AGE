package com.example.engine.online;

import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

public final class Gate implements SecureTransport.Admission {
    public boolean open;
    public String match;
    public String password = "";

    private final byte[] masterSignKey;
    private final Identity own;
    private final Map<SocketAddress, Ticket> tickets = new HashMap<>();
    private LongSupplier seconds = () -> System.currentTimeMillis() / 1000L;

    public Gate(byte[] masterSignKey, Identity own) {
        this.masterSignKey = masterSignKey;
        this.own = own;
    }

    public Gate seconds(LongSupplier seconds) {
        this.seconds = seconds;
        return this;
    }

    public Ticket ticket(SocketAddress address) {
        return tickets.get(address);
    }

    public void forget(SocketAddress address) {
        tickets.remove(address);
    }

    @Override
    public String admit(SocketAddress from, byte[] clientKey, byte[] payload) {
        if (Crypto.same(clientKey, own.raw())) {
            return null;
        }

        if (payload == null || payload.length == 0 || payload.length < 65) {
            if (!open) {
                return "Eintrittskarte fehlt - bitte ueber die Vermittlung beitreten";
            }
            if (!password.isEmpty() && !password.equals(payload == null ? "" : new String(payload, StandardCharsets.UTF_8))) {
                return "Passwort falsch";
            }
            return null;
        }

        Ticket ticket = masterSignKey == null ? null : Ticket.read(payload, masterSignKey);

        if (ticket == null) {
            return "Eintrittskarte ungueltig";
        }

        String problem = ticket.check(clientKey, own.raw(), seconds.getAsLong());

        if (problem != null) {
            return problem;
        }
        if (match != null && !match.equals(ticket.match)) {
            return "Eintrittskarte gilt fuer ein anderes Spiel";
        }

        tickets.put(from, ticket);
        return null;
    }
}
