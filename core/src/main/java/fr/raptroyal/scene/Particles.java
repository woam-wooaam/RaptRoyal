package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

import java.util.ArrayList;
import java.util.List;

/** Petites particules 3D (étincelles, poussière, éclats...) : effets « qui en jettent », peu coûteux. */
final class Particles {
    static final int MAX = 360;

    private static final class P {
        float x, y, z, vx, vy, vz, life, max, size, grow, gravity, spin;
        Color color = new Color();
        boolean flat;
        ModelInstance inst;
    }

    private final List<P> alive = new ArrayList<>();
    private final List<P> free = new ArrayList<>();
    private final Model cube, disc;

    Particles(Model cube, Model disc) {
        this.cube = cube;
        this.disc = disc;
    }

    /** Ajoute une particule ; position et vitesse en unités 3D (1 = une case). */
    void spawn(float x, float y, float z, float vx, float vy, float vz, float life, float size, Color c,
               float gravity, float grow, boolean flat) {
        if (alive.size() >= MAX) return;
        P p = free.isEmpty() ? new P() : free.remove(free.size() - 1);
        p.x = x; p.y = y; p.z = z; p.vx = vx; p.vy = vy; p.vz = vz;
        p.life = p.max = life;
        p.size = size;
        p.grow = grow;
        p.gravity = gravity;
        p.spin = MathUtils.random(360f);
        p.color.set(c);
        p.flat = flat;
        Model want = flat ? disc : cube;
        if (p.inst == null || p.inst.model != want) {
            p.inst = new ModelInstance(want);
            p.inst.materials.get(0).set(new BlendingAttribute(1f));
        }
        alive.add(p);
    }

    /** Gerbe d'éclats autour d'un point. */
    void burst(float x, float y, float z, int n, Color c, float speed, float life, float size, float gravity) {
        for (int i = 0; i < n; i++) {
            float a = MathUtils.random(MathUtils.PI2);
            float s = speed * MathUtils.random(0.5f, 1f);
            spawn(x, y, z, MathUtils.cos(a) * s, MathUtils.random(0.4f, 1.2f) * speed, MathUtils.sin(a) * s,
                    life * MathUtils.random(0.7f, 1.1f), size * MathUtils.random(0.7f, 1.2f), c, gravity, -0.5f, false);
        }
    }

    void update(float dt, Array<ModelInstance> out) {
        for (int i = alive.size() - 1; i >= 0; i--) {
            P p = alive.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                alive.remove(i);
                free.add(p);
                continue;
            }
            p.vy -= p.gravity * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            float f = p.life / p.max;
            float s = Math.max(0.01f, p.size * (1f + p.grow * (1f - f)));
            p.inst.transform.setToTranslation(p.x, p.y, p.z).rotate(Vector3.Y, p.spin + (1f - f) * 200f);
            if (p.flat) p.inst.transform.scale(s, 1f, s);
            else p.inst.transform.scale(s, s, s);
            p.inst.materials.get(0).set(ColorAttribute.createDiffuse(p.color));
            ((BlendingAttribute) p.inst.materials.get(0).get(BlendingAttribute.Type)).opacity = Math.min(1f, f * 2f) * p.color.a;
            out.add(p.inst);
        }
    }
}
