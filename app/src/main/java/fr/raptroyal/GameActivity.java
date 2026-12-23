package fr.raptroyal;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

import java.io.File;
import java.io.IOException;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.net.ClientSession;
import fr.raptroyal.net.GameSession;
import fr.raptroyal.net.HostSession;
import fr.raptroyal.net.LanClient;
import fr.raptroyal.net.LocalSession;
import fr.raptroyal.net.Net;
import fr.raptroyal.ui.Platform;
import fr.raptroyal.ui.RaptGame;

/** Partie en cours : scène 3D libGDX + interface Android par-dessus + fil de simulation. */
public class GameActivity extends AndroidApplication {
    static final String EXTRA_MODE = "mode", EXTRA_NAME = "name", EXTRA_IP = "ip", EXTRA_PORT = "port",
            EXTRA_TEAM_SIZE = "teamSize", EXTRA_MAP = "map", EXTRA_DIFFICULTY = "difficulty";
    static final String MODE_SOLO = "solo", MODE_HOST = "host", MODE_JOIN = "join";

    private GameSession session;
    private final Object lock = new Object();
    private Thread simThread;
    private volatile boolean running;
    private int lastClientState = -1;
    private UpdateManager updater;
    private boolean dialogShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        updater = new UpdateManager(this);

        Intent it = getIntent();
        String mode = it.getStringExtra(EXTRA_MODE);
        String name = it.getStringExtra(EXTRA_NAME);
        if (name == null || name.trim().isEmpty()) name = "Joueur";
        int teamSize = it.getIntExtra(EXTRA_TEAM_SIZE, 4);
        String mapId = it.getStringExtra(EXTRA_MAP);
        int difficulty = it.getIntExtra(EXTRA_DIFFICULTY, 1);
        try {
            if (MODE_HOST.equals(mode)) {
                session = new HostSession(name, teamSize, loadMap(mapId), difficulty, new File(getApplicationInfo().sourceDir),
                        BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, Net.GAME_PORT, Net.APK_PORT);
            } else if (MODE_JOIN.equals(mode)) {
                session = new ClientSession(it.getStringExtra(EXTRA_IP), it.getIntExtra(EXTRA_PORT, Net.GAME_PORT),
                        name, BuildConfig.VERSION_CODE);
            } else {
                session = new LocalSession(name, teamSize, loadMap(mapId), difficulty);
            }
        } catch (IOException e) {
            new AlertDialog.Builder(this)
                    .setTitle("Impossible de créer la partie")
                    .setMessage("Le réseau a refusé l'ouverture de la partie (" + e.getMessage()
                            + "). Une autre partie est peut-être déjà ouverte sur cet appareil.")
                    .setPositiveButton("OK", (d, w) -> finish())
                    .setCancelable(false)
                    .show();
            return;
        }
        final android.content.SharedPreferences prefs = getSharedPreferences("rapt", MODE_PRIVATE);
        Platform platform = new Platform() {
            @Override
            public void requestQuit() {
                runOnUiThread(GameActivity.this::confirmQuit);
            }

            @Override
            public int cameraView() {
                return prefs.getInt("camera", 0);
            }

            @Override
            public boolean soundOn() {
                return prefs.getBoolean("sound", true);
            }

            @Override
            public boolean tutorialSeen() {
                return prefs.getBoolean("tutoV2", false);
            }

            @Override
            public void markTutorialSeen() {
                prefs.edit().putBoolean("tutoV2", true).apply();
            }
        };
        AndroidApplicationConfiguration cfg = new AndroidApplicationConfiguration();
        cfg.useAccelerometer = false;
        cfg.useCompass = false;
        cfg.useImmersiveMode = true;
        cfg.numSamples = 2;
        cfg.depth = 16;
        FrameLayout root = new FrameLayout(this);
        root.addView(initializeForView(new RaptGame(session, lock, platform), cfg));
        setContentView(root);
        hideSystemUi();
        running = true;
        simThread = new Thread(this::simLoop, "rapt-sim");
        simThread.start();
    }

    private static GameMap loadMap(String id) {
        try {
            return GameMap.load(id == null ? GameMap.BUILT_IN[0] : id);
        } catch (RuntimeException e) {
            return GameMap.load(GameMap.BUILT_IN[0]);
        }
    }

    /** Fait avancer la partie indépendamment de l'affichage (l'hôte continue même en arrière-plan). */
    private void simLoop() {
        long last = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            float dt = (now - last) / 1e9f;
            last = now;
            synchronized (lock) {
                session.update(dt);
            }
            if (session instanceof ClientSession) {
                final int st = ((ClientSession) session).client.state;
                if (st != lastClientState) {
                    lastClientState = st;
                    runOnUiThread(() -> onClientState(st));
                }
            }
            try {
                Thread.sleep(8);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void onClientState(int state) {
        if (dialogShown || isFinishing() || !(session instanceof ClientSession)) return;
        LanClient c = ((ClientSession) session).client;
        if (state == LanClient.REJECTED && c.rejectReason == Net.REJECT_VERSION) {
            dialogShown = true;
            AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Versions différentes").setCancelable(false);
            if (c.hostVersionCode > BuildConfig.VERSION_CODE && c.apkPort > 0) {
                final String url = "http://" + c.hostIp + ":" + c.apkPort + "/apk";
                b.setMessage("L'hôte utilise la version " + c.hostVersionName + " (vous : " + BuildConfig.VERSION_NAME
                        + ").\n\nTélécharger la mise à jour directement depuis l'hôte, sans Internet ?")
                        .setPositiveButton("Mettre à jour", (d, w) -> updater.downloadAndInstall(url, this::finish))
                        .setNegativeButton("Quitter", (d, w) -> finish());
            } else if (c.hostVersionCode > BuildConfig.VERSION_CODE) {
                b.setMessage("L'hôte utilise la version " + c.hostVersionName + " (vous : " + BuildConfig.VERSION_NAME
                        + "). Mettez à jour depuis le menu « Mises à jour ».")
                        .setPositiveButton("OK", (d, w) -> finish());
            } else {
                b.setMessage("L'hôte a une version plus ancienne (" + c.hostVersionName + ", vous : "
                        + BuildConfig.VERSION_NAME + ").\n\nL'hôte doit se mettre à jour, ou bien créez vous-même "
                        + "la partie : les autres joueurs pourront alors récupérer votre version.")
                        .setPositiveButton("OK", (d, w) -> finish());
            }
            b.show();
        } else if (state == LanClient.REJECTED || state == LanClient.FAILED || state == LanClient.LOST) {
            dialogShown = true;
            new AlertDialog.Builder(this)
                    .setTitle(state == LanClient.LOST ? "Partie terminée" : "Connexion impossible")
                    .setMessage(c.message + (state == LanClient.FAILED
                            ? "\n\nVérifiez que les deux appareils sont sur le même Wi-Fi (ou sur le point d'accès de l'hôte)."
                            : ""))
                    .setPositiveButton("OK", (d, w) -> finish())
                    .setCancelable(false)
                    .show();
        }
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUi() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ic = getWindow().getInsetsController();
            if (ic != null) {
                ic.hide(WindowInsets.Type.systemBars());
                ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        confirmQuit();
    }

    private void confirmQuit() {
        if (isFinishing()) return;
        String msg = session instanceof HostSession
                ? "Vous êtes l'hôte : quitter fermera la partie pour tout le monde."
                : "Quitter la partie en cours ?";
        new AlertDialog.Builder(this)
                .setTitle("Quitter")
                .setMessage(msg)
                .setPositiveButton("Quitter", (d, w) -> finish())
                .setNegativeButton("Continuer", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        running = false;
        if (simThread != null) {
            try {
                simThread.join(1000);
            } catch (InterruptedException ignored) {
            }
        }
        if (session != null) session.close();
        super.onDestroy();
    }
}
