package fr.raptroyal.net;

import fr.raptroyal.game.Input;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.World;

/** Partie solo contre les bots. Sert aussi de base à l'hôte LAN. */
public class LocalSession implements GameSession {
    protected final World world = new World();
    protected final int localId;
    protected final Input local = new Input();
    private float acc;

    public LocalSession(String name, int teamSize) {
        world.teamSize = Math.max(1, Math.min(8, teamSize));
        Player me = world.addHuman(name);
        localId = me.id;
        world.feed.clear();
        world.addFeed("Enlevez le Roi Patate adverse et ramenez-le à votre trône !");
    }

    @Override
    public void update(float dt) {
        if (dt > 0.25f) dt = 0.25f;
        acc += dt;
        while (acc >= World.DT) {
            acc -= World.DT;
            beforeStep();
            Player me = world.byId(localId);
            if (me != null) {
                synchronized (local) {
                    me.input.set(local);
                }
            }
            world.step();
            afterStep();
            world.newEvents.clear();
        }
        world.smooth(dt);
        world.updateFeed(dt);
    }

    protected void beforeStep() {
    }

    protected void afterStep() {
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public int localId() {
        return localId;
    }

    @Override
    public Input localInput() {
        return local;
    }

    @Override
    public String statusLine() {
        return "Partie solo";
    }

    @Override
    public void close() {
    }
}
