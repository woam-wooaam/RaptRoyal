package fr.raptroyal;

import android.view.MotionEvent;

import fr.raptroyal.game.Input;

/**
 * Contrôles tactiles « double stick » :
 *  - moitié gauche : joystick de déplacement (apparaît sous le doigt) ;
 *  - moitié droite : viser en glissant, attaquer tant que le doigt est posé
 *    (un simple appui vise automatiquement l'ennemi le plus proche) ;
 *  - bouton rond « Saisir » : enlever / lâcher le Roi Patate.
 */
final class TouchControls {
    final float dp;
    float w, h;
    int movePtr = -1, aimPtr = -1, grabPtr = -1;
    float mox, moy, mcx, mcy, aox, aoy, acx, acy;
    int grabSeq;

    TouchControls(float dp) {
        this.dp = dp;
    }

    float stickR() { return 60 * dp; }
    float grabX() { return w - 78 * dp; }
    float grabY() { return h * 0.40f; }
    float grabR() { return 40 * dp; }

    synchronized void setSize(float w, float h) {
        this.w = w;
        this.h = h;
    }

    synchronized boolean onTouch(MotionEvent e) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = e.getActionIndex();
                int id = e.getPointerId(idx);
                float x = e.getX(idx), y = e.getY(idx);
                float gx = x - grabX(), gy = y - grabY();
                if (gx * gx + gy * gy < grabR() * grabR() * 1.4f) {
                    grabSeq++;
                    grabPtr = id;
                } else if (x < w / 2 && movePtr < 0) {
                    movePtr = id;
                    mox = mcx = x;
                    moy = mcy = y;
                } else if (x >= w / 2 && aimPtr < 0) {
                    aimPtr = id;
                    aox = acx = x;
                    aoy = acy = y;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    if (id == movePtr) {
                        mcx = e.getX(i);
                        mcy = e.getY(i);
                        // Le socle suit le doigt s'il s'éloigne trop
                        float dx = mcx - mox, dy = mcy - moy, l = (float) Math.sqrt(dx * dx + dy * dy);
                        if (l > stickR() * 1.4f) {
                            mox = mcx - dx / l * stickR() * 1.4f;
                            moy = mcy - dy / l * stickR() * 1.4f;
                        }
                    } else if (id == aimPtr) {
                        acx = e.getX(i);
                        acy = e.getY(i);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int id = e.getPointerId(e.getActionIndex());
                release(id);
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                movePtr = aimPtr = grabPtr = -1;
                break;
            default:
                break;
        }
        return true;
    }

    private void release(int id) {
        if (id == movePtr) movePtr = -1;
        if (id == aimPtr) aimPtr = -1;
        if (id == grabPtr) grabPtr = -1;
    }

    /** Bouton physique / clavier (manette, Chromebook) : appui sur « Saisir ». */
    synchronized void pressGrab() {
        grabSeq++;
    }

    synchronized void writeTo(Input in) {
        float mx = 0, my = 0;
        if (movePtr >= 0) {
            float r = stickR();
            mx = (mcx - mox) / r;
            my = (mcy - moy) / r;
            float l = (float) Math.sqrt(mx * mx + my * my);
            if (l > 1) { mx /= l; my /= l; }
            if (l < 0.12f) { mx = 0; my = 0; }
        }
        float ax = 0, ay = 0;
        boolean fire = aimPtr >= 0;
        if (fire) {
            float dx = acx - aox, dy = acy - aoy;
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l > 14 * dp) { ax = dx / l; ay = dy / l; }
        }
        synchronized (in) {
            in.mx = mx;
            in.my = my;
            in.ax = ax;
            in.ay = ay;
            in.fire = fire;
            in.grabSeq = grabSeq;
        }
    }
}
