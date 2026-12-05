package fr.raptroyal;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Mises à jour de l'application :
 *  - en ligne : lit un manifeste JSON (publié par GitHub Actions avec chaque version) ;
 *  - en LAN : télécharge l'APK servi par l'hôte de la partie.
 * L'installation passe par PackageInstaller ; Android refuse toute mise à jour qui ne serait pas
 * signée avec la même clé que l'application installée.
 */
final class UpdateManager {
    interface Progress {
        void on(int percent);
    }

    private final Activity act;

    UpdateManager(Activity act) {
        this.act = act;
    }

    static boolean onlineConfigured() {
        return BuildConfig.UPDATE_URL.startsWith("https://") && !BuildConfig.UPDATE_URL.contains("VOTRE_PSEUDO");
    }

    void checkOnline(final boolean silent) {
        if (!onlineConfigured()) {
            if (!silent) alert("Mises à jour en ligne", "Cette version a été compilée sans adresse de mise à jour. "
                    + "Compilez-la avec GitHub Actions (voir README) pour activer les mises à jour automatiques.\n\n"
                    + "La mise à jour par le Wi-Fi depuis l'hôte d'une partie fonctionne dans tous les cas.");
            return;
        }
        if (!silent) toast("Recherche de mise à jour…");
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject(httpGet(BuildConfig.UPDATE_URL));
                final int vc = o.getInt("versionCode");
                final String vn = o.optString("versionName", String.valueOf(vc));
                final String url = o.getString("apkUrl");
                final String notes = o.optString("notes", "");
                act.runOnUiThread(() -> {
                    if (act.isFinishing()) return;
                    if (vc > BuildConfig.VERSION_CODE) offer(vn, notes, url);
                    else if (!silent) toast("Vous avez la dernière version (" + BuildConfig.VERSION_NAME + ")");
                });
            } catch (Exception e) {
                if (!silent) act.runOnUiThread(() -> toast("Vérification impossible : " + e.getMessage()));
            }
        }, "update-check").start();
    }

    private void offer(String vn, String notes, final String url) {
        new AlertDialog.Builder(act)
                .setTitle("Mise à jour disponible")
                .setMessage("Version " + vn + " disponible (vous avez la " + BuildConfig.VERSION_NAME + ")."
                        + (notes.isEmpty() ? "" : "\n\n" + notes))
                .setPositiveButton("Installer", (d, w) -> downloadAndInstall(url, null))
                .setNegativeButton("Plus tard", null)
                .show();
    }

    /** Télécharge l'APK puis lance l'installation. afterCommit (facultatif) est appelé ensuite. */
    void downloadAndInstall(final String url, final Runnable afterCommit) {
        if (Build.VERSION.SDK_INT >= 26 && !act.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(act)
                    .setTitle("Autorisation requise")
                    .setMessage("Pour installer les mises à jour, autorisez « Rapt Royal » à installer des applications, "
                            + "puis revenez et relancez la mise à jour.")
                    .setPositiveButton("Ouvrir les réglages", (d, w) -> act.startActivity(new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.getPackageName()))))
                    .setNegativeButton("Annuler", null)
                    .show();
            return;
        }
        final TextView msg = new TextView(act);
        int pad = (int) (24 * act.getResources().getDisplayMetrics().density);
        msg.setPadding(pad, pad, pad, pad);
        msg.setTextSize(16);
        msg.setText("Téléchargement… 0 %");
        final AlertDialog dlg = new AlertDialog.Builder(act).setTitle("Mise à jour").setView(msg).setCancelable(false).create();
        dlg.show();
        new Thread(() -> {
            try {
                File f = new File(act.getCacheDir(), "update.apk");
                download(url, f, pct -> act.runOnUiThread(() -> msg.setText("Téléchargement… " + pct + " %")));
                checkApk(f);
                act.runOnUiThread(() -> msg.setText("Installation…"));
                install(act, f);
                act.runOnUiThread(() -> {
                    dlg.dismiss();
                    if (afterCommit != null) afterCommit.run();
                });
            } catch (Exception e) {
                act.runOnUiThread(() -> {
                    dlg.dismiss();
                    alert("Échec de la mise à jour", String.valueOf(e.getMessage()));
                });
            }
        }, "update-download").start();
    }

    @SuppressWarnings("deprecation")
    private void checkApk(File f) throws IOException {
        PackageInfo info = act.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(), 0);
        if (info == null) throw new IOException("Le fichier téléchargé n'est pas un APK valide.");
        if (!act.getPackageName().equals(info.packageName))
            throw new IOException("APK d'une autre application (" + info.packageName + ").");
        if (info.versionCode <= BuildConfig.VERSION_CODE)
            throw new IOException("Cet APK n'est pas plus récent (version " + info.versionName + ").");
    }

    static String httpGet(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "RaptRoyal/" + BuildConfig.VERSION_NAME);
        int code = c.getResponseCode();
        if (code != 200) {
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        return c;
    }

    static void download(String url, File dest, Progress progress) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(dest)) {
            long total = c.getContentLengthLong(), done = 0;
            int lastPct = -1;
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int pct = (int) (done * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        progress.on(pct);
                    }
                }
            }
        } finally {
            c.disconnect();
        }
    }

    static void install(Context ctx, File apk) throws IOException {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        int sessionId = pi.createSession(params);
        PackageInstaller.Session session = pi.openSession(sessionId);
        try {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
            Intent intent = new Intent(ctx, InstallResultReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pending = PendingIntent.getBroadcast(ctx, sessionId, intent, flags);
            session.commit(pending.getIntentSender());
        } catch (IOException | RuntimeException e) {
            session.abandon();
            throw e;
        } finally {
            session.close();
        }
    }

    private void toast(String s) {
        Toast.makeText(act, s, Toast.LENGTH_SHORT).show();
    }

    private void alert(String title, String msg) {
        if (act.isFinishing()) return;
        new AlertDialog.Builder(act).setTitle(title).setMessage(msg).setPositiveButton("OK", null).show();
    }
}
