package com.takoyune;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;

public class NoticeActivity extends Activity {

    private CountDownLatch serverReady = new CountDownLatch(1);
    private volatile Throwable serverError = null;
    private AlertDialog activeDialog = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        View root = new View(this);
        root.setBackgroundColor(Color.parseColor("#121218"));
        setContentView(root);

        startLocalServerAsync();
        showNoticeDialog();
    }

    private void startLocalServerAsync() {
        serverError = null;
        serverReady = new CountDownLatch(1);
        final Context appCtx = getApplicationContext();
        final File filesDir = appCtx.getFilesDir();
        final File extDir = appCtx.getExternalFilesDir(null);
        final File logDir = new File(extDir != null ? extDir : filesDir, "logs");
        final String deviceInfo = Build.MANUFACTURER + " " + Build.MODEL
            + " | Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")";
        final CountDownLatch latch = serverReady;

        new Thread(() -> {
            try {
                LocalServer.ensureStarted(
                    relPath -> appCtx.getAssets().open("takoyune_server/" + relPath),
                    filesDir,
                    logDir,
                    deviceInfo
                );
            } catch (Throwable t) {
                serverError = t;
            } finally {
                latch.countDown();
            }
        }, "TakoYune-ServerInit").start();
    }

    private void showNoticeDialog() {
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Notice \u2014 TakoYune")
            .setMessage(
                "This application is 100% FREE.\n" +
                "If you paid for this APK, you got scammed!\n\n" +
                "Standalone Local Private Server (v1.0.82)\n" +
                "Made by TakoYune"
            )
            .setCancelable(false)
            .setPositiveButton("Continue", (dialog, which) -> awaitServerAndLaunch())
            .setNeutralButton("Tools", (dialog, which) -> showQuestToolsMenu())
            .show();
    }

    private void showQuestToolsMenu() {
        final String[] options = new String[] {
            "Reset All (Main Quest + Episodes)",
            "Reset Episodes Only (Keep Stages)",
            "Clear All Quests & Episodes (Unlock-All)",
            "Save Log to Downloads",
            "Share Log",
            "Clear Log"
        };
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Tools \u2014 Quest & Logs")
            .setItems(options, (dialog, which) -> {
                if (which == 0) confirmResetAll();
                else if (which == 1) confirmResetEpisodesOnly();
                else if (which == 2) confirmClearAll();
                else if (which == 3) saveLogToDownloads();
                else if (which == 4) shareServerLog();
                else clearServerLog();
            })
            .setNegativeButton("Back", (dialog, which) -> showNoticeDialog())
            .setCancelable(false)
            .show();
    }

    private void saveLogToDownloads() {
        final CountDownLatch latch = serverReady;
        new Thread(() -> {
            try {
                latch.await();
            } catch (InterruptedException ignored) {
            }
            final String logText = LocalServer.readRecentLog(1_000_000);
            String savedName = "GardenSandbox_local_server.log";
            String errMsg = null;
            try {
                byte[] bytes = logText.getBytes(StandardCharsets.UTF_8);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, savedName);
                    values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) throw new Exception("MediaStore returned null Uri");
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os == null) throw new Exception("Failed to open output stream");
                        os.write(bytes);
                        os.flush();
                    }
                } else {
                    File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (dir != null && !dir.exists()) dir.mkdirs();
                    File outFile = new File(dir, savedName);
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        fos.write(bytes);
                        fos.flush();
                    }
                }
            } catch (Throwable t) {
                errMsg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            }
            final String error = errMsg;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (error != null) {
                    Toast.makeText(this, "Save failed: " + error, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Saved to Download/" + savedName, Toast.LENGTH_LONG).show();
                }
                showNoticeDialog();
            });
        }, "TakoYune-SaveLog").start();
    }

    private void shareServerLog() {
        final CountDownLatch latch = serverReady;
        new Thread(() -> {
            try {
                latch.await();
            } catch (InterruptedException ignored) {
            }
            final String logText = LocalServer.readRecentLog(32_000);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_SUBJECT, "GardenSandbox-Android local_server.log");
                share.putExtra(Intent.EXTRA_TEXT, logText);
                try {
                    startActivity(Intent.createChooser(share, "Share Server Log"));
                } catch (Throwable t) {
                    Toast.makeText(this, "No share target found", Toast.LENGTH_SHORT).show();
                }
                showNoticeDialog();
            });
        }, "TakoYune-ShareLog").start();
    }

    private void clearServerLog() {
        LocalServer.clearLog();
        Toast.makeText(this, "Server log cleared", Toast.LENGTH_SHORT).show();
        showNoticeDialog();
    }

    private void confirmResetAll() {
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Reset All Quests & Episodes?")
            .setMessage(
                "Reset Main Quest (Normal & Hard) back to stage 0 AND mark every episode unread?\n\n" +
                "Characters, LevelLink, modules, and shop progress stay untouched."
            )
            .setCancelable(false)
            .setPositiveButton("Reset All", (d, w) -> runProgressAction(0))
            .setNegativeButton("Cancel", (d, w) -> showNoticeDialog())
            .show();
    }

    private void confirmResetEpisodesOnly() {
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Reset Episode Progress?")
            .setMessage(
                "Mark every episode as unread while keeping all Main Quest stages unlocked?\n\n" +
                "Only episode read marks and scene branches are reset."
            )
            .setCancelable(false)
            .setPositiveButton("Reset", (d, w) -> runProgressAction(1))
            .setNegativeButton("Cancel", (d, w) -> showNoticeDialog())
            .show();
    }

    private void confirmClearAll() {
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Clear All Quests & Episodes?")
            .setMessage(
                "Restore Unlock-All mode: mark every episode read and clear all Main Quest stages?"
            )
            .setCancelable(false)
            .setPositiveButton("Clear All", (d, w) -> runProgressAction(2))
            .setNegativeButton("Cancel", (d, w) -> showNoticeDialog())
            .show();
    }

    private void runProgressAction(final int action) {
        final CountDownLatch latch = serverReady;
        new Thread(() -> {
            try {
                latch.await();
            } catch (InterruptedException ignored) {
            }
            boolean ok = false;
            String summary = "";
            if (serverError == null) {
                if (action == 0) ok = LocalServer.resetAllQuestsAndEpisodes();
                else if (action == 1) ok = LocalServer.resetEpisodeProgress();
                else ok = LocalServer.clearAllQuestsAndEpisodes();
                summary = LocalServer.getMainQuestStatusSummary();
            }
            final boolean succeeded = ok;
            final String statusLine = summary;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!succeeded) {
                    showErrorDialog(serverError != null ? serverError.getMessage()
                        : "Local server is not ready yet.");
                    return;
                }
                String title;
                String msg;
                if (action == 0) {
                    title = "All Progress Reset";
                    msg = "Main Quest and episodes have been reset.\n" + statusLine;
                } else if (action == 1) {
                    title = "Episodes Reset";
                    msg = "Episode read marks have been reset. Stages stay unlocked.\n" + statusLine;
                } else {
                    title = "All Quests Cleared";
                    msg = "Unlock-All restored! All quests and episodes are cleared.\n" + statusLine;
                }
                dismissActiveDialog();
                activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(title)
                    .setMessage(msg)
                    .setCancelable(false)
                    .setPositiveButton("Continue", (d, w) -> awaitServerAndLaunch())
                    .setNeutralButton("Back", (d, w) -> showNoticeDialog())
                    .show();
            });
        }, "TakoYune-QuestProgress").start();
    }

    private void awaitServerAndLaunch() {
        final CountDownLatch latch = serverReady;
        new Thread(() -> {
            try {
                latch.await();
            } catch (InterruptedException ignored) {
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (serverError != null) {
                    showErrorDialog(serverError.getMessage());
                    return;
                }
                Intent intent = new Intent();
                intent.setClassName(getPackageName(), "com.kms.muvluv.UnityPlayerActivityOverride");
                startActivity(intent);
                finish();
            });
        }, "TakoYune-LaunchWait").start();
    }

    private void showErrorDialog(String message) {
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Local Server Error")
            .setMessage("Failed to start embedded server:\n" + (message != null ? message : "Unknown error"))
            .setCancelable(false)
            .setPositiveButton("Retry", (d, w) -> {
                startLocalServerAsync();
                awaitServerAndLaunch();
            })
            .setNegativeButton("Exit", (d, w) -> finish())
            .show();
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try {
                if (activeDialog.isShowing()) activeDialog.dismiss();
            } catch (Throwable ignored) {
            }
            activeDialog = null;
        }
    }

    @Override
    protected void onDestroy() {
        dismissActiveDialog();
        super.onDestroy();
    }
}
