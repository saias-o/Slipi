package fr.slipi.app;

import android.app.*;
import android.app.job.*;
import android.content.*;
import java.time.*;
import static fr.slipi.app.Model.*;

public final class Alarm extends BroadcastReceiver {
    static final int JOB=407;
    static void schedule(Context context){
        Context c=context.getApplicationContext();
        Store db=Store.get(c);
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        if(jobs.getPendingJob(JOB)==null)
            jobs.schedule(new JobInfo.Builder(JOB,new ComponentName(c,Sync.class))
                .setPeriodic(3*60*60*1000L).setPersisted(true).build());
        LocalDate day=LocalDate.now();
        long next=epoch(day,db.deadline());
        if(next<=now())next=epoch(day.plusDays(1),db.deadline());
        PendingIntent pi=PendingIntent.getBroadcast(c,3,new Intent(c,Alarm.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next*60000L,pi);
        PendingIntent start=PendingIntent.getBroadcast(c,4,new Intent(c,Alarm.class).setAction("evening"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        if(db.prefs.getBoolean("auto",true)&&db.prefs.getBoolean("intro",false)){
            long evening=nextWake(now(),1200);
            try{
                if(Wake.possible(c))alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,evening*60000,start);
                else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,evening*60000,start);
            }catch(SecurityException e){alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,evening*60000,start);}
        }else alarms.cancel(start);
    }
    @Override public void onReceive(Context c,Intent i){
        Listen.poke();
        if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())){
            Store db=Store.get(c);
            if(!Listen.armed&&db.prefs.getBoolean("auto",true)&&db.prefs.getBoolean("intro",false)){
                NotificationManager nm=c.getSystemService(NotificationManager.class);
                nm.createNotificationChannel(new NotificationChannel("resume","Reprise après redémarrage",NotificationManager.IMPORTANCE_DEFAULT));
                if(nm.areNotificationsEnabled())nm.notify(54,new Notification.Builder(c,"resume")
                    .setSmallIcon(R.drawable.small).setContentTitle("Réactiver les nuits automatiques")
                    .setContentText("Ouvre Slipi une fois pour réarmer le suivi après le redémarrage.")
                    .setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c,46,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
            }
        }
        PendingResult result=goAsync();
        Store.worker.execute(()->{
            try{schedule(c);Store.get(c).sync();}
            finally{result.finish();}
        });
    }
}
