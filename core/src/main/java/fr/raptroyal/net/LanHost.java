package fr.raptroyal.net;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.Input;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Serveur de partie : accepte les clients TCP, vérifie leur version, reçoit leurs commandes
 * et annonce la partie par diffusion UDP sur le réseau Wi-Fi.
 */
public final class LanHost {
    public static final class Client {
        public final Conn conn;
        public final String name;
        public final String address;
        public final Input input = new Input();
        public volatile int playerId = -1;

        Client(Conn conn, String name, String address) {
            this.conn = conn;
            this.name = name;
            this.address = address;
        }
    }

    public final ConcurrentLinkedQueue<Client> joins = new ConcurrentLinkedQueue<>();
    public final ConcurrentLinkedQueue<Client> leaves = new ConcurrentLinkedQueue<>();
    public final CopyOnWriteArrayList<Client> clients = new CopyOnWriteArrayList<>();

    private final String hostName, versionName;
    private final int versionCode, apkPort;
    private final int gamePort;
    private final GameMap map;
    public volatile int playerCount = 1;
    public static final int MAX_CLIENTS = 15;

    private ServerSocket server;
    private DatagramSocket beacon;
    private volatile boolean running;

    /** @param apkPort port du serveur de mise à jour, ou -1 s'il n'y en a pas. */
    public LanHost(String hostName, int versionCode, String versionName, int apkPort, int gamePort, GameMap map) {
        this.map = map;
        this.hostName = Net.clean(hostName, 24);
        this.versionCode = versionCode;
        this.versionName = Net.clean(versionName, 24);
        this.apkPort = apkPort;
        this.gamePort = gamePort;
    }

    public void start() throws IOException {
        server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(gamePort));
        running = true;
        Thread a = new Thread(this::acceptLoop, "lan-accept");
        a.setDaemon(true);
        a.start();
        try {
            beacon = new DatagramSocket();
            beacon.setBroadcast(true);
            Thread b = new Thread(this::beaconLoop, "lan-beacon");
            b.setDaemon(true);
            b.start();
        } catch (IOException e) {
            beacon = null; // pas de diffusion : on peut toujours rejoindre par IP
        }
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        if (beacon != null) beacon.close();
        byte[] bye = Net.frame(Net.BYE, null);
        for (Client c : clients) {
            c.conn.send(bye);
            c.conn.closeAfterFlush();
        }
    }

    public void broadcast(byte[] frame) {
        for (Client c : clients) c.conn.send(frame);
    }

    /** Appelé par le fil de jeu une fois le joueur créé. */
    public void accept(Client c, int playerId) {
        c.playerId = playerId;
        clients.add(c);
        c.conn.send(Net.frame(Net.WELCOME, o -> {
            o.writeInt(playerId);
            o.writeInt(versionCode);
            byte[] mapBytes = map.source.getBytes(StandardCharsets.UTF_8);
            o.writeUTF(map.id);
            o.writeInt(mapBytes.length);
            o.write(mapBytes);
        }));
    }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket s = server.accept();
                Thread t = new Thread(() -> handle(s), "lan-client");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private void reject(Conn c, int reason) {
        c.send(Net.frame(Net.REJECT, o -> {
            o.writeByte(reason);
            o.writeInt(versionCode);
            o.writeUTF(versionName);
            o.writeInt(apkPort);
        }));
        c.closeAfterFlush();
    }

    private void handle(Socket s) {
        Conn conn;
        try {
            conn = new Conn(s);
        } catch (IOException e) {
            try { s.close(); } catch (IOException ignored) { }
            return;
        }
        Client client = null;
        boolean rejected = false;
        try {
            s.setSoTimeout(5000);
            Net.Frame f = conn.read();
            if (f.type != Net.HELLO) { conn.close(); return; }
            DataInputStream d = f.in();
            int proto = d.readInt();
            int vc = d.readInt();
            String name = Net.clean(d.readUTF(), 16);
            if (name.isEmpty()) name = "Joueur";
            if (proto != Net.PROTOCOL || vc != versionCode) { rejected = true; reject(conn, Net.REJECT_VERSION); return; }
            if (clients.size() + joins.size() >= MAX_CLIENTS) { rejected = true; reject(conn, Net.REJECT_FULL); return; }
            s.setSoTimeout(15000);
            client = new Client(conn, name, s.getInetAddress().getHostAddress());
            joins.add(client);
            while (running) {
                Net.Frame in = conn.read();
                if (in.type == Net.INPUT) {
                    DataInputStream di = in.in();
                    synchronized (client.input) {
                        client.input.read(di);
                    }
                } else if (in.type == Net.BYE) {
                    break;
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (!rejected) conn.close(); // sinon le refus part d'abord, puis le fil d'écriture ferme
            if (client != null) leaves.add(client);
        }
    }

    private void beaconLoop() {
        while (running) {
            String msg = Net.BEACON_MAGIC + "|" + Net.PROTOCOL + "|" + versionCode + "|" + gamePort + "|"
                    + hostName + "|" + playerCount + "|" + (MAX_CLIENTS + 1) + "|" + versionName + "|" + Net.clean(map.name, 24);
            byte[] b = msg.getBytes(StandardCharsets.UTF_8);
            for (InetAddress addr : Net.broadcastAddresses()) {
                try {
                    beacon.send(new DatagramPacket(b, b.length, addr, Net.DISCOVERY_PORT));
                } catch (Exception ignored) {
                }
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}
