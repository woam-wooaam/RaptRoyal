package fr.raptroyal.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;

import java.util.HashMap;

import fr.raptroyal.game.Fx;
import fr.raptroyal.game.King;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.PlayerClass;
import fr.raptroyal.game.World;

/** Sons et musique (créations originales, voir tools/sounds). Un fichier manquant est ignoré. */
final class Sounds implements Disposable {
    private static final String[] NAMES = {"swing", "hit", "arrow", "fire", "blast", "heal", "ko", "wood", "mine",
            "dash", "grab", "capture", "class", "alarm", "win", "lose"};
    /** Distance (unités monde) au-delà de laquelle on n'entend plus rien. */
    private static final float HEAR = 560f;
    private static final long MIN_GAP_MS = 45;

    private final HashMap<String, Sound> sounds = new HashMap<>();
    private final HashMap<String, Long> lastPlayed = new HashMap<>();
    private Music music;
    private int lastKingState = King.HOME, lastPhase = -1, lastBlasts;

    Sounds() {
        for (String n : NAMES) {
            try {
                sounds.put(n, Gdx.audio.newSound(Gdx.files.internal("sounds/" + n + ".ogg")));
            } catch (RuntimeException e) {
                Gdx.app.error("Sounds", "son indisponible : " + n, e);
            }
        }
        try {
            music = Gdx.audio.newMusic(Gdx.files.internal("sounds/music.ogg"));
            music.setLooping(true);
            music.setVolume(0.28f);
            music.play();
        } catch (RuntimeException e) {
            Gdx.app.error("Sounds", "musique indisponible", e);
        }
    }

    private void play(String name, float volume, float pitch, float pan) {
        Sound s = sounds.get(name);
        if (s == null || volume < 0.03f) return;
        long now = System.currentTimeMillis();
        Long last = lastPlayed.get(name);
        if (last != null && now - last < MIN_GAP_MS) return;
        lastPlayed.put(name, now);
        s.play(volume, pitch, pan);
    }

    private void playAt(String name, float x, float y, float volume, Player me) {
        if (me == null) return;
        float near = Math.max(0f, 1f - World.dist(x, y, me.x, me.y) / HEAR);
        float pan = Math.max(-0.7f, Math.min(0.7f, (x - me.x) / HEAR));
        play(name, volume * near, 0.92f + (float) Math.random() * 0.16f, pan);
    }

    /** Joue le son d'un effet de la simulation. */
    void onFx(Fx f, Player me) {
        boolean mine = me != null && f.who == me.id;
        switch (f.type) {
            case Fx.SWING: playAt("swing", f.x, f.y, 0.5f, me); break;
            case Fx.SHOOT:
                playAt((int) f.v == PlayerClass.MAGE.ordinal() ? "fire" : "arrow", f.x, f.y, 0.55f, me);
                break;
            case Fx.HIT: playAt("hit", f.x, f.y, mine ? 1f : 0.7f, me); break;
            case Fx.HEAL: playAt("heal", f.x, f.y, 0.6f, me); break;
            case Fx.KO: playAt("ko", f.x, f.y, mine ? 1f : 0.6f, me); break;
            case Fx.GATE: playAt("wood", f.x, f.y, 0.7f, me); break;
            case Fx.MINE: playAt("mine", f.x, f.y, 0.6f, me); break;
            case Fx.DASH: playAt("dash", f.x, f.y, 0.6f, me); break;
            case Fx.GRAB: if (me != null && f.team == me.team) play("grab", 0.8f, 1f, 0); break;
            case Fx.CAPTURE: play("capture", 0.9f, me != null && f.team == me.team ? 1f : 0.7f, 0); break;
            case Fx.CLASS: if (mine) play("class", 0.8f, 1f, 0); break;
            case Fx.ARMOR: playAt("class", f.x, f.y, 0.5f, me); break;
            default: break;
        }
    }

    /** Alerte d'enlèvement, explosions et fin de manche. Appelé à chaque image, sous le verrou. */
    void update(World w, Player me) {
        if (me == null) return;
        int state = w.kings[me.team].state;
        if (state == King.CARRIED && lastKingState != King.CARRIED) play("alarm", 0.9f, 1f, 0);
        lastKingState = state;
        if (w.blasts.size() > lastBlasts) {
            float[] b = w.blasts.get(w.blasts.size() - 1);
            playAt("blast", b[0], b[1], 0.9f, me);
        }
        lastBlasts = w.blasts.size();
        if (w.phase == World.ENDED && lastPhase == World.PLAYING) play(w.winner == me.team ? "win" : "lose", 1f, 1f, 0);
        lastPhase = w.phase;
    }

    @Override
    public void dispose() {
        for (Sound s : sounds.values()) s.dispose();
        if (music != null) music.dispose();
    }
}
