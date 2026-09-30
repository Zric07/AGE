package com.example.engine.online;

import java.net.SocketAddress;

import com.example.engine.netcode.Transport;

public final class Mux {
    public static final int GAME = 0xE9;
    public static final int VOICE = 0xA7;
    public static final int MASTER = 0xB0;

    private static final int QUEUE = 512;

    private final Transport inner;
    private final Channel[] channels = new Channel[256];
    private final byte[] scratch = new byte[2048];
    private final SocketAddress[] source = new SocketAddress[1];
    private int open;
    private long dropped;

    public Mux(Transport inner) {
        this.inner = inner;
    }

    public Transport inner() {
        return inner;
    }

    public Transport channel(int tag) {
        Channel channel = channels[tag & 0xFF];

        if (channel == null) {
            channel = new Channel(tag & 0xFF);
            channels[tag & 0xFF] = channel;
            open++;
        }
        return channel;
    }

    public long dropped() {
        return dropped;
    }

    public void close() {
        inner.close();
    }

    private void drain() {
        int length;

        while ((length = inner.receive(scratch, source)) >= 0) {
            if (length == 0) {
                continue;
            }

            Channel channel = channels[scratch[0] & 0xFF];

            if (channel == null || !channel.push(scratch, length, source[0])) {
                dropped++;
            }
        }
    }

    private final class Channel implements Transport {
        final int tag;
        final byte[][] data = new byte[QUEUE][];
        final int[] lengths = new int[QUEUE];
        final SocketAddress[] senders = new SocketAddress[QUEUE];
        int head;
        int count;
        boolean closed;

        Channel(int tag) {
            this.tag = tag;
        }

        boolean push(byte[] source, int length, SocketAddress sender) {
            if (count == QUEUE || closed) {
                return false;
            }

            int slot = (head + count) % QUEUE;

            if (data[slot] == null || data[slot].length < length) {
                data[slot] = new byte[Math.max(length, 256)];
            }
            System.arraycopy(source, 0, data[slot], 0, length);
            lengths[slot] = length;
            senders[slot] = sender;
            count++;
            return true;
        }

        @Override
        public void send(SocketAddress to, byte[] payload, int length) {
            if (length > 0 && (payload[0] & 0xFF) == tag) {
                inner.send(to, payload, length);
            }
        }

        @Override
        public int receive(byte[] buffer, SocketAddress[] from) {
            if (count == 0) {
                drain();
            }
            if (count == 0) {
                return -1;
            }

            int length = Math.min(lengths[head], buffer.length);
            System.arraycopy(data[head], 0, buffer, 0, length);
            from[0] = senders[head];
            senders[head] = null;
            head = (head + 1) % QUEUE;
            count--;
            return length;
        }

        @Override
        public SocketAddress local() {
            return inner.local();
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                open--;

                if (open == 0) {
                    inner.close();
                }
            }
        }
    }
}
