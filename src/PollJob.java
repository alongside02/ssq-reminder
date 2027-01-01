package cn.ssqtongbao.reminder;

import android.app.job.*;
import android.content.Context;
import android.os.*;
import java.util.*;

public final class PollJob extends JobService {
    private final Set<JobParameters> active=new HashSet<>();
    @Override public boolean onStartJob(final JobParameters p){
        active.add(p);
        final Context c=getApplicationContext();
        final Handler main=new Handler(Looper.getMainLooper());
        Sync.SERIAL.execute(new Runnable(){
            public void run(){
                if(p.getJobId()==5 || p.getJobId()==6){
                    long now=System.currentTimeMillis();
                    Draw d=Sync.saved(c);
                    if(d!=null && d.time==Draw.slot(now,false))Sync.alert(c,d,now);
                    else Sync.refresh(c);
                }else Sync.refresh(c);
                main.post(new Runnable(){
                    public void run(){
                        if(!active.remove(p))return;
                        boolean scheduled=Sync.plan(c,p.getJobId());
                        jobFinished(p,!scheduled);
                    }
                });
            }
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters p){active.remove(p);return true;}
}