package fr.raptroyal.ui;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;

import fr.raptroyal.game.World;
import fr.raptroyal.net.GameSession;
import fr.raptroyal.scene.Scene3D;

/** Application libGDX d'une partie : scène 3D puis interface par-dessus. */
public final class RaptGame implements ApplicationListener {
    private final GameSession session;
    private final Object lock;
    private final Platform platform;
    public Scene3D scene;
    public Hud hud;
    private Sounds sounds;

    public RaptGame(GameSession session, Object lock, Platform platform) {
        this.session = session;
        this.lock = lock;
        this.platform = platform;
    }

    @Override
    public void create() {
        scene = new Scene3D(session, lock);
        scene.viewDist = Scene3D.VIEW_DISTS[Math.max(0, Math.min(Scene3D.VIEW_DISTS.length - 1, platform.cameraView()))];
        scene.create();
        hud = new Hud(session, lock, scene, platform);
        if (platform.soundOn()) {
            sounds = new Sounds();
            scene.fxListener = sounds::onFx;
        }
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        Gdx.input.setInputProcessor(hud);
    }

    @Override
    public void resize(int width, int height) {
        scene.resize(width, height);
        hud.resize(width, height);
    }

    @Override
    public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        scene.render(dt);
        hud.render(dt);
        if (sounds != null) {
            synchronized (lock) {
                World w = session.world();
                if (w != null) sounds.update(w, w.byId(session.localId()));
            }
        }
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        if (sounds != null) sounds.dispose();
        hud.dispose();
        scene.dispose();
    }
}
