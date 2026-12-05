package fr.raptroyal.net;

import fr.raptroyal.game.Input;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicReference;

/** Client de partie : se connecte à l'hôte, envoie ses commandes, reçoit l'état du monde. */
public final class LanClient {
    public static final int CONNECTING = 0, CONNECTED = 1, REJECTED = 2, LOST = 3, FAILED = 4;

    public final String hostIp;
    public final int port;
    private final String name;
    private final int versionCode;

    public volatile int state = CONNECTING;
    public volatile String message = "Connexion à l'hôte…";
    public volatile int playerId = -1;
    public volatile int rejectReason, hostVersionCode = -1, apkPort = -1;
    public volatile String hostVersionName = "";
    /** Carte envoyée par l'hôte (texte du fichier) et son identifiant. */
    public volatile String mapText, mapId;
    public final AtomicReference<byte[]> latestSnapshot = new AtomicReference<>();

    private volatile Conn conn;
    private volatile boolean closing;

    public LanClient(String hostIp, int port, String name, int versionCode) {
        this.hostIp = hostIp;
        this.port = port;
        this.name = Net.clean(name, 16);
        this.versionCode = versionCode;
    }

    public void start() {
        Thread t = new Thread(this::run, "lan-client");
        t.setDaemon(true);
        t.start();
    }

    private void run() {
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(hostIp, port), 5000);
            s.setSoTimeout(8000);
            conn = new Conn(s);
            conn.send(Net.frame(Net.HELLO, o -> {
                o.writeInt(Net.PROTOCOL);
                o.writeInt(versionCode);
                o.writeUTF(name);
            }));
            while (!closing) {
                Net.Frame f = conn.read();
                DataInputStream d = f.in();
                switch (f.type) {
                    case Net.WELCOME:
                        playerId = d.readInt();
                        hostVersionCode = d.readInt();
                        mapId = d.readUTF();
                        int len = d.readInt();
                        if (len < 0 || len > 200_000) throw new IOException("carte invalide");
                        byte[] mb = new byte[len];
                        d.readFully(mb);
                        mapText = new String(mb, java.nio.charset.StandardCharsets.UTF_8);
                        state = CONNECTED;
                        message = "Connecté à " + hostIp;
                        break;
                    case Net.REJECT:
                        rejectReason = d.readByte();
                        hostVersionCode = d.readInt();
                        hostVersionName = d.readUTF();
                        apkPort = d.readInt();
                        message = rejectReason == Net.REJECT_FULL ? "La partie est pleine." : "Version différente de l'hôte.";
                        state = REJECTED;
                        conn.close();
                        return;
                    case Net.SNAPSHOT:
                        latestSnapshot.set(f.data);
                        break;
                    case Net.BYE:
                        message = "L'hôte a fermé la partie.";
                        state = LOST;
                        conn.close();
                        return;
                    default:
                        break;
                }
            }
        } catch (IOException e) {
            if (closing) return;
            if (state == CONNECTING) {
                message = "Connexion impossible à " + hostIp + " (" + e.getMessage() + ")";
                state = FAILED;
            } else if (state == CONNECTED) {
                message = "Connexion à l'hôte perdue.";
                state = LOST;
            }
        }
    }

    public void sendInput(Input in) {
        Conn c = conn;
        if (c == null || state != CONNECTED) return;
        c.send(Net.frame(Net.INPUT, in::write));
    }

    public void close() {
        closing = true;
        Conn c = conn;
        if (c != null) {
            c.send(Net.frame(Net.BYE, null));
            c.closeAfterFlush();
        }
    }
}
