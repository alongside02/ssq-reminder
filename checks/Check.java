package cn.ssqtongbao.reminder;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public final class Check {
    static int count;
    static void ok(boolean v) {if(!v) throw new AssertionError("case "+(count+1)); count++;}
    static void bad(Runnable r) {
        try {r.run();throw new AssertionError("accepted invalid data");}
        catch(IllegalArgumentException expected){count++;}
    }
    // Offline fallback for the source archive. Only public draw facts, inside minimal test markup.
    static String row(String serial,String reds,String blue,String path) {
        String line="<tr><td>"+serial+"</td><td>";
        for(String n:reds.split(" ")) line+="<span class=\"lottery-ball\">"+n+"</span>";
        return line+"</td><td><span class=\"lottery-ball lottery-ball--special\">"+blue+
            "</span></td><td><a href=\"https://www.cwl.gov.cn/c/2026/12/"+path+".shtml\"></a></td></tr>";
    }
    static String detail(String serial,String date,String reds,String blue) {
        return "双色球”第"+serial+"期开奖公告<p class=\"lotteryDate\">开奖日期："+date+
            "</p>var khHq = [\""+reds.replace(" ","\",\"") + "\",];var khLq = \""+blue+"\";";
    }
    static String read(String name) throws Exception {
        if(!Boolean.getBoolean("fixture") && Files.exists(Paths.get("work",name+".html")))
            return new String(Files.readAllBytes(Paths.get("work",name+".html")),StandardCharsets.UTF_8);
        if(name.equals("gd"))return "<table class=\"lottery-game-draw-table--ssq\"><tbody>"+
            row("2026151","05 15 16 17 22 31","08","31/678371")+
            row("2026150","05 07 15 18 27 32","03","29/678057")+"</tbody></table>";
        if(name.equals("detail")) return detail("2026151","2026-12-31","17 05 16 31 15 22","08");
        return detail("2026150","2026-12-29","05 07 15 18 27 32","03");
    }
    public static void main(String[] args) throws Exception {
        String list=read("gd"), html=read("detail"), prev=read("previous");
        long now=1798819200000L; // 2027-01-01 16:00 UTC, after both fixture draws
        Draw d=Draw.row(list,now);
        d.verify(html);
        ok(d.issue==2026151 && d.day.equals("2026-12-31") && d.red.equals("05 15 16 17 22 31") && d.blue.equals("08"));
        Draw e=Draw.row(list.replaceFirst("(?s)<tbody><tr>.*?</tr>","<tbody>"),now);
        e.verify(prev); ok(e.issue==2026150);
        ok(d.newerThan(e)); ok(!d.newerThan(Draw.decode(d.encode(),now)));
        bad(()->e.newerThan(d));
        bad(()->d.verify(prev));
        bad(()->d.verify(html.replace("khLq = \"08\"","khLq = \"09\"")));
        bad(()->d.verify(html.replace("2026-12-31","2026-12-30")));
        bad(()->Draw.row(list,d.time-1));
        bad(()->Draw.row(list.replace("2026151","2026000"),now));
        bad(()->Draw.row(list.replace("2026151","2027151"),now));
        bad(()->Draw.row(list.replace("/2026/12/31/","/2026/02/31/"),now));
        bad(()->Draw.row(list.replace("/2026/12/31/","/2026/12/30/"),now));
        bad(()->Draw.row(list.replace(">05</span>",">15</span>"),now));
        bad(()->Draw.row(list.replace(">31</span>",">34</span>"),now));
        bad(()->Draw.row(list.replace(">08</span>",">17</span>"),now));
        bad(()->Draw.row(list.replace("www.cwl.gov.cn","invalid.example"),now));
        bad(()->Draw.row("blocked",now));
        long m=Draw.morning(d.time);
        ok(Draw.fmt(m,"yyyy-MM-dd HH:mm").equals("2027-01-01 08:00"));
        ok(!d.mayAlert(d.time+180000,e.issue));
        ok(!d.mayAlert(m-1,e.issue));
        ok(d.mayAlert(m,e.issue));
        ok(!d.mayAlert(m,d.issue));
        ok(d.mayAlert(m+4*3600000L-1,e.issue));
        ok(!d.mayAlert(m+4*3600000L,e.issue));
        ok(Draw.upcoming(d.time)==m);
        ok(Draw.upcoming(m-1)==m);
        ok(Draw.fmt(Draw.upcoming(m),"yyyy-MM-dd HH:mm").equals("2027-01-04 08:00"));
        ok(Draw.fmt(Draw.upcoming(Draw.upcoming(m)),"yyyy-MM-dd HH:mm").equals("2027-01-06 08:00"));
        ok(Draw.fmt(Draw.upcoming(Draw.upcoming(Draw.upcoming(m))),"yyyy-MM-dd HH:mm").equals("2027-01-08 08:00"));
        ok(Draw.nextCheck(m,null,5)==m+900000L);
        ok(!e.mayAlert(m,0));
        ok(!d.mayAlert(d.time+180000,d.issue));
        ok(!d.mayAlert(d.time+4*3600000,e.issue));
        ok(!e.mayAlert(d.time+180000,0));
        ok(Draw.slot(d.time-1,true)==d.time);
        ok(Draw.slot(d.time,false)==d.time);
        ok(Draw.nextCheck(d.time+120000,e,0)==d.time+240000);
        ok(Draw.fmt(Draw.nextCheck(d.time+120000,d,0),"yyyy-MM-dd HH:mm").equals("2027-01-03 21:15"));
        ok(Draw.nextCheck(d.time-30000,e,7)==d.time);
        ok(Draw.nextCheck(d.time,null,7)==d.time+120000);
        ok(Draw.nextCheck(d.time+3600000,e,0)==d.time+4200000);
        ok(Draw.nextCheck(d.time,d,8)==Draw.slot(d.time,true));
        ok(Draw.nextCheck(d.time+1200000,e,0)==d.time+1440000);
        System.out.println("PASS "+count+" checks | "+d.title()+" "+d.numbers()+" / previous "+e.issue);
        if(args.length>0) {
            Draw live=Draw.fetch(null);
            System.out.println("HTTPS live: "+live.encode());
        }
    }
}
