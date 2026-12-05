package fr.raptroyal.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.LinkedBlockingQueue;

/** Connexion TCP avec un fil d'écriture dédié : le fil de jeu n'est jamais bloqué par le réseau. */
public final class Conn {
    private static final byte[] POISON = new byte[0];

    public final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final LinkedBlockingQueue<byte[]> queue = new LinkedBlockingQueue<>();
    private volatile boolean closed;

    public Conn(Socket s) throws IOException {
        socket = s;
        s.setTcpNoDelay(true);
        in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
        Thread t = new Thread(this::writeLoop, "conn-writer");
        t.setDaemon(true);
        t.start();
    }

    public void send(byte[] frame) {
        if (closed) return;
        if (queue.size() > 20) {
            // Client trop lent : on jette les vieux états, seuls les plus récents comptent.
            queue.removeIf(f -> f.length > 0 && f[0] == Net.SNAPSHOT);
        }
        queue.offer(frame);
    }

    public Net.Frame read() throws IOException {
        return Net.readFrame(in);
    }

    /** Envoie ce qui reste en file puis ferme. */
    public void closeAfterFlush() {
        queue.offer(POISON);
    }

    public void close() {
        closed = true;
        queue.offer(POISON);
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    public boolean isClosed() {
        return closed;
    }

    private void writeLoop() {
        try {
            while (true) {
                byte[] f = queue.take();
                if (f == POISON) break;
                out.write(f);
                if (queue.isEmpty()) out.flush();
            }
            out.flush();
        } catch (Exception ignored) {
        } finally {
            closed = true;
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
