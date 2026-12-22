package fr.raptroyal.ui;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;

import fr.raptroyal.net.GameSession;
import fr.raptroyal.scene.Scene3D;

/** Application libGDX d'une partie : scène 3D puis interface par-dessus. */
public final class RaptGame implements ApplicationListener {
    private final GameSession session;
    private final Object lock;
    private final Platform platform;
    public Scene3D scene;
    public Hud hud;

    public RaptGame(GameSession session, Object lock, Platform platform) {
        this.session = session;
        this.lock = lock;
        this.platform = platform;
    }

    @Override
    public void create() {
        scene = new Scene3D(session, lock);
        scene.create();
        hud = new Hud(session, lock, scene, platform);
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
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        hud.dispose();
        scene.dispose();
    }
}
