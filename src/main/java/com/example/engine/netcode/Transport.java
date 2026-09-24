package com.example.engine.netcode;

import java.net.SocketAddress;

public interface Transport {
    void send(SocketAddress to, byte[] data, int length);

    int receive(byte[] buffer, SocketAddress[] from);

    SocketAddress local();

    void close();
}
