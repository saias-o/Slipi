package fr.slipi.app;

import java.time.*;
import java.util.*;
import static fr.slipi.app.Model.*;

public class Checks {
    static int checks=0;
    static void ok(boolean b,String title){
        if(!b)throw new AssertionError(title);
        System.out.println("OK  "+title);checks++;
    }
    static Signal frame(long t,int i){
        int cycle=(i+15)%98;
        boolean still=cycle<43,variable=cycle>71;
        double db=still?-59:variable?-54:-50;
        return new Signal(t,db+(i%3)*.65,still?2:variable?9:5,still?.56:variable?.08:.32,still?.01:variable?.015:.038,0,0);
    }
    public static void main(String[] args){
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"));
        LocalDate day=LocalDate.of(2026,12,16);
        long a=epoch(day.minusDays(1),1380),b=a+504;
        List<Event> ev=Arrays.asList(new Event(a,OFF),new Event(a+230,ON),new Event(a+231,OFF),new Event(a+300,ON),new Event(a+308,OFF),new Event(b,ON));
        List<Part> raw=gaps(ev),merged=merged(raw);
        ok(merged.size()==1&&merged.get(0).a==a&&merged.get(0).b==b,"brief screen wakes are merged");
        ok(gaps(Arrays.asList(new Event(a,DOWN),new Event(b,BOOT))).get(0).type==POWER,"shutdown and restart");
        ok(gaps(Arrays.asList(new Event(a,OFF))).isEmpty(),"no invented wake");
        List<Night> history=new ArrayList<>();
        Part range=best(day,merged,history);
        ok(range!=null,"selects overnight interval");
        Night n=predict(range,history,new HashMap<>(),raw,b+2);
        ok(n.minutes(UNKNOWN)>450&&n.minutes(AWAKE)==8&&!n.hasPhases(),"screen only, no fake stages");
        ok(!n.due(epoch(day,1199),1200)&&n.due(epoch(day,1200),1200),"20 h threshold");
        n.status=CONFIRMED;
        ok(!n.due(epoch(day,1210),1200),"confirmed never auto-overwritten");
        for(int i=1;i<=12;i++){
            Night p=new Night(day.minusDays(i),a-i*1440+36,b-i*1440-17);
            p.status=AUTO;p.off=a-i*1440;p.on=b-i*1440;history.add(p);
        }
        ok(offset(history,day,true,n)==13,"no automatic feedback loop");
        for(Night p:history)p.status=EDITED;
        ok(offset(history,day,true,n)>=29&&offset(history,day,false,n)<=-12,"learns both personal offsets");
        Map<Long,Signal> data=new TreeMap<>();
        for(int i=0;i<b-a;i++)if(i<210||i>=250)data.put(a+i,frame(a+i,i));
        Night audio=predict(range,history,data,raw,b+5);
        System.out.println("STAGES "+Arrays.toString(new int[]{audio.minutes(AWAKE),audio.minutes(REM),audio.minutes(LIGHT),audio.minutes(UNKNOWN),audio.minutes(DEEP)}));
        int sum=0;long prev=audio.a;
        for(Part p:audio.parts){if(prev!=p.a)throw new AssertionError("gap");sum+=p.b-p.a;prev=p.b;}
        ok(audio.hasPhases()&&audio.minutes(UNKNOWN)>=40&&sum==audio.total(),"complete disjoint timeline, incl missing audio");
        ok(audio.minutes(REM)>0&&audio.minutes(DEEP)>0&&audio.minutes(LIGHT)>0,"distinct patterns produce distinct states");
        double[] base=audio.base.clone();
        history.get(0).base=new double[]{-28,-17,5,8,.13,.25};
        ok(adapt(base,history,day)[0]>base[0],"rolling noise adaptation");
        Stats stats=new Stats();stats.add(n);stats.add(audio);
        ok(stats.analyzed==1&&stats.count==2&&stats.sum()==audio.total()+n.total(),"duration and coverage");
        Stats times=new Stats();
        times.add(new Night(day,a+50,b));times.add(new Night(day,a+70,b+20));
        ok(times.typical(true)==0&&times.typical(false)==minute(b+10),"circular average at midnight");
        LocalDate dst=LocalDate.of(2026,3,29);
        ok(epoch(dst,480)-epoch(dst.minusDays(1),1380)==480,"daylight saving time");
        Sound s=new Sound();
        short[] buf=new short[1600];
        for(int i=0;i<600;i++){
            Arrays.fill(buf,(short)(100+80*Math.sin(i*Math.PI/20)));
            s.append(buf,buf.length);
        }
        Signal f=s.finish(a,0,0,0);
        ok(f.valid()&&f.rhythm>.9&&buf[0]==0,"envelope analysis and PCM clearing");
        s=new Sound();
        for(int i=0;i<600;i++)s.append(buf,buf.length);
        ok(!s.finish(a,0,0,0).valid(),"muted microphone");
        for(int i=0;i<500;i++)data.put(a+i,new Signal(a+i,-55,.1,.1,.002,0,0));
        Night flat=new Night(day,a,a+500);
        analyze(flat,history,data,Collections.emptyList());
        ok(flat.minutes(UNKNOWN)==500,"featureless signal");
        long limit=epoch(day,540);
        ok(nextWake(epoch(day,473),540)==limit&&nextWake(limit,540)==limit+1440,"09:00 limit and daily recurrence");
        long probe=limit-40;
        data.clear();
        Night live=new Night(day,probe-450,probe);
        live.base=new double[]{-58,-47,3,7,.01,.4};
        for(long t=probe-7;t<probe;t++)data.put(t,new Signal(t,-44,8,.27,.044,4,0));
        live.add(live.a,probe-10,DEEP);live.add(probe-10,probe,LIGHT);
        ok(favorable(probe,limit,60,live,data),"early wake at 08:20 on a favorable transition");
        ok(!favorable(probe,limit,30,live,data)&&!favorable(probe,probe,60,live,data),"never outside the window");
        data.remove(probe-2);
        ok(!favorable(probe,limit,60,live,data),"missing sensor defers to the deadline");
        data.put(probe-2,frame(probe-2,90));
        for(int state:new int[]{DEEP,UNKNOWN,REM}){
            live.parts.clear();live.add(live.a,probe,state);
            ok(!favorable(probe,limit,60,live,data),"no early wake in state "+state);
        }
        long evening=epoch(day,1200);
        ok(!shouldStart(evening-1,-1,false)&&shouldStart(evening,-1,false),"screen off before and at 20:00");
        ok(!shouldStart(evening+1,-1,true)&&shouldStart(evening+301,-1,false),"screen on and after midnight");
        ok(!shouldStart(evening+600,-1,false)&&!shouldStart(evening+410,evening(evening),false),"morning and manually stopped night");
        float[] scores=new float[521];
        scores[38]=.9f;ok(Sound.classify(scores)==0,"snoring");
        scores[0]=.81f;ok(Sound.classify(scores)==2,"speech masks a mixed window");
        scores[0]=0;scores[38]=0;scores[36]=.6f;
        ok(Sound.classify(scores)==1,"breathing");
        scores[48]=.55f;ok(Sound.classify(scores)==3,"footsteps excluded");
        data.clear();
        for(int i=0;i<320;i++)data.put(evening+i,new Signal(evening+i,-50,3,.2,.01,0,i>=12&&i<16?2:0,
              new int[]{0,0,i<87?29:0,0,0},61));
        ok(quiet(data,evening,true,new double[]{-50,-41,3,7,.01,.3})>=87,"sustained conversation delays predicted onset");
        Cycles cycles=new Cycles(a,day,Collections.emptyList());
        ok(cycles.context(a+47)==0,"no imposed cycle on an unobserved night");
        cycles.boundary(a+82,1.3);cycles.boundary(a+166,1.3);
        ok(cycles.context(a+206)<-.7&&cycles.context(a+248)>.7,"middle and end from two previous cycles");
        ok(cycles.context(a+400)==0,"no projection across a long signal gap");
        Night previous=new Night(day.minusDays(1),a-1440,a-1440+390);
        previous.base=base.clone();
        for(int i=0;i<4;i++){
            long st=previous.a+94*i;
            previous.add(st,st+70,LIGHT);previous.add(st+70,st+94,REM);
        }
        previous.add(previous.a+376,previous.b,LIGHT);
        Cycles informed=new Cycles(a,day,Collections.singletonList(previous));
        ok(informed.context(a+94)>.4&&informed.context(a+49)<-.4,"previous night's stage sequence");
        live.parts.clear();live.add(live.a,probe,LIGHT);
        for(long t=probe-4;t<probe;t++)data.put(t,new Signal(t,-57,4,.3,.038,0,0));
        live.cycleEvidence=-1;
        ok(!favorable(probe,limit,60,live,data),"ambiguous at midcycle");
        live.cycleEvidence=1;
        ok(favorable(probe,limit,60,live,data),"same movement at a supported cycle boundary");
        data.put(probe-2,new Signal(probe-2,-44,8,.27,.15,4,0,new int[]{0,0,20,0,0},61));
        ok(!favorable(probe,limit,60,live,data),"voice still blocks early wake at boundary");
        long five=epoch(day,300),nine=epoch(day,540);
        List<Event> late=Arrays.asList(new Event(a-165,OFF),new Event(five-3,ON),new Event(five-3,UNLOCK),new Event(five,OFF),new Event(nine,ON),new Event(nine,UNLOCK));
        long cutoff=lastReset(day,late,0);
        Part picked=screenNight(day,gaps(late),Collections.emptyList(),cutoff);
        ok(cutoff==five-3&&picked!=null&&picked.a==five&&picked.b==nine,"05:00 last lock wins over a long earlier gap");
        ok(restartOnUse(five-1,true,true,false)&&!restartOnUse(five,true,false,false),"unlock restarts, a notification does not");
        ok(!restartOnUse(epoch(day,360),true,true,false)&&!restartOnUse(five,false,true,false)&&!restartOnUse(five,true,true,true),"morning, manual and finished sessions are safe");
        ok(shouldStart(five,-1,false)&&!shouldStart(five,-1,true),"05:00 rearm on lock");
        List<Event> lit=Arrays.asList(new Event(a,OFF),new Event(five-1,ON),new Event(five,OFF),new Event(nine,ON));
        ok(screenNight(day,gaps(lit),Collections.emptyList(),0).a==a,"notification alone preserves start");
        ok(screenNight(day,gaps(late),Collections.emptyList(),five+20)==null,"no resurrection of abandoned attempt");
        List<Night> personal=new ArrayList<>();
        for(int i=1;i<=5;i++){
            Night earlier=new Night(day.minusDays(i),five-i*1440-60,nine-i*1440);
            earlier.off=five-i*1440;earlier.on=earlier.b;earlier.status=EDITED;personal.add(earlier);
        }
        ok(predict(picked,personal,new TreeMap<>(),Collections.emptyList(),nine+30).a>=five,"correction bias cannot predate last lock");
        long noon=epoch(day,720);
        Plan empty=new Plan(Collections.emptyList(),noon,480,0,60);
        ok(empty.count==0&&empty.debt==0&&minute(empty.bed)==1425,"no invented debt, initial bedtime at 23:45");
        ArrayList<Night> logs=new ArrayList<>();
        long wake=epoch(day,480);
        Night shortNight=new Night(day.minusDays(2),wake-2880-420,wake-2880);
        shortNight.off=shortNight.a-20;shortNight.status=EDITED;
        logs.add(shortNight);logs.add(new Night(day,wake-510,wake));
        logs.add(new Night(day.minusDays(7),wake-10080-180,wake-10080));
        Plan plan=new Plan(logs,noon,480,nine+1440,60);
        ok(plan.count==2&&plan.debt==30,"rolling seven days, excludes missing and older days");
        ok(plan.latency==20&&plan.recovery==10&&minute(plan.bed)==1410&&plan.wake==wake+1440,"bedtime uses first smart wake, latency and debt");
        shortNight.a+=180;shortNight.off=shortNight.a-20;
        Plan change=new Plan(logs,noon,480,0,0);
        ok(change.debt==210&&change.recovery==30&&change.habit,"debt follows edits and bedtime advance is capped");
        Plan modified=new Plan(logs,noon,420,0,0);
        ok(modified.debt==90,"custom sleep goal");
        Plan fixed=new Plan(logs,noon,480,nine+1440,0);
        ok(fixed.bed==change.bed+60,"fixed alarm versus habitual wake");
        Plan afterMidnight=new Plan(logs,epoch(day.plusDays(1),15),480,0,0);
        ok(afterMidnight.through.equals(day)&&afterMidnight.wake==wake+1440,"late bedtime stays on the current night");
        Plan clockChange=new Plan(Collections.emptyList(),epoch(dst.minusDays(1),720),480,epoch(dst,480),0);
        ok(clockChange.wake-clockChange.bed==495,"elapsed bedtime across DST");
        System.out.println(checks+" checks passed");
    }
}
