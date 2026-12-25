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
                "Standalone Offline/Local Server (v1.0.81)\n" +
                "Made by TakoYune"
            )
            .setCancelable(false)
            .setPositiveButton("Continue", (dialog, which) -> awaitServerAndLaunch())
            .show();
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
