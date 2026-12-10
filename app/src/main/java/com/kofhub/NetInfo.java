package com.kofhub;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

final class NetInfo {
    /** Las IP que el anfitrion puede dictar, con el tipo de red. */
    static String addresses() {
        StringBuilder out = new StringBuilder();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                String name = n.getName();
                String kind = name.startsWith("wlan") || name.startsWith("swlan") || name.startsWith("ap")
                        ? "Wi-Fi" : name.startsWith("tun") || name.startsWith("tailscale") || name.startsWith("zt")
                        ? "VPN" : name.startsWith("rmnet") || name.startsWith("ccmni") ? "Datos móviles" : name;
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address)
                        out.append(kind).append(": ").append(a.getHostAddress()).append('\n');
            }
        } catch (Exception ignored) { }
        return out.length() == 0 ? "Sin red. Conéctate a una Wi-Fi." : out.toString().trim();
    }
}
