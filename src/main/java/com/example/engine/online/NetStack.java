package com.example.engine.online;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.DoubleSupplier;

import com.example.engine.netcode.Transport;
import com.example.engine.netcode.UdpTransport;

public final class NetStack {
    public final Transport raw;
    public final NatTransport nat;
    public final SecureTransport secure;
    public final Mux mux;

    public NetStack(Transport raw, Identity identity) {
        this.raw = raw;
        this.nat = new NatTransport(raw);
        this.secure = new SecureTransport(nat, identity);
        this.mux = new Mux(secure);
    }

    public static NetStack open(int port, Identity identity) {
        UdpTransport udp = UdpTransport.open(port);
        return udp == null ? null : new NetStack(udp, identity);
    }

    public NetStack clock(DoubleSupplier clock) {
        nat.clock(clock);
        secure.clock(clock);
        return this;
    }

    public Identity identity() {
        return secure.identity();
    }

    public Transport game() {
        return mux.channel(Mux.GAME);
    }

    public Transport voice() {
        return mux.channel(Mux.VOICE);
    }

    public Transport master() {
        return mux.channel(Mux.MASTER);
    }

    public int port() {
        SocketAddress local = raw.local();
        return local instanceof InetSocketAddress inet ? inet.getPort() : 0;
    }

    public SocketAddress prepare(Matchmaker.Found found, SocketAddress relay) {
        if (found.token != 0L) {
            nat.introduce(found.address, found.candidates, relay, found.token);
        }
        secure.trust(found.address, found.key);

        if (found.ticket != null) {
            secure.hello(found.address, found.ticket);
        }
        secure.connect(found.address);
        return found.address;
    }

    public List<SocketAddress> locals() {
        SocketAddress local = raw.local();

        if (!(local instanceof InetSocketAddress inet) || inet.getAddress() == null) {
            return local == null ? List.of() : List.of(local);
        }

        List<SocketAddress> found = new ArrayList<>();

        try {
            for (NetworkInterface face : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!face.isUp() || face.isLoopback() || face.isVirtual()) {
                    continue;
                }
                for (InetAddress address : Collections.list(face.getInetAddresses())) {
                    if (address instanceof Inet4Address && address.isSiteLocalAddress() && found.size() < 3) {
                        found.add(new InetSocketAddress(address, inet.getPort()));
                    }
                }
            }
        } catch (Exception unreadable) {
            return found;
        }
        return found;
    }

    public void close() {
        mux.close();
    }
}
