package fr.raptroyal.scene;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Plane;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.badlogic.gdx.utils.Array;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.HatStand;
import fr.raptroyal.game.King;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.Projectile;
import fr.raptroyal.game.World;
import fr.raptroyal.net.GameSession;

/**
 * Rendu 3D d'une partie, vue plongeante qui suit le joueur local. Partagé entre Android et la
 * version ordinateur (captures d'écran). Le monde est lu sous le verrou fourni.
 */
public final class Scene3D implements ApplicationListener {
    static final float T = GameMap.T;

    private final GameSession session;
    private final Object lock;

    /** Position écran (pixels, origine en haut à gauche) des deux rois : x, y, visible(1/0). */
    public final float[] kingScreen = new float[6];
    /** Zone du sol visible (coordonnées monde) : minX, minY, maxX, maxY. */
    public final float[] viewBounds = new float[4];

    private PerspectiveCamera cam;
    private ModelBatch batch;
    private Environment env;
    private Models models;
    private Model terrainModel;
    private ModelInstance terrain;
    private String terrainMapId;
    private final List<ModelInstance> statics = new ArrayList<>();
    private final List<GateView> gateViews = new ArrayList<>();
    private final HashMap<Integer, PlayerView> playerViews = new HashMap<>();
    private final ModelInstance[] kingInst = new ModelInstance[2];
    private final List<ModelInstance> pool = new ArrayList<>();
    private final Array<ModelInstance> frame = new Array<>(false, 256);
    private int poolUsed;
    private float time;
    private float camX = -1, camY, camDist = 15f;
    private Float overrideX, overrideY;
    private float overrideDist = -1;
    private final Vector3 tmp = new Vector3();
    private final Plane ground = new Plane(new Vector3(0, 1, 0), 0);

    private static final class GateView {
        int x, y, team;
        boolean vertical;
        ModelInstance wood, rubble;
    }

    private static final class PlayerView {
        int team = -1, cls = -1;
        ModelInstance body, hat, weapon, shadow, ring;
        float lastX, lastY, moving;
    }

    public Scene3D(GameSession session, Object lock) {
        this.session = session;
        this.lock = lock;
    }

    /** Captures d'écran : force la caméra sur un point (coordonnées monde) et une distance. */
    public void setCameraOverride(float x, float y, float dist) {
        overrideX = x;
        overrideY = y;
        overrideDist = dist;
    }

    @Override
    public void create() {
        batch = new ModelBatch();
        env = new Environment();
        env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.55f, 0.55f, 0.6f, 1f));
        env.add(new DirectionalLight().set(0.85f, 0.82f, 0.75f, -0.45f, -1f, -0.35f));
        cam = new PerspectiveCamera(42, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        cam.near = 0.5f;
        cam.far = 200f;
        models = new Models();
    }

    @Override
    public void resize(int width, int height) {
        cam.viewportWidth = width;
        cam.viewportHeight = height;
    }

    // ------------------------------------------------------------------ positions

    static float sx(float x) { return x / T; }
    static float sz(float y) { return y / T; }

    /** Altitude 3D du sol sous un point du monde. */
    static float groundY(GameMap m, float x, float y) {
        float h = m.groundZ(x, y) * Terrain.LEVEL;
        byte t = m.at(GameMap.tileOf(x), GameMap.tileOf(y));
        if (t == GameMap.SHALLOW) h -= Terrain.SHALLOW_D * 0.8f;
        return h;
    }

    private ModelInstance pooled(Model model) {
        ModelInstance mi;
        if (poolUsed < pool.size() && pool.get(poolUsed).model == model) {
            mi = pool.get(poolUsed);
        } else {
            mi = new ModelInstance(model);
            if (poolUsed < pool.size()) pool.set(poolUsed, mi);
            else pool.add(mi);
        }
        poolUsed++;
        frame.add(mi);
        return mi;
    }

    // ------------------------------------------------------------------ construction du décor

    private void buildMap(GameMap m) {
        if (terrainModel != null) terrainModel.dispose();
        terrainModel = Terrain.build(m);
        terrain = new ModelInstance(terrainModel);
        terrainMapId = m.id + "@" + System.identityHashCode(m);
        statics.clear();
        gateViews.clear();
        for (int y = 0; y < GameMap.H; y++)
            for (int x = 0; x < GameMap.W; x++) {
                byte t = m.at(x, y);
                float bx = x + 0.5f, bz = y + 0.5f, by = m.height(x, y) * Terrain.LEVEL;
                if (t == GameMap.TREE) {
                    ModelInstance mi = new ModelInstance(models.tree);
                    float s = 0.85f + (((x * 31 + y * 17) % 7) / 20f);
                    mi.transform.setToTranslation(bx, by, bz).rotate(Vector3.Y, (x * 47 + y * 13) % 360).scale(s, s, s);
                    statics.add(mi);
                } else if (t == GameMap.ORE) {
                    ModelInstance mi = new ModelInstance(models.rock);
                    mi.transform.setToTranslation(bx, by, bz).rotate(Vector3.Y, (x * 29 + y * 11) % 360);
                    statics.add(mi);
                } else if (GameMap.gateTeam(t) >= 0) {
                    GateView g = new GateView();
                    g.x = x;
                    g.y = y;
                    g.team = GameMap.gateTeam(t);
                    g.vertical = m.at(x, y - 1) == t || m.at(x, y + 1) == t;
                    g.wood = new ModelInstance(models.gateWood);
                    g.wood.transform.setToTranslation(bx, by, bz).rotate(Vector3.Y, g.vertical ? 0 : 90);
                    g.rubble = new ModelInstance(models.rubble);
                    g.rubble.transform.setToTranslation(bx, by, bz).rotate(Vector3.Y, (x * 37 + y * 23) % 360);
                    gateViews.add(g);
                }
            }
        for (int team = 0; team < 2; team++) {
            ModelInstance th = new ModelInstance(models.throne);
            float tx = m.throneX[team], ty = m.throneY[team];
            // Le trône tourne le dos au mur le plus proche (face à la porte)
            float yaw = (float) Math.toDegrees(Math.atan2(m.gateX[team] - tx, m.gateY[team] - ty));
            th.transform.setToTranslation(sx(tx), groundY(m, tx, ty), sz(ty)).rotate(Vector3.Y, yaw);
            statics.add(th);
        }
        for (HatStand st : m.stands) {
            float gy = groundY(m, st.x, st.y);
            ModelInstance ped = new ModelInstance(models.pedestal);
            ped.transform.setToTranslation(sx(st.x), gy, sz(st.y));
            statics.add(ped);
            ModelInstance ring = new ModelInstance(models.standRing[st.team]);
            ring.transform.setToTranslation(sx(st.x), gy + 0.25f, sz(st.y));
            statics.add(ring);
            ModelInstance hat = new ModelInstance(models.hat[st.cls.ordinal()]);
            hat.transform.setToTranslation(sx(st.x), gy + 0.32f, sz(st.y)).rotate(Vector3.Y, 0);
            statics.add(hat);
        }
        for (int t = 0; t < 2; t++) kingInst[t] = new ModelInstance(models.king[t]);
        playerViews.clear();
    }

    // ------------------------------------------------------------------ image

    @Override
    public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        time += dt;
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(0.43f, 0.68f, 0.86f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        frame.clear();
        poolUsed = 0;
        synchronized (lock) {
            World w = session.world();
            if (w == null) return;
            GameMap m = w.map;
            if (terrain == null || !terrainMapId.equals(m.id + "@" + System.identityHashCode(m))) buildMap(m);
            placeCamera(w);
            frame.add(terrain);
            for (ModelInstance mi : statics) frame.add(mi);
            for (GateView g : gateViews) {
                if (m.gateBroken[g.team]) {
                    frame.add(g.rubble);
                } else {
                    float hp = m.gateHp[g.team] / (float) GameMap.GATE_MAX_HP;
                    Material mat = g.wood.materials.get(0);
                    mat.set(ColorAttribute.createDiffuse(0.45f + 0.55f * hp, 0.45f + 0.55f * hp, 0.45f + 0.55f * hp, 1f));
                    frame.add(g.wood);
                }
            }
            drawKings(w);
            drawPlayers(w);
            drawProjectiles(w);
            computeOverlay(w);
        }
        batch.begin(cam);
        batch.render(frame, env);
        batch.end();
    }

    private void placeCamera(World w) {
        GameMap m = w.map;
        Player me = w.byId(session.localId());
        float tx, ty;
        if (overrideX != null) {
            tx = overrideX;
            ty = overrideY;
            camDist = overrideDist;
        } else if (me != null) {
            tx = me.rx;
            ty = me.ry;
            camDist = 14f;
        } else {
            tx = GameMap.W * T / 2;
            ty = GameMap.H * T / 2;
        }
        if (camX < 0 || overrideX != null) { camX = tx; camY = ty; }
        else {
            float k = 1f - (float) Math.exp(-Gdx.graphics.getDeltaTime() * 10f);
            camX += (tx - camX) * k;
            camY += (ty - camY) * k;
        }
        float gy = groundY(m, camX, camY);
        // Vue plongeante à ~58° : on voit le terrain de haut, les personnages de trois-quarts.
        float pitch = (float) Math.toRadians(58);
        float px = sx(camX), pz = sz(camY);
        cam.position.set(px, gy + camDist * (float) Math.sin(pitch), pz + camDist * (float) Math.cos(pitch));
        cam.up.set(0, 1, 0);
        cam.direction.set(0, 0, -1);
        cam.lookAt(px, gy, pz);
        cam.update();
    }

    private void drawKings(World w) {
        GameMap m = w.map;
        for (King k : w.kings) {
            ModelInstance mi = kingInst[k.team];
            float x, y, lift = 0, scale = 1.3f;
            if (k.state == King.CARRIED) {
                Player c = w.byId(k.carrier);
                if (c == null) continue;
                x = c.rx;
                y = c.ry;
                lift = 0.95f;
                scale = 0.85f;
            } else {
                x = k.rx;
                y = k.ry;
                if (k.state == King.DROPPED) lift = 0.05f + 0.06f * (float) Math.abs(Math.sin(time * 4));
            }
            float gy = groundY(m, x, y) + lift;
            float yaw = k.state == King.HOME ? (float) Math.toDegrees(Math.atan2(m.gateX[k.team] - x, m.gateY[k.team] - y)) : time * 40f;
            if (k.state == King.CARRIED) yaw = 0;
            mi.transform.setToTranslation(sx(x), gy, sz(y)).rotate(Vector3.Y, yaw).scale(scale, scale, scale);
            frame.add(mi);
            if (k.state != King.CARRIED) {
                ModelInstance sh = pooled(models.shadow);
                sh.transform.setToTranslation(sx(x), groundY(m, x, y) + 0.02f, sz(y)).scale(1.3f, 1f, 1.3f);
            }
            for (int i = 0; i < k.armor; i++) {
                ModelInstance pl = pooled(models.armorPlate);
                double a = i * Math.PI * 2 / King.MAX_ARMOR;
                float r = 0.36f * scale;
                pl.transform.setToTranslation(sx(x) + (float) Math.sin(a) * r, gy + 0.42f * scale, sz(y) + (float) Math.cos(a) * r)
                        .rotate(Vector3.Y, (float) Math.toDegrees(a)).scale(scale, scale, scale);
            }
        }
    }

    private void drawPlayers(World w) {
        GameMap m = w.map;
        int me = session.localId();
        for (Iterator<Integer> it = playerViews.keySet().iterator(); it.hasNext(); )
            if (w.byId(it.next()) == null) it.remove();
        for (Player p : w.players) {
            PlayerView v = playerViews.get(p.id);
            if (v == null) {
                v = new PlayerView();
                v.lastX = p.rx;
                v.lastY = p.ry;
                v.shadow = new ModelInstance(models.shadow);
                v.ring = new ModelInstance(models.ring);
                playerViews.put(p.id, v);
            }
            if (v.team != p.team) {
                v.team = p.team;
                v.body = new ModelInstance(models.body[p.team]);
            }
            if (v.cls != p.cls.ordinal()) {
                v.cls = p.cls.ordinal();
                v.hat = new ModelInstance(models.hat[v.cls]);
                v.weapon = new ModelInstance(models.weapon[v.cls]);
            }
            float moved = World.dist(p.rx, p.ry, v.lastX, v.lastY);
            v.lastX = p.rx;
            v.lastY = p.ry;
            v.moving += ((moved > 0.3f ? 1f : 0f) - v.moving) * 0.2f;
            if (!p.alive) continue;

            float x = sx(p.rx), z = sz(p.ry);
            float gy = groundY(m, p.rx, p.ry);
            float bob = v.moving * Math.abs((float) Math.sin(time * 13 + p.id)) * 0.07f;
            // Le modèle regarde vers +Z ; direction monde (dx, dz) = (cos a, sin a) -> lacet = atan2(dx, dz)
            float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(p.angle), Math.sin(p.angle)));

            v.shadow.transform.setToTranslation(x, gy + 0.02f, z);
            frame.add(v.shadow);
            if (p.id == me) {
                v.ring.transform.setToTranslation(x, gy + 0.03f, z);
                frame.add(v.ring);
            }
            v.body.transform.setToTranslation(x, gy + bob, z).rotate(Vector3.Y, yaw);
            Material bm = v.body.materials.get(0);
            if (p.hurtAnim > 0) bm.set(ColorAttribute.createEmissive(0.8f, 0.8f, 0.8f, 1f));
            else bm.remove(ColorAttribute.Emissive);
            frame.add(v.body);
            v.hat.transform.set(v.body.transform).translate(0, 0.9f, 0);
            frame.add(v.hat);
            if (p.carrying < 0) {
                float swing = p.swinging() ? -70f : -10f;
                v.weapon.transform.set(v.body.transform).translate(0.3f, 0.36f, 0.08f).rotate(Vector3.X, swing + 10f);
                frame.add(v.weapon);
            }
            if (p.ore) {
                ModelInstance o = pooled(models.rock);
                o.transform.set(v.body.transform).translate(0, 0.3f, -0.32f).scale(0.35f, 0.35f, 0.35f);
            }
        }
    }

    private void drawProjectiles(World w) {
        GameMap m = w.map;
        float lag = w.renderLag;
        for (Projectile pr : w.projectiles) {
            float x = pr.x + pr.vx * lag, y = pr.y + pr.vy * lag;
            float gy = Math.max(groundY(m, x, y), pr.z * Terrain.LEVEL) + 0.45f;
            Model model = pr.type == Projectile.ARROW ? models.arrow
                    : pr.type == Projectile.FIREBALL ? models.fireball : models.heal;
            ModelInstance mi = pooled(model);
            float yaw = (float) Math.toDegrees(Math.atan2(pr.vx, pr.vy));
            mi.transform.setToTranslation(sx(x), gy, sz(y)).rotate(Vector3.Y, yaw);
        }
        for (float[] b : w.blasts) {
            float f = Math.max(0, b[2] / 0.35f);
            float s = 3.2f * (1.2f - f * 0.6f);
            ModelInstance mi = pooled(models.blast);
            mi.transform.setToTranslation(sx(b[0]), groundY(m, b[0], b[1]) + 0.3f, sz(b[1])).scale(s, s * 0.7f, s);
        }
    }

    /** Données pour l'interface Android dessinée par-dessus (flèches vers les rois, mini-carte). */
    private void computeOverlay(World w) {
        int sw = Gdx.graphics.getWidth(), sh = Gdx.graphics.getHeight();
        for (King k : w.kings) {
            float x = k.state == King.CARRIED ? k.x : k.rx, y = k.state == King.CARRIED ? k.y : k.ry;
            tmp.set(sx(x), groundY(w.map, x, y) + 0.6f, sz(y));
            cam.project(tmp);
            kingScreen[k.team * 3] = tmp.x;
            kingScreen[k.team * 3 + 1] = sh - tmp.y;
            kingScreen[k.team * 3 + 2] = (tmp.x >= 0 && tmp.x <= sw && tmp.y >= 0 && tmp.y <= sh && tmp.z < 1) ? 1 : 0;
        }
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float[][] corners = {{0, 0}, {sw, 0}, {0, sh}, {sw, sh}};
        for (float[] c : corners) {
            Ray r = cam.getPickRay(c[0], c[1]);
            if (Intersector.intersectRayPlane(r, ground, tmp)) {
                minX = Math.min(minX, tmp.x * T);
                maxX = Math.max(maxX, tmp.x * T);
                minY = Math.min(minY, tmp.z * T);
                maxY = Math.max(maxY, tmp.z * T);
            }
        }
        viewBounds[0] = minX;
        viewBounds[1] = minY;
        viewBounds[2] = maxX;
        viewBounds[3] = maxY;
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        batch.dispose();
        models.dispose();
        if (terrainModel != null) terrainModel.dispose();
    }
}
