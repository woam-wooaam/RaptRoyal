package fr.raptroyal.desktop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

import java.io.File;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.World;
import fr.raptroyal.net.LocalSession;
import fr.raptroyal.scene.Scene3D;

/**
 * Lance chaque carte, laisse les bots jouer, puis enregistre des captures du rendu 3D.
 * Utilisé par la CI (sous xvfb) pour vérifier le rendu sans téléphone.
 * Usage : gradlew :desktop:run --args="dossier_de_sortie"
 */
public final class Screenshots extends ApplicationAdapter {
    private final File out;
    private int mapIdx = -1, shot, warm;
    private LocalSession session;
    private Scene3D scene;
    private final Object lock = new Object();

    Screenshots(File out) {
        this.out = out;
    }

    public static void main(String[] args) {
        File out = new File(args.length > 0 ? args[0] : "build/screenshots");
        out.mkdirs();
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Rapt Royal - captures");
        cfg.setWindowedMode(1280, 720);
        cfg.useVsync(false);
        cfg.setForegroundFPS(0);
        cfg.setBackBufferConfig(8, 8, 8, 8, 16, 0, 0);
        new Lwjgl3Application(new Screenshots(out), cfg);
    }

    private void nextMap() {
        if (scene != null) scene.dispose();
        scene = null;
        mapIdx++;
        if (mapIdx >= GameMap.BUILT_IN.length) {
            Gdx.app.exit();
            return;
        }
        GameMap map = GameMap.load(GameMap.BUILT_IN[mapIdx]);
        session = new LocalSession("Moi", 4, map);
        // Laisser les bots jouer ~45 s pour avoir de l'action à l'écran
        for (int i = 0; i < 45 * 30; i++) session.update(World.DT);
        scene = new Scene3D(session, lock);
        scene.create();
        scene.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        shot = 0;
        warm = 0;
    }

    @Override
    public void render() {
        if (session == null) nextMap();
        if (session == null || scene == null) return;
        World w = session.world();
        GameMap m = w.map;
        float T = GameMap.T;
        switch (shot) {
            case 0: scene.setCameraOverride(m.throneX[0] + 4 * T, m.throneY[0], 15f); break;      // château rouge
            case 1: scene.setCameraOverride(GameMap.W * T / 2f, GameMap.H * T / 2f, 15f); break;  // centre
            case 2: {                                                                             // action de près
                Player best = null;
                for (Player p : w.players) if (p.alive && (best == null || Math.abs(p.x - GameMap.W * T / 2) < Math.abs(best.x - GameMap.W * T / 2))) best = p;
                if (best == null) best = w.players.get(0);
                scene.setCameraOverride(best.x, best.y, 9f);
                break;
            }
            default: scene.setCameraOverride(GameMap.W * T / 2f, GameMap.H * T / 2f, 46f); break; // vue d'ensemble
        }
        session.update(1 / 60f);
        scene.render();
        if (++warm < 3) return; // quelques images pour stabiliser
        warm = 0;
        save(new File(out, m.id + "_" + shot + ".png"));
        shot++;
        if (shot > 3) nextMap();
    }

    private void save(File f) {
        int w = Gdx.graphics.getBackBufferWidth(), h = Gdx.graphics.getBackBufferHeight();
        Pixmap raw = Pixmap.createFromFrameBuffer(0, 0, w, h);
        Pixmap img = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        img.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) img.drawPixmap(raw, 0, y, w, 1, 0, h - 1 - y, w, 1);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) img.drawPixel(x, y, img.getPixel(x, y) | 0xFF);
        PixmapIO.writePNG(Gdx.files.absolute(f.getAbsolutePath()), img);
        raw.dispose();
        img.dispose();
        System.out.println("capture : " + f);
    }

    @Override
    public void dispose() {
        if (scene != null) scene.dispose();
        scene = null;
    }
}
