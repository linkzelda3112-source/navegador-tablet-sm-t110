package com.kofhub;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Cliente MQTT 3.1.1 minimo (QoS 0), lo justo para usar un servidor publico como relevo. */
final class Mqtt {
    interface Listener {
        void message(String topic, byte[] payload);
        void closed();
    }

    private final Socket socket;
    private final OutputStream out;
    private final DataInputStream in;
    private volatile boolean closed;

    /**
     * server: "tls://host:puerto" o "tcp://host:puerto". willTopic/will: mensaje que el servidor
     * publica solo si esta conexion se corta.
     */
    Mqtt(String server, String clientId, String willTopic, byte[] will, Listener listener) throws IOException {
        boolean tls = server.startsWith("tls://");
        String[] hp = server.substring(6).split(":");
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(hp[0], Integer.parseInt(hp[1])), 6000);
        raw.setTcpNoDelay(true);
        raw.setSoTimeout(8000);
        if (tls) {
            SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                    .createSocket(raw, hp[0], Integer.parseInt(hp[1]), true);
            SSLParameters p = s.getSSLParameters();
            p.setEndpointIdentificationAlgorithm("HTTPS");   // comprueba el nombre del certificado
            s.setSSLParameters(p);
            s.startHandshake();
            socket = s;
        } else {
            socket = raw;
        }
        out = socket.getOutputStream();
        in = new DataInputStream(socket.getInputStream());

        ByteArrayOutputStream b = new ByteArrayOutputStream();
        field(b, "MQTT");
        b.write(4);                                          // version 3.1.1
        b.write(willTopic == null ? 0x02 : 0x06);            // sesion limpia + testamento
        b.write(0);
        b.write(30);                                         // keep alive en segundos
        field(b, clientId);
        if (willTopic != null) {
            field(b, willTopic);
            b.write(will.length >> 8);
            b.write(will.length);
            b.write(will);
        }
        send(0x10, b.toByteArray());
        int type = in.readUnsignedByte();
        byte[] ack = body();
        if (type != 0x20 || ack.length < 2 || ack[1] != 0) throw new IOException("El servidor rechazó la conexión");
        raw.setSoTimeout(45000);                             // los PINGRESP mantienen viva la lectura

        Thread reader = new Thread(() -> {
            try {
                while (!closed) {
                    int head = in.readUnsignedByte();
                    byte[] data = body();
                    if ((head >> 4) != 3 || data.length < 2) continue;
                    int n = ((data[0] & 255) << 8) | (data[1] & 255);
                    int start = 2 + n + (((head >> 1) & 3) > 0 ? 2 : 0);
                    if (start > data.length) continue;
                    byte[] payload = new byte[data.length - start];
                    System.arraycopy(data, start, payload, 0, payload.length);
                    listener.message(new String(data, 2, n, StandardCharsets.UTF_8), payload);
                }
            } catch (IOException ignored) {
            } finally {
                if (!closed) {
                    close();
                    listener.closed();
                }
            }
        }, "mqtt");
        reader.setDaemon(true);
        reader.start();

        Thread ping = new Thread(() -> {
            try {
                while (!closed) {
                    Thread.sleep(10000);
                    if (!closed) send(0xC0, new byte[0]);
                }
            } catch (Exception ignored) { }
        }, "mqtt-ping");
        ping.setDaemon(true);
        ping.start();
    }

    private static void field(ByteArrayOutputStream b, String s) throws IOException {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        b.write(data.length >> 8);
        b.write(data.length);
        b.write(data);
    }

    private byte[] body() throws IOException {
        int length = 0, shift = 0, digit;
        do {
            digit = in.readUnsignedByte();
            length |= (digit & 127) << shift;
            shift += 7;
        } while ((digit & 128) != 0 && shift < 28);
        if (length > 1 << 20) throw new IOException("Mensaje demasiado grande");
        byte[] data = new byte[length];
        in.readFully(data);
        return data;
    }

    private synchronized void send(int head, byte[] body) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(body.length + 5);
        b.write(head);
        int n = body.length;
        do {
            int digit = n & 127;
            n >>= 7;
            b.write(n > 0 ? digit | 128 : digit);
        } while (n > 0);
        b.write(body);
        out.write(b.toByteArray());                          // un solo envio por paquete
        out.flush();
    }

    void subscribe(String topic) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(0);
        b.write(1);
        field(b, topic);
        b.write(0);
        send(0x82, b.toByteArray());
    }

    void publish(String topic, byte[] payload) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(payload.length + topic.length() + 2);
        field(b, topic);
        b.write(payload);
        send(0x30, b.toByteArray());
    }

    void close() {
        closed = true;
        try { socket.close(); } catch (IOException ignored) { }
    }
}
