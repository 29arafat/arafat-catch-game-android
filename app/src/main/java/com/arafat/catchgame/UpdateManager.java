package com.arafat.catchgame;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Self-update from GitHub: reads version.json from the repository's main
 * branch, and if it advertises a newer versionCode, downloads the APK with
 * DownloadManager and opens the system installer so the user only has to
 * tap Install. Fails gracefully (e.g. while the repository is private,
 * version.json is not publicly readable and the check reports that).
 */
public final class UpdateManager {
    private static final String VERSION_URL =
            "https://raw.githubusercontent.com/29arafat/arafat-catch-game-android/main/version.json";
    private static final String DEFAULT_APK_URL =
            "https://github.com/29arafat/arafat-catch-game-android/releases/download/latest-apk/ArafatCatchGame.apk";

    private static Uri pendingInstallUri;
    private static boolean downloadReceiverRegistered;

    private UpdateManager() {
    }

    public static int currentVersionCode(Context context) {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return (int) info.getLongVersionCode();
            }
            return info.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String currentVersionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "?" : info.versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /**
     * Checks for a newer version. When manual is false the check is silent
     * unless an update exists; when true, every outcome is reported.
     */
    public static void checkForUpdate(final Activity activity, final boolean manual) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String error = null;
            int remoteCode = -1;
            String remoteName = "";
            String apkUrl = DEFAULT_APK_URL;
            String notes = "";
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(VERSION_URL).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Cache-Control", "no-cache");
                int status = conn.getResponseCode();
                if (status != HttpURLConnection.HTTP_OK) {
                    error = "Server replied " + status
                            + (status == 404
                            ? " (update file not reachable \u2014 the repository may still be private)"
                            : "");
                } else {
                    StringBuilder body = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                            conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            body.append(line);
                        }
                    }
                    JSONObject json = new JSONObject(body.toString());
                    remoteCode = json.optInt("versionCode", -1);
                    remoteName = json.optString("versionName", "");
                    apkUrl = json.optString("apkUrl", DEFAULT_APK_URL);
                    notes = json.optString("notes", "");
                    if (remoteCode < 0) {
                        error = "Update file did not contain a version.";
                    }
                }
                conn.disconnect();
            } catch (Exception e) {
                error = "Could not reach the update server. Check your internet connection.";
            }

            final String finalError = error;
            final int finalRemoteCode = remoteCode;
            final String finalRemoteName = remoteName;
            final String finalApkUrl = apkUrl;
            final String finalNotes = notes;
            main.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                int current = currentVersionCode(activity);
                if (finalError != null) {
                    if (manual) {
                        showMessage(activity, "Update check failed", finalError);
                    }
                } else if (finalRemoteCode > current) {
                    promptUpdate(activity, finalRemoteName, finalNotes, finalApkUrl);
                } else if (manual) {
                    showMessage(activity, "You are up to date",
                            "Version " + currentVersionName(activity)
                                    + " is the latest version.");
                }
            });
        }).start();
    }

    private static void promptUpdate(final Activity activity, String versionName,
                                     String notes, final String apkUrl) {
        String message = "A new version"
                + (versionName.isEmpty() ? "" : " (" + versionName + ")")
                + " is available."
                + (notes.isEmpty() ? "" : "\n\n" + notes)
                + "\n\nDownload and install it now?";
        new AlertDialog.Builder(activity)
                .setTitle("Update available")
                .setMessage(message)
                .setPositiveButton("Update now", (dialog, which) -> downloadAndInstall(activity, apkUrl))
                .setNegativeButton("Later", null)
                .show();
    }

    private static void downloadAndInstall(Activity activity, String apkUrl) {
        try {
            DownloadManager manager = (DownloadManager)
                    activity.getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager == null) {
                showMessage(activity, "Update failed", "Download service is not available.");
                return;
            }
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(apkUrl));
            request.setTitle("Arafat Game Center update");
            request.setDescription("Downloading the latest version");
            request.setMimeType("application/vnd.android.package-archive");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(activity,
                    Environment.DIRECTORY_DOWNLOADS, "ArafatCatchGame-update.apk");
            final long downloadId = manager.enqueue(request);
            Toast.makeText(activity, "Downloading update\u2026", Toast.LENGTH_LONG).show();
            registerDownloadReceiver(activity.getApplicationContext(), downloadId);
        } catch (Exception e) {
            showMessage(activity, "Update failed",
                    "The download could not be started. You can also download the APK "
                            + "manually from the GitHub release page.");
        }
    }

    private static void registerDownloadReceiver(final Context appContext, final long downloadId) {
        if (downloadReceiverRegistered) {
            return;
        }
        downloadReceiverRegistered = true;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long finishedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (finishedId != downloadId) {
                    return;
                }
                try {
                    appContext.unregisterReceiver(this);
                } catch (Exception ignored) {
                    // Already unregistered.
                }
                downloadReceiverRegistered = false;

                DownloadManager manager = (DownloadManager)
                        appContext.getSystemService(Context.DOWNLOAD_SERVICE);
                if (manager == null) {
                    return;
                }
                int status = DownloadManager.STATUS_FAILED;
                Cursor cursor = manager.query(
                        new DownloadManager.Query().setFilterById(downloadId));
                if (cursor != null) {
                    if (cursor.moveToFirst()) {
                        status = cursor.getInt(cursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_STATUS));
                    }
                    cursor.close();
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    Uri uri = manager.getUriForDownloadedFile(downloadId);
                    if (uri != null) {
                        pendingInstallUri = uri;
                        launchInstall(appContext, uri);
                        return;
                    }
                }
                Toast.makeText(appContext,
                        "Update download failed. Please try again from Settings.",
                        Toast.LENGTH_LONG).show();
            }
        };
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            appContext.registerReceiver(receiver, filter);
        }
    }

    /**
     * Called from the activity's onResume: if an install was waiting for the
     * "install unknown apps" permission, retry it once permission is granted.
     */
    public static void onResume(Activity activity) {
        if (pendingInstallUri != null && canInstall(activity)) {
            Uri uri = pendingInstallUri;
            pendingInstallUri = null;
            launchInstall(activity, uri);
        }
    }

    private static boolean canInstall(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return context.getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    private static void launchInstall(Context context, Uri apkUri) {
        if (!canInstall(context)) {
            pendingInstallUri = apkUri;
            Toast.makeText(context,
                    "Allow \"Install unknown apps\" for this game, then come back \u2014 "
                            + "the update will install automatically.",
                    Toast.LENGTH_LONG).show();
            try {
                Intent settings = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + context.getPackageName()));
                settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(settings);
            } catch (Exception e) {
                Toast.makeText(context,
                        "Open Settings > Apps > Arafat Game Center > Install unknown apps "
                                + "and allow it, then check for updates again.",
                        Toast.LENGTH_LONG).show();
            }
            return;
        }
        pendingInstallUri = null;
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(install);
        } catch (Exception e) {
            Toast.makeText(context,
                    "Could not open the installer. The downloaded APK is in the "
                            + "app's Downloads folder.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private static void showMessage(Activity activity, String title, String message) {
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }
}
