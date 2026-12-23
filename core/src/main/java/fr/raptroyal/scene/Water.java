package fr.raptroyal.scene;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;

import fr.raptroyal.game.GameMap;

/**
 * Surface de l'eau : transparente près des bords, bleu profond au large, reflets mouvants et
 * écume le long des berges. Dessinée après la scène, qui reste visible au travers.
 */
final class Water implements Disposable {
    private static final int SUB = 4; // subdivisions par case, pour des transitions douces
    private static final String VERT = ""
            + "attribute vec3 a_position;\n"
            + "attribute vec2 a_data;\n" // x : distance à la berge, y : profondeur (0 à 1)
            + "uniform mat4 u_pv;\n"
            + "varying vec2 v_world;\n"
            + "varying vec2 v_data;\n"
            + "void main() {\n"
            + "  v_world = a_position.xz;\n"
            + "  v_data = a_data;\n"
            + "  gl_Position = u_pv * vec4(a_position, 1.0);\n"
            + "}\n";
    private static final String FRAG = ""
            + "#ifdef GL_ES\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n#endif\n"
            + "uniform sampler2D u_tex;\n"
            + "uniform vec4 u_scroll;\n"  // défilement des deux couches de reflets
            + "uniform float u_phase;\n"  // avancée des vaguelettes d'écume
            + "varying vec2 v_world;\n"
            + "varying vec2 v_data;\n"
            + "void main() {\n"
            + "  float wob = texture2D(u_tex, v_world * 0.125 + u_scroll.zw).g - 0.5;\n"
            + "  vec2 p = v_world + wob * 0.55;\n"
            + "  float c1 = texture2D(u_tex, p * 0.25 + u_scroll.xy).r;\n"
            + "  float c2 = texture2D(u_tex, p * 0.25 - u_scroll.yx).b;\n"
            + "  float deep = v_data.y;\n"
            + "  vec3 col = mix(vec3(0.24, 0.80, 0.90), vec3(0.09, 0.44, 0.79), deep);\n"
            + "  col += wob * 0.14;\n"
            + "  float net = smoothstep(0.35, 0.9, c1 * 0.75 + c2 * 0.45);\n"
            + "  float spark = smoothstep(0.55, 0.95, c1 * c2 * 1.6);\n"
            + "  col += vec3(0.32, 0.36, 0.33) * net * (1.0 - 0.45 * deep) + vec3(0.6) * spark;\n"
            + "  float shore = v_data.x + wob * 0.3;\n"
            + "  float edge = 1.0 - smoothstep(0.05, 0.13, shore);\n"
            + "  float wave = smoothstep(0.72, 0.95, sin(shore * 15.0 + u_phase)) * (1.0 - smoothstep(0.12, 0.62, shore));\n"
            + "  float foam = clamp(edge + wave * 0.8, 0.0, 1.0);\n"
            + "  col = mix(col, vec3(0.97, 1.0, 1.0), foam);\n"
            + "  float alpha = mix(0.6, 0.92, deep) + net * 0.2;\n"
            + "  gl_FragColor = vec4(col, clamp(max(alpha, foam * 0.92), 0.0, 1.0));\n"
            + "}\n";

    private final ShaderProgram shader;
    private final Texture tex;
    private final Mesh mesh;

    Water(GameMap m) {
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) Gdx.app.error("Water", "ERREUR shader eau : " + shader.getLog());
        tex = new Texture(Gdx.files.internal("textures/water.png"), true);
        tex.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        tex.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        FloatArray v = new FloatArray();
        ShortArray idx = new ShortArray();
        for (int y = 0; y < GameMap.H; y++)
            for (int x = 0; x < GameMap.W; x++) {
                if (!Terrain.isWater(m.at(x, y))) continue;
                int first = v.size / 5;
                float h = m.height(x, y) * Terrain.LEVEL - Terrain.SURFACE_D;
                for (int j = 0; j <= SUB; j++)
                    for (int i = 0; i <= SUB; i++) {
                        float px = x + i / (float) SUB, pz = y + j / (float) SUB;
                        float deep = MathUtils.clamp(distance(m, px, pz, true) / 1.3f, 0f, 1f);
                        v.addAll(px, h, pz, distance(m, px, pz, false));
                        v.add(deep * deep * (3 - 2 * deep));
                    }
                for (int j = 0; j < SUB; j++)
                    for (int i = 0; i < SUB; i++) {
                        int a = first + j * (SUB + 1) + i, d = a + SUB + 1;
                        idx.addAll((short) a, (short) d, (short) (a + 1));
                        idx.addAll((short) (a + 1), (short) d, (short) (d + 1));
                    }
            }
        if (idx.size == 0) {
            mesh = null;
            return;
        }
        mesh = new Mesh(true, v.size / 5, idx.size, new VertexAttribute(Usage.Position, 3, "a_position"),
                new VertexAttribute(Usage.Generic, 2, "a_data"));
        mesh.setVertices(v.items, 0, v.size);
        mesh.setIndices(idx.items, 0, idx.size);
    }

    /** Distance (en cases, 2 au plus) à la terre ferme, ou aux zones non profondes si deepOnly. */
    private static float distance(GameMap m, float px, float pz, boolean deepOnly) {
        float best = 2f;
        int cx = (int) Math.floor(px), cz = (int) Math.floor(pz);
        for (int z = cz - 2; z <= cz + 2; z++)
            for (int x = cx - 2; x <= cx + 2; x++) {
                byte t = m.at(x, z);
                if (deepOnly ? t == GameMap.WATER || t == GameMap.BRIDGE : Terrain.isWater(t)) continue;
                float dx = Math.max(0, Math.max(x - px, px - x - 1)), dz = Math.max(0, Math.max(z - pz, pz - z - 1));
                best = Math.min(best, (float) Math.sqrt(dx * dx + dz * dz));
            }
        return best;
    }

    void render(Camera cam, float time) {
        if (mesh == null || !shader.isCompiled()) return;
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shader.bind();
        tex.bind(0);
        shader.setUniformi("u_tex", 0);
        shader.setUniformMatrix("u_pv", cam.combined);
        shader.setUniformf("u_scroll", time * 0.021f % 1f, time * 0.013f % 1f, time * 0.017f % 1f, time * 0.03f % 1f);
        shader.setUniformf("u_phase", time * 1.7f % MathUtils.PI2);
        mesh.render(shader, GL20.GL_TRIANGLES);
        Gdx.gl.glDepthMask(true);
    }

    @Override
    public void dispose() {
        shader.dispose();
        tex.dispose();
        if (mesh != null) mesh.dispose();
    }
}
