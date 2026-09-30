package com.example.engine.netcode;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.PriorityQueue;
import java.util.Random;

public final class SimulatedNetwork {
    public float latency = 0.05f;
    public float jitter = 0.0f;
    public float loss = 0.0f;
    public float duplicate = 0.0f;

    private final Random dice;
    private final Map<SocketAddress, Endpoint> endpoints = new HashMap<>();
    private final Map<String, Router> routers = new HashMap<>();
    private final PriorityQueue<Flight> air = new PriorityQueue<>((a, b) -> a.arrival != b.arrival
            ? Double.compare(a.arrival, b.arrival) : Long.compare(a.order, b.order));
    private double time;
    private long order;
    private long bytes;
    private long packets;
    private long dropped;

    private static final class Flight {
        double arrival;
        long order;
        SocketAddress from;
        SocketAddress to;
        byte[] data;
    }

    private static final class Router {
        final String host;
        final boolean symmetric;
        final Map<String, Integer> out = new HashMap<>();
        final Map<Integer, Endpoint> in = new HashMap<>();
        final Map<Integer, Set<SocketAddress>> permits = new HashMap<>();
        int next = 40000;

        Router(String host, boolean symmetric) {
            this.host = host;
            this.symmetric = symmetric;
        }

        SocketAddress outside(Endpoint inside, SocketAddress to) {
            String key = symmetric ? inside.address + ">" + to : inside.address.toString();
            Integer port = out.get(key);

            if (port == null) {
                port = next++;
                out.put(key, port);
                in.put(port, inside);
                permits.put(port, new HashSet<>());
            }
            permits.get(port).add(to);
            return InetSocketAddress.createUnresolved(host, port);
        }
    }

    private final class Endpoint implements Transport {
        final SocketAddress address;
        final ArrayDeque<Flight> inbox = new ArrayDeque<>();
        Router router;
        float extraLatency;
        float extraLoss;
        boolean closed;

        Endpoint(SocketAddress address) {
            this.address = address;
        }

        @Override
        public void send(SocketAddress to, byte[] data, int length) {
            if (closed) {
                return;
            }

            packets++;
            bytes += length;

            Endpoint target = endpoints.get(to);
            float lose = loss + extraLoss + (target != null ? target.extraLoss : 0.0f);

            if (dice.nextFloat() < lose) {
                dropped++;
                return;
            }

            int copies = dice.nextFloat() < duplicate ? 2 : 1;

            for (int i = 0; i < copies; i++) {
                Flight flight = new Flight();
                float delay = latency * 0.5f + extraLatency * 0.5f + (target != null ? target.extraLatency * 0.5f : 0.0f);

                flight.arrival = time + delay + dice.nextFloat() * jitter;
                flight.order = order++;
                flight.from = router == null || target != null && target.router == router ? address : router.outside(this, to);
                flight.to = to;
                flight.data = Arrays.copyOf(data, length);
                air.add(flight);
            }
        }

        @Override
        public int receive(byte[] buffer, SocketAddress[] from) {
            if (inbox.isEmpty()) {
                return -1;
            }

            Flight flight = inbox.poll();
            int length = Math.min(flight.data.length, buffer.length);

            System.arraycopy(flight.data, 0, buffer, 0, length);
            from[0] = flight.from;
            return length;
        }

        @Override
        public SocketAddress local() {
            return address;
        }

        @Override
        public void close() {
            closed = true;
            endpoints.remove(address);
        }
    }

    public SimulatedNetwork(long seed) {
        dice = new Random(seed);
    }

    public Transport open(String host, int port) {
        SocketAddress address = InetSocketAddress.createUnresolved(host, port);
        Endpoint endpoint = new Endpoint(address);
        endpoints.put(address, endpoint);
        return endpoint;
    }

    public Transport behindNat(String host, int port, String publicHost, boolean symmetric) {
        Endpoint endpoint = (Endpoint) open(host, port);
        endpoint.router = routers.computeIfAbsent(publicHost, name -> new Router(name, symmetric));
        return endpoint;
    }

    public void slow(Transport endpoint, float extraRoundTrip, float extraLoss) {
        Endpoint found = (Endpoint) endpoint;
        found.extraLatency = extraRoundTrip;
        found.extraLoss = extraLoss;
    }

    public void advance(float dt) {
        time += dt;

        while (!air.isEmpty() && air.peek().arrival <= time) {
            Flight flight = air.poll();
            Endpoint target = endpoints.get(flight.to);

            if (target == null && flight.to instanceof InetSocketAddress inet) {
                Router router = routers.get(inet.getHostString());
                Endpoint inside = router == null ? null : router.in.get(inet.getPort());

                if (inside != null && router.permits.get(inet.getPort()).contains(flight.from)) {
                    target = inside;
                } else if (router != null) {
                    dropped++;
                }
            }

            if (target != null && !target.closed) {
                target.inbox.add(flight);
            }
        }
    }

    public double time() {
        return time;
    }

    public long bytes() {
        return bytes;
    }

    public long packets() {
        return packets;
    }

    public long dropped() {
        return dropped;
    }
}
