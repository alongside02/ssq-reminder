package cn.ssqtongbao.reminder;

import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.text.*;
import java.util.*;
import java.util.regex.*;

final class Draw {
    static final String LIST = "https://www.gdfc.org.cn/lottery/ssq.html";
    static final String SITE = "https://www.cwl.gov.cn";
    static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Shanghai");
    final int issue;
    final long time;
    final String path, day, red, blue;

    static Calendar clock(long now) {
        Calendar c = Calendar.getInstance(ZONE, Locale.US);
        c.setTimeInMillis(now);
        return c;
    }
    static String fmt(long at, String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.CHINA);
        f.setTimeZone(ZONE);
        return f.format(new Date(at));
    }
    static boolean scheduled(Calendar c) {
        int d = c.get(Calendar.DAY_OF_WEEK);
        return d == Calendar.TUESDAY || d == Calendar.THURSDAY || d == Calendar.SUNDAY;
    }
    static long slot(long now, boolean next) {
        Calendar c = clock(now);
        c.set(Calendar.HOUR_OF_DAY,21);
        c.set(Calendar.MINUTE,15);
        c.set(Calendar.SECOND,0);
        c.set(Calendar.MILLISECOND,0);
        while (!scheduled(c) || (c.getTimeInMillis() > now) != next)
            c.add(Calendar.DATE,next ? 1 : -1);
        return c.getTimeInMillis();
    }
    static long morning(long drawTime){
        Calendar c=clock(drawTime);
        c.add(Calendar.DATE,1);
        c.set(Calendar.HOUR_OF_DAY,8);
        c.set(Calendar.MINUTE,0);
        c.set(Calendar.SECOND,0);
        c.set(Calendar.MILLISECOND,0);
        return c.getTimeInMillis();
    }
    static long upcoming(long now){
        long due=morning(slot(now,false));
        return due>now ? due : morning(slot(now,true));
    }
    static boolean catchup(long now){
        long delta=now-morning(slot(now,false));
        return delta>=0 && delta<4*3600000L;
    }
    static long nextCheck(long now, Draw d, int failures) {
        long next = slot(now,true);
        long last = slot(now,false);
        if (d!=null && d.time>=last) return next;
        if(catchup(now))return Math.min(next,now+15*60000L);
        long elapsed=(now-last)/60000L;
        // Keep retries close to publication. A prior outage must not delay a new draw.
        int minutes = elapsed<20 ? 2 : elapsed<45 ? 4 : elapsed<105 ? 10 : elapsed<165 ? 30 : 360;
        if(elapsed>=165 && failures>0)
            minutes=Math.min(minutes,15 << Math.min(5,failures-1));
        return Math.min(next,now + minutes*60000L);
    }
    static void check(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Unverified draw");
    }
    private static Matcher first(String source,String regex) {
        Matcher m = Pattern.compile(regex,Pattern.DOTALL).matcher(source);
        check(m.find());
        return m;
    }
    private static String field(String s,String regex) { return first(s,regex).group(1); }

    Draw(String serial,String date,String reds,String b,String link,long now) {
        check(serial.matches("20[0-9]{5}") && date.matches("20[0-9]{2}-[0-9]{2}-[0-9]{2}"));
        day = date; issue = Integer.parseInt(serial);
        check(serial.startsWith(date.substring(0,4)) && issue%1000>=1 && issue%1000<=158);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US);
        f.setTimeZone(ZONE); f.setLenient(false);
        try { time = f.parse(day+" 21:15").getTime(); }
        catch(ParseException e) { throw new IllegalArgumentException(e); }
        check(time<=now && scheduled(clock(time)));
        check(issue%1000 <= (clock(time).get(Calendar.DAY_OF_YEAR)+6)/7*3);
        check(link.matches("/c/"+day.replace('-','/')+"/[0-9]{4,12}\\.shtml"));
        path=link;
        check(reds.matches("[0-9]{2}( [0-9]{2}){5}") && b.matches("[0-9]{2}"));
        int last=0;
        for(String r : reds.split(" ")) {
            int n = Integer.parseInt(r);
            check(n>last && n<=33);
            last=n;
        }
        check(Integer.parseInt(b)>0 && Integer.parseInt(b)<=16);
        red=reds; blue=b;
    }
    static Draw row(String html,long now) {
        String body=field(html,"<table\\b[^>]{0,250}lottery-game-draw-table--ssq[^>]*>.*?<tbody[^>]*>(.*?)</tbody>");
        String line=field(body,"^\\s*<tr[^>]*>(.{1,3000}?)</tr>");
        String serial=field(line,"^\\s*<td>\\s*([0-9]{7})\\s*</td>");
        Matcher ball=Pattern.compile("<span class=\"lottery-ball( lottery-ball--special)?\">\\s*([0-9]{2})\\s*</span>").matcher(line);
        String[] v=new String[7];
        for(int i=0;i<7;i++){
            check(ball.find() && ((ball.group(1)!=null)==(i==6)));
            v[i]=ball.group(2);
        }
        check(!ball.find() && line.split("<span\\b",-1).length==8);
        Matcher url=first(line,"href=\"https://www\\.cwl\\.gov\\.cn(/c/([0-9]{4}/[0-9]{2}/[0-9]{2})/[0-9]{4,12}\\.shtml)\"");
        return new Draw(serial,url.group(2).replace('/','-'),join(v),v[6],url.group(1),now);
    }
    static String join(String[] v) {
        return v[0]+" "+v[1]+" "+v[2]+" "+v[3]+" "+v[4]+" "+v[5];
    }
    void verify(String html) {
        check(html.contains("双色球”第"+issue+"期开奖公告"));
        check(day.equals(field(html,"class=\"lotteryDate\">\\s*开奖日期[：:]\\s*([0-9-]+)\\s*</p>")));
        String block=field(html,"\\bvar\\s+khHq\\s*=\\s*\\[([^\\]]{1,200})\\]");
        String clean=block.replaceAll("\\s","").replaceFirst(",$","");
        check(clean.matches("\"[0-9]{2}\"(,\"[0-9]{2}\"){5}"));
        String[] r=clean.replace("\"","").split(",");
        Arrays.sort(r);
        check(join(r).equals(red) && blue.equals(field(html,"\\bvar\\s+khLq\\s*=\\s*\"([0-9]{2})\"")));
    }
    String encode() {return issue+";"+day+";"+red+";"+blue+";"+path;}
    static Draw decode(String value,long now) {
        if (value==null) return null;
        String[] a=value.split(";",-1);
        check(a.length==5);
        return new Draw(a[0],a[1],a[2],a[3],a[4],now);
    }
    boolean newerThan(Draw old) {
        if(old==null) return true;
        if(issue==old.issue){check(encode().equals(old.encode()));return false;}
        check(issue>old.issue && time>old.time);
        if(issue/1000==old.issue/1000) check(issue-old.issue <= (time-old.time)/(2*86400000L));
        return true;
    }
    boolean mayAlert(long now,int sent) {
        return issue>sent && now>=morning(time) && now<morning(time)+4*3600000L;
    }
    String title(){return "双色球  第"+issue+"期";}
    String numbers(){return "红 "+red+"  蓝 "+blue;}

    static String get(String url) throws IOException {
        HttpsURLConnection h=(HttpsURLConnection)new URL(url).openConnection();
        try {
            h.setConnectTimeout(8500); h.setReadTimeout(10000);
            h.setInstanceFollowRedirects(false); h.setUseCaches(false);
            h.setRequestProperty("User-Agent","SsqReminder/1.2 (Android)");
            if(h.getResponseCode()!=200) throw new IOException("HTTP "+h.getResponseCode());
            try(InputStream in=h.getInputStream()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1) {
                    if(out.size()+n>512000)throw new IOException("Page too large");
                    out.write(buf,0,n);
                }
                return out.toString("UTF-8");
            }
        } finally {h.disconnect();}
    }
    static Draw fetch(Draw old) throws IOException {
        Draw d=row(get(LIST),System.currentTimeMillis());
        if(d.newerThan(old)) d.verify(get(SITE+d.path));
        return d;
    }
}