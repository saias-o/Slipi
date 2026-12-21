package fr.slipi.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.inspector.WindowInspector;
import android.widget.*;
import java.util.*;
import java.time.*;
import java.io.*;
import static fr.slipi.app.Model.*;

public final class QA extends Instrumentation {
    static volatile boolean fired;
    static volatile long at;
    static void markAlarm(Context c){
        if(!c.getPackageName().equals("fr.slipi.qa"))throw new IllegalStateException();
        at=System.currentTimeMillis();fired=true;
    }
    private final StringBuilder log=new StringBuilder();
    private Main m;
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);log.append(name).append(" OK\n");}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Context c=getTargetContext();Bundle out=new Bundle();
        try{
            check("fr.slipi.qa".equals(c.getPackageName()),"isolated test package");
            Store db=Store.get(c);db.clear();
            try(Acoustic classifier=new Acoustic(c)){
                Sound summary=new Sound();long start=SystemClock.elapsedRealtime();
                short[] pcm=new short[1600];Random noise=new Random(1);
                for(int i=0;i<200;i++){
                    for(int j=0;j<pcm.length;j++)pcm[j]=(short)(noise.nextGaussian()*300*(1+Math.sin(i*.18)));
                    classifier.append(pcm,pcm.length,summary);summary.append(pcm,pcm.length);
                }
                check(summary.windows>=19,"YAMNet "+summary.windows+" windows in "+(SystemClock.elapsedRealtime()-start)+" ms");
                Signal signal=summary.finish(now()-1,.034,1,0);db.signal(signal);
                check(db.samples(now()-2,now()).size()==1,"signals stored");
            }
            for(String category:new String[]{"snoring","breathing","footsteps","speech"}){
                int[] hits=new int[5];int n=0,files=0;
                for(String f:c.getAssets().list(""))if(f.startsWith(category+"_")&&f.endsWith(".pcm")){
                    try(Acoustic classifier=new Acoustic(c);DataInputStream src=new DataInputStream(c.getAssets().open(f))){
                        Sound summary=new Sound();short[] pcm=new short[1600];files++;
                        int len=src.available()/2;
                        for(int i=0;i<len-pcm.length;i+=pcm.length){
                            for(int j=0;j<pcm.length;j++)pcm[j]=Short.reverseBytes(src.readShort());
                            classifier.append(pcm,pcm.length,summary);
                        }
                        n+=summary.windows;for(int j=0;j<5;j++)hits[j]+=summary.tags[j];
                    }
                }
                log.append(category+" files="+files+" frames="+n+" "+Arrays.toString(hits)+"\n");
            }
            check(Wake.possible(c),"exact alarm permission");
            Wake.arm(c,540,false,60,now());
            check(Wake.target(c)==nextWake(now(),540),"09:00 deadline");
            long goal=System.currentTimeMillis()+3600;
            AlarmManager am=c.getSystemService(AlarmManager.class);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(goal,Wake.show(c)),Wake.signal(c,Wake.target(c),false));
            for(int i=0;i<140&&!fired;i++)SystemClock.sleep(90);
            SystemClock.sleep(180);
            boolean consumed=Wake.target(c)==0;
            Wake.disable(c);Ring.stop(c);
            check(fired&&consumed,"silent start of alarm service, delay "+(at-goal)+"ms, one shot consumed");
            runOnMainSync(()->{
                try(android.content.res.AssetFileDescriptor fd=c.getResources().openRawResourceFd(R.raw.aube)){
                    android.media.MediaPlayer player=new android.media.MediaPlayer();
                    player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
                    player.prepare();check(player.getDuration()==9000,"decode alarm tone");player.release();
                }catch(Exception e){throw new RuntimeException(e);}
            });
            m=(Main)startActivitySync(new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            SystemClock.sleep(550);
            runOnMainSync(()->{
                m.history=db.all();m.tab=0;m.render(false);
                render("home");m.tab=1;m.render(false);render("empty");
            });
            ArrayList<Night> history=new ArrayList<>();
            for(int i=85;i>=0;i--){
                LocalDate day=LocalDate.now().minusDays(i);
                long b=epoch(day,435+(i*19)%59),a=b-477+(i*37)%120;
                if(i==0){b=epoch(day,462);a=b-473;}
                Night n=new Night(day,a,b);n.off=a-15;n.on=b+2;n.status=i==0?PENDING:i%4==0?AUTO:i%2==0?CONFIRMED:EDITED;
                Map<Long,Signal> data=new TreeMap<>();
                for(int j=0;j<n.total();j++){
                    if((j>=206&&j<224)||j>=350&&j<356)continue;
                    int cycle=(j+36)%99;
                    boolean still=cycle<41,variable=cycle>71;
                    double level=(still?-58:variable?-54:-50)+(j%3)*.65;
                    int[] tags={j%23<3?4:0,j%8<3?7:0,j%87==0?2:0,j%54==0?1:0,0};
                    Signal s=new Signal(a+j,level,still?2:variable?9:5,still?.56:variable?.08:.32,still?.01:variable?.015:.038,0,j>252&&j<=260?2:0,tags,61);
                    data.put(s.t,s);if(i==0)db.signal(s);
                }
                analyze(n,history,data,Collections.emptyList());db.put(n);history.add(n);
            }
            runOnMainSync(()->{
                m.history=db.all();m.tab=5;m.render(false);render("night");
                m.tab=0;m.render(false);render("tonight");
                LinearLayout feed=(LinearLayout)m.scroll.getChildAt(0);
                View debt=feed.getChildAt(1),stats=feed.getChildAt(2);
                check(debt.getTop()>=m.scroll.getHeight(),"debt below the fold");
                m.scroll.scrollTo(0,debt.getTop()-m.top);
                check(m.tab==0,"debt visible before stats");
                bitmap(m.root,"scroll",m.root.getWidth(),m.root.getHeight());
                m.scroll.scrollTo(0,stats.getTop());
                check(m.tab==1&&m.navItems[2].isSelected(),"scroll activates stats");
                m.scroll.scrollTo(0,0);
                check(m.tab==0&&m.navItems[0].isSelected(),"return to tonight");
                m.tab=1;m.period=0;m.render(false);render("stats");
                m.period=1;m.render(false);render("month");
                m.period=2;m.render(false);render("year");
                m.period=3;m.render(false);render("alltime");
                m.tab=2;m.render(false);render("journal");
                m.tab=4;m.selected=LocalDate.now();m.render(false);render("details");
                m.tab=3;m.render(false);render("options");
                m.planSheet();
            });
            SystemClock.sleep(450);
            if(Build.VERSION.SDK_INT>=29)runOnMainSync(()->{
                for(View view:WindowInspector.getGlobalWindowViews())if(view!=m.getWindow().getDecorView()&&view.getWidth()>0){
                    bitmap(view,"plan",view.getWidth(),view.getHeight());break;
                }
            });
            Night saved=db.all().get(1);
            saved.status=PENDING;db.put(saved);db.sync();
            check(db.all().get(1).status==AUTO,"catch up evening validation");
            Night recent=db.all().get(0);
            check(recent.hasPhases()&&recent.sounds[1]>40,"load sleep data");
            db.confirm(recent);db.sync();
            check(db.all().get(0).status==CONFIRMED,"manual validation");
            db.edit(recent,recent.day,recent.a+10,recent.b-12);db.sync();
            Night edited=db.all().get(0);
            check(edited.status==EDITED&&edited.a==recent.a+10&&edited.b==recent.b-12&&edited.hasPhases(),"correction preserved");
            db.erase(edited);db.sync();
            check(db.all().size()==85,"night deletion");
            db.clear();check(db.all().isEmpty(),"erase");
            long morning=epoch(LocalDate.now().minusDays(1),450);
            long start=morning-536;
            db.prefs.edit().putLong("since",start-1).apply();
            db.run(start,morning);
            for(int j=0;j<536;j++){
                int[] tags={j%47<6?4:0,7,j<31?38:0,0,0};
                db.signal(new Signal(start+j,-58+j%7,j<31?9:3,j%9*.1,.01,0,0,tags,61));
            }
            db.sync();Night monitored=db.all().get(0);
            check(monitored.a>=start+31&&monitored.b<=morning&&monitored.hasPhases()&&monitored.status==AUTO,"sensor-only night and delayed onset without usage permission");
            db.clear();
            long five=epoch(LocalDate.now().minusDays(1),300);
            db.prefs.edit().putLong("since",five-600).apply();
            db.run(five-530,five-3);db.resetFrom(five-3);db.run(five,five+240);
            for(int j=0;j<240;j++)db.signal(new Signal(five+j,-56+j%4,3+j%2,.2,.01,0,0));
            db.sync();Night last=db.all().get(0);
            check(db.all().size()==1&&last.off==five&&last.a>=five&&last.b<=five+240,"05:00 last lock and no earlier sleep counted");
            check(m.plan().goal==480,"default eight-hour goal");
            db.prefs.edit().putInt("goal",450).commit();
            Plan plan=new Plan(db.all(),now(),db.prefs.getInt("goal",480),0,0);
            check(plan.debt==450-last.duration()&&plan.recovery==30,"rolling debt using saved goal");
            db.clear();
            runOnMainSync(()->m.finishAndRemoveTask());
            out.putString("results",log.toString());finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            out.putString("results",log.toString());out.putString("error",android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,out);
        }
    }
    void render(String file){
        int w=m.dp(372),h=m.dp(828);
        if(m.top==0){m.top=m.dp(32);m.bottom=m.dp(24);m.render(false);}
        m.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        m.root.layout(0,0,w,h);bitmap(m.root,file,w,h);
        if(file.equals("details")||file.equals("month")){
            View full=m.scroll.getChildAt(0);bitmap(full,file+"_full",w,full.getHeight());
        }
    }
    void bitmap(View view,String name,int w,int h){
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);canvas.drawColor(Art.BG);view.draw(canvas);
        try(FileOutputStream file=m.openFileOutput(name+".png",0)){
            b.compress(Bitmap.CompressFormat.PNG,95,file);
        }catch(IOException e){throw new RuntimeException(e);}
        b.recycle();
    }
}
