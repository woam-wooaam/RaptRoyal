package fr.raptroyal.net;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.Input;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.World;

/** Partie solo contre les bots. Sert aussi de base à l'hôte LAN. */
public class LocalSession implements GameSession {
    protected final World world;
    protected final int localId;
    protected final Input local = new Input();
    private float acc;
    private volatile boolean paused;

    @Override
    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public LocalSession(String name, int teamSize, GameMap map) {
        this(name, teamSize, map, 1);
    }

    public LocalSession(String name, int teamSize, GameMap map, int difficulty) {
        world = new World(map);
        world.difficulty = Math.max(0, Math.min(2, difficulty));
        world.teamSize = Math.max(1, Math.min(8, teamSize));
        Player me = world.addHuman(name);
        localId = me.id;
        world.feed.clear();
        world.addFeed("Carte : " + map.name + ". Enlevez le Roi Patate adverse !");
    }

    @Override
    public void update(float dt) {
        if (dt > 0.25f) dt = 0.25f;
        if (paused) dt = 0;
        acc += dt;
        while (acc >= World.DT) {
            acc -= World.DT;
            beforeStep();
            Player me = world.byId(localId);
            if (me != null && !me.bot) {
                synchronized (local) {
                    me.input.set(local);
                }
            }
            world.step();
            afterStep();
            world.newEvents.clear();
            world.fx.clear();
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
