package cn.ssqtongbao.reminder;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import android.content.pm.PackageManager;
import java.io.IOException;
import java.util.concurrent.*;

final class Sync {
    static final ExecutorService SERIAL=Executors.newSingleThreadExecutor();
    static final String CHANNEL="draws";
    static final int LIVE=101, TEST=102;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("latest",0);}
    static Draw saved(Context c) {
        try{return Draw.decode(prefs(c).getString("data",null),System.currentTimeMillis());}
        catch(IllegalArgumentException ex){return null;}
    }
    static NotificationManager manager(Context c) {
        return (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
    }
    static void channel(Context c){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel nc=new NotificationChannel(CHANNEL,"开奖号码",NotificationManager.IMPORTANCE_HIGH);
            nc.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            manager(c).createNotificationChannel(nc);
        }
    }
    static boolean enabled(Context c) {
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm=manager(c);
        if(Build.VERSION.SDK_INT>=24 && !nm.areNotificationsEnabled())return false;
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
            return ch!=null && ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
        }
        return true;
    }
    static boolean post(Context c,Draw d){
        boolean test=d==null;
        try{
            channel(c);
            if(!enabled(c))return false;
            String title=test?"【测试】双色球开奖提醒":d.title();
            String text=test?"这是一条测试通知，没有开奖号码。":d.numbers();
            Intent i=new Intent(c,Home.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi=PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,CHANNEL):new Notification.Builder(c);
            b.setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(test?text:"红球  "+d.red+"\n蓝球  "+d.blue))
                .setSmallIcon(R.drawable.notice).setColor(0xffac2434)
                .setContentIntent(pi).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true).setOnlyAlertOnce(!test);
            if(Build.VERSION.SDK_INT<26)b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
            // Issue-specific tag lets each new draw ring even if the previous one is still present.
            if(test)manager(c).notify(TEST,b.build());
            else manager(c).notify(String.valueOf(d.issue),LIVE,b.build());
            return true;
        }catch(RuntimeException denied){return false;}
    }
    static synchronized long start(Context c) {
        SharedPreferences p=prefs(c);
        if(!p.contains("morningStart"))p.edit().putLong("morningStart",System.currentTimeMillis()).commit();
        return p.getLong("morningStart",Long.MAX_VALUE);
    }
    static synchronized boolean alert(Context c,Draw d,long now){
        SharedPreferences p=prefs(c);
        if(d==null || Draw.morning(d.time)<start(c) || !d.mayAlert(now,p.getInt("sent",0)) || !post(c,d))return false;
        p.edit().putInt("sent",d.issue).commit();
        return true;
    }
    static void refresh(Context c){
        SharedPreferences p=prefs(c);
        Draw old=saved(c);
        start(c);
        alert(c,old,System.currentTimeMillis());
        try{
            Draw d=Draw.fetch(old);
            long now=System.currentTimeMillis();
            SharedPreferences.Editor edit=p.edit().putString("data",d.encode())
                .putLong("checked",now).remove("error").putInt("failures",0);
            if(old==null || old.issue!=d.issue)edit.putLong("updated",now);
            if(!edit.commit())throw new IOException("storage");
            alert(c,d,now);
        }catch(Exception e){
            p.edit().putString("error",e instanceof IOException?"网络或官网暂不可用":"公告未能核实")
                .putInt("failures",Math.min(8,p.getInt("failures",0)+1)).commit();
        }
    }
    static synchronized boolean plan(Context c,int running) {
        try{
            JobScheduler jobs=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            ComponentName name=new ComponentName(c,PollJob.class);
            long now=System.currentTimeMillis();
            start(c);
            long morning=Draw.upcoming(now);
            long delay=morning-now;
            // Independent of network and night checks. Also survives a reboot.
            int backup=running==5?6:5;
            JobInfo local=new JobInfo.Builder(backup,name).setPersisted(true)
                .setMinimumLatency(delay).setOverrideDeadline(delay+60000L).build();
            boolean backupOk=jobs.schedule(local)==JobScheduler.RESULT_SUCCESS;
            if(backupOk && running!=5 && running!=6)jobs.cancel(6);
            boolean alarmOk=Wake.morning(c,morning);
            if(!alarmOk && !backupOk)return false;
            long at=Draw.nextCheck(now,saved(c),prefs(c).getInt("failures",0));
            Draw d=saved(c);
            boolean pending=Draw.catchup(now) && Draw.morning(Draw.slot(now,false))>=start(c)
                && (d==null || d.time<Draw.slot(now,false) || (enabled(c) && d.mayAlert(now,prefs(c).getInt("sent",0))));
            if(pending && d!=null && d.time==Draw.slot(now,false))
                at=Math.min(at,now+180000L);
            int id=running==1?2:1;
            JobInfo info=new JobInfo.Builder(id,name).setPersisted(true)
                .setMinimumLatency(Math.max(1000L,at-now))
                .setOverrideDeadline(Math.max(1000L,at-now)+90000L)
                .setRequiredNetworkType(pending && d!=null && d.time==Draw.slot(now,false)?JobInfo.NETWORK_TYPE_NONE:JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(10*60000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
            if(jobs.schedule(info)!=JobScheduler.RESULT_SUCCESS)return false;
            if(running==0)jobs.cancel(2);
            boolean exact=Wake.arm(c,at);
            prefs(c).edit().putLong("next",at).putLong("morning",morning).putBoolean("exact",exact).apply();
            return true;
        }catch(RuntimeException ex){return false;}
    }
}
