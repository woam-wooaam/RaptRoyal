package fr.raptroyal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.List;

import fr.raptroyal.game.GameMap;
import fr.raptroyal.net.LanDiscovery;
import fr.raptroyal.net.Net;

/** Menu principal construit en code (pas de fichiers de mise en page). */
public class MainActivity extends Activity {
    static final int BG = 0xFF1B1530, GOLD = 0xFFFFC94A, CARD = 0xFF2A2245;

    private SharedPreferences prefs;
    private EditText nameEdit;
    private Button botsBtn, mapBtn;
    private int teamSize, mapIdx;
    private final String[] mapNames = new String[GameMap.BUILT_IN.length];
    private float dp;
    private UpdateManager updater;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("rapt", MODE_PRIVATE);
        updater = new UpdateManager(this);
        teamSize = prefs.getInt("teamSize", 4);
        mapIdx = Math.max(0, Math.min(GameMap.BUILT_IN.length - 1, prefs.getInt("map", 0)));
        for (int i = 0; i < mapNames.length; i++) {
            try {
                mapNames[i] = GameMap.load(GameMap.BUILT_IN[i]).name;
            } catch (RuntimeException e) {
                mapNames[i] = GameMap.BUILT_IN[i];
            }
        }
        dp = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = px(20);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = label("RAPT ROYAL", 40, GOLD);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);
        col.addView(label("Enlevez le Roi Patate adverse, protégez le vôtre !", 15, 0xFFE0D7FF));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, px(14), 0, px(6));
        TextView nl = label("Votre nom :", 15, 0xFFFFFFFF);
        row.addView(nl);
        nameEdit = new EditText(this);
        nameEdit.setSingleLine(true);
        nameEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nameEdit.setText(prefs.getString("name", "Joueur" + (int) (Math.random() * 90 + 10)));
        nameEdit.setTextColor(0xFFFFFFFF);
        nameEdit.setMinWidth(px(180));
        row.addView(nameEdit);
        col.addView(row);

        col.addView(button("⚔  Partie solo (contre les bots)", v -> startGame(GameActivity.MODE_SOLO, null, 0)));
        col.addView(button("📡  Créer une partie LAN (Wi-Fi)", v -> startGame(GameActivity.MODE_HOST, null, 0)));
        col.addView(button("🔍  Rejoindre une partie LAN", v -> showJoinDialog()));
        botsBtn = button("", v -> {
            teamSize = teamSize >= 8 ? 1 : teamSize + 1;
            prefs.edit().putInt("teamSize", teamSize).apply();
            updateBotsLabel();
        });
        updateBotsLabel();
        col.addView(botsBtn);
        mapBtn = button("", v -> {
            mapIdx = (mapIdx + 1) % GameMap.BUILT_IN.length;
            prefs.edit().putInt("map", mapIdx).apply();
            updateMapLabel();
        });
        updateMapLabel();
        col.addView(mapBtn);
        col.addView(button("⬇  Mises à jour", v -> updater.checkOnline(false)));
        col.addView(button("❓  Comment jouer", v -> showHelp()));

        TextView ver = label("Version " + BuildConfig.VERSION_NAME + " (code " + BuildConfig.VERSION_CODE + ")", 12, 0xFF9E95C7);
        ver.setPadding(0, px(14), 0, 0);
        col.addView(ver);

        setContentView(scroll);
        if (savedInstanceState == null) updater.checkOnline(true);
    }

    private int px(float v) {
        return (int) (v * dp + 0.5f);
    }

    private TextView label(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private Button button(String s, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(360), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void updateBotsLabel() {
        botsBtn.setText("👥  Joueurs par équipe (complétés par des bots) : " + teamSize);
    }

    private void updateMapLabel() {
        mapBtn.setText("🗺  Carte : " + mapNames[mapIdx]);
    }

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
        if (ip != null) {
            i.putExtra(GameActivity.EXTRA_IP, ip);
            i.putExtra(GameActivity.EXTRA_PORT, port);
        }
        startActivity(i);
    }

    private void showJoinDialog() {
        final LanDiscovery disc = new LanDiscovery();
        final WifiManager.MulticastLock lock = acquireMulticastLock();
        String error = null;
        try {
            disc.start();
        } catch (IOException e) {
            error = e.getMessage();
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = px(18);
        box.setPadding(pad, px(8), pad, 0);
        final TextView info = new TextView(this);
        info.setTextSize(15);
        info.setText(error == null ? "Recherche de parties sur le Wi-Fi…" : "Recherche automatique indisponible (" + error + ")");
        box.addView(info);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        box.addView(list);
        final EditText ip = new EditText(this);
        ip.setHint("ou IP de l'hôte (ex : 192.168.1.20)");
        ip.setSingleLine(true);
        ip.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ip.setText(prefs.getString("lastIp", ""));
        box.addView(ip);

        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Rejoindre une partie")
                .setView(box)
                .setPositiveButton("Connexion par IP", null)
                .setNegativeButton("Annuler", null)
                .create();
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
                        Button b = new Button(MainActivity.this);
                        b.setAllCaps(false);
                        boolean same = hi.versionCode == BuildConfig.VERSION_CODE && hi.protocol == Net.PROTOCOL;
                        b.setText("Partie de " + hi.name + (hi.mapName.isEmpty() ? "" : " · " + hi.mapName)
                                + " · " + hi.players + "/" + hi.max + " joueurs · v" + hi.versionName
                                + (same ? "" : hi.versionCode > BuildConfig.VERSION_CODE ? "  (plus récente : MAJ proposée)" : "  (version plus ancienne)"));
                        b.setOnClickListener(v -> {
                            d.dismiss();
                            startGame(GameActivity.MODE_JOIN, hi.ip, hi.port);
                        });
                        list.addView(b);
                    }
                    if (!hosts.isEmpty()) info.setText("Parties trouvées :");
                }
                h.postDelayed(this, 700);
            }
        };
        d.setOnShowListener(di -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String s = ip.getText().toString().trim();
            if (s.isEmpty()) {
                Toast.makeText(this, "Saisissez l'adresse IP affichée sur l'écran de l'hôte", Toast.LENGTH_SHORT).show();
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
            d.dismiss();
            startGame(GameActivity.MODE_JOIN, s, port);
        }));
        d.setOnDismissListener(di -> {
            h.removeCallbacks(refresh);
            disc.stop();
            if (lock != null && lock.isHeld()) lock.release();
        });
        d.show();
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
                .setMessage("BUT : enlever le Roi Patate de l'équipe adverse et le porter jusqu'à votre trône. "
                        + "3 livraisons = victoire (ou le meilleur score au bout de 8 minutes).\n\n"
                        + "• Pouce gauche : se déplacer.\n"
                        + "• Pouce droit : viser en glissant et attaquer. Un simple appui vise l'ennemi le plus proche.\n"
                        + "• SAISIR : enlever le roi ennemi quand vous êtes dessus (le bouton clignote), ou le lâcher.\n\n"
                        + "CLASSES : marchez sur un chapeau dans votre château.\n"
                        + "• Guerrier : costaud, épée.\n• Archer : tir à distance.\n• Mage : boule de feu à zone.\n"
                        + "• Soigneur : ses tirs soignent les alliés.\n"
                        + "• Ouvrier : casse les portes, répare la vôtre, extrait du minerai (4 coups sur un rocher doré) "
                        + "à rapporter au trône pour blinder votre roi : plus il est blindé, plus son porteur est lent.\n\n"
                        + "La porte ennemie bloque l'entrée : détruisez-la ! Une porte détruite reste ouverte "
                        + "tant qu'un ouvrier ne l'a pas entièrement réparée.\n\n"
                        + "Si votre roi tombe par terre, touchez-le pour le renvoyer au château.\n\n"
                        + "RELIEF : on ne grimpe pas une falaise, il faut passer par les pentes. Tirer depuis "
                        + "les hauteurs porte plus loin, et les collines bloquent les tirs venus d'en bas. "
                        + "L'eau peu profonde ralentit, l'eau profonde ne se traverse que par les ponts.\n\n"
                        + "LAN : tous les appareils sur le même Wi-Fi (ou sur le point d'accès de l'hôte). "
                        + "Si un joueur a une version plus ancienne, il peut télécharger celle de l'hôte directement.")
                .setPositiveButton("OK", null)
                .show();
    }
}
