package cn.ssqtongbao.reminder;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.view.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk={23,35},qualifiers="w320dp-h640dp")
public class AppTest {
    Application c;
    @Before public void init(){
        c=RuntimeEnvironment.getApplication();
        shadowOf(c).grantPermissions("android.permission.POST_NOTIFICATIONS","android.permission.RECEIVE_BOOT_COMPLETED","android.permission.ACCESS_NETWORK_STATE");
        Sync.channel(c);
    }
    @Test public void actualNotice() throws Exception {
        Draw d=Draw.row(Check.read("gd"),System.currentTimeMillis());
        d.verify(Check.read("detail"));
        long m=Draw.morning(d.time);
        Sync.prefs(c).edit().putLong("morningStart",m+1000).commit();
        assertFalse(Sync.alert(c,d,m+2000));
        Sync.prefs(c).edit().putLong("morningStart",d.time).putString("data",d.encode()).commit();
        assertFalse(Sync.alert(c,d,d.time+60000));
        assertFalse(Sync.alert(c,d,m-1));
        if(Build.VERSION.SDK_INT>=33){
        shadowOf(c).denyPermissions("android.permission.POST_NOTIFICATIONS");
        assertFalse(Sync.alert(c,d,m));
        assertEquals(0,Sync.prefs(c).getInt("sent",0));
        shadowOf(c).grantPermissions("android.permission.POST_NOTIFICATIONS");
        }
        assertTrue(Sync.alert(c,Sync.saved(c),m));
        Notification n=shadowOf(Sync.manager(c)).getNotification(""+d.issue,101);
        assertNotNull(n);
        assertTrue(n.extras.getString(Notification.EXTRA_TITLE).contains("2026151"));
        assertEquals("红 05 15 16 17 22 31  蓝 08",n.extras.getString(Notification.EXTRA_TEXT));
        assertEquals(Notification.VISIBILITY_PUBLIC,n.visibility);
        assertEquals(Home.class.getName(),shadowOf(n.contentIntent).getSavedIntent().getComponent().getClassName());
        Sync.manager(c).cancelAll();
        assertFalse(Sync.alert(c,d,m+120000));
        assertEquals(0,shadowOf(Sync.manager(c)).size());
        Sync.prefs(c).edit().remove("sent").commit();
        assertFalse(Sync.alert(c,d,m+4*3600000));
    }
    @Test public void homeAndTestButton() throws Exception {
        try(ActivityController<Home> ctrl=Robolectric.buildActivity(Home.class).setup()){
            Home h=ctrl.get();
            Sync.SERIAL.submit(()->{}).get(45,java.util.concurrent.TimeUnit.SECONDS);
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(h.status.getText().toString(),h.card.getVisibility()==View.VISIBLE);
            Draw d=Sync.saved(c);
            assertNotNull(d);
            assertTrue(h.issue.getText().toString().contains(""+d.issue));
            assertEquals(d.blue,h.nums[6].getText().toString());
            assertEquals(d.red.split(" ")[0],h.nums[0].getText().toString());
            assertTrue(h.test.performClick());
            Notification n=shadowOf(Sync.manager(c)).getNotification(102);
            assertNotNull(n);
            assertTrue(n.extras.getString(Notification.EXTRA_TITLE).contains("测试"));
            assertEquals(0,Sync.prefs(c).getInt("sent",0));
            JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            JobInfo job=null,backup=null;
            for(JobInfo j:js.getAllPendingJobs()){
                if(j.getId()==1)job=j;
                if(j.getId()==5)backup=j;
            }
            assertNotNull(backup);
            assertTrue(backup.isPersisted());
            assertEquals(JobInfo.NETWORK_TYPE_NONE,backup.getNetworkType());
            long due=Sync.prefs(c).getLong("morning",0);
            assertEquals("08:00",Draw.fmt(due,"HH:mm"));
            assertTrue(Math.abs(due-System.currentTimeMillis()-backup.getMinLatencyMillis())<10000);
            assertTrue(h.next.getText().toString().contains("08:00"));
            assertNotNull(job);assertTrue(job.isPersisted());
            assertEquals(JobInfo.NETWORK_TYPE_ANY,job.getNetworkType());
            assertTrue(job.getMinLatencyMillis()>0);
            assertTrue(job.getMaxExecutionDelayMillis()>job.getMinLatencyMillis());
            assertTrue(Sync.plan(c,1));
            boolean follow=false;
            for(JobInfo j:js.getAllPendingJobs()) if(j.getId()==2)follow=true;
            assertTrue(follow);
            assertEquals(PollJob.class.getName(),job.getService().getClassName());
            Sync.prefs(c).edit().putString("error","网络或官网暂不可用").commit();
            h.showData();
            assertTrue(h.status.getText().toString().contains("旧数据"));
            assertEquals(d.blue,h.nums[6].getText().toString());
            assertTrue(h.refresh.performClick());
            Sync.SERIAL.submit(()->{}).get(45,java.util.concurrent.TimeUnit.SECONDS);
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(Sync.prefs(c).contains("error"));
            System.out.println("Home + button + persisted job PASS, issue "+d.issue);
        }
    }
}