package fr.slipi.app;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.os.*;
import static fr.slipi.app.Model.*;

public final class Ring extends Service {
    static volatile boolean ringing;
    static volatile boolean early;
    static final String CHANNEL="slipi_wake";
    private MediaPlayer player;
    private Ringtone fallback;
    private PowerManager.WakeLock lock;
    private Vibrator vibrator;
    private final Handler ui=new Handler(Looper.getMainLooper());
    static void channel(Context c){
        NotificationChannel ch=new NotificationChannel(CHANNEL,"Réveil",NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null,null);ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static boolean visible(Context c){
        channel(c);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        return nm.areNotificationsEnabled()&&nm.getNotificationChannel(CHANNEL).getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    @Override public IBinder onBind(Intent i){return null;}
    static void stop(Context c){c.stopService(new Intent(c,Ring.class));}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||"end".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(ringing)return START_NOT_STICKY;
        long tag=intent.getLongExtra("target",0);
        if(tag==0||tag!=Wake.target(this)){stopSelf();return START_NOT_STICKY;}
        early="smart".equals(intent.getAction())&&now()<tag;
        ringing=true;
        channel(this);
        PendingIntent screen=PendingIntent.getActivity(this,10,new Intent(this,Rise.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent dismiss=PendingIntent.getService(this,11,new Intent(this,Ring.class).setAction("end"),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.small)
            .setContentTitle("Bonjour · Slipi").setContentText(early?"Réveil en douceur":"C’est l’heure de se lever")
            .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(screen).setFullScreenIntent(screen,true).setOngoing(true)
            .addAction(new Notification.Action.Builder(null,"Arrêter",dismiss).build()).build();
        if(Build.VERSION.SDK_INT>=29)startForeground(53,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(53,n);
        lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Slipi:reveil");
        lock.acquire(11*60*1000L);
        sound();
        Wake.fired(this,tag);
        Listen.end(this);
        ui.postDelayed(()->stopSelf(),10*60*1000L);
        return START_NOT_STICKY;
    }
    private void sound(){
        AudioAttributes attr=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        try(AssetFileDescriptor fd=getResources().openRawResourceFd(R.raw.aube)){
            player=new MediaPlayer();
            player.setAudioAttributes(attr);
            player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            player.setLooping(true);player.setVolume(.20f,.20f);player.prepare();player.start();
            ui.postDelayed(new Runnable(){
                float gain=.20f;
                public void run(){
                    if(player!=null&&gain<1){
                        gain=Math.min(1,gain+.04f);player.setVolume(gain,gain);
                        ui.postDelayed(this,1000);
                    }
                }
            },1000);
        }catch(Exception e){
            try{
                fallback=RingtoneManager.getRingtone(this,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
                fallback.setAudioAttributes(attr);fallback.setLooping(true);fallback.play();
            }catch(RuntimeException ignored){}
        }
        try{
            vibrator=getSystemService(Vibrator.class);
            vibrator.vibrate(VibrationEffect.createWaveform(new long[]{2300,450,400,450,1800},0),attr);
        }catch(RuntimeException ignored){}
    }
    @Override public void onDestroy(){
        ringing=false;
        ui.removeCallbacksAndMessages(null);
        if(player!=null)player.release();
        if(fallback!=null)fallback.stop();
        if(vibrator!=null)vibrator.cancel();
        if(lock!=null&&lock.isHeld())lock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
