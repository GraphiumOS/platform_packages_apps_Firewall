/*
 * Copyright (C) 2026 GraphiumOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.graphium.firewall.engine;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.graphium.firewall.util.LogManager;

public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "FirewallBootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            LogManager.i(TAG, "Device booted. Per-app permissions, scopes, and hardening states are enforced by system_server.");
        }
    }
}
