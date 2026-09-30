package com.example.engine.online;

import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

import com.example.engine.netcode.BitReader;
import com.example.engine.netcode.BitWriter;
import com.example.engine.netcode.Link;
import com.example.engine.netcode.Transport;

public final class Messenger {
    public interface Handler {
        void message(SocketAddress from, String text);
    }

    private static final int MAX_BURST = 8;
    private static final int EMPTY = 12;

    public float keepAlive = 1.0f;
    public float timeout = 15.0f;

    private final Transport transport;
    private final int tag;
    private final Map<SocketAddress, Link> links = new HashMap<>();
    private final byte[] buffer = new byte[2048];
    private final SocketAddress[] from = new SocketAddress[1];
    private final BitReader reader = new BitReader();
    private final BitWriter writer = new BitWriter(1400);
    private final List<SocketAddress> lost = new ArrayList<>();
    private final Set<SocketAddress> owed = new HashSet<>();

    public Messenger(Transport transport, int tag) {
        this.transport = transport;
        this.tag = tag & 0xFF;
    }

    public Transport transport() {
        return transport;
    }

    public void send(SocketAddress to, String text, double now) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        if (data.length > 1000) {
            throw new IllegalArgumentException("Nachricht zu lang: " + data.length);
        }
        link(to, now).reliable(data);
    }

    public boolean knows(SocketAddress address) {
        return links.containsKey(address);
    }

    public void forget(SocketAddress address) {
        links.remove(address);
        owed.remove(address);
    }

    public int pending(SocketAddress address) {
        Link link = links.get(address);
        return link == null ? 0 : link.pending();
    }

    public float ping(SocketAddress address) {
        Link link = links.get(address);
        return link == null ? 0.0f : (float) (link.rtt() * 1000.0);
    }

    public List<SocketAddress> update(double now, Handler handler) {
        int length;

        while ((length = transport.receive(buffer, from)) >= 0) {
            if (length < 2 || (buffer[0] & 0xFF) != tag) {
                continue;
            }

            SocketAddress sender = from[0];
            Link link = link(sender, now);
            BitReader in = reader.wrap(buffer, 1, length - 1);

            if (!link.read(in, now)) {
                continue;
            }
            link.counted(0, length, now);
            if (length > EMPTY) {
                owed.add(sender);
            }

            byte[] data;

            while ((data = link.takeMessage()) != null) {
                handler.message(sender, new String(data, StandardCharsets.UTF_8));
            }
        }

        lost.clear();

        for (Map.Entry<SocketAddress, Link> entry : links.entrySet()) {
            Link link = entry.getValue();

            if (link.silence(now) > timeout) {
                lost.add(entry.getKey());
                continue;
            }
            flush(entry.getKey(), link, now);
        }

        for (SocketAddress gone : lost) {
            links.remove(gone);
        }
        owed.clear();
        return lost;
    }

    private void flush(SocketAddress to, Link link, double now) {
        boolean due = owed.remove(to) || link.sinceSent(now) >= keepAlive;

        for (int i = 0; i < MAX_BURST; i++) {
            if (!due && !link.due(now)) {
                return;
            }

            BitWriter out = writer.reset();
            out.bits(tag, 8);
            int written = link.write(out, now);
            byte[] packet = out.finish();
            transport.send(to, packet, packet.length);
            link.counted(packet.length, 0, now);
            due = false;

            if (written == 0) {
                return;
            }
        }
    }

    private Link link(SocketAddress address, double now) {
        Link link = links.get(address);

        if (link == null) {
            link = new Link(address, now);
            link.reliableBudget = 1100;
            links.put(address, link);
        }
        return link;
    }
}
