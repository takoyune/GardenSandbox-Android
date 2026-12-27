package com.takoyune;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import java.io.File;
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
        final CountDownLatch latch = serverReady;

        new Thread(() -> {
            try {
                LocalServer.ensureStarted(
                    relPath -> appCtx.getAssets().open("takoyune_server/" + relPath),
                    filesDir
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
                "Standalone Local Private Server (v1.0.81)\n" +
                "Made by TakoYune"
            )
            .setCancelable(false)
            .setPositiveButton("Continue", (dialog, which) -> awaitServerAndLaunch())
            .setNeutralButton("Quest / Story", (dialog, which) -> showQuestToolsMenu())
            .show();
    }

    private void showQuestToolsMenu() {
        final String[] options = new String[] {
            "Reset All (Main Quest + Episodes)",
            "Reset Episodes Only (Keep Stages)",
            "Clear All Quests & Episodes (Unlock-All)"
        };
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Quest / Story Progress")
            .setItems(options, (dialog, which) -> {
                if (which == 0) confirmResetAll();
                else if (which == 1) confirmResetEpisodesOnly();
                else confirmClearAll();
            })
            .setNegativeButton("Back", (dialog, which) -> showNoticeDialog())
            .setCancelable(false)
            .show();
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
