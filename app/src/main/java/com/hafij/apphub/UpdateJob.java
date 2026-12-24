package com.hafij.apphub;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.ConnectivityManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/** Periodic background check; optionally installs the updates it finds. */
public final class UpdateJob extends JobService {
    private static final int JOB_ID = 42, SOON_ID = 43;
    private static final long PERIOD = 6 * 60 * 60 * 1000L;

    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(JOB_ID) != null) return;
        js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD)
                .setPersisted(true)
                .build());
    }

    /** One check about a minute from now, once there is a network. */
    static void soon(Context c) {
        c.getSystemService(JobScheduler.class).schedule(
                new JobInfo.Builder(SOON_ID, new ComponentName(c, UpdateJob.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setMinimumLatency(60 * 1000L)
                        .build());
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (MainActivity.visible || InstallQueue.busy()) return false;
        new Thread(() -> {
            run(this);
            jobFinished(params, false);
        }, "update-check").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }

    private static void run(Context c) {
        List<AppEntry> apps = Catalog.load(c);
        Updates.checkAll(c, apps);
        List<AppEntry> pending = new ArrayList<>();
        // Installed version unknown ("?" or no digits): can't tell whether the release is really
        // newer, so only notify; the user can still update by hand.
        List<AppEntry> manual = new ArrayList<>();
        AppEntry self = null;
        for (AppEntry e : apps) {
            if (!e.hasUpdate()) continue;
            if (!Versions.known(e.installedVersion)) manual.add(e);
            else if (e.self) self = e;
            else pending.add(e);
        }
        if (self != null) pending.add(self); // last: updating App Hub ends this process

        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        boolean auto = Settings.autoInstall(c) && Build.VERSION.SDK_INT >= 31
                && cm != null && !cm.isActiveNetworkMetered();
        if (!auto || pending.isEmpty()) {
            List<AppEntry> all = new ArrayList<>(pending);
            all.addAll(manual);
            Notify.updates(c, all);
            return;
        }
        List<String> done = new ArrayList<>(), failed = new ArrayList<>();
        for (AppEntry e : pending) {
            if (e.self) {
                Notify.result(c, "Updated " + done.size() + " apps", "Now updating Reefora Hub itself");
            }
            String err = InstallQueue.installBlocking(c, e);
            if (err == null) done.add(e.name + " " + e.release.version);
            else failed.add(e.name + ": " + err);
            InstallQueue.status.remove(e.id);
        }
        StringBuilder text = new StringBuilder(String.join(", ", done));
        if (!failed.isEmpty()) {
            if (text.length() > 0) text.append("\n");
            text.append(String.join("\n", failed));
        }
        if (!manual.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (AppEntry e : manual) names.add(e.name);
            if (text.length() > 0) text.append("\n");
            text.append("Update by hand: ").append(String.join(", ", names));
        }
        Notify.result(c, failed.isEmpty() ? "Apps updated" : "Some updates need attention", text.toString());
    }
}
