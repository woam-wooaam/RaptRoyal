package fr.raptroyal.net;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.Input;
import fr.raptroyal.game.Snapshot;
import fr.raptroyal.game.World;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

/** Partie rejointe : l'hôte simule, on envoie nos commandes et on affiche son état. */
public final class ClientSession implements GameSession {
    /** Créé à la connexion, avec la carte envoyée par l'hôte. */
    private volatile World world;
    private final Input local = new Input();
    private final Input sent = new Input();
    public final LanClient client;
    private float acc;
    private String error;

    public ClientSession(String hostIp, int port, String name, int versionCode) {
        client = new LanClient(hostIp, port, name, versionCode);
        client.start();
    }

    @Override
    public void update(float dt) {
        if (dt > 0.25f) dt = 0.25f;
        if (world == null) {
            String text = client.mapText;
            if (text == null || error != null) return;
            try {
                world = new World(GameMap.parse(client.mapId, text));
            } catch (RuntimeException e) {
                error = "Carte de l'hôte illisible : " + e.getMessage();
                return;
            }
        }
        byte[] snap = client.latestSnapshot.getAndSet(null);
        if (snap != null) {
            try {
                Snapshot.read(world, new DataInputStream(new ByteArrayInputStream(snap)));
            } catch (IOException ignored) {
            }
        }
        acc = Math.min(acc + dt, World.DT * 3);
        if (acc >= World.DT) {
            acc %= World.DT;
            synchronized (local) {
                sent.set(local);
            }
            client.sendInput(sent);
        }
        world.smooth(dt);
        world.updateFeed(dt);
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public int localId() {
        return world == null ? -1 : client.playerId;
    }

    @Override
    public Input localInput() {
        return local;
    }

    @Override
    public String statusLine() {
        return error != null ? error : client.message;
    }

    @Override
    public void close() {
        client.close();
    }
}
