package fr.slipi.app;

import android.app.*;
import android.content.*;
import android.os.Build;
import java.util.Map;
import static fr.slipi.app.Model.*;

public final class Wake extends BroadcastReceiver {
    static SharedPreferences prefs(Context c){
        return c.createDeviceProtectedStorageContext().getSharedPreferences("alarm",Context.MODE_PRIVATE);
    }
    static boolean possible(Context c){
        return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static long target(Context c){return prefs(c).getLong("target",0);}
    static int time(Context c){return prefs(c).getInt("time",540);}
    static boolean repeat(Context c){return prefs(c).getBoolean("repeat",false);}
    static int window(Context c){return prefs(c).getInt("window",60);}
    static PendingIntent signal(Context c,long target,boolean early){
        Intent i=new Intent(c,Ring.class).setAction(early?"smart":"limit").putExtra("target",target);
        return PendingIntent.getForegroundService(c,early?91:90,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static PendingIntent show(Context c){
        return PendingIntent.getActivity(c,93,new Intent(c,Main.class).setAction("alarm"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static synchronized void disable(Context c){
        prefs(c).edit().remove("target").commit();
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        alarms.cancel(signal(c,0,false));alarms.cancel(signal(c,0,true));
    }
    static synchronized boolean arm(Context c,int time,boolean repeat,int window,long after){
        if(!possible(c))return false;
        long target=nextWake(after,time);
        return install(c,time,repeat,window,target);
    }
    static synchronized boolean install(Context c,int time,boolean repeat,int window,long target){
        try{
            AlarmManager alarms=c.getSystemService(AlarmManager.class);
            alarms.cancel(signal(c,0,true));
            alarms.setAlarmClock(new AlarmManager.AlarmClockInfo(target*60000L,show(c)),signal(c,target,false));
            prefs(c).edit().putLong("target",target).putInt("time",time)
                    .putInt("window",window).putBoolean("repeat",repeat).commit();
            return true;
        }catch(RuntimeException e){disable(c);return false;}
    }
    static void consider(Context c,Store db,long start,long at){
        long target=target(c);
        int minutes=window(c);
        if(target==0||at>=target||at<target-minutes||at-start<45)return;
        try{
            Map<Long,Signal> data=db.samples(start,at);
            java.util.List<Night> history=db.all();
            Night span=new Night(date(at),start,at);
            span.off=start;span.on=at;span.source=SENSORS;
            double[] ref=adapt(baseline(data.values(),start,at),history,span.day);
            span.hintA=quiet(data,start,true,ref);
            long onset=start+Math.max(0,offset(history,span.day,true,span));
            if(at-onset<45)return;
            Night live=new Night(date(at),onset,at);
            analyze(live,history,data,java.util.Collections.emptyList());
            if(!favorable(at,target,minutes,live,data))return;
            synchronized(Wake.class){
                if(target!=target(c)||now()>=target)return;
                // The independent deadline remains armed until the early alarm actually starts.
                c.getSystemService(AlarmManager.class).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis()+1000,signal(c,target,true));
            }
        }catch(RuntimeException ignored){/* Keep the deadline even on a failed analysis. */}
    }
    static synchronized void fired(Context c,long tag){
        if(tag!=target(c))return;
        if(repeat(c))arm(c,time(c),true,window(c),Math.max(tag,now()));
        else disable(c);
    }
    static synchronized void restore(Context c,boolean localTimeChanged){
        if(target(c)==0||!possible(c))return;
        long t=target(c);
        if(localTimeChanged)t=nextWake(now(),time(c));
        if(t<now()-5){
            if(repeat(c))arm(c,time(c),true,window(c),now());
            else disable(c);
        }else install(c,time(c),repeat(c),window(c),t);
    }
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        restore(c,Intent.ACTION_TIMEZONE_CHANGED.equals(action)||Intent.ACTION_TIME_CHANGED.equals(action));
    }
}
