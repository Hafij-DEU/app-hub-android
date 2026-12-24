package com.hafij.apphub;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The phone was switched on, or Reefora Hub was updated: look for updates soon. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        UpdateJob.schedule(c);
        UpdateJob.soon(c);
    }
}
