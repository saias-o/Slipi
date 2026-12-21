package fr.slipi.app;

import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.os.Build;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static fr.slipi.app.Model.*;

final class Store extends SQLiteOpenHelper {
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static Store singleton;
    static synchronized Store get(Context c){
        if(singleton==null)singleton=new Store(c.getApplicationContext());
        return singleton;
    }
    final Context ctx;
    final SharedPreferences prefs;
    Store(Context c){
        super(c,"slipi.db",null,1);ctx=c;prefs=c.getSharedPreferences("options",0);
        setWriteAheadLoggingEnabled(true);
    }
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE nights(day TEXT PRIMARY KEY, a INTEGER,b INTEGER,offtime INTEGER,ontime INTEGER,ha INTEGER,hb INTEGER,status INTEGER,source INTEGER,profile TEXT,parts TEXT,tags TEXT,listened INTEGER)");
        db.execSQL("CREATE TABLE signals(t INTEGER PRIMARY KEY,db REAL,spread REAL,rhythm REAL,movement REAL,lux REAL,screen INTEGER,tags TEXT,frames INTEGER)");
        db.execSQL("CREATE TABLE runs(start INTEGER PRIMARY KEY,finish INTEGER)");
    }
    public void onUpgrade(SQLiteDatabase db,int before,int after){}
    int deadline(){return prefs.getInt("deadline",20*60);}
    boolean allowed(){
        AppOpsManager a=ctx.getSystemService(AppOpsManager.class);
        return a!=null&&a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),ctx.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    boolean usesScreen(){return prefs.getBoolean("screen",true)&&allowed();}
    static String tags(int[] t){
        StringJoiner j=new StringJoiner(",");
        for(int v:t)j.add(String.valueOf(v));return j.toString();
    }
    static int[] parse(String encoded){
        String[] parts=encoded.split(",");int[] r=new int[5];
        for(int i=0;i<5;i++)r[i]=Integer.parseInt(parts[i]);return r;
    }
    void signal(Signal s){
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO signals VALUES(?,?,?,?,?,?,?,?,?)",new Object[]{s.t,s.db,s.spread,s.rhythm,s.move,s.lux,s.screen,tags(s.tags),s.windows});
    }
    void resetFrom(long at){
        long key=evening(at)+1;
        prefs.edit().putLong("reset."+key,at).remove("reset."+(key-8)).apply();
    }
    void discard(long start,long finish){
        SQLiteDatabase sql=getWritableDatabase();
        sql.execSQL("DELETE FROM runs WHERE start=?",new Object[]{start});
        sql.execSQL("DELETE FROM signals WHERE t>=? AND t<?",new Object[]{start,finish});
    }
    void run(long start,long finish){
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO runs VALUES(?,?)",new Object[]{start,finish});
    }
    Map<Long,Signal> samples(long a,long b){
        Map<Long,Signal> result=new TreeMap<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM signals WHERE t>=? AND t<? ORDER BY t",new String[]{""+a,""+b})){
            while(c.moveToNext()){
                Signal s=new Signal(c.getLong(0),c.getDouble(1),c.getDouble(2),c.getDouble(3),c.getDouble(4),c.getDouble(5),c.getInt(6),parse(c.getString(7)),c.getInt(8));
                result.put(s.t,s);
            }
        }
        return result;
    }
    static String profile(double[] values){
        StringJoiner j=new StringJoiner(",");
        for(double v:values)j.add(Double.toString(v));return j.toString();
    }
    static String parts(Night n){
        StringJoiner j=new StringJoiner(",");
        for(Part p:n.parts)j.add(p.type+"."+(p.b-p.a));return j.toString();
    }
    void put(Night n){
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO nights VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",new Object[]{
            n.day.toString(),n.a,n.b,n.off,n.on,n.hintA,n.hintB,n.status,n.source,profile(n.base),parts(n),tags(n.sounds),n.listened});
    }
    List<Night> all(){return list(false);}
    private List<Night> list(boolean includeHidden){
        ArrayList<Night> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM nights "+(includeHidden?"":"WHERE status!=4 ")+"ORDER BY day DESC",null)){
            while(c.moveToNext()){
                Night n=new Night(LocalDate.parse(c.getString(0)),c.getLong(1),c.getLong(2));
                n.off=c.getLong(3);n.on=c.getLong(4);n.hintA=c.getInt(5);n.hintB=c.getInt(6);
                n.status=c.getInt(7);n.source=c.getInt(8);
                n.sounds=parse(c.getString(11));n.listened=c.getInt(12);
                if(!c.getString(9).isEmpty()){
                    String[] values=c.getString(9).split(",");
                    n.base=new double[values.length];
                    for(int i=0;i<values.length;i++)n.base[i]=Double.parseDouble(values[i]);
                }
                long from=n.a;
                if(!c.getString(10).isEmpty())for(String part:c.getString(10).split(",")){
                    int pos=part.indexOf('.');
                    long to=from+Integer.parseInt(part.substring(pos+1));
                    n.add(from,to,Integer.parseInt(part.substring(0,pos)));from=to;
                }
                result.add(n);
            }
        }
        return result;
    }
    synchronized void confirm(Night n){n.status=CONFIRMED;put(n);}
    synchronized void erase(Night n){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            Night hidden=new Night(n.day,0,0);hidden.status=HIDDEN;put(hidden);
            long a=n.off==0?n.a:Math.min(n.a,n.off),b=Math.max(n.on,n.b);
            db.execSQL("DELETE FROM signals WHERE t>=? AND t<=?",new Object[]{a,b});
            db.execSQL("DELETE FROM runs WHERE start<=? AND finish>=?",new Object[]{b,a});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized void clear(){
        prefs.edit().clear().putLong("since",now()+1).putBoolean("screen",false).apply();
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            db.execSQL("DELETE FROM signals");db.execSQL("DELETE FROM nights");db.execSQL("DELETE FROM runs");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized Night edit(Night old,LocalDate day,long a,long b){
        Night n=new Night(day,a,b);n.status=EDITED;
        if(old!=null){
            n.off=old.off;n.on=old.on;n.hintA=old.hintA;n.hintB=old.hintB;n.source=old.source;
        }
        Map<Long,Signal> samples=samples(a,b);
        List<Part> raw=gaps(events(a-30,Math.min(now()+1,b+31)));
        analyze(n,all(),samples,raw);
        // Keep previously detected screen awakenings when Android has purged those events.
        if(old!=null && raw.isEmpty()){
            ArrayList<Part> copy=new ArrayList<>(n.parts);
            n.parts.clear();
            int i=0,k=0;
            for(long t=n.a;t<n.b;t++){
                while(i<copy.size()&&copy.get(i).b<=t)i++;
                while(k<old.parts.size()&&old.parts.get(k).b<=t)k++;
                boolean awake=k<old.parts.size()&&old.parts.get(k).a<=t&&old.parts.get(k).type==AWAKE;
                n.add(t,t+1,awake?AWAKE:copy.get(i).type);
            }
        }
        put(n);return n;
    }
    ArrayList<Event> events(long start,long end){
        ArrayList<Event> result=new ArrayList<>();
        if(!usesScreen()||end<=start)return result;
        try{
            UsageStatsManager um=ctx.getSystemService(UsageStatsManager.class);
            UsageEvents feed;
            if(Build.VERSION.SDK_INT>=35){
                feed=um.queryEvents(new UsageEventsQuery.Builder(start*60000,end*60000)
                        .setEventTypes(15,16,18,26,27).build());
            }else feed=um.queryEvents(start*60000,end*60000);
            if(feed==null)return result;
            UsageEvents.Event e=new UsageEvents.Event();
            while(feed.hasNextEvent()){
                feed.getNextEvent(e);
                int type;
                switch(e.getEventType()){
                    case UsageEvents.Event.SCREEN_NON_INTERACTIVE:type=OFF;break;
                    case UsageEvents.Event.SCREEN_INTERACTIVE:type=ON;break;
                    case UsageEvents.Event.KEYGUARD_HIDDEN:type=UNLOCK;break;
                    case UsageEvents.Event.DEVICE_SHUTDOWN:type=DOWN;break;
                    case UsageEvents.Event.DEVICE_STARTUP:type=BOOT;break;
                    default:continue;
                }
                result.add(new Event(e.getTimeStamp()/60000,type));
            }
        }catch(RuntimeException ignored){prefs.edit().putBoolean("eventFailure",true).apply();}
        return result;
    }
    private List<Part> completedRuns(long since,long at){
        ArrayList<Part> runs=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM runs WHERE start>=? ORDER BY start",new String[]{""+since})){
            while(c.moveToNext()){
                long a=c.getLong(0),b=c.getLong(1);
                if(b<=a&&!Listen.running){
                    try(Cursor last=getReadableDatabase().rawQuery("SELECT MAX(t) FROM signals WHERE t>=? AND t<?",new String[]{""+a,""+(a+840)})){
                        if(last.moveToFirst())b=last.getLong(0)+1;
                    }
                    run(a,Math.max(a,b));
                }
                if(b-a<20||b>at)continue;
                Map<Long,Signal> m=samples(a,b);
                long first=0,last=0;
                for(Signal s:m.values())if(s.screen==0){
                    if(first==0)first=s.t;
                    last=s.t+1;
                }
                if(last-first>=20){a=first;b=last;}
                else if(b-a<45)continue;
                runs.add(new Part(a,b,SENSORS));
            }
        }
        return runs;
    }
    synchronized void sync(){
        long at=now();
        long since=Math.max(prefs.getLong("since",0),at-6*1440);
        List<Event> events=events(since,at+1);
        List<Part> raw=gaps(events),runs=completedRuns(since,at);
        List<Night> history=list(true);
        Map<LocalDate,Night> existing=new HashMap<>();
        int deadline=deadline();
        for(Night n:history){
            existing.put(n.day,n);
            if(n.due(at,deadline)){n.status=AUTO;put(n);}
        }
        LocalDate today=date(at);
        for(int i=5;i>=0;i--){
            LocalDate day=today.minusDays(i);
            Night old=existing.get(day);
            long reset=lastReset(day,events,prefs.getLong("reset."+day.toEpochDay(),0));
            Part run=null;
            for(Part r:runs)if(date(r.b).equals(day)&&r.a>=reset&&(run==null||r.a>run.a))run=r;
            if(old!=null && (old.status==HIDDEN||old.trained()||old.status==AUTO&&(run==null||old.base.length>0)))continue;
            if(old!=null&&old.status==PENDING&&old.off>0&&old.off<reset){
                getWritableDatabase().delete("nights","day=? AND status=0",new String[]{day.toString()});
                history.remove(old);old=null;
            }
            Part range=screenNight(day,raw,history,reset);
            if(run!=null){
                if(range!=null&&Math.abs(range.a-run.a)<90&&Math.abs(range.b-run.b)<60){
                    long lower=Math.max(range.a,run.a);
                    range=range.b-lower>=20?new Part(lower,range.b,range.type|SENSORS):run;
                }else range=run;
            }
            if(range==null)continue;
            if(Listen.running&&range.b>=Listen.started-10)continue;
            if(old!=null && old.off==range.a&&old.on==range.b&&(run==null||old.base.length>0))continue;
            if(old!=null && run==null && old.total()>range.b-range.a+30)continue;
            Night n=predict(range,history,samples(Math.max(reset,range.a),range.b+100),raw,at);
            if(n.due(at,deadline))n.status=AUTO;
            if(old!=null)history.remove(old);
            put(n);history.add(n);
        }
    }
}
