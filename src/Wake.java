package cn.ssqtongbao.reminder;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;

public final class Wake extends BroadcastReceiver {
    static boolean allowed(Context c) {
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        return Build.VERSION.SDK_INT<31 || am.canScheduleExactAlarms();
    }
    static boolean morning(Context c,long at){
        try{
            AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
            Intent i=new Intent(c,Wake.class).setAction("cn.ssqtongbao.reminder.MORNING");
            PendingIntent pi=PendingIntent.getBroadcast(c,8,i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            if(allowed(c))am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);
            return true;
        }catch(RuntimeException denied){return false;}
    }
    static boolean arm(Context c,long at){
        try{
            AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi=PendingIntent.getBroadcast(c,7,new Intent(c,Wake.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            // Only wake for the actual draw window. Routine daytime checks use the persisted job.
            if(at-Draw.slot(at,false)>=165*60000L || !allowed(c) || !Sync.enabled(c)){
                am.cancel(pi);
                return false;
            }
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);
            return true;
        }catch(RuntimeException denied){return false;}
    }
    @Override public void onReceive(Context context,Intent intent) {
        Context c=context.getApplicationContext();
        if("cn.ssqtongbao.reminder.MORNING".equals(intent.getAction())){
            long now=System.currentTimeMillis();
            // Post from verified local data immediately, even when the phone is offline.
            Sync.alert(c,Sync.saved(c),now);
            morning(c,Draw.upcoming(now));
            return;
        }
        long due=Sync.prefs(c).getLong("next",0);
        if(due==0 || due>System.currentTimeMillis()+2000)return;
        // The persisted job remains the backup if Android delays this immediate request.
        try{
            JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            js.schedule(new JobInfo.Builder(4,new ComponentName(c,PollJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(0).build());
        }catch(RuntimeException ignored){}
    }
}
