package fr.raptroyal.desktop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;

import java.io.File;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.World;
import fr.raptroyal.net.LocalSession;
import fr.raptroyal.scene.Scene3D;
import fr.raptroyal.ui.Hud;
import fr.raptroyal.ui.Platform;

/**
 * Lance chaque carte, laisse les bots jouer (le joueur local compris), puis enregistre des
 * captures du rendu 3D et de l'interface. Utilisé par la CI (sous xvfb) pour vérifier le rendu.
 * Usage : gradlew :desktop:run --args="dossier_de_sortie"
 */
public final class Screenshots extends ApplicationAdapter {
    private final File out;
    private int mapIdx = -1, shot, frames;
    private LocalSession session;
    private Scene3D scene;
    private Hud hud;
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
        if (hud != null) hud.dispose();
        if (scene != null) scene.dispose();
        hud = null;
        scene = null;
        mapIdx++;
        if (mapIdx >= GameMap.BUILT_IN.length) {
            Gdx.app.exit();
            return;
        }
        GameMap map = GameMap.load(GameMap.BUILT_IN[mapIdx]);
        session = new LocalSession("Moi", 4, map);
        Player me = session.world().byId(session.localId());
        me.bot = true; // le joueur local joue tout seul pour les captures
        session.world().balance();
        for (int i = 0; i < 40 * 30; i++) session.update(World.DT);
        scene = new Scene3D(session, lock);
        scene.create();
        hud = new Hud(session, lock, scene, Platform.NONE);
        int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        scene.resize(w, h);
        hud.resize(w, h);
        shot = 0;
        frames = 0;
    }

    @Override
    public void render() {
        if (scene == null) nextMap();
        if (scene == null) return;
        World w = session.world();
        GameMap m = w.map;
        float T = GameMap.T;
        hud.demoAiming = false;
        hud.showTutorial(-1);
        switch (shot) {
            case 0: scene.clearCameraOverride(); break;                                              // en jeu
            case 1: scene.setCameraOverride(m.throneX[0] + 5 * T, m.throneY[0], 13f); break;        // château rouge
            case 2: {                                                                                // action de près
                Player best = null;
                for (Player p : w.players)
                    if (p.alive && (best == null || Math.abs(p.x - GameMap.W * T / 2) < Math.abs(best.x - GameMap.W * T / 2))) best = p;
                if (best == null) best = w.players.get(0);
                scene.setCameraOverride(best.x, best.y, 8f);
                break;
            }
            case 3: scene.setCameraOverride(GameMap.W * T / 2f, GameMap.H * T / 2f, 44f); break;     // vue d'ensemble
            case 7: {                                                                                // eau de près
                int wx = GameMap.W / 2, wy = GameMap.H / 2, d = 9999;
                for (int y = 2; y < GameMap.H - 2; y++)
                    for (int x = 2; x < GameMap.W / 2; x++) {
                        int e = Math.abs(x - GameMap.W / 2) + Math.abs(y - GameMap.H / 2 - 5);
                        if (m.at(x, y) == GameMap.SHALLOW && e < d) { d = e; wx = x; wy = y; }
                    }
                scene.setCameraOverride((wx + 0.5f) * T, (wy + 0.5f) * T, 11f);
                break;
            }
            case 6: {                                                                                // arbres de près
                int bx = 0, by = 0, most = -1;
                for (int y = 4; y < GameMap.H - 4; y++)
                    for (int x = 16; x < GameMap.W / 2; x++) {
                        int n = 0;
                        for (int dy = -3; dy <= 3; dy++)
                            for (int dx = -4; dx <= 4; dx++) if (m.at(x + dx, y + dy) == GameMap.TREE) n++;
                        if (n > most) { most = n; bx = x; by = y; }
                    }
                scene.setCameraOverride((bx + 0.5f) * T, (by + 0.5f) * T, 9f);
                break;
            }
            default:
                scene.clearCameraOverride();
                if (mapIdx == 0) {                                                                    // visée + tutoriel
                    hud.demoAiming = shot == 4;
                    hud.demoAimAngle = 0.4f;
                    if (shot == 5) hud.showTutorial(1);
                }
                break;
        }
        if (m.id.equals("citadelle")) { // salles du grand château
            if (shot == 1) scene.setCameraOverride(6 * T, 17.5f * T, 15f);
            if (shot == 2) scene.setCameraOverride(21 * T, 17.5f * T, 15f);
            if (shot == 6) scene.setCameraOverride(17 * T, 9 * T, 13f);
            if (shot == 7) scene.setCameraOverride(8 * T, 26 * T, 15f);
        }
        if (shot == 8) { // états de la porte : un par carte, le joueur local devant
            int[] hp = {330, 100, 800, 1200, 400};
            m.gateHp[0] = hp[mapIdx];
            m.gateBroken[0] = mapIdx == 4;
            Player me = w.byId(session.localId());
            me.alive = true;
            me.hp = me.cls.maxHp;
            me.x = m.gateX[0] - 2.5f * T;
            me.y = m.gateY[0] + 2.2f * T;
            scene.setCameraOverride(m.gateX[0], m.gateY[0], 9f);
        }
        // Simulation en direct entre deux images (les captures montrent des animations en cours)
        for (int i = 0; i < 2; i++) session.update(1 / 60f);
        scene.render(1 / 30f);
        hud.render(1 / 30f);
        if (++frames < 45) return; // laisser vivre la scène ~1,5 s
        frames = 0;
        save(new File(out, m.id + "_" + shot + ".png"));
        shot++;
        if (mapIdx > 0 && shot == 4) shot = 6; // visée et tutoriel : première carte seulement
        if (shot > 8) nextMap();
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
        if (hud != null) hud.dispose();
        if (scene != null) scene.dispose();
        hud = null;
        scene = null;
    }
}
