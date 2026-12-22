package fr.raptroyal.net;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.Snapshot;

import java.io.File;
import java.io.IOException;

/** Partie hébergée : simulation locale + clients LAN + distribution de l'APK. */
public final class HostSession extends LocalSession {
    private final LanHost host;
    private final ApkServer apkServer;
    private final String ip;

    public HostSession(String name, int teamSize, GameMap map, File apk, int versionCode, String versionName) throws IOException {
        this(name, teamSize, map, apk, versionCode, versionName, Net.GAME_PORT, Net.APK_PORT);
    }

    public HostSession(String name, int teamSize, GameMap map, File apk, int versionCode, String versionName,
                       int gamePort, int apkPort) throws IOException {
        this(name, teamSize, map, 1, apk, versionCode, versionName, gamePort, apkPort);
    }

    public HostSession(String name, int teamSize, GameMap map, int difficulty, File apk, int versionCode,
                       String versionName, int gamePort, int apkPort) throws IOException {
        super(name, teamSize, map, difficulty);
        ApkServer srv = null;
        if (apk != null && apk.isFile()) {
            srv = new ApkServer(apk, versionCode, versionName, apkPort);
            try {
                srv.start();
            } catch (IOException e) {
                srv = null; // la partie fonctionne sans, seule la mise à jour LAN est indisponible
            }
        }
        apkServer = srv;
        host = new LanHost(name, versionCode, versionName, srv != null ? apkPort : -1, gamePort, map);
        host.start();
        ip = Net.localIpv4();
        world.addFeed("Partie LAN ouverte : " + ip);
    }

    @Override
    protected void beforeStep() {
        LanHost.Client c;
        while ((c = host.joins.poll()) != null) {
            if (c.conn.isClosed()) continue;
            Player p = world.addHuman(c.name);
            host.accept(c, p.id);
        }
        while ((c = host.leaves.poll()) != null) {
            host.clients.remove(c);
            if (c.playerId >= 0) world.removePlayer(c.playerId);
        }
        for (LanHost.Client cl : host.clients) {
            Player p = world.byId(cl.playerId);
            if (p == null) continue;
            synchronized (cl.input) {
                p.input.set(cl.input);
            }
        }
        host.playerCount = 1 + host.clients.size();
    }

    @Override
    protected void afterStep() {
        if (host.clients.isEmpty()) return;
        byte[] frame = Net.frame(Net.SNAPSHOT, o -> Snapshot.write(world, o));
        host.broadcast(frame);
    }

    @Override
    public void setPaused(boolean paused) {
        // pas de pause quand d'autres joueurs sont connectés
    }

    public int clientCount() {
        return host.clients.size();
    }

    @Override
    public String statusLine() {
        int n = host.clients.size();
        return "Hôte LAN " + ip + " · " + n + (n > 1 ? " joueurs connectés" : " joueur connecté")
                + (apkServer != null ? " · MAJ LAN active" : "");
    }

    @Override
    public void close() {
        host.stop();
        if (apkServer != null) apkServer.stop();
    }
}
