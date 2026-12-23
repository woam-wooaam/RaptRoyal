package fr.raptroyal.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;

import fr.raptroyal.game.FeedLine;
import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.HatStand;
import fr.raptroyal.game.Input;
import fr.raptroyal.game.King;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.PlayerClass;
import fr.raptroyal.game.World;
import fr.raptroyal.net.GameSession;
import fr.raptroyal.scene.Scene3D;

/**
 * Interface de jeu dessinée par libGDX : contrôles tactiles, score, objectif, mini-carte,
 * barres de vie, chiffres de dégâts, tutoriel. Gère aussi le clavier (ordinateur).
 */
public final class Hud extends InputAdapter implements Disposable {
    static final Color RED = new Color(0xE8453CFF), BLUE = new Color(0x3D7FE6FF), GOLD = new Color(0xFFC94AFF),
            PANEL = new Color(0.08f, 0.06f, 0.15f, 0.72f), WHITE = Color.WHITE, GREEN = new Color(0x66BB6AFF),
            DANGER = new Color(0xFF5252FF);
    static final Color GATE_WOOD = new Color(0xC98A4BFF), GATE_STEEL = new Color(0xC4D2E2FF);
    static final String EXTRA_CHARS = "àâäçéèêëîïôöùûüÿœæÀÂÄÇÉÈÊËÎÏÔÖÙÛÜŒÆ’«»…·•–—°×";

    private final GameSession session;
    private final Object lock;
    private final Scene3D scene;
    private final Platform platform;

    private final OrthographicCamera ortho = new OrthographicCamera();
    private final ShapeRenderer sr = new ShapeRenderer();
    private final SpriteBatch batch = new SpriteBatch();
    private final GlyphLayout layout = new GlyphLayout();
    private BitmapFont small, medium, big, huge;
    private float u = 1f, w, h, time;
    private final Vector3 tmp = new Vector3();

    // --- contrôles (coordonnées écran, y vers le haut)
    private int movePtr = -1, attackPtr = -1;
    private float moveOx, moveOy, moveX, moveY, atkX, atkY, atkOx, atkOy;
    /** Prolonge un appui très bref pour qu'il soit toujours pris en compte par la simulation. */
    private float tapHold;
    private int grabSeq, dashSeq;
    private boolean keyUp, keyDown, keyLeft, keyRight, keyFire;
    /** Tutoriel : -1 = caché, sinon carte affichée. */
    private int tutorial = -1;

    /** Démo pour les captures : force la visée et l'appui sur l'attaque. */
    public boolean demoAiming;
    public float demoAimAngle;

    public Hud(GameSession session, Object lock, Scene3D scene, Platform platform) {
        this.session = session;
        this.lock = lock;
        this.scene = scene;
        this.platform = platform;
        if (!platform.tutorialSeen()) {
            tutorial = 0;
            session.setPaused(true);
        }
    }

    public void showTutorial(int card) {
        tutorial = card;
    }

    public void resize(int width, int height) {
        w = width;
        h = height;
        float nu = Math.max(0.75f, Math.min(width / 820f, height / 400f));
        ortho.setToOrtho(false, width, height);
        if (small == null || Math.abs(nu - u) > 0.01f) {
            u = nu;
            buildFonts();
        }
        moveOx = 135 * u;
        moveOy = 125 * u;
    }

    private void buildFonts() {
        if (small != null) { small.dispose(); medium.dispose(); big.dispose(); huge.dispose(); }
        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(Gdx.files.internal("fonts/LilitaOne-Regular.ttf"));
        small = font(gen, 13);
        medium = font(gen, 18);
        big = font(gen, 26);
        huge = font(gen, 48);
        gen.dispose();
    }

    private BitmapFont font(FreeTypeFontGenerator gen, int sizeDp) {
        FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
        p.size = Math.max(8, Math.round(sizeDp * u));
        p.characters = FreeTypeFontGenerator.DEFAULT_CHARS + EXTRA_CHARS;
        p.borderWidth = Math.max(1f, sizeDp * u / 12f);
        p.borderColor = new Color(0.1f, 0.05f, 0.15f, 1f);
        p.shadowOffsetX = 0;
        p.shadowOffsetY = Math.max(1, Math.round(sizeDp * u / 10f));
        p.shadowColor = new Color(0, 0, 0, 0.5f);
        BitmapFont f = gen.generateFont(p);
        f.setUseIntegerPositions(true);
        return f;
    }

    // ------------------------------------------------------------------ positions des boutons

    float attackX() { return w - 118 * u; }
    float attackY() { return 118 * u; }
    float attackR() { return 56 * u; }
    float dashX() { return w - 238 * u; }
    float dashY() { return 64 * u; }
    float dashR() { return 36 * u; }
    float grabX() { return w - 110 * u; }
    float grabY() { return 258 * u; }
    float grabR() { return 46 * u; }
    float pauseX() { return 28 * u; }
    float pauseY() { return h - 28 * u; }
    float stickR() { return 62 * u; }

    // ------------------------------------------------------------------ entrées

    @Override
    public boolean touchDown(int sx, int sy, int pointer, int button) {
        float x = sx, y = h - sy;
        if (tutorial >= 0) {
            tutorial++;
            if (tutorial >= TUTO.length) {
                tutorial = -1;
                platform.markTutorialSeen();
                session.setPaused(false);
            }
            return true;
        }
        if (dist(x, y, pauseX(), pauseY()) < 34 * u) { platform.requestQuit(); return true; }
        if (grabVisible && dist(x, y, grabX(), grabY()) < grabR() * 1.25f) { grabSeq++; return true; }
        if (dist(x, y, dashX(), dashY()) < dashR() * 1.35f) { dashSeq++; return true; }
        if (attackPtr < 0 && (dist(x, y, attackX(), attackY()) < attackR() * 1.5f || (x > w * 0.55f && y < h * 0.55f))) {
            attackPtr = pointer;
            atkX = atkOx = x;
            atkY = atkOy = y;
            tapHold = 0.12f;
            return true;
        }
        if (movePtr < 0 && x < w * 0.5f) {
            movePtr = pointer;
            // Le joystick apparaît sous le doigt s'il est posé loin de sa place habituelle
            if (dist(x, y, 135 * u, 125 * u) > stickR() * 1.6f) { moveOx = x; moveOy = y; }
            else { moveOx = 135 * u; moveOy = 125 * u; }
            moveX = x;
            moveY = y;
            return true;
        }
        return false;
    }

    @Override
    public boolean touchDragged(int sx, int sy, int pointer) {
        float x = sx, y = h - sy;
        if (pointer == movePtr) { moveX = x; moveY = y; }
        if (pointer == attackPtr) { atkX = x; atkY = y; }
        return true;
    }

    @Override
    public boolean touchUp(int sx, int sy, int pointer, int button) {
        if (pointer == movePtr) {
            movePtr = -1;
            moveOx = 135 * u;
            moveOy = 125 * u;
        }
        if (pointer == attackPtr) attackPtr = -1;
        return true;
    }

    @Override
    public boolean keyDown(int k) {
        setKey(k, true);
        if (k == Keys.SHIFT_LEFT || k == Keys.CONTROL_LEFT) dashSeq++;
        if (k == Keys.E || k == Keys.ENTER) grabSeq++;
        return true;
    }

    @Override
    public boolean keyUp(int k) {
        setKey(k, false);
        return true;
    }

    private void setKey(int k, boolean v) {
        if (k == Keys.W || k == Keys.Z || k == Keys.UP) keyUp = v;
        if (k == Keys.S || k == Keys.DOWN) keyDown = v;
        if (k == Keys.A || k == Keys.Q || k == Keys.LEFT) keyLeft = v;
        if (k == Keys.D || k == Keys.RIGHT) keyRight = v;
        if (k == Keys.SPACE) keyFire = v;
    }

    private boolean aimDragged() {
        // Glissement mesuré depuis l'endroit touché : un appui simple reste en visée automatique
        return attackPtr >= 0 && dist(atkX, atkY, atkOx, atkOy) > 26 * u;
    }

    /** Écrit les commandes du joueur (appelé à chaque image). */
    private void writeInput() {
        float mx = 0, my = 0;
        if (movePtr >= 0) {
            float dx = moveX - moveOx, dy = moveY - moveOy;
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l > 8 * u) {
                float k = Math.min(1f, l / stickR()) / l;
                mx = dx * k;
                my = -dy * k; // écran vers le haut = nord = y du jeu qui diminue
            }
        }
        if (keyLeft) mx -= 1;
        if (keyRight) mx += 1;
        if (keyUp) my -= 1;
        if (keyDown) my += 1;
        boolean fire = attackPtr >= 0 || tapHold > 0 || keyFire || demoAiming;
        float ax = 0, ay = 0;
        boolean manual = aimDragged() || demoAiming;
        if (manual) {
            float dx = demoAiming ? MathUtils.cos(demoAimAngle) : atkX - atkOx;
            float dy = demoAiming ? -MathUtils.sin(demoAimAngle) : atkY - atkOy;
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            ax = dx / l;
            ay = -dy / l;
        }
        scene.aiming = manual;
        scene.aimAngle = (float) Math.atan2(ay, ax);
        Input in = session.localInput();
        synchronized (in) {
            in.mx = mx;
            in.my = my;
            in.ax = ax;
            in.ay = ay;
            in.fire = fire && tutorial < 0;
            in.grabSeq = grabSeq;
            in.dashSeq = dashSeq;
        }
    }

    // ------------------------------------------------------------------ dessin

    private boolean grabVisible;

    public void render(float dt) {
        time += dt;
        tapHold = Math.max(0, tapHold - dt);
        writeInput();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        ortho.update();
        sr.setProjectionMatrix(ortho.combined);
        batch.setProjectionMatrix(ortho.combined);
        synchronized (lock) {
            World wd = session.world();
            if (wd == null) {
                shapes(ShapeRenderer.ShapeType.Filled);
                sr.setColor(0, 0, 0, 0.75f);
                sr.rect(0, 0, w, h);
                sr.end();
                batch.begin();
                text(big, session.statusLine(), w / 2, h / 2, WHITE, Align.center);
                batch.end();
                return;
            }
            Player me = wd.byId(session.localId());
            drawWorldLabels(wd, me);
            drawPanels(wd, me);
            drawControls(wd, me);
            drawOverlays(wd, me);
        }
    }

    /** SpriteBatch.end() coupe la transparence : on la réactive avant chaque série de formes. */
    private void shapes(ShapeRenderer.ShapeType type) {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        sr.begin(type);
    }

    private void text(BitmapFont f, String s, float x, float y, Color c, int align) {
        f.setColor(c);
        layout.setText(f, s);
        float dx = align == Align.center ? -layout.width / 2 : align == Align.right ? -layout.width : 0;
        f.draw(batch, s, x + dx, y + layout.height / 2);
    }

    private static float dist(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void roundRect(float x, float y, float rw, float rh, float r) {
        r = Math.min(r, Math.min(rw, rh) / 2);
        sr.rect(x + r, y, rw - 2 * r, rh);
        sr.rect(x, y + r, r, rh - 2 * r);
        sr.rect(x + rw - r, y + r, r, rh - 2 * r);
        // quarts de disque : aucun recouvrement, donc pas de coins plus foncés en transparence
        sr.arc(x + r, y + r, r, 180, 90, 8);
        sr.arc(x + rw - r, y + r, r, 270, 90, 8);
        sr.arc(x + rw - r, y + rh - r, r, 0, 90, 8);
        sr.arc(x + r, y + rh - r, r, 90, 90, 8);
    }

    /** Place tmp au-dessus de la porte ; faux si elle est loin du joueur ou hors de l'écran. */
    private boolean gateLabel(GameMap m, Player me, int team) {
        if (me == null || World.dist(me.x, me.y, m.gateX[team], m.gateY[team]) > 7 * GameMap.T) return false;
        scene.project(m, m.gateX[team], m.gateY[team], 2.3f, tmp);
        boolean seen = tmp.z <= 1 && tmp.x > 0 && tmp.x < w && tmp.y > 0 && tmp.y < h + 40 * u;
        // Jamais caché sous le score et le bandeau d'objectif
        if (Math.abs(tmp.x - w / 2) < 230 * u) tmp.y = Math.min(tmp.y, h - 142 * u);
        return seen;
    }

    // --- étiquettes accrochées au monde : barres de vie, noms, dégâts, socles de classe
    private void drawWorldLabels(World wd, Player me) {
        GameMap m = wd.map;
        shapes(ShapeRenderer.ShapeType.Filled);
        for (Player p : wd.players) {
            if (!p.alive || p == me) continue;
            scene.project(m, p.rx, p.ry, 1.75f, tmp);
            if (tmp.z > 1 || tmp.x < -50 || tmp.x > w + 50 || tmp.y < -50 || tmp.y > h + 50) continue;
            float frac = Math.max(0, p.hp / p.cls.maxHp);
            float bw = 46 * u, bh = 7 * u;
            sr.setColor(0, 0, 0, 0.6f);
            sr.rect(tmp.x - bw / 2 - u, tmp.y - u, bw + 2 * u, bh + 2 * u);
            boolean enemy = me != null && p.team != me.team;
            sr.setColor(enemy ? DANGER : (p.team == 0 ? RED : BLUE));
            if (me != null && !enemy) sr.setColor(GREEN);
            sr.rect(tmp.x - bw / 2, tmp.y, bw * frac, bh);
        }
        // Solidité des portes proches : bois, puis renfort en acier par-dessus
        for (int t = 0; t < 2; t++) {
            if (!gateLabel(m, me, t)) continue;
            float bw = 110 * u, bh = 10 * u, x0 = tmp.x - bw / 2;
            float f = Math.min(1f, m.gateHp[t] / (float) GameMap.GATE_MAX_HP);
            float extra = Math.max(0, m.gateHp[t] - GameMap.GATE_MAX_HP) / (float) (GameMap.GATE_TOP_HP - GameMap.GATE_MAX_HP);
            sr.setColor(0, 0, 0, 0.65f);
            sr.rect(x0 - 2 * u, tmp.y - 2 * u, bw + 4 * u, bh + 4 * u);
            if (m.gateBroken[t]) sr.setColor(0.6f, 0.6f, 0.65f, 1f);
            else sr.setColor(f > 0.5f ? GATE_WOOD : f > 0.25f ? GOLD : DANGER);
            sr.rect(x0, tmp.y, bw * f, bh);
            sr.setColor(GATE_STEEL);
            sr.rect(x0, tmp.y, bw * extra, bh);
        }
        // Jauge de sauvetage au-dessus d'un roi à terre
        for (King k : wd.kings) {
            if (k.state != King.DROPPED || k.rescue <= 0) continue;
            scene.project(m, k.rx, k.ry, 2.1f, tmp);
            if (tmp.z > 1) continue;
            float bw = 70 * u, bh = 9 * u;
            sr.setColor(0, 0, 0, 0.6f);
            sr.rect(tmp.x - bw / 2 - u, tmp.y - u, bw + 2 * u, bh + 2 * u);
            sr.setColor(k.team == 0 ? RED : BLUE);
            sr.rect(tmp.x - bw / 2, tmp.y, bw * Math.min(1f, k.rescue / World.RESCUE_TIME), bh);
        }
        sr.end();
        batch.begin();
        for (Player p : wd.players) {
            if (!p.alive || p == me || p.bot) continue;
            scene.project(m, p.rx, p.ry, 1.75f, tmp);
            if (tmp.z > 1 || tmp.x < -50 || tmp.x > w + 50) continue;
            text(small, p.name, tmp.x, tmp.y + 16 * u, p.team == 0 ? RED : BLUE, Align.center);
        }
        for (int t = 0; t < 2; t++) {
            if (!gateLabel(m, me, t)) continue;
            int r = m.gateReinforcement(t);
            String s = m.gateBroken[t] ? (m.gateHp[t] > 0 ? "Reconstruction" : "Porte détruite") : r == 2 ? "Porte blindée" : r == 1 ? "Porte ferrée" : "Porte";
            text(small, s, tmp.x, tmp.y + 21 * u, WHITE, Align.center);
        }
        // Socles de classe : nom au-dessus (dans son propre château)
        for (HatStand st : m.stands) {
            if (me == null || st.team != me.team || World.dist(me.x, me.y, st.x, st.y) > 9 * GameMap.T) continue;
            scene.project(m, st.x, st.y, 1.75f, tmp);
            if (tmp.z > 1 || tmp.x < 0 || tmp.x > w || tmp.y < 0 || tmp.y > h) continue;
            boolean mine = me != null && me.cls == st.cls;
            text(small, mine ? "✓ " + st.cls.label : st.cls.label, tmp.x, tmp.y, mine ? GOLD : WHITE, Align.center);
        }
        for (Scene3D.Floater f : scene.floaters) {
            scene.projectRaw(f.x, f.y, f.z, tmp);
            if (tmp.z > 1) continue;
            Color c = new Color(((f.color >> 16) & 255) / 255f, ((f.color >> 8) & 255) / 255f, (f.color & 255) / 255f, Math.min(1f, f.life * 2f));
            text(medium, f.text, tmp.x, tmp.y, c, Align.center);
        }
        batch.end();
    }

    // --- panneaux : score, objectif, mini-carte, fil d'actualité, carte du joueur
    private void drawPanels(World wd, Player me) {
        GameMap m = wd.map;
        float cx = w / 2;
        String obj = objective(wd, me);
        shapes(ShapeRenderer.ShapeType.Filled);
        // score
        sr.setColor(PANEL);
        roundRect(cx - 150 * u, h - 62 * u, 300 * u, 54 * u, 16 * u);
        sr.setColor(RED);
        roundRect(cx - 142 * u, h - 54 * u, 96 * u, 38 * u, 12 * u);
        sr.setColor(BLUE);
        roundRect(cx + 46 * u, h - 54 * u, 96 * u, 38 * u, 12 * u);
        crown(cx - 122 * u, h - 35 * u, 12 * u, GOLD);
        crown(cx + 122 * u, h - 35 * u, 12 * u, GOLD);
        // objectif
        if (obj != null) {
            layout.setText(medium, obj);
            float ow = layout.width + 40 * u;
            sr.setColor(PANEL);
            roundRect(cx - ow / 2, h - 100 * u, ow, 32 * u, 14 * u);
        }
        // pause
        sr.setColor(PANEL);
        sr.circle(pauseX(), pauseY(), 22 * u, 20);
        sr.setColor(WHITE);
        sr.rect(pauseX() - 8 * u, pauseY() - 9 * u, 5 * u, 18 * u);
        sr.rect(pauseX() + 3 * u, pauseY() - 9 * u, 5 * u, 18 * u);
        // carte du joueur (bas, centre)
        if (me != null) {
            float bw = 230 * u;
            sr.setColor(PANEL);
            roundRect(cx - bw / 2 - 40 * u, 10 * u, bw + 50 * u, 44 * u, 14 * u);
            classIcon(me.cls, cx - bw / 2 - 16 * u, 32 * u, 15 * u, WHITE);
            sr.setColor(0, 0, 0, 0.5f);
            roundRect(cx - bw / 2 + 4 * u, 18 * u, bw, 14 * u, 6 * u);
            float frac = Math.max(0, Math.min(1, me.hp / me.cls.maxHp));
            sr.setColor(frac > 0.5f ? GREEN : frac > 0.25f ? GOLD : DANGER);
            if (frac > 0.02f) roundRect(cx - bw / 2 + 4 * u, 18 * u, bw * frac, 14 * u, 6 * u);
        }
        sr.end();
        drawMinimap(wd, me);

        batch.begin();
        text(big, String.valueOf(wd.score[0]), cx - 80 * u, h - 34 * u, WHITE, Align.center);
        text(big, String.valueOf(wd.score[1]), cx + 80 * u, h - 34 * u, WHITE, Align.center);
        int tl = (int) Math.ceil(Math.max(0, wd.timeLeft));
        text(medium, String.format("%d:%02d", tl / 60, tl % 60), cx, h - 27 * u, GOLD, Align.center);
        text(small, "armure " + wd.kings[0].armor + " · " + wd.kings[1].armor, cx, h - 47 * u, new Color(0.8f, 0.85f, 0.9f, 1f), Align.center);
        if (obj != null) {
            boolean alarm = me != null && wd.kings[me.team].state == King.CARRIED && me.carrying < 0;
            Color oc = alarm ? (((int) (time * 4) & 1) == 0 ? DANGER : WHITE) : WHITE;
            text(medium, obj, cx, h - 84 * u, oc, Align.center);
        }
        float fy = h - 22 * u;
        for (FeedLine f : wd.feed) {
            text(small, f.text, w - 14 * u, fy, new Color(1, 1, 1, Math.min(1f, f.t)), Align.right);
            fy -= 20 * u;
        }
        if (me != null) {
            text(small, me.cls.label + "  " + (int) Math.ceil(me.hp) + "/" + me.cls.maxHp
                    + (me.ore ? "  · minerai !" : ""), cx + 9 * u, 43 * u, WHITE, Align.center);
            HatStand near = null;
            for (HatStand st : m.stands)
                if (st.team == me.team && st.cls != me.cls && World.dist(me.x, me.y, st.x, st.y) < 1.4f * GameMap.T) near = st;
            if (near != null)
                text(medium, "Reste sur le socle pour devenir " + near.cls.label, cx, 170 * u, GOLD, Align.center);
        }
        text(small, m.name + " · " + session.statusLine(), 14 * u, 18 * u, new Color(1, 1, 1, 0.75f), Align.left);
        batch.end();
        drawKingArrows(wd, me);
    }

    private String objective(World wd, Player me) {
        if (me == null || wd.phase != World.PLAYING) return null;
        King own = wd.kings[me.team], enemy = wd.kings[1 - me.team];
        String adj = World.ADJ[1 - me.team];
        if (!me.alive) return null;
        if (me.carrying >= 0) return "Rapporte le Roi à ton trône !";
        if (own.state == King.CARRIED) return "Ton Roi est enlevé ! Rattrape-le";
        if (own.state == King.DROPPED) return "Reste près de ton Roi pour le sauver";
        if (enemy.state == King.CARRIED) return "Escorte ton porteur jusqu'au trône !";
        if (enemy.state == King.DROPPED) return "Le Roi " + adj + " est à terre : ramasse-le !";
        if (wd.timeLeft > World.MATCH_TIME - 30 && me.cls == PlayerClass.PAYSAN)
            return "Choisis ta classe sur un socle";
        return "Va enlever le Roi Patate " + adj;
    }

    private void drawMinimap(World wd, Player me) {
        GameMap m = wd.map;
        float mw = 150 * u, mh = mw * GameMap.H / GameMap.W;
        float ox = 58 * u, oy = h - 14 * u - mh, k = mw / (GameMap.W * GameMap.T);
        shapes(ShapeRenderer.ShapeType.Filled);
        sr.setColor(PANEL);
        roundRect(ox - 5 * u, oy - 5 * u, mw + 10 * u, mh + 10 * u, 8 * u);
        float cw = mw / GameMap.W, ch = mh / GameMap.H;
        for (int y = 0; y < GameMap.H; y++)
            for (int x = 0; x < GameMap.W; x++) {
                sr.setColor(miniColor(m, x, y));
                sr.rect(ox + x * cw, oy + mh - (y + 1) * ch, cw + 0.5f, ch + 0.5f);
            }
        for (Player p : wd.players) {
            if (!p.alive) continue;
            sr.setColor(p == me ? WHITE : (p.team == 0 ? RED : BLUE));
            sr.circle(ox + p.x * k, oy + mh - p.y * k, (p == me ? 3.2f : 2.3f) * u, 8);
        }
        for (King kg : wd.kings) {
            sr.setColor(GOLD);
            sr.circle(ox + kg.x * k, oy + mh - kg.y * k, 4.5f * u, 10);
        }
        sr.end();
        float[] vb = scene.viewBounds;
        if (vb[2] > vb[0]) {
            shapes(ShapeRenderer.ShapeType.Line);
            sr.setColor(1, 1, 1, 0.7f);
            float x0 = Math.max(0, vb[0]) * k, x1 = Math.min(GameMap.W * GameMap.T, vb[2]) * k;
            float y0 = Math.max(0, vb[1]) * k, y1 = Math.min(GameMap.H * GameMap.T, vb[3]) * k;
            sr.rect(ox + x0, oy + mh - y1, x1 - x0, y1 - y0);
            sr.end();
        }
    }

    private static Color miniColor(GameMap m, int x, int y) {
        byte t = m.at(x, y);
        switch (t) {
            case GameMap.WALL: return new Color(0x6E6A78FF);
            case GameMap.WATER: return new Color(0x3FA0E0FF);
            case GameMap.SHALLOW: return new Color(0x6CC4E8FF);
            case GameMap.TREE: return new Color(0x2E7D32FF);
            case GameMap.ORE: return new Color(0xFFD54FFF);
            case GameMap.FLOOR_RED: return new Color(0xD8B8A0FF);
            case GameMap.FLOOR_BLUE: return new Color(0xA9B8D6FF);
            case GameMap.BRIDGE: return new Color(0xB98450FF);
            case GameMap.GATE_RED: return new Color(0x8E2323FF);
            case GameMap.GATE_BLUE: return new Color(0x23468EFF);
            case GameMap.SLOPE: return new Color(0xC9B27AFF);
            case GameMap.FURNITURE: return new Color(0x8D5A2BFF);
            default: {
                float hh = m.height(x, y) * 0.07f;
                return new Color(0.45f + hh, 0.75f + hh, 0.3f + hh * 0.5f, 1f);
            }
        }
    }

    private void drawKingArrows(World wd, Player me) {
        if (me == null) return;
        shapes(ShapeRenderer.ShapeType.Filled);
        for (King k : wd.kings) {
            float kx = k.state == King.CARRIED ? k.x : k.rx, ky = k.state == King.CARRIED ? k.y : k.ry;
            scene.project(wd.map, kx, ky, 1f, tmp);
            float margin = 40 * u;
            boolean behind = tmp.z > 1;
            if (!behind && tmp.x > margin && tmp.x < w - margin && tmp.y > margin && tmp.y < h - margin) continue;
            float cx = w / 2, cy = h / 2, dx = tmp.x - cx, dy = tmp.y - cy;
            if (behind) { dx = -dx; dy = -dy; }
            float f = Math.min((w / 2 - margin) / Math.max(1, Math.abs(dx)), (h / 2 - margin) / Math.max(1, Math.abs(dy)));
            float ax = cx + dx * f, ay = cy + dy * f, a = (float) Math.atan2(dy, dx);
            sr.setColor(k.team == me.team ? (k.team == 0 ? RED : BLUE) : GOLD);
            float s = 18 * u;
            sr.triangle(ax + MathUtils.cos(a) * s, ay + MathUtils.sin(a) * s,
                    ax + MathUtils.cos(a + 2.4f) * s, ay + MathUtils.sin(a + 2.4f) * s,
                    ax + MathUtils.cos(a - 2.4f) * s, ay + MathUtils.sin(a - 2.4f) * s);
            crown(ax - MathUtils.cos(a) * 22 * u, ay - MathUtils.sin(a) * 22 * u, 9 * u, k.team == me.team ? WHITE : GOLD);
        }
        sr.end();
    }

    // --- contrôles
    private void drawControls(World wd, Player me) {
        boolean carrying = me != null && me.carrying >= 0;
        boolean canGrab = false;
        if (me != null && me.alive && !carrying) {
            King ek = wd.kings[1 - me.team];
            canGrab = ek.state != King.CARRIED && World.dist(me.x, me.y, ek.x, ek.y) < World.GRAB_DIST + 14;
        }
        grabVisible = carrying || canGrab;
        shapes(ShapeRenderer.ShapeType.Filled);
        // joystick
        float sx = movePtr >= 0 ? moveOx : 135 * u, sy = movePtr >= 0 ? moveOy : 125 * u;
        sr.setColor(1, 1, 1, movePtr >= 0 ? 0.22f : 0.12f);
        sr.circle(sx, sy, stickR(), 36);
        float kx = sx, ky = sy;
        if (movePtr >= 0) {
            float dx = moveX - sx, dy = moveY - sy, l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l > stickR()) { dx = dx / l * stickR(); dy = dy / l * stickR(); }
            kx += dx;
            ky += dy;
        }
        sr.setColor(1, 1, 1, movePtr >= 0 ? 0.75f : 0.4f);
        sr.circle(kx, ky, 26 * u, 28);
        // attaque
        boolean pressed = attackPtr >= 0;
        float cool = me != null ? Math.max(0, me.cooldown) / Math.max(0.01f, me.cls.cooldown) : 0;
        sr.setColor(pressed ? new Color(1f, 0.45f, 0.35f, 0.95f) : new Color(0.92f, 0.3f, 0.25f, 0.82f));
        sr.circle(attackX(), attackY(), attackR() * (pressed ? 0.94f : 1f), 40);
        if (cool > 0.02f) {
            sr.setColor(0, 0, 0, 0.35f);
            sr.arc(attackX(), attackY(), attackR(), 90, 360 * cool, 40);
        }
        if (me != null) classIcon(me.cls, attackX(), attackY(), 26 * u, WHITE);
        if (aimDragged()) {
            sr.setColor(1, 1, 1, 0.6f);
            sr.circle(atkX, atkY, 16 * u, 20);
        }
        // roulade
        float dcool = me != null ? Math.max(0, me.dashCooldown) / World.DASH_COOLDOWN : 0;
        sr.setColor(0.25f, 0.55f, 0.95f, dcool > 0.02f ? 0.45f : 0.85f);
        sr.circle(dashX(), dashY(), dashR(), 32);
        if (dcool > 0.02f) {
            sr.setColor(0, 0, 0, 0.35f);
            sr.arc(dashX(), dashY(), dashR(), 90, 360 * dcool, 32);
        }
        chevrons(dashX(), dashY(), 12 * u);
        // saisir / lâcher
        if (grabVisible) {
            float pulse = 1f + 0.08f * MathUtils.sin(time * 8);
            sr.setColor(carrying ? new Color(1f, 0.55f, 0.25f, 0.92f) : new Color(1f, 0.8f, 0.2f, 0.95f));
            sr.circle(grabX(), grabY(), grabR() * pulse, 36);
            crown(grabX(), grabY() + 6 * u, 16 * u, WHITE);
        }
        sr.end();
        batch.begin();
        text(small, "ROULADE", dashX(), dashY() - dashR() - 9 * u, WHITE, Align.center);
        text(small, me != null && !me.cls.melee() ? (me.cls == PlayerClass.SOIGNEUR ? "SOIGNER" : "TIRER") : "FRAPPER", attackX(), attackY() - attackR() - 10 * u, WHITE, Align.center);
        if (grabVisible) text(medium, carrying ? "LÂCHER" : "SAISIR !", grabX(), grabY() - 20 * u, WHITE, Align.center);
        if (movePtr < 0) text(small, "BOUGER", 135 * u, 125 * u - stickR() - 10 * u, new Color(1, 1, 1, 0.6f), Align.center);
        batch.end();
    }

    // --- écrans superposés : K.O., fin de manche, tutoriel
    static final String[][] TUTO = {
            {"Ton but", "Entre dans le château ennemi, attrape son Roi Patate et rapporte-le sur ton trône. 3 rois livrés = victoire !"},
            {"Bouger et attaquer", "Pouce gauche : bouger. Bouton rouge : attaquer la cible entourée de rouge. Glisse depuis le bouton pour viser toi-même."},
            {"Esquiver", "Une zone rouge au sol = un ennemi va frapper. Recule ou fais une ROULADE (bouton bleu) : tu es intouchable pendant la roulade."},
            {"Choisir sa classe", "Dans ton château, reste un instant sur un socle : Guerrier, Archer, Mage, Soigneur ou Ouvrier (casse, répare et renforce les portes)."},
    };

    private void drawOverlays(World wd, Player me) {
        float cx = w / 2, cy = h / 2;
        if (tutorial >= 0) {
            shapes(ShapeRenderer.ShapeType.Filled);
            sr.setColor(0, 0, 0, 0.55f);
            sr.rect(0, 0, w, h);
            sr.setColor(new Color(0.13f, 0.1f, 0.24f, 0.97f));
            roundRect(cx - 260 * u, cy - 110 * u, 520 * u, 220 * u, 24 * u);
            sr.setColor(GOLD);
            roundRect(cx - 260 * u, cy + 60 * u, 520 * u, 50 * u, 24 * u);
            for (int i = 0; i < TUTO.length; i++) {
                sr.setColor(i == tutorial ? GOLD : new Color(1, 1, 1, 0.3f));
                sr.circle(cx + (i - (TUTO.length - 1) / 2f) * 20 * u, cy - 90 * u, 5 * u, 12);
            }
            sr.end();
            batch.begin();
            text(big, TUTO[tutorial][0], cx, cy + 86 * u, new Color(0.15f, 0.08f, 0.2f, 1f), Align.center);
            medium.setColor(WHITE);
            medium.draw(batch, TUTO[tutorial][1], cx - 230 * u, cy + 34 * u, 460 * u, Align.center, true);
            text(small, tutorial < TUTO.length - 1 ? "Touche l'écran pour continuer" : "Touche l'écran : c'est parti !", cx, cy - 68 * u, GOLD, Align.center);
            batch.end();
            return;
        }
        if (wd.phase == World.ENDED) {
            shapes(ShapeRenderer.ShapeType.Filled);
            sr.setColor(0, 0, 0, 0.55f);
            sr.rect(0, 0, w, h);
            sr.end();
            batch.begin();
            String t;
            Color c;
            if (wd.winner < 0) { t = "ÉGALITÉ"; c = WHITE; }
            else if (me != null && wd.winner == me.team) { t = "VICTOIRE !"; c = GOLD; }
            else { t = "DÉFAITE"; c = new Color(1f, 0.55f, 0.5f, 1f); }
            text(huge, t, cx, cy + 30 * u, c, Align.center);
            text(big, "Rouge " + wd.score[0] + " - " + wd.score[1] + " Bleu", cx, cy - 20 * u, WHITE, Align.center);
            text(medium, "Nouvelle manche dans " + (int) Math.ceil(Math.max(0, wd.phaseTimer)) + " s", cx, cy - 56 * u, GOLD, Align.center);
            batch.end();
        } else if (me != null && !me.alive) {
            shapes(ShapeRenderer.ShapeType.Filled);
            sr.setColor(0.2f, 0, 0, 0.35f);
            sr.rect(0, 0, w, h);
            sr.end();
            batch.begin();
            text(huge, "K.O. !", cx, cy + 20 * u, WHITE, Align.center);
            text(medium, "Retour au château dans " + (int) Math.ceil(Math.max(0, me.respawn)) + " s", cx, cy - 24 * u, GOLD, Align.center);
            batch.end();
        }
    }

    // ------------------------------------------------------------------ icônes

    private void crown(float x, float y, float s, Color c) {
        sr.setColor(c);
        sr.rect(x - s, y - s * 0.6f, 2 * s, s * 0.6f);
        sr.triangle(x - s, y, x - s * 0.55f, y, x - s, y + s * 0.75f);
        sr.triangle(x - s * 0.45f, y, x + s * 0.45f, y, x, y + s * 0.9f);
        sr.triangle(x + s, y, x + s * 0.55f, y, x + s, y + s * 0.75f);
    }

    private void chevrons(float x, float y, float s) {
        sr.setColor(WHITE);
        for (int i = 0; i < 2; i++) {
            float ox = x - s * 0.6f + i * s * 0.9f;
            sr.triangle(ox - s * 0.4f, y + s, ox + s * 0.6f, y, ox - s * 0.4f, y - s);
        }
    }

    /** Petite icône dessinée pour chaque classe (épée, arbalète, bâton, soin, hache, poing). */
    private void classIcon(PlayerClass c, float x, float y, float s, Color col) {
        sr.setColor(col);
        switch (c) {
            case GUERRIER:
                sr.rectLine(x - s * 0.7f, y - s * 0.7f, x + s * 0.7f, y + s * 0.7f, s * 0.22f);
                sr.rectLine(x - s * 0.45f, y + s * 0.05f, x - s * 0.05f, y - s * 0.45f, s * 0.2f);
                break;
            case ARCHER:
                sr.rectLine(x - s * 0.8f, y, x + s * 0.8f, y, s * 0.16f);
                sr.triangle(x + s * 0.95f, y, x + s * 0.55f, y + s * 0.3f, x + s * 0.55f, y - s * 0.3f);
                sr.rectLine(x - s * 0.3f, y - s * 0.8f, x - s * 0.3f, y + s * 0.8f, s * 0.16f);
                break;
            case MAGE:
                sr.rectLine(x - s * 0.6f, y - s * 0.8f, x + s * 0.3f, y + s * 0.4f, s * 0.18f);
                sr.circle(x + s * 0.45f, y + s * 0.6f, s * 0.33f, 14);
                break;
            case SOIGNEUR:
                sr.rect(x - s * 0.2f, y - s * 0.75f, s * 0.4f, s * 1.5f);
                sr.rect(x - s * 0.75f, y - s * 0.2f, s * 1.5f, s * 0.4f);
                break;
            case OUVRIER:
                sr.rectLine(x - s * 0.6f, y - s * 0.8f, x + s * 0.4f, y + s * 0.6f, s * 0.18f);
                sr.triangle(x + s * 0.1f, y + s * 0.9f, x + s * 0.9f, y + s * 0.5f, x + s * 0.35f, y + s * 0.15f);
                break;
            default:
                sr.circle(x, y, s * 0.6f, 16);
                break;
        }
    }

    @Override
    public void dispose() {
        sr.dispose();
        batch.dispose();
        if (small != null) { small.dispose(); medium.dispose(); big.dispose(); huge.dispose(); }
    }
}
