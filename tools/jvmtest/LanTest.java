import fr.raptroyal.game.*;
import fr.raptroyal.net.*;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.List;

/** Test bout à bout du mode LAN sur localhost : connexion, synchro, version, APK, découverte. */
public class LanTest {
    static void check(boolean ok, String what) {
        System.out.println((ok ? "  OK   " : "  ÉCHEC ") + what);
        if (!ok) System.exit(1);
    }

    public static void main(String[] a) throws Exception {
        File apk = File.createTempFile("fake", ".apk");
        byte[] content = new byte[300_000];
        new java.util.Random(1).nextBytes(content);
        Files.write(apk.toPath(), content);

        LanDiscovery disc = new LanDiscovery();
        boolean discOk = true;
        try { disc.start(); } catch (IOException e) { discOk = false; System.out.println("  (découverte UDP indisponible ici : " + e + ")"); }

        HostSession host = new HostSession("Hôte", 4, GameMap.load("lac"), apk, 7, "1.0.7");
        ClientSession c1 = new ClientSession("127.0.0.1", Net.GAME_PORT, "Alice", 7);
        ClientSession c2 = new ClientSession("127.0.0.1", Net.GAME_PORT, "Bob", 7);
        ClientSession old = new ClientSession("127.0.0.1", Net.GAME_PORT, "Vieux", 5);

        // Alice avance vers la droite en continu
        synchronized (c1.localInput()) { c1.localInput().mx = 1; }
        long end = System.currentTimeMillis() + 4000;
        float startX = Float.NaN;
        while (System.currentTimeMillis() < end) {
            host.update(1 / 60f);
            c1.update(1 / 60f);
            c2.update(1 / 60f);
            old.update(1 / 60f);
            Player alice = c1.world() == null ? null : c1.world().byId(c1.localId());
            if (alice != null && Float.isNaN(startX)) startX = alice.x;
            Thread.sleep(16);
        }
        check(c1.client.state == LanClient.CONNECTED && c2.client.state == LanClient.CONNECTED, "2 clients connectés");
        check(host.world().players.size() == 8, "hôte : 8 joueurs (3 humains + 5 bots) -> " + host.world().players.size());
        int humans = 0;
        for (Player p : host.world().players) if (!p.bot) humans++;
        check(humans == 3, "3 humains côté hôte");
        check(c1.world().players.size() == 8 && c2.world().players.size() == 8, "clients reçoivent les 8 joueurs");
        check(c1.world().map.id.equals("lac") && c1.world().map.name.equals(host.world().map.name), "carte transmise : " + c1.world().map.name);
        Player aliceHost = host.world().byId(c1.localId());
        Player aliceCli = c1.world().byId(c1.localId());
        check(aliceHost != null && aliceHost.input.mx == 1f, "commande d'Alice appliquée par l'hôte (x " + startX + " -> " + (aliceHost == null ? -1 : aliceHost.x) + ")");
        check(aliceCli != null && Math.abs(aliceCli.x - aliceHost.x) < 40, "position cohérente côté client");
        check(Math.abs(c2.world().tick - host.world().tick) < 5, "ticks synchronisés (" + c2.world().tick + " vs " + host.world().tick + ")");

        check(old.client.state == LanClient.REJECTED && old.client.hostVersionCode == 7
                && old.client.apkPort == Net.APK_PORT, "version 5 refusée, hôte annonce v7 + port APK");

        // Téléchargement de l'APK comme le ferait l'appareil à mettre à jour
        HttpURLConnection h = (HttpURLConnection) new URL("http://127.0.0.1:" + old.client.apkPort + "/apk").openConnection(Proxy.NO_PROXY);
        byte[] got;
        try (InputStream in = h.getInputStream()) { got = in.readAllBytes(); }
        check(java.util.Arrays.equals(got, content), "APK servi identique (" + got.length + " octets)");
        HttpURLConnection v = (HttpURLConnection) new URL("http://127.0.0.1:" + Net.APK_PORT + "/version").openConnection(Proxy.NO_PROXY);
        String json;
        try (InputStream in = v.getInputStream()) { json = new String(in.readAllBytes(), "UTF-8"); }
        check(json.contains("\"versionCode\":7"), "/version -> " + json);

        if (discOk) {
            Thread.sleep(1500);
            List<LanDiscovery.HostInfo> hs = disc.list();
            System.out.println("  hôtes découverts : " + hs.size() + (hs.isEmpty() ? "" : " (" + hs.get(0).name + " " + hs.get(0).players + " joueurs, v" + hs.get(0).versionName + ")"));
        }

        // Déconnexion d'un client -> remplacé par un bot
        c2.close();
        end = System.currentTimeMillis() + 1500;
        while (System.currentTimeMillis() < end) { host.update(1 / 60f); c1.update(1 / 60f); Thread.sleep(16); }
        humans = 0;
        for (Player p : host.world().players) if (!p.bot) humans++;
        check(humans == 2 && host.world().players.size() == 8, "départ de Bob : remplacé par un bot");

        host.close();
        end = System.currentTimeMillis() + 1500;
        while (System.currentTimeMillis() < end && c1.client.state == LanClient.CONNECTED) { c1.update(1 / 60f); Thread.sleep(16); }
        check(c1.client.state == LanClient.LOST, "fermeture de l'hôte détectée : " + c1.client.message);
        disc.stop();
        System.out.println("LAN OK");
        System.exit(0);
    }
}
