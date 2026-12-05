package fr.raptroyal;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import fr.raptroyal.game.FeedLine;
import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.HatStand;
import fr.raptroyal.game.King;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.PlayerClass;
import fr.raptroyal.game.Projectile;
import fr.raptroyal.game.World;
import fr.raptroyal.net.GameSession;

/** Dessin du jeu entièrement en formes vectorielles (aucune image externe). */
final class Renderer {
    static final int RED = 0xFFE04848, BLUE = 0xFF4A86E8, RED_D = 0xFF8E2323, BLUE_D = 0xFF23468E;
    static final int GOLD = 0xFFFFC94A;
    static final int T = GameMap.T;

    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();
    final Path path = new Path();
    final Rect src = new Rect();
    Bitmap mini;
    float camX = -1, camY, scale, time;
    int sw, sh;

    Renderer(float dp) {
        this.dp = dp;
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    static int team(int t) { return t == 0 ? RED : BLUE; }
    static int teamDark(int t) { return t == 0 ? RED_D : BLUE_D; }

    // ===================================================================== image complète

    void draw(Canvas c, GameSession s, TouchControls tc, int w, int h, float dt) {
        World wd = s.world();
        GameMap m = wd.map;
        time += dt;
        sw = w;
        sh = h;
        Player me = wd.byId(s.localId());
        scale = h / (13.5f * T);
        if (me != null) {
            camX = me.rx;
            camY = me.ry;
        } else if (camX < 0) {
            camX = GameMap.W * T / 2f;
            camY = GameMap.H * T / 2f;
        }
        float halfW = w / 2f / scale, halfH = h / 2f / scale;
        float mapW = GameMap.W * T, mapH = GameMap.H * T;
        camX = halfW * 2 >= mapW ? mapW / 2 : Math.max(halfW, Math.min(mapW - halfW, camX));
        camY = halfH * 2 >= mapH ? mapH / 2 : Math.max(halfH, Math.min(mapH - halfH, camY));

        c.drawColor(0xFF15301A);
        c.save();
        c.translate(w / 2f, h / 2f);
        c.scale(scale, scale);
        c.translate(-camX, -camY);

        int tx0 = Math.max(0, (int) Math.floor((camX - halfW) / T));
        int tx1 = Math.min(GameMap.W - 1, (int) Math.floor((camX + halfW) / T));
        int ty0 = Math.max(0, (int) Math.floor((camY - halfH) / T));
        int ty1 = Math.min(GameMap.H - 1, (int) Math.floor((camY + halfH) / T));
        for (int ty = ty0; ty <= ty1; ty++)
            for (int tx = tx0; tx <= tx1; tx++) drawTile(c, m, tx, ty);
        for (int t = 0; t < 2; t++) drawGateBar(c, m, t);
        for (int t = 0; t < 2; t++) drawThrone(c, m.throneX[t], m.throneY[t], t);
        for (HatStand st : m.stands) drawStand(c, st);

        for (King k : wd.kings) if (k.state != King.CARRIED) drawKing(c, k, k.rx, k.ry, 1f);
        for (Player pl : wd.players) if (pl.alive) drawPlayer(c, wd, pl, pl == me);
        for (Projectile pr : wd.projectiles) drawProjectile(c, pr, wd.renderLag);
        for (float[] b : wd.blasts) {
            float f = Math.max(0, b[2] / 0.35f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFF8A00);
            p.setAlpha((int) (200 * f));
            c.drawCircle(b[0], b[1], 52 * (1.2f - f * 0.6f), p);
            p.setColor(0xFFFFE082);
            p.setAlpha((int) (230 * f));
            c.drawCircle(b[0], b[1], 26 * (1.2f - f * 0.6f), p);
            p.setAlpha(255);
        }
        c.restore();

        drawKingArrows(c, wd, me);
        drawHud(c, s, wd, me);
        drawMinimap(c, wd, me);
        drawControls(c, tc, wd, me);
    }

    float sx(float wx) { return (wx - camX) * scale + sw / 2f; }
    float sy(float wy) { return (wy - camY) * scale + sh / 2f; }

    // ===================================================================== décor

    void fill(int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    void stroke(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(width);
    }

    void grass(Canvas c, int tx, int ty, float x, float y) {
        fill(((tx + ty) & 1) == 0 ? 0xFF5FA845 : 0xFF59A03F);
        c.drawRect(x, y, x + T, y + T, p);
    }

    void drawTile(Canvas c, GameMap m, int tx, int ty) {
        byte t = m.at(tx, ty);
        float x = tx * T, y = ty * T;
        switch (t) {
            case GameMap.GRASS:
                grass(c, tx, ty, x, y);
                if (((tx * 7 + ty * 13) % 11) == 0) {
                    fill(0xFF7CC35C);
                    c.drawCircle(x + 9, y + 21, 2, p);
                    c.drawCircle(x + 22, y + 9, 1.5f, p);
                }
                break;
            case GameMap.WALL:
                fill(0xFF6E6A78);
                c.drawRect(x, y, x + T, y + T, p);
                fill(0xFF8C889A);
                c.drawRect(x, y, x + T, y + 7, p);
                stroke(0xFF55515E, 1.2f);
                c.drawLine(x, y + 19, x + T, y + 19, p);
                c.drawLine(x + ((ty & 1) == 0 ? 10 : 22), y + 7, x + ((ty & 1) == 0 ? 10 : 22), y + 19, p);
                c.drawLine(x + ((ty & 1) == 0 ? 22 : 10), y + 19, x + ((ty & 1) == 0 ? 22 : 10), y + T, p);
                break;
            case GameMap.WATER:
                fill(0xFF2F78C4);
                c.drawRect(x, y, x + T, y + T, p);
                stroke(0xFF5FA3E8, 1.5f);
                float wy = y + 16 + (float) Math.sin(time * 2 + tx + ty * 0.7f) * 5;
                c.drawLine(x + 5, wy, x + 15, wy, p);
                break;
            case GameMap.TREE:
                grass(c, tx, ty, x, y);
                fill(0x33000000);
                rf.set(x + 4, y + 20, x + 28, y + 30);
                c.drawOval(rf, p);
                fill(0xFF6D4C2E);
                c.drawRect(x + 13, y + 16, x + 19, y + 28, p);
                fill(0xFF2E7D32);
                c.drawCircle(x + 16, y + 12, 13, p);
                fill(0xFF43A047);
                c.drawCircle(x + 12, y + 9, 6, p);
                break;
            case GameMap.ORE:
                grass(c, tx, ty, x, y);
                fill(0xFF7D7A80);
                path.reset();
                path.moveTo(x + 4, y + 26);
                path.lineTo(x + 8, y + 8);
                path.lineTo(x + 18, y + 3);
                path.lineTo(x + 28, y + 12);
                path.lineTo(x + 29, y + 27);
                path.close();
                c.drawPath(path, p);
                fill(0xFFFFD54F);
                c.drawCircle(x + 12, y + 14, 2.5f, p);
                c.drawCircle(x + 20, y + 19, 2.2f, p);
                c.drawCircle(x + 17, y + 9, 1.8f, p);
                break;
            case GameMap.FLOOR_RED:
                fill(((tx + ty) & 1) == 0 ? 0xFFB08F80 : 0xFFA88676);
                c.drawRect(x, y, x + T, y + T, p);
                break;
            case GameMap.FLOOR_BLUE:
                fill(((tx + ty) & 1) == 0 ? 0xFF8494B0 : 0xFF7C8CA8);
                c.drawRect(x, y, x + T, y + T, p);
                break;
            case GameMap.BRIDGE:
                fill(0xFFA0703F);
                c.drawRect(x, y, x + T, y + T, p);
                stroke(0xFF7A5230, 1.5f);
                for (int i = 1; i < 4; i++) c.drawLine(x + i * 8, y, x + i * 8, y + T, p);
                break;
            case GameMap.GATE_RED:
            case GameMap.GATE_BLUE: {
                int gt = GameMap.gateTeam(t);
                fill(gt == 0 ? 0xFFA88676 : 0xFF7C8CA8);
                c.drawRect(x, y, x + T, y + T, p);
                if (!m.gateBroken[gt]) {
                    fill(0xFF8D5A2B);
                    c.drawRect(x + 3, y, x + T - 3, y + T, p);
                    stroke(0xFF5D3A1A, 1.5f);
                    c.drawLine(x + 12, y, x + 12, y + T, p);
                    c.drawLine(x + 20, y, x + 20, y + T, p);
                    fill(team(gt));
                    c.drawRect(x + 3, y + 13, x + T - 3, y + 19, p);
                    float dmg = 1f - m.gateHp[gt] / (float) GameMap.GATE_MAX_HP;
                    if (dmg > 0.05f) {
                        fill(0x000000);
                        p.setAlpha((int) (dmg * 140));
                        c.drawRect(x + 3, y, x + T - 3, y + T, p);
                        p.setAlpha(255);
                    }
                } else {
                    fill(0xFF6D5A48);
                    c.drawCircle(x + 9, y + 10, 4, p);
                    c.drawCircle(x + 22, y + 22, 5, p);
                    fill(0xFF8D5A2B);
                    c.drawRect(x + 6, y + 20, x + 16, y + 23, p);
                    if (m.gateHp[gt] > 0) { // en reconstruction
                        stroke(0xFF8D5A2B, 2);
                        float f = m.gateHp[gt] / (float) GameMap.GATE_MAX_HP;
                        c.drawLine(x + 5, y + 2, x + 5, y + 2 + f * (T - 4), p);
                    }
                }
                break;
            }
            default:
                grass(c, tx, ty, x, y);
        }
    }

    void drawGateBar(Canvas c, GameMap m, int t) {
        int hp = m.gateHp[t];
        if (hp >= GameMap.GATE_MAX_HP) return;
        float cx = (m.gateTx[t] + 0.5f) * T, y = GameMap.GATE_Y0 * T - 12;
        fill(0xAA000000);
        c.drawRect(cx - 30, y, cx + 30, y + 6, p);
        fill(m.gateBroken[t] ? 0xFFFFA000 : team(t));
        c.drawRect(cx - 29, y + 1, cx - 29 + 58 * hp / (float) GameMap.GATE_MAX_HP, y + 5, p);
    }

    void drawThrone(Canvas c, float x, float y, int t) {
        stroke(0x55FFFFFF, 1.5f);
        c.drawCircle(x, y, World.CAPTURE_DIST, p);
        fill(0xFFC79A1E);
        c.drawRect(x - 13, y - 24, x + 13, y + 2, p);
        fill(GOLD);
        c.drawRect(x - 15, y - 2, x + 15, y + 12, p);
        fill(team(t));
        c.drawRect(x - 10, y - 20, x + 10, y - 2, p);
        fill(GOLD);
        c.drawCircle(x - 13, y - 26, 3, p);
        c.drawCircle(x + 13, y - 26, 3, p);
    }

    void drawStand(Canvas c, HatStand s) {
        fill(0x33000000);
        rf.set(s.x - 15, s.y + 4, s.x + 15, s.y + 14);
        c.drawOval(rf, p);
        fill(0xFF4E3B2A);
        c.drawCircle(s.x, s.y, 14, p);
        stroke(team(s.team), 2.5f);
        c.drawCircle(s.x, s.y, 14, p);
        drawHat(c, s.cls, s.x, s.y + 2, 0.9f);
        worldText(c, s.cls.label, s.x, s.y + 26, 8, 0xFFFFFFFF);
    }

    void worldText(Canvas c, String s, float x, float y, float size, int color) {
        tp.setTextSize(size);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setColor(0xAA000000);
        c.drawText(s, x + 0.8f, y + 0.8f, tp);
        tp.setColor(color);
        c.drawText(s, x, y, tp);
    }

    // ===================================================================== personnages

    void drawKing(Canvas c, King k, float x, float y, float s) {
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        fill(0x33000000);
        rf.set(-14, 10, 14, 18);
        c.drawOval(rf, p);
        fill(team(k.team));
        rf.set(-15, -4, 15, 16);
        c.drawOval(rf, p);
        fill(0xFFC8A165);
        rf.set(-13, -16, 13, 14);
        c.drawOval(rf, p);
        fill(0xFFA9824A);
        c.drawCircle(-6, 5, 2, p);
        c.drawCircle(5, -3, 1.5f, p);
        c.drawCircle(3, 9, 2, p);
        if (k.armor > 0) {
            stroke(0xFFB0BEC5, 3.5f);
            rf.set(-15, -17, 15, 16);
            for (int i = 0; i < k.armor; i++) c.drawArc(rf, 15 + i * 26, 20, false, p);
        }
        fill(0xFFFFFFFF);
        c.drawCircle(-5, -5, 3.2f, p);
        c.drawCircle(5, -5, 3.2f, p);
        fill(0xFF222222);
        c.drawCircle(-4.5f, -4.5f, 1.6f, p);
        c.drawCircle(5.5f, -4.5f, 1.6f, p);
        stroke(0xFF5D3A1A, 1.5f);
        rf.set(-5, -2, 5, 5);
        c.drawArc(rf, 20, 140, false, p);
        fill(GOLD);
        path.reset();
        path.moveTo(-10, -13);
        path.lineTo(-11, -25);
        path.lineTo(-5, -19);
        path.lineTo(0, -27);
        path.lineTo(5, -19);
        path.lineTo(11, -25);
        path.lineTo(10, -13);
        path.close();
        c.drawPath(path, p);
        fill(team(k.team));
        c.drawCircle(0, -17, 2.2f, p);
        c.restore();
        if (k.state == King.DROPPED) {
            float f = k.dropTimer / World.DROP_RETURN_TIME;
            stroke(0xCCFFFFFF, 2);
            rf.set(x - 20, y - 20, x + 20, y + 20);
            c.drawArc(rf, -90, 360 * f, false, p);
        }
    }

    void drawHat(Canvas c, PlayerClass cls, float x, float y, float s) {
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        switch (cls) {
            case PAYSAN:
                fill(0xFFE0C068);
                rf.set(-12, -3, 12, 3);
                c.drawOval(rf, p);
                rf.set(-6, -9, 6, 1);
                c.drawOval(rf, p);
                fill(0xFFB5452F);
                c.drawRect(-6, -3, 6, -1, p);
                break;
            case GUERRIER:
                fill(0xFFB0B7BF);
                rf.set(-11, -10, 11, 10);
                c.drawArc(rf, 180, 180, true, p);
                fill(0xFF7E868F);
                c.drawRect(-1.5f, -10, 1.5f, 0, p);
                fill(0xFFE53935);
                rf.set(-3, -17, 3, -8);
                c.drawOval(rf, p);
                break;
            case ARCHER:
                fill(0xFF2E7D32);
                path.reset();
                path.moveTo(-11, 2);
                path.lineTo(0, -14);
                path.lineTo(11, 2);
                path.close();
                c.drawPath(path, p);
                stroke(0xFFFFF59D, 1.5f);
                c.drawLine(4, -8, 12, -16, p);
                break;
            case MAGE:
                fill(0xFF7E57C2);
                path.reset();
                path.moveTo(-10, 1);
                path.lineTo(3, -22);
                path.lineTo(10, 1);
                path.close();
                c.drawPath(path, p);
                rf.set(-13, -2, 13, 3);
                c.drawOval(rf, p);
                fill(0xFFFFEB3B);
                c.drawCircle(1, -9, 2, p);
                break;
            case SOIGNEUR:
                fill(0xFFFFFFFF);
                rf.set(-9, -9, 9, 2);
                c.drawRoundRect(rf, 4, 4, p);
                fill(0xFFE53935);
                c.drawRect(-1.5f, -7.5f, 1.5f, 0.5f, p);
                c.drawRect(-4.5f, -5, 4.5f, -2, p);
                break;
            case OUVRIER:
                fill(0xFFFFC107);
                rf.set(-11, -10, 11, 10);
                c.drawArc(rf, 180, 180, true, p);
                rf.set(-14, -1, 14, 2);
                c.drawRect(rf, p);
                fill(0xFFFFFFFF);
                c.drawCircle(0, -5, 2, p);
                break;
        }
        c.restore();
    }

    void drawWeapon(Canvas c, PlayerClass cls) {
        switch (cls) {
            case PAYSAN:
                stroke(0xFF8D6E63, 2.5f);
                c.drawLine(6, 0, 21, 0, p);
                break;
            case GUERRIER:
                stroke(0xFFCFD8DC, 3);
                c.drawLine(9, 0, 27, 0, p);
                stroke(GOLD, 2.5f);
                c.drawLine(9, -5, 9, 5, p);
                break;
            case ARCHER:
                stroke(0xFF8D6E63, 2.5f);
                rf.set(0, -12, 18, 12);
                c.drawArc(rf, -80, 160, false, p);
                stroke(0xFFEEEEEE, 0.8f);
                c.drawLine(10.5f, -11.5f, 10.5f, 11.5f, p);
                break;
            case MAGE:
                stroke(0xFF8D6E63, 2.5f);
                c.drawLine(6, 5, 24, 5, p);
                fill(0xFFB388FF);
                c.drawCircle(25, 5, 4, p);
                break;
            case SOIGNEUR:
                stroke(0xFFEEEEEE, 2);
                c.drawLine(6, 4, 20, 4, p);
                fill(0xFF69F0AE);
                c.drawCircle(21, 4, 3.5f, p);
                break;
            case OUVRIER:
                stroke(0xFF8D6E63, 2.5f);
                c.drawLine(6, 0, 22, 0, p);
                stroke(0xFF9E9E9E, 3);
                path.reset();
                path.moveTo(17, -8);
                path.lineTo(23, 0);
                path.lineTo(17, 8);
                c.drawPath(path, p);
                break;
        }
    }

    void drawPlayer(Canvas c, World wd, Player pl, boolean isMe) {
        float x = pl.rx, y = pl.ry, r = World.PR;
        fill(0x40000000);
        rf.set(x - 11, y + 6, x + 11, y + 14);
        c.drawOval(rf, p);
        if (isMe) {
            stroke(0xCCFFFFFF, 2);
            c.drawCircle(x, y, r + 4, p);
        }
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(pl.angle) + (pl.swinging() ? 40 : 0));
        drawWeapon(c, pl.cls);
        c.restore();

        fill(team(pl.team));
        c.drawCircle(x, y, r, p);
        stroke(teamDark(pl.team), 2);
        c.drawCircle(x, y, r, p);
        if (pl.hurtAnim > 0) {
            fill(0x99FFFFFF);
            c.drawCircle(x, y, r, p);
        }
        float ex = (float) Math.cos(pl.angle) * 4, ey = (float) Math.sin(pl.angle) * 3;
        fill(0xFFFFFFFF);
        c.drawCircle(x + ex - 3.5f, y - 1 + ey, 2.6f, p);
        c.drawCircle(x + ex + 3.5f, y - 1 + ey, 2.6f, p);
        fill(0xFF222222);
        c.drawCircle(x + ex * 1.3f - 3.5f, y - 1 + ey * 1.3f, 1.2f, p);
        c.drawCircle(x + ex * 1.3f + 3.5f, y - 1 + ey * 1.3f, 1.2f, p);
        drawHat(c, pl.cls, x, y - r + 3, 1f);

        if (pl.ore) {
            fill(0xFF7D7A80);
            c.drawCircle(x + 11, y + 7, 4.5f, p);
            fill(0xFFFFD54F);
            c.drawCircle(x + 11, y + 7, 1.8f, p);
        }
        float frac = pl.hp / pl.cls.maxHp;
        if (frac < 0.999f) {
            fill(0xAA000000);
            c.drawRect(x - 14, y - r - 16, x + 14, y - r - 12, p);
            fill(frac > 0.5f ? 0xFF66BB6A : frac > 0.25f ? 0xFFFFCA28 : 0xFFEF5350);
            c.drawRect(x - 13.5f, y - r - 15.5f, x - 13.5f + 27 * frac, y - r - 12.5f, p);
        }
        if (!isMe) worldText(c, pl.name, x, y - r - 19, 8, pl.bot ? 0xDDFFFFFF : 0xFFFFF59D);
        if (pl.carrying >= 0) {
            King k = wd.kings[pl.carrying];
            drawKing(c, k, x, y - 34, 0.85f);
        }
    }

    void drawProjectile(Canvas c, Projectile pr, float lag) {
        float x = pr.x + pr.vx * lag, y = pr.y + pr.vy * lag;
        switch (pr.type) {
            case Projectile.ARROW: {
                float l = (float) Math.sqrt(pr.vx * pr.vx + pr.vy * pr.vy);
                float dx = pr.vx / l, dy = pr.vy / l;
                stroke(0xFF8D6E63, 2);
                c.drawLine(x - dx * 12, y - dy * 12, x, y, p);
                stroke(0xFFEEEEEE, 2.5f);
                c.drawLine(x - dx * 3, y - dy * 3, x + dx * 2, y + dy * 2, p);
                break;
            }
            case Projectile.FIREBALL:
                fill(0xFFFF6D00);
                c.drawCircle(x, y, 7, p);
                fill(0xFFFFD180);
                c.drawCircle(x, y, 3.5f, p);
                break;
            case Projectile.HEAL:
                fill(0xAA69F0AE);
                c.drawCircle(x, y, 6, p);
                fill(0xFFFFFFFF);
                c.drawCircle(x, y, 2.5f, p);
                break;
            default:
                break;
        }
    }

    // ===================================================================== interface

    void text(Canvas c, String s, float x, float y, float sizeDp, int color, Paint.Align align) {
        tp.setTextSize(sizeDp * dp);
        tp.setTextAlign(align);
        tp.setColor(0xAA000000);
        c.drawText(s, x + 1.5f * dp, y + 1.5f * dp, tp);
        tp.setColor(color);
        c.drawText(s, x, y, tp);
    }

    void drawKingArrows(Canvas c, World wd, Player me) {
        if (me == null) return;
        for (King k : wd.kings) {
            float kx = k.state == King.CARRIED ? k.x : k.rx, ky = k.state == King.CARRIED ? k.y : k.ry;
            float x = sx(kx), y = sy(ky);
            float margin = 34 * dp;
            if (x > margin && x < sw - margin && y > margin && y < sh - margin) continue;
            float cx = sw / 2f, cy = sh / 2f;
            float dx = x - cx, dy = y - cy;
            float f = Math.min((sw / 2f - margin) / Math.max(1, Math.abs(dx)), (sh / 2f - margin) / Math.max(1, Math.abs(dy)));
            float ax = cx + dx * f, ay = cy + dy * f;
            float ang = (float) Math.toDegrees(Math.atan2(dy, dx));
            c.save();
            c.translate(ax, ay);
            c.rotate(ang);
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
            String label = k.team == me.team ? "Votre roi" : "Roi ennemi";
            text(c, label, ax, ay + (ay < cy ? 26 : -18) * dp, 11, 0xFFFFFFFF, Paint.Align.CENTER);
        }
    }

    void drawHud(Canvas c, GameSession s, World wd, Player me) {
        float cx = sw / 2f;
        // Score
        fill(0xAA000000);
        rf.set(cx - 130 * dp, 6 * dp, cx + 130 * dp, 62 * dp);
        c.drawRoundRect(rf, 12 * dp, 12 * dp, p);
        text(c, "ROUGE", cx - 34 * dp, 30 * dp, 15, RED, Paint.Align.RIGHT);
        text(c, wd.score[0] + " : " + wd.score[1], cx, 31 * dp, 20, 0xFFFFFFFF, Paint.Align.CENTER);
        text(c, "BLEU", cx + 34 * dp, 30 * dp, 15, BLUE, Paint.Align.LEFT);
        int tl = (int) Math.ceil(Math.max(0, wd.timeLeft));
        String time = String.format("%d:%02d", tl / 60, tl % 60);
        text(c, "armure " + wd.kings[0].armor, cx - 34 * dp, 52 * dp, 10, 0xFFCFD8DC, Paint.Align.RIGHT);
        text(c, time, cx, 53 * dp, 12, 0xFFFFE082, Paint.Align.CENTER);
        text(c, "armure " + wd.kings[1].armor, cx + 34 * dp, 52 * dp, 10, 0xFFCFD8DC, Paint.Align.LEFT);

        // Fil d'actualité
        float fy = 22 * dp;
        for (FeedLine f : wd.feed) {
            tp.setAlpha(255);
            int a = (int) (255 * Math.min(1f, f.t));
            text(c, f.text, sw - 12 * dp, fy, 11.5f, (a << 24) | 0xFFFFFF, Paint.Align.RIGHT);
            fy += 17 * dp;
        }

        // Bandeau d'objectif
        if (me != null && wd.phase == World.PLAYING) {
            King own = wd.kings[me.team], enemy = wd.kings[1 - me.team];
            String msg = null;
            int col = 0xFFFFFFFF;
            if (me.carrying >= 0) {
                msg = "Ramenez le Roi à votre trône !";
                col = GOLD;
            } else if (own.state == King.CARRIED) {
                msg = "Votre Roi est enlevé ! Rattrapez le voleur !";
                col = ((int) (time() * 4) & 1) == 0 ? 0xFFFF5252 : 0xFFFFFFFF;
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

        // Infos du joueur
        if (me != null) {
            String info = me.cls.label + " · " + (int) Math.ceil(me.hp) + "/" + me.cls.maxHp + " PV · "
                    + me.kills + " K / " + me.deaths + " M" + (me.ore ? " · minerai !" : "");
            text(c, info, cx, sh - 14 * dp, 13, 0xFFFFFFFF, Paint.Align.CENTER);
        }
        text(c, s.statusLine(), 12 * dp, sh - 14 * dp, 10, 0xCCFFFFFF, Paint.Align.LEFT);

        // Mort / fin de manche / connexion
        if (s.localId() < 0) {
            veil(c, 0xAA000000);
            text(c, s.statusLine(), cx, sh / 2f, 18, 0xFFFFFFFF, Paint.Align.CENTER);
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

    float time() {
        return time;
    }

    void veil(Canvas c, int color) {
        fill(color);
        c.drawRect(0, 0, sw, sh, p);
    }

    void drawMinimap(Canvas c, World wd, Player me) {
        GameMap m = wd.map;
        if (mini == null) {
            mini = Bitmap.createBitmap(GameMap.W, GameMap.H, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < GameMap.H; y++)
                for (int x = 0; x < GameMap.W; x++) mini.setPixel(x, y, miniColor(m.at(x, y)));
        }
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
            float gx = ox + m.gateTx[t] * T * k, gy = oy + GameMap.GATE_Y0 * T * k;
            c.drawRect(gx, gy, gx + T * k, gy + 4 * T * k, p);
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
        stroke(0x88FFFFFF, 1 * dp);
        float vw = sw / scale * k, vh = sh / scale * k;
        c.drawRect(ox + camX * k - vw / 2, oy + camY * k - vh / 2, ox + camX * k + vw / 2, oy + camY * k + vh / 2, p);
    }

    static int miniColor(byte t) {
        switch (t) {
            case GameMap.WALL: return 0xFF4A4752;
            case GameMap.WATER: return 0xFF2F78C4;
            case GameMap.TREE: return 0xFF2E7D32;
            case GameMap.ORE: return 0xFFFFD54F;
            case GameMap.FLOOR_RED: return 0xFFB08F80;
            case GameMap.FLOOR_BLUE: return 0xFF8494B0;
            case GameMap.BRIDGE: return 0xFFA0703F;
            case GameMap.GATE_RED: return RED_D;
            case GameMap.GATE_BLUE: return BLUE_D;
            default: return 0xFF5FA845;
        }
    }

    void drawControls(Canvas c, TouchControls tc, World wd, Player me) {
        float r;
        int movePtr, aimPtr;
        float mox, moy, mcx, mcy, aox, aoy, acx, acy, gx, gy, gr;
        synchronized (tc) {
            r = tc.stickR();
            movePtr = tc.movePtr; aimPtr = tc.aimPtr;
            mox = tc.mox; moy = tc.moy; mcx = tc.mcx; mcy = tc.mcy;
            aox = tc.aox; aoy = tc.aoy; acx = tc.acx; acy = tc.acy;
            gx = tc.grabX(); gy = tc.grabY(); gr = tc.grabR();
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
