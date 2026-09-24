package com.example.engine.netcode;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;

public final class UdpTransport implements Transport {
    private final DatagramChannel channel;
    private final ByteBuffer outgoing = ByteBuffer.allocateDirect(2048);
    private final ByteBuffer incoming = ByteBuffer.allocateDirect(2048);

    private UdpTransport(DatagramChannel channel) {
        this.channel = channel;
    }

    public static UdpTransport open(int port) {
        try {
            DatagramChannel channel = DatagramChannel.open();
            channel.setOption(StandardSocketOptions.SO_RCVBUF, 1 << 20);
            channel.setOption(StandardSocketOptions.SO_SNDBUF, 1 << 20);
            channel.bind(new InetSocketAddress(port));
            channel.configureBlocking(false);
            return new UdpTransport(channel);
        } catch (IOException | RuntimeException failure) {
            System.err.println("UDP-Anschluss " + port + " nicht offen: " + failure.getMessage());
            return null;
        }
    }

    @Override
    public void send(SocketAddress to, byte[] data, int length) {
        outgoing.clear();
        outgoing.put(data, 0, Math.min(length, outgoing.capacity()));
        outgoing.flip();

        try {
            channel.send(outgoing, to);
        } catch (IOException | RuntimeException ignored) {
            return;
        }
    }

    @Override
    public int receive(byte[] buffer, SocketAddress[] from) {
        incoming.clear();

        try {
            SocketAddress sender = channel.receive(incoming);

            if (sender == null) {
                return -1;
            }

            incoming.flip();
            int length = Math.min(incoming.remaining(), buffer.length);
            incoming.get(buffer, 0, length);
            from[0] = sender;
            return length;
        } catch (IOException | RuntimeException failure) {
            return -1;
        }
    }

    @Override
    public SocketAddress local() {
        try {
            return channel.getLocalAddress();
        } catch (IOException failure) {
            return null;
        }
    }

    public int port() {
        SocketAddress address = local();
        return address instanceof InetSocketAddress ? ((InetSocketAddress) address).getPort() : 0;
    }

    @Override
    public void close() {
        try {
            channel.close();
        } catch (IOException ignored) {
            return;
        }
    }
}
