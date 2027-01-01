package cn.ssqtongbao.reminder;

import android.content.*;

public final class Restore extends BroadcastReceiver {
    @Override public void onReceive(final Context context,Intent intent) {
        final Context c=context.getApplicationContext();
        // Keep a persisted check even if this process exits during startup.
        Sync.alert(c,Sync.saved(c),System.currentTimeMillis());
        Sync.plan(c,0);
        android.app.job.JobScheduler jobs=(android.app.job.JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        try {
            jobs.schedule(new android.app.job.JobInfo.Builder(3,new ComponentName(c,PollJob.class))
                .setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(30000).build());
        }catch(RuntimeException ignored){}
    }
}