package fr.raptroyal.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Constantes et trames du protocole LAN. Trame = [type:1][longueur:4][données]. */
public final class Net {
    /** À incrémenter à chaque changement incompatible du protocole ou des règles. */
    public static final int PROTOCOL = 2;
    public static final int DISCOVERY_PORT = 47777, GAME_PORT = 47778, APK_PORT = 47779;
    public static final byte HELLO = 1, WELCOME = 2, REJECT = 3, INPUT = 4, SNAPSHOT = 5, BYE = 6;
    public static final int REJECT_VERSION = 1, REJECT_FULL = 2;
    public static final String BEACON_MAGIC = "RAPTROYAL";
    static final int MAX_FRAME = 1 << 20;

    private Net() {}

    public static final class Frame {
        public final byte type;
        public final byte[] data;

        Frame(byte type, byte[] data) {
            this.type = type;
            this.data = data;
        }

        public DataInputStream in() {
            return new DataInputStream(new ByteArrayInputStream(data));
        }
    }

    public interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    public static byte[] frame(byte type, Writer w) {
        try {
            ByteArrayOutputStream body = new ByteArrayOutputStream(256);
            DataOutputStream d = new DataOutputStream(body);
            if (w != null) w.write(d);
            d.flush();
            byte[] payload = body.toByteArray();
            ByteArrayOutputStream all = new ByteArrayOutputStream(payload.length + 5);
            DataOutputStream o = new DataOutputStream(all);
            o.writeByte(type);
            o.writeInt(payload.length);
            o.write(payload);
            o.flush();
            return all.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Frame readFrame(DataInputStream in) throws IOException {
        byte type = in.readByte();
        int len = in.readInt();
        if (len < 0 || len > MAX_FRAME) throw new IOException("Trame invalide (" + len + " octets)");
        byte[] data = new byte[len];
        in.readFully(data);
        return new Frame(type, data);
    }

    /** Adresses de diffusion de toutes les interfaces actives (Wi-Fi, point d'accès...). */
    public static List<InetAddress> broadcastAddresses() {
        List<InetAddress> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress b = ia.getBroadcast();
                    if (b != null && !out.contains(b)) out.add(b);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            InetAddress all = InetAddress.getByName("255.255.255.255");
            if (!out.contains(all)) out.add(all);
        } catch (Exception ignored) {
        }
        return out;
    }

    /** IPv4 locales (pour afficher l'adresse de l'hôte à saisir à la main si besoin). */
    public static String localIpv4() {
        StringBuilder sb = new StringBuilder();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(a.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    public static String clean(String s, int max) {
        if (s == null) return "";
        s = s.replace('|', ' ').replace('\n', ' ').trim();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
