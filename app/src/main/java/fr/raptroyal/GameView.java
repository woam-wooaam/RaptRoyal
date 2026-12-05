package fr.raptroyal;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import fr.raptroyal.net.ClientSession;
import fr.raptroyal.net.GameSession;

/** Surface de jeu : un fil dédié fait avancer la partie puis dessine (~60 images/s). */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    interface Listener {
        void onClientState(int state);
    }

    final GameSession session;
    final TouchControls controls;
    final Renderer renderer;
    private final Object drawLock = new Object();
    private Thread thread;
    private volatile boolean running, surfaceOk;
    private volatile int width, height;
    private Listener listener;
    private int lastClientState = -1;

    public GameView(Context ctx, GameSession session) {
        super(ctx);
        this.session = session;
        float dp = getResources().getDisplayMetrics().density;
        controls = new TouchControls(dp);
        renderer = new Renderer(dp);
        getHolder().addCallback(this);
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    void setListener(Listener l) {
        listener = l;
    }

    void start() {
        if (running) return;
        running = true;
        thread = new Thread(this, "rapt-game");
        thread.start();
    }

    void stop() {
        running = false;
        Thread t = thread;
        if (t != null) {
            try {
                t.join(1000);
            } catch (InterruptedException ignored) {
            }
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        synchronized (drawLock) {
            surfaceOk = true;
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        width = w;
        height = h;
        controls.setSize(w, h);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        synchronized (drawLock) {
            surfaceOk = false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return controls.onTouch(e);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_BUTTON_A) {
            controls.pressGrab();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void run() {
        long last = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            float dt = (now - last) / 1e9f;
            last = now;

            controls.writeTo(session.localInput());
            session.update(dt);
            checkClientState();

            boolean drew = false;
            synchronized (drawLock) {
                if (surfaceOk && width > 0) {
                    SurfaceHolder holder = getHolder();
                    Canvas c = null;
                    try {
                        c = Build.VERSION.SDK_INT >= 26 ? holder.lockHardwareCanvas() : holder.lockCanvas();
                        if (c != null) {
                            renderer.draw(c, session, controls, width, height, dt);
                            drew = true;
                        }
                    } catch (Exception ignored) {
                    } finally {
                        if (c != null) {
                            try {
                                holder.unlockCanvasAndPost(c);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
            }
            long spent = (System.nanoTime() - now) / 1_000_000L;
            long wait = (drew ? 16 : 33) - spent;
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException ignored) {
                }
            }
        }
    }

    private void checkClientState() {
        if (!(session instanceof ClientSession) || listener == null) return;
        final int st = ((ClientSession) session).client.state;
        if (st != lastClientState) {
            lastClientState = st;
            post(() -> listener.onClientState(st));
        }
    }
}
