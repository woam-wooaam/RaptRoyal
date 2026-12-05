package fr.raptroyal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import fr.raptroyal.game.FeedLine;
import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.King;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.World;
import fr.raptroyal.net.GameSession;
import fr.raptroyal.scene.Scene3D;

/**
 * Interface dessinée par-dessus la scène 3D : score, fil d'actualité, mini-carte, flèches vers
 * les rois, joysticks. Reçoit aussi les touchers.
 */
public class HudView extends View {
    static final int RED = 0xFFE04848, BLUE = 0xFF4A86E8, RED_D = 0xFF8E2323, BLUE_D = 0xFF23468E;
    static final int GOLD = 0xFFFFC94A;

    final GameSession session;
    final Object lock;
    final Scene3D scene;
    final TouchControls controls;
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();
    final Path path = new Path();
    final Rect src = new Rect();
    Bitmap mini;
    String miniFor;
    float time;
    long lastNanos;
    int sw, sh;

    public HudView(Context ctx, GameSession session, Object lock, Scene3D scene) {
        super(ctx);
        this.session = session;
        this.lock = lock;
        this.scene = scene;
        dp = getResources().getDisplayMetrics().density;
        controls = new TouchControls(dp);
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        controls.setSize(w, h);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return controls.onTouch(e);
    }

    static int team(int t) { return t == 0 ? RED : BLUE; }

    @Override
    protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        if (lastNanos != 0) time += Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        sw = getWidth();
        sh = getHeight();
        synchronized (lock) {
            World wd = session.world();
            Player me = wd == null ? null : wd.byId(session.localId());
            if (wd != null) {
                drawKingArrows(c, wd, me);
                drawHud(c, wd, me);
                drawMinimap(c, wd, me);
                drawControls(c, wd, me);
            } else {
                veil(c, 0xCC000000);
                text(c, session.statusLine(), sw / 2f, sh / 2f, 18, 0xFFFFFFFF, Paint.Align.CENTER);
            }
        }
        postInvalidateOnAnimation();
    }

    // ------------------------------------------------------------------ outils

    void fill(int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    void stroke(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(width);
    }

    void text(Canvas c, String s, float x, float y, float sizeDp, int color, Paint.Align align) {
        tp.setTextSize(sizeDp * dp);
        tp.setTextAlign(align);
        tp.setColor(0xAA000000);
        c.drawText(s, x + 1.5f * dp, y + 1.5f * dp, tp);
        tp.setColor(color);
        c.drawText(s, x, y, tp);
    }

    void veil(Canvas c, int color) {
        fill(color);
        c.drawRect(0, 0, sw, sh, p);
    }

    // ------------------------------------------------------------------ éléments

    void drawKingArrows(Canvas c, World wd, Player me) {
        if (me == null) return;
        float[] ks = scene.kingScreen;
        for (King k : wd.kings) {
            float x = ks[k.team * 3], y = ks[k.team * 3 + 1];
            float margin = 34 * dp;
            if (ks[k.team * 3 + 2] > 0 && x > margin && x < sw - margin && y > margin && y < sh - margin) continue;
            float cx = sw / 2f, cy = sh / 2f;
            float dx = x - cx, dy = y - cy;
            float f = Math.min((sw / 2f - margin) / Math.max(1, Math.abs(dx)), (sh / 2f - margin) / Math.max(1, Math.abs(dy)));
            float ax = cx + dx * f, ay = cy + dy * f;
            c.save();
            c.translate(ax, ay);
            c.rotate((float) Math.toDegrees(Math.atan2(dy, dx)));
            fill(k.team == me.team ? team(k.team) : GOLD);
            path.reset();
            path.moveTo(16 * dp, 0);
            path.lineTo(-8 * dp, -11 * dp);
            path.lineTo(-8 * dp, 11 * dp);
            path.close();
            c.drawPath(path, p);
            stroke(0xFF000000, 1.5f * dp);
            c.drawPath(path, p);
            c.restore();
            text(c, k.team == me.team ? "Votre roi" : "Roi ennemi", ax, ay + (ay < cy ? 26 : -18) * dp, 11, 0xFFFFFFFF, Paint.Align.CENTER);
        }
    }

    void drawHud(Canvas c, World wd, Player me) {
        float cx = sw / 2f;
        fill(0xAA000000);
        rf.set(cx - 130 * dp, 6 * dp, cx + 130 * dp, 62 * dp);
        c.drawRoundRect(rf, 12 * dp, 12 * dp, p);
        text(c, "ROUGE", cx - 34 * dp, 30 * dp, 15, RED, Paint.Align.RIGHT);
        text(c, wd.score[0] + " : " + wd.score[1], cx, 31 * dp, 20, 0xFFFFFFFF, Paint.Align.CENTER);
        text(c, "BLEU", cx + 34 * dp, 30 * dp, 15, BLUE, Paint.Align.LEFT);
        int tl = (int) Math.ceil(Math.max(0, wd.timeLeft));
        text(c, "armure " + wd.kings[0].armor, cx - 34 * dp, 52 * dp, 10, 0xFFCFD8DC, Paint.Align.RIGHT);
        text(c, String.format("%d:%02d", tl / 60, tl % 60), cx, 53 * dp, 12, 0xFFFFE082, Paint.Align.CENTER);
        text(c, "armure " + wd.kings[1].armor, cx + 34 * dp, 52 * dp, 10, 0xFFCFD8DC, Paint.Align.LEFT);

        float fy = 22 * dp;
        for (FeedLine f : wd.feed) {
            int a = (int) (255 * Math.min(1f, f.t));
            text(c, f.text, sw - 12 * dp, fy, 11.5f, (a << 24) | 0xFFFFFF, Paint.Align.RIGHT);
            fy += 17 * dp;
        }

        if (me != null && wd.phase == World.PLAYING) {
            King own = wd.kings[me.team], enemy = wd.kings[1 - me.team];
            String msg = null;
            int col = 0xFFFFFFFF;
            if (me.carrying >= 0) {
                msg = "Ramenez le Roi à votre trône !";
                col = GOLD;
            } else if (own.state == King.CARRIED) {
                msg = "Votre Roi est enlevé ! Rattrapez le voleur !";
                col = ((int) (time * 4) & 1) == 0 ? 0xFFFF5252 : 0xFFFFFFFF;
            } else if (own.state == King.DROPPED) {
                msg = "Votre Roi est par terre : touchez-le pour le ramener";
                col = 0xFFFF8A80;
            } else if (enemy.state == King.CARRIED) {
                msg = "Escortez votre porteur jusqu'au trône !";
                col = 0xFFB9F6CA;
            } else if (wd.timeLeft > World.MATCH_TIME - 25) {
                msg = "Marchez sur un chapeau dans votre château pour changer de classe";
                col = 0xFFFFF59D;
            }
            if (msg != null) text(c, msg, cx, 86 * dp, 14, col, Paint.Align.CENTER);
        }

        if (me != null) {
            String info = me.cls.label + " · " + (int) Math.ceil(me.hp) + "/" + me.cls.maxHp + " PV · "
                    + me.kills + " K / " + me.deaths + " M" + (me.ore ? " · minerai !" : "");
            text(c, info, cx, sh - 14 * dp, 13, 0xFFFFFFFF, Paint.Align.CENTER);
        }
        text(c, wd.map.name + " · " + session.statusLine(), 12 * dp, sh - 14 * dp, 10, 0xCCFFFFFF, Paint.Align.LEFT);

        if (session.localId() < 0) {
            veil(c, 0xAA000000);
            text(c, session.statusLine(), cx, sh / 2f, 18, 0xFFFFFFFF, Paint.Align.CENTER);
        } else if (wd.phase == World.ENDED) {
            veil(c, 0x99000000);
            String big;
            int col;
            if (wd.winner < 0) { big = "ÉGALITÉ"; col = 0xFFFFFFFF; }
            else if (me != null && wd.winner == me.team) { big = "VICTOIRE !"; col = GOLD; }
            else { big = "DÉFAITE"; col = 0xFFFF8A80; }
            text(c, big, cx, sh / 2f - 10 * dp, 44, col, Paint.Align.CENTER);
            text(c, "Rouge " + wd.score[0] + " - " + wd.score[1] + " Bleu", cx, sh / 2f + 24 * dp, 18, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, "Nouvelle manche dans " + (int) Math.ceil(Math.max(0, wd.phaseTimer)) + " s", cx, sh / 2f + 52 * dp, 14, 0xFFCFD8DC, Paint.Align.CENTER);
        } else if (me != null && !me.alive) {
            veil(c, 0x77000000);
            text(c, "Vous êtes K.O.", cx, sh / 2f - 6 * dp, 28, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, "Retour au château dans " + (int) Math.ceil(Math.max(0, me.respawn)) + " s", cx, sh / 2f + 24 * dp, 15, 0xFFCFD8DC, Paint.Align.CENTER);
        }
    }

    static int miniColor(GameMap m, int x, int y) {
        byte t = m.at(x, y);
        int h = m.height(x, y);
        switch (t) {
            case GameMap.WALL: return 0xFF4A4752;
            case GameMap.WATER: return 0xFF2F78C4;
            case GameMap.SHALLOW: return 0xFF5BA3D9;
            case GameMap.TREE: return 0xFF2E7D32;
            case GameMap.ORE: return 0xFFFFD54F;
            case GameMap.FLOOR_RED: return 0xFFB08F80;
            case GameMap.FLOOR_BLUE: return 0xFF8494B0;
            case GameMap.BRIDGE: return 0xFFA0703F;
            case GameMap.GATE_RED: return RED_D;
            case GameMap.GATE_BLUE: return BLUE_D;
            case GameMap.SLOPE: return 0xFF8FA35A;
            default: {
                int g = Math.min(255, 0xA8 + h * 22);
                return 0xFF000000 | ((0x50 + h * 12) << 16) | (g << 8) | 0x45;
            }
        }
    }

    void drawMinimap(Canvas c, World wd, Player me) {
        GameMap m = wd.map;
        if (mini == null || !m.id.equals(miniFor)) {
            mini = Bitmap.createBitmap(GameMap.W, GameMap.H, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < GameMap.H; y++)
                for (int x = 0; x < GameMap.W; x++) mini.setPixel(x, y, miniColor(m, x, y));
            miniFor = m.id;
        }
        int T = GameMap.T;
        float mw = 150 * dp, mh = mw * GameMap.H / GameMap.W;
        float ox = 10 * dp, oy = 10 * dp, k = mw / (GameMap.W * T);
        fill(0xAA000000);
        rf.set(ox - 3 * dp, oy - 3 * dp, ox + mw + 3 * dp, oy + mh + 3 * dp);
        c.drawRoundRect(rf, 6 * dp, 6 * dp, p);
        src.set(0, 0, GameMap.W, GameMap.H);
        rf.set(ox, oy, ox + mw, oy + mh);
        p.setAlpha(220);
        c.drawBitmap(mini, src, rf, p);
        p.setAlpha(255);
        for (int t = 0; t < 2; t++) {
            if (!m.gateBroken[t]) continue;
            fill(0xFFFFA000);
            c.drawCircle(ox + m.gateX[t] * k, oy + m.gateY[t] * k, 4 * dp, p);
        }
        for (Player pl : wd.players) {
            if (!pl.alive) continue;
            fill(pl == me ? 0xFFFFFFFF : team(pl.team));
            c.drawCircle(ox + pl.x * k, oy + pl.y * k, (pl == me ? 3 : 2) * dp, p);
        }
        for (King kg : wd.kings) {
            fill(GOLD);
            c.drawCircle(ox + kg.x * k, oy + kg.y * k, 4 * dp, p);
            stroke(team(kg.team), 1.5f * dp);
            c.drawCircle(ox + kg.x * k, oy + kg.y * k, 4 * dp, p);
        }
        float[] vb = scene.viewBounds;
        if (vb[2] > vb[0]) {
            stroke(0x88FFFFFF, 1 * dp);
            c.drawRect(ox + Math.max(0, vb[0]) * k, oy + Math.max(0, vb[1]) * k,
                    ox + Math.min(GameMap.W * T, vb[2]) * k, oy + Math.min(GameMap.H * T, vb[3]) * k, p);
        }
    }

    void drawControls(Canvas c, World wd, Player me) {
        float r;
        int movePtr, aimPtr;
        float mox, moy, mcx, mcy, aox, aoy, acx, acy, gx, gy, gr;
        synchronized (controls) {
            r = controls.stickR();
            movePtr = controls.movePtr;
            aimPtr = controls.aimPtr;
            mox = controls.mox; moy = controls.moy; mcx = controls.mcx; mcy = controls.mcy;
            aox = controls.aox; aoy = controls.aoy; acx = controls.acx; acy = controls.acy;
            gx = controls.grabX(); gy = controls.grabY(); gr = controls.grabR();
        }
        if (movePtr >= 0) stick(c, mox, moy, mcx, mcy, r, 0xFFFFFFFF);
        else {
            stroke(0x44FFFFFF, 2 * dp);
            c.drawCircle(110 * dp, sh - 110 * dp, r, p);
            text(c, "BOUGER", 110 * dp, sh - 106 * dp, 11, 0x88FFFFFF, Paint.Align.CENTER);
        }
        if (aimPtr >= 0) stick(c, aox, aoy, acx, acy, r, 0xFFFF8A80);
        else {
            stroke(0x44FFFFFF, 2 * dp);
            c.drawCircle(sw - 120 * dp, sh - 110 * dp, r, p);
            text(c, "ATTAQUER", sw - 120 * dp, sh - 106 * dp, 11, 0x88FFFFFF, Paint.Align.CENTER);
        }
        boolean carrying = me != null && me.carrying >= 0;
        boolean canGrab = false;
        if (me != null && !carrying && me.alive) {
            King ek = wd.kings[1 - me.team];
            canGrab = ek.state != King.CARRIED && World.dist(me.x, me.y, ek.x, ek.y) < World.GRAB_DIST + 10;
        }
        fill(carrying ? 0xCCFF7043 : canGrab ? (((int) (time * 5) & 1) == 0 ? 0xEEFFC94A : 0xCCFFE082) : 0x66000000);
        c.drawCircle(gx, gy, gr, p);
        stroke(0xAAFFFFFF, 2 * dp);
        c.drawCircle(gx, gy, gr, p);
        text(c, carrying ? "LÂCHER" : "SAISIR", gx, gy + 5 * dp, 13, 0xFFFFFFFF, Paint.Align.CENTER);
    }

    void stick(Canvas c, float ox, float oy, float x, float y, float r, int color) {
        fill(0x33FFFFFF);
        c.drawCircle(ox, oy, r, p);
        stroke(0x66FFFFFF, 2 * dp);
        c.drawCircle(ox, oy, r, p);
        float dx = x - ox, dy = y - oy, l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l > r) { dx = dx / l * r; dy = dy / l * r; }
        fill(color);
        p.setAlpha(170);
        c.drawCircle(ox + dx, oy + dy, r * 0.42f, p);
        p.setAlpha(255);
    }
}
