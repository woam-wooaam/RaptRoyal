package fr.raptroyal.net;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Écoute les annonces UDP des hôtes présents sur le même réseau. */
public final class LanDiscovery {
    public static final class HostInfo {
        public String ip, name, versionName, mapName = "";
        public int port, versionCode, protocol, players, max;
        public long seen;

        public String key() {
            return ip + ":" + port + ":" + players + ":" + versionCode;
        }
    }

    private final ConcurrentHashMap<String, HostInfo> hosts = new ConcurrentHashMap<>();
    private DatagramSocket sock;
    private volatile boolean running;

    public void start() throws IOException {
        sock = new DatagramSocket(null);
        sock.setReuseAddress(true);
        sock.setBroadcast(true);
        sock.bind(new InetSocketAddress(Net.DISCOVERY_PORT));
        running = true;
        Thread t = new Thread(this::loop, "lan-discovery");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        if (sock != null) sock.close();
    }

    private void loop() {
        byte[] buf = new byte[512];
        while (running) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                sock.receive(p);
                HostInfo h = parse(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8),
                        p.getAddress().getHostAddress());
                if (h != null) hosts.put(h.ip + ":" + h.port, h);
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    static HostInfo parse(String msg, String ip) {
        String[] f = msg.split("\\|", -1);
        if (f.length < 8 || !Net.BEACON_MAGIC.equals(f[0])) return null;
        try {
            HostInfo h = new HostInfo();
            h.ip = ip;
            h.protocol = Integer.parseInt(f[1]);
            h.versionCode = Integer.parseInt(f[2]);
            h.port = Integer.parseInt(f[3]);
            h.name = f[4];
            h.players = Integer.parseInt(f[5]);
            h.max = Integer.parseInt(f[6]);
            h.versionName = f[7];
            if (f.length > 8) h.mapName = f[8];
            h.seen = System.currentTimeMillis();
            return h;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public List<HostInfo> list() {
        long now = System.currentTimeMillis();
        for (Iterator<HostInfo> it = hosts.values().iterator(); it.hasNext(); )
            if (now - it.next().seen > 4000) it.remove();
        List<HostInfo> l = new ArrayList<>(hosts.values());
        Collections.sort(l, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return l;
    }
}
