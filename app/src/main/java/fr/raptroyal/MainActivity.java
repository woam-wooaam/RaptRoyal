package fr.raptroyal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.List;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.net.LanDiscovery;
import fr.raptroyal.net.Net;

/** Menu principal : construit en code, avec la police du jeu et des boutons arrondis. */
public class MainActivity extends Activity {
    static final int BG_TOP = 0xFF2B1B5A, BG_BOTTOM = 0xFF0E2A4F, GOLD = 0xFFFFC94A, CARD = 0xCC1A1238,
            RED = 0xFFE8453C, BLUE = 0xFF3D7FE6, GREEN = 0xFF43A047, INK = 0xFF1E1236;
    static final String[] CAMERA = {"proche", "moyenne", "large"};
    static final String[] DIFFICULTY = {"Facile", "Normal", "Difficile"};

    private SharedPreferences prefs;
    private EditText nameEdit;
    private TextView mapName, mapDesc, teamLabel, diffLabel;
    private ImageView mapPreview;
    private int teamSize, mapIdx, difficulty;
    private final GameMap[] maps = new GameMap[GameMap.BUILT_IN.length];
    private float dp;
    private Typeface font;
    private UpdateManager updater;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("rapt", MODE_PRIVATE);
        updater = new UpdateManager(this);
        dp = getResources().getDisplayMetrics().density;
        try {
            font = Typeface.createFromAsset(getAssets(), "fonts/LilitaOne-Regular.ttf");
        } catch (RuntimeException e) {
            font = Typeface.DEFAULT_BOLD;
        }
        teamSize = prefs.getInt("teamSize", 4);
        mapIdx = Math.max(0, Math.min(GameMap.BUILT_IN.length - 1, prefs.getInt("map", 0)));
        difficulty = Math.max(0, Math.min(2, prefs.getInt("difficulty", 1)));
        for (int i = 0; i < maps.length; i++) {
            try {
                maps[i] = GameMap.load(GameMap.BUILT_IN[i]);
            } catch (RuntimeException ignored) {
            }
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG_TOP, BG_BOTTOM}));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(20), px(14), px(20), px(14));
        scroll.addView(row, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // --- colonne gauche : titre, nom, gros bouton JOUER
        LinearLayout left = column();
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = label("RAPT ROYAL", 46, GOLD);
        title.setShadowLayer(px(4), 0, px(3), 0xFF000000);
        left.addView(title);
        left.addView(label("Enlève le Roi Patate adverse.\nProtège le tien !", 16, 0xFFE0D7FF));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setGravity(Gravity.CENTER);
        nameRow.setPadding(0, px(12), 0, px(4));
        nameRow.addView(label("Ton nom ", 16, 0xFFFFFFFF));
        nameEdit = new EditText(this);
        nameEdit.setSingleLine(true);
        nameEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nameEdit.setText(prefs.getString("name", "Joueur" + (int) (Math.random() * 90 + 10)));
        nameEdit.setTextColor(0xFFFFFFFF);
        nameEdit.setTypeface(font);
        nameEdit.setMinWidth(px(170));
        nameEdit.setBackground(rounded(0x33FFFFFF, 12));
        nameEdit.setPadding(px(12), px(8), px(12), px(8));
        nameRow.addView(nameEdit);
        left.addView(nameRow);
        left.addView(bigButton("JOUER", GOLD, INK, 30, v -> startGame(GameActivity.MODE_SOLO, null, 0)));
        left.addView(bigButton("Jouer à plusieurs (Wi-Fi)", BLUE, 0xFFFFFFFF, 19, v -> showMultiplayer()));
        LinearLayout small = new LinearLayout(this);
        small.setGravity(Gravity.CENTER);
        small.addView(smallButton("Comment jouer", v -> showHelp()));
        small.addView(smallButton("Mises à jour", v -> updater.checkOnline(false)));
        final TextView[] sound = new TextView[1];
        sound[0] = smallButton(prefs.getBoolean("sound", true) ? "Son : oui" : "Son : non", v -> {
            boolean on = !prefs.getBoolean("sound", true);
            prefs.edit().putBoolean("sound", on).apply();
            sound[0].setText(on ? "Son : oui" : "Son : non");
        });
        small.addView(sound[0]);
        left.addView(small);
        final TextView[] camera = new TextView[1];
        camera[0] = smallButton("Caméra : " + CAMERA[prefs.getInt("camera", 0) % CAMERA.length], v -> {
            int next = (prefs.getInt("camera", 0) + 1) % CAMERA.length;
            prefs.edit().putInt("camera", next).apply();
            camera[0].setText("Caméra : " + CAMERA[next]);
        });
        ((LinearLayout.LayoutParams) camera[0].getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        left.addView(camera[0]);
        TextView ver = label("Version " + BuildConfig.VERSION_NAME, 12, 0xFF9E95C7);
        ver.setPadding(0, px(6), 0, 0);
        left.addView(ver);

        // --- colonne droite : carte, difficulté, joueurs
        LinearLayout right = column();
        right.setBackground(rounded(CARD, 22));
        right.setPadding(px(16), px(14), px(16), px(14));
        right.addView(sectionTitle("Carte"));
        mapPreview = new ImageView(this);
        mapPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mapPreview.setAdjustViewBounds(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(300), px(169));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        right.addView(mapPreview, lp);
        LinearLayout mapRow = new LinearLayout(this);
        mapRow.setGravity(Gravity.CENTER_VERTICAL);
        mapRow.addView(arrow("◀", v -> { mapIdx = (mapIdx + maps.length - 1) % maps.length; updateMap(); }));
        mapName = label("", 20, GOLD);
        mapRow.addView(mapName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mapRow.addView(arrow("▶", v -> { mapIdx = (mapIdx + 1) % maps.length; updateMap(); }));
        right.addView(mapRow);
        mapDesc = label("", 13, 0xFFCFC8E8);
        right.addView(mapDesc);
        right.addView(sectionTitle("Difficulté des bots"));
        LinearLayout diffRow = new LinearLayout(this);
        diffRow.setGravity(Gravity.CENTER_VERTICAL);
        diffRow.addView(arrow("◀", v -> { difficulty = Math.max(0, difficulty - 1); updateOptions(); }));
        diffLabel = label("", 18, 0xFFFFFFFF);
        diffRow.addView(diffLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        diffRow.addView(arrow("▶", v -> { difficulty = Math.min(2, difficulty + 1); updateOptions(); }));
        right.addView(diffRow);
        right.addView(sectionTitle("Joueurs par équipe"));
        LinearLayout teamRow = new LinearLayout(this);
        teamRow.setGravity(Gravity.CENTER_VERTICAL);
        teamRow.addView(arrow("−", v -> { teamSize = Math.max(1, teamSize - 1); updateOptions(); }));
        teamLabel = label("", 18, 0xFFFFFFFF);
        teamRow.addView(teamLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        teamRow.addView(arrow("+", v -> { teamSize = Math.min(8, teamSize + 1); updateOptions(); }));
        right.addView(teamRow);

        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rlp.leftMargin = px(18);
        row.addView(right, rlp);

        updateMap();
        updateOptions();
        setContentView(scroll);
        if (savedInstanceState == null) updater.checkOnline(true);
    }

    // ------------------------------------------------------------------ éléments d'interface

    private int px(float v) {
        return (int) (v * dp + 0.5f);
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusDp * dp);
        return d;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView label(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(font);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView sectionTitle(String s) {
        TextView t = label(s, 14, 0xFF9E95C7);
        t.setPadding(0, px(10), 0, px(2));
        return t;
    }

    private TextView bigButton(String s, int bg, int fg, float size, View.OnClickListener l) {
        TextView b = label(s, size, fg);
        GradientDrawable d = rounded(bg, 22);
        d.setStroke(px(3), 0x55000000);
        b.setBackground(d);
        b.setPadding(px(18), px(12), px(18), px(12));
        b.setOnClickListener(l);
        b.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(320), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(10);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        b.setLayoutParams(lp);
        return b;
    }

    private TextView smallButton(String s, View.OnClickListener l) {
        TextView b = label(s, 14, 0xFFFFFFFF);
        b.setBackground(rounded(0x33FFFFFF, 14));
        b.setPadding(px(14), px(8), px(14), px(8));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(px(5), px(12), px(5), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView arrow(String s, View.OnClickListener l) {
        TextView b = label(s, 20, INK);
        b.setBackground(rounded(GOLD, 14));
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(px(44), px(40)));
        return b;
    }

    private void updateMap() {
        prefs.edit().putInt("map", mapIdx).apply();
        GameMap m = maps[mapIdx];
        mapName.setText(m != null ? m.name : GameMap.BUILT_IN[mapIdx]);
        mapDesc.setText(m != null ? m.description : "");
        if (m != null) mapPreview.setImageBitmap(preview(m));
    }

    private void updateOptions() {
        prefs.edit().putInt("teamSize", teamSize).putInt("difficulty", difficulty).apply();
        diffLabel.setText(DIFFICULTY[difficulty]);
        teamLabel.setText(teamSize + (teamSize > 1 ? " (complétés par des bots)" : " (toi contre 1 bot)"));
    }

    /** Aperçu de la carte vu de dessus. */
    private static Bitmap preview(GameMap m) {
        int s = 5;
        Bitmap b = Bitmap.createBitmap(GameMap.W * s, GameMap.H * s, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < GameMap.H; y++)
            for (int x = 0; x < GameMap.W; x++) {
                int c = color(m, x, y);
                for (int dy = 0; dy < s; dy++)
                    for (int dx = 0; dx < s; dx++) b.setPixel(x * s + dx, y * s + dy, c);
            }
        for (int t = 0; t < 2; t++) {
            int kx = (int) (m.kingHomeX[t] / GameMap.T) * s, ky = (int) (m.kingHomeY[t] / GameMap.T) * s;
            for (int dy = -s; dy < 2 * s; dy++)
                for (int dx = -s; dx < 2 * s; dx++)
                    if (kx + dx >= 0 && ky + dy >= 0 && kx + dx < b.getWidth() && ky + dy < b.getHeight()) b.setPixel(kx + dx, ky + dy, GOLD);
        }
        return b;
    }

    private static int color(GameMap m, int x, int y) {
        int h = m.height(x, y);
        switch (m.at(x, y)) {
            case GameMap.WALL: return 0xFF8D879B;
            case GameMap.WATER: return 0xFF3FA0E0;
            case GameMap.SHALLOW: return 0xFF6CC4E8;
            case GameMap.TREE: return 0xFF2E7D32;
            case GameMap.ORE: return 0xFFFFD54F;
            case GameMap.FLOOR_RED: return 0xFFD8B8A0;
            case GameMap.FLOOR_BLUE: return 0xFFA9B8D6;
            case GameMap.BRIDGE: return 0xFFB98450;
            case GameMap.GATE_RED: return RED;
            case GameMap.GATE_BLUE: return BLUE;
            case GameMap.SLOPE: return 0xFFC9B27A;
            case GameMap.FURNITURE: return 0xFF8D5A2B;
            default: {
                int g = Math.min(255, 0xC0 + h * 20);
                return 0xFF000000 | ((0x6A + h * 18) << 16) | (g << 8) | (0x48 + h * 10);
            }
        }
    }

    // ------------------------------------------------------------------ actions

    private String playerName() {
        String n = nameEdit.getText().toString().trim();
        if (n.isEmpty()) n = "Joueur";
        n = Net.clean(n, 16);
        prefs.edit().putString("name", n).apply();
        return n;
    }

    private void startGame(String mode, String ip, int port) {
        Intent i = new Intent(this, GameActivity.class);
        i.putExtra(GameActivity.EXTRA_MODE, mode);
        i.putExtra(GameActivity.EXTRA_NAME, playerName());
        i.putExtra(GameActivity.EXTRA_TEAM_SIZE, teamSize);
        i.putExtra(GameActivity.EXTRA_MAP, GameMap.BUILT_IN[mapIdx]);
        i.putExtra(GameActivity.EXTRA_DIFFICULTY, difficulty);
        if (ip != null) {
            i.putExtra(GameActivity.EXTRA_IP, ip);
            i.putExtra(GameActivity.EXTRA_PORT, port);
        }
        startActivity(i);
    }

    /** Écran « Jouer à plusieurs » : créer une partie ou rejoindre celles trouvées sur le Wi-Fi. */
    private void showMultiplayer() {
        final LanDiscovery disc = new LanDiscovery();
        final WifiManager.MulticastLock lock = acquireMulticastLock();
        String error = null;
        try {
            disc.start();
        } catch (IOException e) {
            error = e.getMessage();
        }
        LinearLayout box = column();
        box.setPadding(px(20), px(16), px(20), px(10));
        box.setBackground(rounded(0xFF1A1238, 0));
        box.addView(label("Tous les téléphones doivent être sur le même Wi-Fi\n(ou sur le partage de connexion de l'un d'eux).", 14, 0xFFCFC8E8));
        final AlertDialog[] dlg = new AlertDialog[1];
        TextView create = bigButton("Créer une partie", GREEN, 0xFFFFFFFF, 20, v -> {
            dlg[0].dismiss();
            startGame(GameActivity.MODE_HOST, null, 0);
        });
        box.addView(create);
        final TextView info = label(error == null ? "Recherche des parties…" : "Recherche automatique indisponible (" + error + ")", 15, GOLD);
        info.setPadding(0, px(14), 0, px(4));
        box.addView(info);
        final LinearLayout list = column();
        box.addView(list);
        final EditText ip = new EditText(this);
        ip.setHint("Sinon : IP affichée chez l'hôte (ex : 192.168.1.20)");
        ip.setSingleLine(true);
        ip.setTextColor(0xFFFFFFFF);
        ip.setHintTextColor(0x88FFFFFF);
        ip.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ip.setText(prefs.getString("lastIp", ""));
        box.addView(ip);
        box.addView(smallButton("Rejoindre cette IP", v -> {
            String s = ip.getText().toString().trim();
            if (s.isEmpty()) {
                Toast.makeText(this, "Saisis l'adresse IP affichée en bas de l'écran de l'hôte", Toast.LENGTH_SHORT).show();
                return;
            }
            int port = Net.GAME_PORT;
            int colon = s.lastIndexOf(':');
            if (colon > 0) {
                try {
                    port = Integer.parseInt(s.substring(colon + 1));
                    s = s.substring(0, colon);
                } catch (NumberFormatException ignored) {
                }
            }
            prefs.edit().putString("lastIp", s).apply();
            dlg[0].dismiss();
            startGame(GameActivity.MODE_JOIN, s, port);
        }));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        dlg[0] = new AlertDialog.Builder(this).setView(sv).setNegativeButton("Fermer", null).create();
        final Handler h = new Handler(Looper.getMainLooper());
        final String[] shownKey = {""};
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                List<LanDiscovery.HostInfo> hosts = disc.list();
                StringBuilder key = new StringBuilder();
                for (LanDiscovery.HostInfo hi : hosts) key.append(hi.key()).append(';');
                if (!key.toString().equals(shownKey[0])) {
                    shownKey[0] = key.toString();
                    list.removeAllViews();
                    for (final LanDiscovery.HostInfo hi : hosts) {
                        boolean same = hi.versionCode == BuildConfig.VERSION_CODE && hi.protocol == Net.PROTOCOL;
                        String txt = "Rejoindre " + hi.name + (hi.mapName.isEmpty() ? "" : " · " + hi.mapName)
                                + " · " + hi.players + " joueur" + (hi.players > 1 ? "s" : "")
                                + (same ? "" : hi.versionCode > BuildConfig.VERSION_CODE ? "\n(version plus récente : mise à jour proposée)" : "\n(version plus ancienne)");
                        list.addView(bigButton(txt, GOLD, INK, 16, v -> {
                            dlg[0].dismiss();
                            startGame(GameActivity.MODE_JOIN, hi.ip, hi.port);
                        }));
                    }
                    info.setText(hosts.isEmpty() ? "Recherche des parties…" : "Parties trouvées :");
                }
                h.postDelayed(this, 700);
            }
        };
        dlg[0].setOnDismissListener(di -> {
            h.removeCallbacks(refresh);
            disc.stop();
            if (lock != null && lock.isHeld()) lock.release();
        });
        dlg[0].show();
        h.post(refresh);
    }

    private WifiManager.MulticastLock acquireMulticastLock() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            WifiManager.MulticastLock l = wm.createMulticastLock("rapt-discovery");
            l.setReferenceCounted(false);
            l.acquire();
            return l;
        } catch (Exception e) {
            return null;
        }
    }

    private void showHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Comment jouer")
                .setMessage("BUT : entre dans le château ennemi, attrape son Roi Patate et rapporte-le sur ton trône. "
                        + "3 rois livrés = victoire. Suis la balise lumineuse : elle montre toujours quoi faire.\n\n"
                        + "• Pouce gauche : bouger.\n"
                        + "• Bouton rouge : attaquer la cible entourée de rouge (visée automatique). "
                        + "Glisse depuis le bouton pour viser toi-même.\n"
                        + "• Bouton bleu : ROULADE. Tu es intouchable pendant la roulade : parfait pour fuir.\n"
                        + "• Zone rouge au sol devant un ennemi = il va frapper : écarte-toi !\n"
                        + "• SAISIR apparaît quand le roi ennemi est à portée.\n\n"
                        + "CLASSES : reste un instant sur un socle dans ton château.\n"
                        + "• Guerrier : solide, gros coups.\n• Archer : tire de loin.\n• Mage : boule de feu à zone.\n"
                        + "• Soigneur : ses tirs soignent les alliés.\n"
                        + "• Ouvrier : casse les portes, répare la tienne puis la renforce (ferrée, blindée), extrait du minerai pour blinder ton roi "
                        + "(plus il est blindé, plus son voleur est lent).\n\n"
                        + "Ton roi est à terre ? Reste 3 secondes près de lui, sans ennemi autour, pour le sauver.\n\n"
                        + "RELIEF : on monte par les pentes ; tirer d'en haut porte plus loin. "
                        + "L'eau profonde ne se traverse que par les ponts.\n\n"
                        + "CRÉDITS : modèles 3D des personnages et décors KayKit par Kay Lousberg (licence CC0), "
                        + "police Lilita One (licence SIL OFL). Licences complètes dans le dossier assets/licences.")
                .setPositiveButton("OK", null)
                .setNeutralButton("Revoir le tutoriel", (d, w) -> prefs.edit().putBoolean("tutoV2", false).apply())
                .show();
    }
}
