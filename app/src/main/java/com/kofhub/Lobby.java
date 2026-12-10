package com.kofhub;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Lista de salas en la red local: quien busca pregunta por difusion UDP y cada
 * anfitrion en espera responde con su nombre y su juego.
 */
final class Lobby {
    static final int PORT = 7846;
    private static final String ASK = "KOFHUB1?", ANSWER = "KOFHUB1!";

    static final class Room {
        final String address, game, name;
        long seen;
        Room(String address, String game, String name) {
            this.address = address; this.game = game; this.name = name;
        }
    }

    private volatile DatagramSocket socket;
    private volatile boolean closed;

    /** Anfitrion: contesta a quien busque salas hasta que se llame close(). */
    static Lobby announce(String game, String name) throws IOException {
        Lobby l = new Lobby();
        DatagramSocket s = new DatagramSocket(null);
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(PORT));
        l.socket = s;
        String clean = name.replace('\n', ' ').trim();
        byte[] reply = (ANSWER + "\n" + game + "\n" + clean).getBytes(StandardCharsets.UTF_8);
        l.start(() -> {
            byte[] buf = new byte[64];
            while (!l.closed) {
                try {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    s.receive(p);
                    if (ASK.equals(new String(buf, 0, p.getLength(), StandardCharsets.UTF_8)))
                        s.send(new DatagramPacket(reply, reply.length, p.getSocketAddress()));
                } catch (IOException e) {
                    if (s.isClosed()) return;
                }
            }
        });
        return l;
    }

    /** Invitado: entrega la lista actualizada cada segundo, desde su propio hilo. */
    static Lobby search(Consumer<List<Room>> onRooms) throws IOException {
        Lobby l = new Lobby();
        DatagramSocket s = new DatagramSocket();
        s.setBroadcast(true);
        s.setSoTimeout(200);
        l.socket = s;
        l.start(() -> {
            Map<String, Room> rooms = new LinkedHashMap<>();
            byte[] ask = ASK.getBytes(StandardCharsets.UTF_8);
            byte[] buf = new byte[512];
            while (!l.closed) {
                for (InetAddress target : targets()) {
                    try { s.send(new DatagramPacket(ask, ask.length, target, PORT)); }
                    catch (IOException ignored) { }
                }
                long until = System.currentTimeMillis() + 1000;
                while (!l.closed && System.currentTimeMillis() < until) {
                    try {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        s.receive(p);
                        String[] f = new String(buf, 0, p.getLength(), StandardCharsets.UTF_8).split("\n", 3);
                        if (f.length < 3 || !f[0].equals(ANSWER)) continue;
                        String address = p.getAddress().getHostAddress();
                        Room r = new Room(address, f[1], f[2]);
                        r.seen = System.currentTimeMillis();
                        rooms.put(address, r);
                    } catch (SocketTimeoutException ignored) {
                    } catch (IOException e) {
                        if (s.isClosed()) return;
                    }
                }
                long old = System.currentTimeMillis() - 3500;
                rooms.values().removeIf(r -> r.seen < old);
                if (!l.closed) onRooms.accept(new ArrayList<>(rooms.values()));
            }
        });
        return l;
    }

    /** Direcciones de difusion de cada red (Wi-Fi, punto de acceso, VPN). */
    private static Set<InetAddress> targets() {
        Set<InetAddress> out = new LinkedHashSet<>();
        try {
            out.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses())
                    if (a.getBroadcast() != null) out.add(a.getBroadcast());
            }
        } catch (IOException ignored) { }
        return out;
    }

    private void start(Runnable work) {
        Thread t = new Thread(work, "salas");
        t.setDaemon(true);
        t.start();
    }

    void close() {
        closed = true;
        if (socket != null) socket.close();
    }
}
