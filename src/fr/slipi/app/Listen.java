package fr.slipi.app;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.*;
import android.media.*;
import android.os.*;
import java.util.concurrent.TimeUnit;
import static fr.slipi.app.Model.*;

public final class Listen extends Service implements SensorEventListener {
    static final String STOP="fr.slipi.app.STOP";
    static volatile boolean running;
    static volatile long started;
    private PowerManager.WakeLock lock;
    private PowerManager power;
    private KeyguardManager keyguard;
    private SensorManager sensors;
    private Store db;
    private volatile boolean stopping;
    private volatile double lux=-1;
    private double movement;
    private int count;
    private float x,y,z;
    private boolean seen;
    private int awake,interactive,checks;
    private final Handler ui=new Handler(Looper.getMainLooper());
    @Override public IBinder onBind(Intent intent){return null;}
    static final String ARM="fr.slipi.app.ARM", DISARM="fr.slipi.app.DISARM";
    static volatile boolean armed;
    private static volatile Listen instance;
    private boolean registered,foreground;
    private volatile boolean falseStart,autoSession,failed,destroyed;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            String action=intent.getAction();
            if(Intent.ACTION_USER_PRESENT.equals(action)||
              (Intent.ACTION_SCREEN_ON.equals(action)&&!keyguard.isKeyguardLocked()&&power.isInteractive())){
                unlocked(now());return;
            }
            probe();
        }
    };
    static void poke(){Listen l=instance;if(l!=null)l.ui.post(l::probe);}
    static void end(Context c){
        Listen l=instance;
        if(l!=null)l.ui.post(l::finishSession);
        else if(c.getSystemService(UserManager.class).isUserUnlocked())
            Store.get(c).prefs.edit().putLong("skip",evening(now())).apply();
    }
    void note(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel("night","Nuits automatiques",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);nm.createNotificationChannel(channel);nm.cancel(54);
        PendingIntent main=PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent end=PendingIntent.getService(this,running?1:2,new Intent(this,Listen.class).setAction(running?STOP:DISARM),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,"night").setSmallIcon(R.drawable.small)
            .setContentTitle(running?"Slipi · Analyse en cours":"Slipi · Nuits automatiques")
            .setContentText(running?"Micro et capteurs actifs · Aucun audio conservé":"Micro inactif · Suivi à la mise en veille après 20 h")
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(main).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(new Notification.Action.Builder(null,running?"Terminer la nuit":"Désactiver",end).build()).build();
        if(foreground)nm.notify(51,n);
        else if(Build.VERSION.SDK_INT>=30)startForeground(51,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(51,n);
        foreground=true;
    }
    private void unlocked(long t){
        if(!running||!restartOnUse(t,autoSession,true,stopping)||Ring.ringing)return;
        // Set the durable lower bound before the reader can be restarted.
        db.resetFrom(t);
        falseStart=true;stopping=true;
    }
    void finishSession(){
        db.prefs.edit().putLong("skip",evening(now())).apply();stopping=true;
    }
    void probe(){
        if(destroyed||!armed||running||!db.prefs.getBoolean("auto",true))return;
        if(shouldStart(now(),db.prefs.getLong("skip",-1),power.isInteractive()))capture(true);
    }
    @Override public void onCreate(){
        super.onCreate();
        db=Store.get(this);
        power=getSystemService(PowerManager.class);
        keyguard=getSystemService(KeyguardManager.class);
        sensors=getSystemService(SensorManager.class);
        instance=this;
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?ARM:intent.getAction();
        if(DISARM.equals(action)){
            db.prefs.edit().putBoolean("auto",false).apply();
            armed=false;
            if(running)finishSession();else stopSelf();
            return START_NOT_STICKY;
        }
        if(STOP.equals(action)){
            finishSession();if(!running&&!armed)stopSelf();
            return armed?START_STICKY:START_NOT_STICKY;
        }
        try{
            armed=db.prefs.getBoolean("auto",true);
            if(!armed&&ARM.equals(action)){stopSelf();return START_NOT_STICKY;}
            note();
            if(armed&&!registered){
                IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
                f.addAction(Intent.ACTION_USER_PRESENT);
                f.addAction(Intent.ACTION_SCREEN_ON);
                f.addAction(Intent.ACTION_DATE_CHANGED);f.addAction(Intent.ACTION_TIME_CHANGED);
                if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(receiver,f);
                registered=true;
            }
            if(ARM.equals(action))probe();
            else if(!running)capture(false);
        }catch(RuntimeException e){
            db.prefs.edit().putBoolean("micError",true).apply();
            armed=false;stopSelf();return START_NOT_STICKY;
        }
        return armed?START_STICKY:START_NOT_STICKY;
    }
    private void capture(boolean automatic){
        try{
            db.prefs.edit().remove("micError").apply();
            awake=interactive=checks=count=0;movement=0;seen=false;lux=-1;
            started=now();autoSession=automatic;falseStart=failed=stopping=false;running=true;
            note();
            lock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Slipi:analyse");
            lock.acquire(TimeUnit.MINUTES.toMillis(845));
            for(int type:new int[]{Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_LIGHT}){
                Sensor s=sensors.getDefaultSensor(type);
                if(s!=null)sensors.registerListener(this,s,SensorManager.SENSOR_DELAY_NORMAL);
            }
            db.run(started,0);
            new Thread(this::read,"Slipi-audio").start();
        }catch(RuntimeException e){
            db.prefs.edit().putBoolean("micError",true).apply();
            running=false;armed=false;stopSelf();
        }
    }
    @Override public synchronized void onSensorChanged(SensorEvent event){
        float[] v=event.values;
        if(event.sensor.getType()==Sensor.TYPE_LIGHT){lux=v[0];return;}
        if(seen){
            double a=x-v[0],b=y-v[1],c=z-v[2];
            movement+=Math.min(9,a*a+b*b+c*c);count++;
        }
        seen=true;x=v[0];y=v[1];z=v[2];
    }
    @Override public void onAccuracyChanged(Sensor s,int value){}
    synchronized double motion(){
        double m=count>0?Math.sqrt(movement/count):-1;
        movement=0;count=0;return m;
    }
    private void checkScreen(){
        checks++;
        if(power.isInteractive()){
            interactive++;
            if(!keyguard.isKeyguardLocked()){
                awake++;
                if(autoSession&&!stopping&&bedtimeWindow(now())){
                    long t=now();ui.post(()->{if(started<=t&&power.isInteractive())unlocked(t);});
                }
            }
        }
    }
    private int screen(){
        int v=awake>checks/3?2:interactive>checks/4?1:0;
        awake=interactive=checks=0;return v;
    }
    private void read(){
        AudioRecord record=null;
        Acoustic acoustic=null;
        long begin=SystemClock.elapsedRealtime();
        try{
            acoustic=new Acoustic(this);
            int size=Math.max(32000,AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT));
            record=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,size);
            if(record.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException();
            record.startRecording();
            if(record.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            short[] buf=new short[1600];Sound sound=new Sound();
            long t=now();int active=0,frame=0,invalid=0;
            while(!stopping&&SystemClock.elapsedRealtime()-begin<TimeUnit.HOURS.toMillis(14)){
                int read=record.read(buf,0,buf.length,AudioRecord.READ_BLOCKING);
                if(read<=0)throw new IllegalStateException();
                acoustic.append(buf,read,sound);
                sound.append(buf,read);
                if(frame++%20==0)checkScreen();
                long wall=now();
                if(wall==t)continue;
                int use=screen();
                Signal s=sound.finish(t,motion(),lux,use);
                db.signal(s);
                if(s.valid())invalid=0;else invalid++;
                if(invalid>=5)throw new IllegalStateException();
                active=use==2?active+1:0;
                Wake.consider(this,db,started,wall);
                if(active>=8&&(wall-started>=120||autoSession&&!bedtimeWindow(wall)&&wall-started>=20))break;
                sound=new Sound();t=wall;
            }
        }catch(Exception|LinkageError e){
            failed=true;db.prefs.edit().putBoolean("micError",true).apply();
        }finally{
            if(acoustic!=null)acoustic.close();
            if(record!=null){
                try{record.stop();}catch(RuntimeException ignored){}
                record.release();
            }
            long from=started,until=now();
            if(autoSession&&(falseStart||until-from<20))db.discard(from,until);
            else db.run(from,until);
            ui.post(()->{
                if(destroyed)return;
                release();running=false;
                if(!falseStart&&!failed&&until-from>=110)db.prefs.edit().putLong("skip",evening(from)).apply();
                if(armed){
                    try{note();}catch(RuntimeException e){armed=false;stopSelf();}
                    if(falseStart)ui.postDelayed(this::probe,500);
                }else{stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
                Store.worker.execute(db::sync);
            });
        }
    }
    private void release(){
        if(sensors!=null)sensors.unregisterListener(this);
        if(lock!=null&&lock.isHeld())lock.release();
    }
    @Override public void onDestroy(){
        destroyed=true;stopping=true;armed=false;running=false;instance=null;
        if(registered)unregisterReceiver(receiver);
        release();super.onDestroy();
    }
}
