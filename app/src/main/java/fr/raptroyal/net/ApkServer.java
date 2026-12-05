package fr.raptroyal.net;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Mini serveur HTTP de l'hôte : distribue son propre APK aux joueurs qui ont une version plus
 * ancienne (mise à jour sans Internet). Android n'installe la mise à jour que si l'APK est signé
 * avec la même clé : un APK piégé sur le réseau local serait refusé.
 *   GET /version -> {"versionCode":12,"versionName":"1.0.12"}
 *   GET /apk     -> le fichier APK
 */
public final class ApkServer {
    private final File apk;
    private final int versionCode;
    private final String versionName;
    private final int port;
    private ServerSocket ss;
    private volatile boolean running;

    public ApkServer(File apk, int versionCode, String versionName, int port) {
        this.apk = apk;
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.port = port;
    }

    public void start() throws IOException {
        ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(port));
        running = true;
        Thread t = new Thread(() -> {
            while (running) {
                try {
                    final Socket s = ss.accept();
                    Thread h = new Thread(() -> handle(s), "apk-http");
                    h.setDaemon(true);
                    h.start();
                } catch (IOException e) {
                    if (!running) return;
                }
            }
        }, "apk-server");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try {
            if (ss != null) ss.close();
        } catch (IOException ignored) {
        }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c, state = 0;
        while ((c = in.read()) != -1) {
            b.write(c);
            if (b.size() > 8192) throw new IOException("en-tête trop long");
            if (c == '\r' && (state == 0 || state == 2)) state++;
            else if (c == '\n' && (state == 1 || state == 3)) state++;
            else state = 0;
            if (state == 4) break;
        }
        return b.toString("ISO-8859-1");
    }

    private void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(15000);
            InputStream in = sock.getInputStream();
            OutputStream out = new BufferedOutputStream(sock.getOutputStream(), 64 * 1024);
            String head = readHead(in);
            String[] first = head.split("\r\n", 2)[0].split(" ");
            String path = first.length > 1 ? first[1] : "/";
            boolean headOnly = first.length > 0 && "HEAD".equals(first[0]);
            if (path.equals("/version")) {
                byte[] body = ("{\"versionCode\":" + versionCode + ",\"versionName\":\"" + versionName + "\"}")
                        .getBytes(StandardCharsets.UTF_8);
                out.write(("HTTP/1.0 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + body.length
                        + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                if (!headOnly) out.write(body);
            } else if (path.equals("/apk") && apk != null && apk.isFile()) {
                out.write(("HTTP/1.0 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\n"
                        + "Content-Disposition: attachment; filename=\"RaptRoyal-" + versionName + ".apk\"\r\n"
                        + "Content-Length: " + apk.length() + "\r\nConnection: close\r\n\r\n")
                        .getBytes(StandardCharsets.ISO_8859_1));
                if (!headOnly) {
                    try (FileInputStream f = new FileInputStream(apk)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = f.read(buf)) > 0) out.write(buf, 0, n);
                    }
                }
            } else {
                byte[] body = "Introuvable".getBytes(StandardCharsets.UTF_8);
                out.write(("HTTP/1.0 404 Not Found\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n")
                        .getBytes(StandardCharsets.ISO_8859_1));
                out.write(body);
            }
            out.flush();
        } catch (IOException ignored) {
        }
    }
}
