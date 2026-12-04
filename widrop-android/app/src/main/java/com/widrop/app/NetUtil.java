package com.widrop.app;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

final class NetUtil {
    private NetUtil() {}

    /** Wi-Fi veya hotspot arayüzündeki yerel IPv4 adresini bulur. */
    static String localIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName().toLowerCase();
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    String ip = a.getHostAddress();
                    boolean wifiLike = n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan")
                            || n.startsWith("softap") || n.startsWith("eth") || n.startsWith("rndis");
                    if (wifiLike && a.isSiteLocalAddress()) return ip;
                    if (a.isSiteLocalAddress() && fallback == null) fallback = ip;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    static String humanSize(long b) {
        if (b < 0) return "?";
        if (b < 1024) return b + " B";
        double v = b;
        String[] u = {"KB", "MB", "GB", "TB"};
        int i = -1;
        do { v /= 1024; i++; } while (v >= 1024 && i < u.length - 1);
        return String.format(java.util.Locale.US, "%.1f %s", v, u[i]);
    }
}
