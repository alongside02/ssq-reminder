package cn.ssqtongbao.reminder;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class Home extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final int INK=0xff162942, MUTED=0xff425673, PAPER=0xfff3f5fa, RED=0xffb51e34, BLUE=0xff154fa8, GREEN=0xff116149;
    LinearLayout page,card;
    TextView issue,date,status,stamp,permission;
    TextView[] nums=new TextView[7];
    Button refresh,settings,test,exact;
    TextView next;
    boolean busy,planFailed;
    long lastStart;
    final Runnable tick=new Runnable() {
        public void run() {
            long due=Sync.prefs(Home.this).getLong("next",0);
            if(!busy && due>0 && System.currentTimeMillis()>=due)load();
            else showData();
            page.postDelayed(this,60000);
        }
    };
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color,int radius) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout box(boolean horizontal) {
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);l.setGravity(Gravity.CENTER);return l;
    }
    void add(LinearLayout l,View v,int top) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);l.addView(v,p);
    }
    TextView label(LinearLayout l,String s,int size,int color,boolean bold,int top) {
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(true);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        add(l,v,top);return v;
    }
    Button button(String s,boolean solid,int top) {
        Button b=new Button(this);b.setText(s);b.setTextSize(19);b.setAllCaps(false);
        b.setTextColor(solid?Color.WHITE:BLUE);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33204780),bg(solid?BLUE:0xffe1ebfc,15),null));
        b.setMinHeight(dp(58));b.setPadding(dp(6),dp(9),dp(6),dp(9));add(page,b,top);return b;
    }
    void balls(LinearLayout row,int start,int count,int size,int color){
        for(int i=start;i<start+count;i++){
            TextView v=nums[i]=new TextView(this);
            v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);
            v.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size*0.57f);
            v.setTextColor(Color.WHITE);v.setSingleLine();
            GradientDrawable circle=bg(color,100);circle.setShape(GradientDrawable.OVAL);
            v.setBackground(circle);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(size,size);
            p.setMargins(dp(3),dp(4),dp(3),dp(4)); row.addView(v,p);
        }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(PAPER);scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((v,w)->{
            v.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());
            return w;
        });
        if(Build.VERSION.SDK_INT>=35)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        page=box(false);page.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(14),dp(14),dp(14),dp(24));
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        label(page,"双色球开奖",25,INK,true,0);
        label(page,"周一、三、五 8点提醒",16,MUTED,false,3);
        card=box(false);card.setBackground(bg(Color.WHITE,22));card.setPadding(dp(4),dp(16),dp(4),dp(16));
        add(page,card,14);
        issue=label(card,"",23,INK,true,0);
        date=label(card,"",17,MUTED,true,4);
        LinearLayout group=box(true);add(card,group,14);
        LinearLayout left=box(false),right=box(false);
        group.addView(left);group.addView(right);
        right.setPadding(dp(10),0,0,0);
        label(left,"红球",17,RED,true,0); label(right,"蓝球",17,BLUE,true,0);
        int size=Math.min(dp(76),Math.max(dp(34),(dp(getResources().getConfiguration().screenWidthDp)-dp(80))/4));
        for(int n=0;n<2;n++){
            LinearLayout line=box(true);add(left,line,0);balls(line,n*3,3,size,RED);
        }
        LinearLayout line=box(true);add(right,line,0);line.setMinimumHeight(2*(size+dp(8)));balls(line,6,1,size,BLUE);
        status=label(page,"",18,GREEN,true,13);

        refresh=button("刷新开奖结果",true,13);refresh.setOnClickListener(v->load());
        permission=label(page,"",18,INK,true,16);
        next=label(page,"",16,MUTED,false,4);
        exact=button("允许准时提醒",false,8);
        exact.setOnClickListener(v->{
            if(Build.VERSION.SDK_INT>=31)try{
                startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));
            }catch(RuntimeException e){appSettings();}
        });
        settings=button("开启通知",false,8);settings.setOnClickListener(v->openPermission());
        test=button("发送测试通知",false,8);
        test.setOnClickListener(v->{
            if(!Sync.enabled(this)){openPermission();return;}
            toast(Sync.post(this,null)?"测试通知已提交，请查看通知栏":"未能发送，请检查通知设置");
        });
        Button help=button("锁屏和后台设置",false,8);
        help.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("只需设置一次")
            .setMessage("① 允许通知，打开锁屏通知和显示内容。\n\n② 在手机设置或手机管家中，允许本应用自启动、后台运行，电池管理选“不限制”。\n\n③ 点“发送测试通知”检查通知栏。请勿强行停止应用。\n\n每周二、四、日晚上静默核对，次日早上 8 点提醒一次。有延迟时只在中午 12 点前补发。断网、休市或系统省电可能导致延迟或收不到。可打开应用手动刷新。")
            .setPositiveButton("手机应用设置",(d,w)->appSettings()).setNegativeButton("知道了",null).show());
        stamp=label(page,"",14,MUTED,false,16);
        label(page,"广东福彩 · 中国福彩网\n北京时间  ·  非官方应用  1.2.0",14,MUTED,false,10);
        setContentView(scroll);
        Sync.start(this);Sync.channel(this);showData();
        if(needAsk() && !Sync.prefs(this).getBoolean("asked",false))openPermission();
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    boolean needAsk(){return Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0;}
    void appSettings(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(RuntimeException e){toast("请在手机的应用管理中找到“双色球开奖”");}
    }
    void openPermission(){
        if(needAsk() && (!Sync.prefs(this).getBoolean("asked",false) || shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS"))){
            Sync.prefs(this).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);return;
        }
        if(Build.VERSION.SDK_INT>=26)try{
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));return;
        }catch(RuntimeException ignored){}
        appSettings();
    }
    @Override protected void onResume(){
        super.onResume();page.postDelayed(tick,60000);Sync.prefs(this).registerOnSharedPreferenceChangeListener(this);
        showData();
        if(lastStart==0 || SystemClock.elapsedRealtime()-lastStart>60000)load();
        if(!busy && Sync.prefs(this).getLong("next",0)>0){
            long at=Sync.prefs(this).getLong("next",0);
            if(at<=System.currentTimeMillis())load();
            else Sync.prefs(this).edit().putBoolean("exact",Wake.arm(this,at)).apply();
        }
        if(Sync.enabled(this)) {
            Context c=getApplicationContext();
            Sync.SERIAL.execute(()->Sync.alert(c,Sync.saved(c),System.currentTimeMillis()));
        }
    }
    @Override protected void onPause(){page.removeCallbacks(tick);Sync.prefs(this).unregisterOnSharedPreferenceChangeListener(this);super.onPause();}
    public void onSharedPreferenceChanged(SharedPreferences p,String k){showData();}
    void load(){
        if(busy)return;
        busy=true;lastStart=SystemClock.elapsedRealtime();showData();
        Context c=getApplicationContext();
        if(Sync.prefs(c).getLong("next",0)==0)Sync.plan(c,0);
        Sync.SERIAL.execute(()->{
            Sync.refresh(c);
            boolean ok=Sync.plan(c,0);
            runOnUiThread(()->{if(!isDestroyed()){busy=false;planFailed=!ok;showData();}});
        });
    }
    void showData(){
        Draw d=Sync.saved(this);SharedPreferences p=Sync.prefs(this);
        boolean on=Sync.enabled(this);
        permission.setText(planFailed?"后台任务未安排，请重新刷新":on?"开奖通知已开启":"开奖通知未开启");
        permission.setTextColor(on && !planFailed?GREEN:RED);
        long due=p.getLong("next",0);
        boolean precise=Wake.allowed(this);
        exact.setVisibility(on && !precise ? View.VISIBLE : View.GONE);
        next.setText(!on || due==0 || planFailed ? "" : "下次提醒  "+Draw.fmt(Draw.upcoming(System.currentTimeMillis()),"M月d日 HH:mm")+
            (!precise?"\n省电时可能延迟":""));
        next.setVisibility(next.length()==0?View.GONE:View.VISIBLE);
        settings.setText(on?"通知设置":"开启通知");
        refresh.setEnabled(!busy);refresh.setText(busy?"正在查询…":"刷新开奖结果");
        card.setVisibility(d==null?View.GONE:View.VISIBLE);
        if(d!=null){
            issue.setText("第 "+d.issue+" 期");
            date.setText(Draw.fmt(d.time,"yyyy年M月d日 EEE"));
            String[] a=(d.red+" "+d.blue).split(" ");
            for(int i=0;i<7;i++){nums[i].setText(a[i]);nums[i].setContentDescription((i<6?"红球 ":"蓝球 ")+a[i]);}
        }
        String error=p.getString("error",null);
        boolean old=d!=null && d.time<Draw.slot(System.currentTimeMillis(),false);
        status.setTextColor(busy?MUTED:error!=null || old?0xff984007:GREEN);
        if(busy)status.setText(d==null?"正在核对官方公告":"正在核对号码");
        else if(error!=null)status.setText(error+(d==null?"\n暂无已核实号码，稍后重试":"\n显示上次保存的旧数据"));
        else if(old)status.setText("尚未查到新一期，显示上次结果");
        else status.setText(d==null?"暂无已核实号码":"已核对两处公告");
        String s=d==null?"":"号码更新  "+Draw.fmt(p.getLong("updated",0),"M月d日 HH:mm")+
            "\n上次核对  "+Draw.fmt(p.getLong("checked",0),"M月d日 HH:mm");
        stamp.setText(s);stamp.setVisibility(d==null?View.GONE:View.VISIBLE);
    }
}
