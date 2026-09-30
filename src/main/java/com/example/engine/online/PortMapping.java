package com.example.engine.online;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PortMapping {
    public enum State { SEARCHING, OPEN, FAILED, CLOSED }

    public static final InetSocketAddress SSDP = new InetSocketAddress("239.255.255.250", 1900);

    private static final String[] SERVICES = {
            "urn:schemas-upnp-org:service:WANIPConnection:2",
            "urn:schemas-upnp-org:service:WANIPConnection:1",
            "urn:schemas-upnp-org:service:WANPPPConnection:1" };
    private static final Pattern LOCATION = Pattern.compile("(?im)^location:\\s*(\\S+)");
    private static final int LEASE = 3600;

    private final int port;
    private final String description;
    private final InetSocketAddress discovery;
    private volatile State state = State.SEARCHING;
    private volatile String reason = "";
    private volatile String external = "";
    private volatile boolean running = true;
    private String control;
    private String service;
    private String internal;
    private Thread worker;

    private PortMapping(int port, String description, InetSocketAddress discovery) {
        this.port = port;
        this.description = description;
        this.discovery = discovery;
    }

    public static PortMapping open(int port, String description) {
        return open(port, description, SSDP);
    }

    public static PortMapping open(int port, String description, InetSocketAddress discovery) {
        PortMapping mapping = new PortMapping(port, description, discovery);
        mapping.worker = new Thread(mapping::work, "Router-Freigabe");
        mapping.worker.setDaemon(true);
        mapping.worker.start();
        return mapping;
    }

    public State state() {
        return state;
    }

    public String reason() {
        return reason;
    }

    public String externalAddress() {
        return external;
    }

    public int port() {
        return port;
    }

    public void close() {
        running = false;

        if (worker != null) {
            worker.interrupt();
        }
        if (state == State.OPEN && control != null) {
            Thread remove = new Thread(() -> {
                try {
                    soap("DeletePortMapping", "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port
                            + "</NewExternalPort><NewProtocol>UDP</NewProtocol>");
                } catch (IOException ignored) {
                    return;
                }
            }, "Router-Freigabe schliessen");
            remove.setDaemon(true);
            remove.start();
        }
        state = State.CLOSED;
    }

    private void work() {
        try {
            String location = search();

            if (location == null) {
                fail("kein Router mit UPnP gefunden");
                return;
            }

            describe(location);

            while (running) {
                String answer = soap("AddPortMapping", "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port
                        + "</NewExternalPort><NewProtocol>UDP</NewProtocol><NewInternalPort>" + port
                        + "</NewInternalPort><NewInternalClient>" + internal + "</NewInternalClient><NewEnabled>1</NewEnabled>"
                        + "<NewPortMappingDescription>" + escape(description) + "</NewPortMappingDescription><NewLeaseDuration>"
                        + LEASE + "</NewLeaseDuration>");

                if (answer == null) {
                    fail("Router hat die Freigabe abgelehnt");
                    return;
                }

                String ip = tag(soap("GetExternalIPAddress", ""), "NewExternalIPAddress");
                external = ip == null ? "" : ip + ":" + port;
                state = State.OPEN;

                Thread.sleep(LEASE * 500L);
            }
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException failure) {
            fail(failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage());
        }
    }

    private void fail(String text) {
        reason = text;
        state = State.FAILED;
    }

    private String search() throws IOException {
        String request = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n"
                + "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n";
        byte[] data = request.getBytes(StandardCharsets.US_ASCII);

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(1000);

            for (int attempt = 0; attempt < 3 && running; attempt++) {
                socket.send(new DatagramPacket(data, data.length, discovery));
                long until = System.currentTimeMillis() + 1500;

                while (System.currentTimeMillis() < until) {
                    byte[] buffer = new byte[2048];
                    DatagramPacket answer = new DatagramPacket(buffer, buffer.length);

                    try {
                        socket.receive(answer);
                    } catch (SocketTimeoutException quiet) {
                        break;
                    }

                    Matcher found = LOCATION.matcher(new String(buffer, 0, answer.getLength(), StandardCharsets.US_ASCII));

                    if (found.find()) {
                        return found.group(1);
                    }
                }
            }
        }
        return null;
    }

    private void describe(String location) throws IOException {
        URL url = URI.create(location).toURL();
        String xml = new String(get(url), StandardCharsets.UTF_8);

        for (String wanted : SERVICES) {
            int at = xml.indexOf("<serviceType>" + wanted + "</serviceType>");

            if (at < 0) {
                continue;
            }

            int end = xml.indexOf("</service>", at);
            String block = xml.substring(at, end < 0 ? xml.length() : end);
            String path = tag(block, "controlURL");

            if (path != null) {
                String base = tag(xml, "URLBase");
                control = URI.create(base != null && !base.isBlank() ? base : location).resolve(path.trim()).toString();
                service = wanted;
                break;
            }
        }

        if (control == null) {
            throw new IOException("Router bietet keine Portfreigabe an");
        }

        URL target = URI.create(control).toURL();

        try (Socket probe = new Socket()) {
            int targetPort = target.getPort() < 0 ? target.getDefaultPort() : target.getPort();
            probe.connect(new InetSocketAddress(InetAddress.getByName(target.getHost()), targetPort), 2000);
            internal = probe.getLocalAddress().getHostAddress();
        }
    }

    private String soap(String action, String arguments) throws IOException {
        String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\""
                + service + "\">" + arguments + "</u:" + action + "></s:Body></s:Envelope>";
        HttpURLConnection connection = (HttpURLConnection) URI.create(control).toURL().openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
        connection.setRequestProperty("SOAPAction", "\"" + service + "#" + action + "\"");

        try (OutputStream out = connection.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }

        int code = connection.getResponseCode();

        if (code != 200) {
            connection.disconnect();
            return null;
        }

        try (InputStream in = connection.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static byte[] get(URL url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);

        try (InputStream in = connection.getInputStream()) {
            return in.readAllBytes();
        }
    }

    private static String tag(String xml, String name) {
        if (xml == null) {
            return null;
        }

        Matcher found = Pattern.compile("<(?:\\w+:)?" + name + ">([^<]*)</(?:\\w+:)?" + name + ">").matcher(xml);
        return found.find() ? found.group(1).trim() : null;
    }

    private static String escape(String text) {
        String safe = text == null || text.isBlank() ? "AGEJ" : text;
        return safe.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
