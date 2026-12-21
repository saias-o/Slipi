package fr.slipi.app;

import java.time.*;
import java.util.*;
import static java.lang.Math.*;

/** All intervals are half-open and use UTC epoch minutes. The key is the local wake date. */
final class Model {
    static final int PENDING=0, AUTO=1, CONFIRMED=2, EDITED=3, HIDDEN=4;
    static final int AWAKE=0, REM=1, LIGHT=2, UNKNOWN=3, DEEP=4, TYPES=5;
    static final int SCREEN=1, SENSORS=2, POWER=4;
    static final int OFF=0, ON=1, UNLOCK=2, DOWN=3, BOOT=4;
    static final int MAX=16*60;
    static long now(){return System.currentTimeMillis()/60000;}
    static long epoch(LocalDate day, int minute){
        return day.atStartOfDay().plusMinutes(minute).atZone(ZoneId.systemDefault()).toEpochSecond()/60;
    }
    static ZonedDateTime local(long t){return Instant.ofEpochSecond(t*60).atZone(ZoneId.systemDefault());}
    static LocalDate date(long t){return local(t).toLocalDate();}
    static int minute(long t){return local(t).toLocalTime().toSecondOfDay()/60;}
    static int diff(int a,int b){return Math.floorMod(a-b+720,1440)-720;}
    static double clip(double x,double a,double b){return max(a,min(b,x));}
    static double unit(double x){return clip(x,0,1);}
    static int roundInt(double a){return (int)Math.round(a);}
    static final class Part {
        long a,b;
        final int type;
        Part(long a,long b,int type){this.a=a;this.b=b;this.type=type;}
    }
    static final class Night {
        LocalDate day;
        long a,b,off,on;
        int hintA,hintB,status,source;
        double[] base=new double[0];
        int[] sounds=new int[5];
        int listened;
        double cycleEvidence;
        final ArrayList<Part> parts=new ArrayList<>();
        Night(LocalDate day,long a,long b){this.day=day;this.a=a;this.b=b;}
        int total(){return (int)(b-a);}
        int duration(){return total()-minutes(AWAKE);}
        int minutes(int type){
            int result=0;
            for(Part p:parts) if(p.type==type) result+=p.b-p.a;
            return result;
        }
        boolean trained(){return status==CONFIRMED||status==EDITED;}
        boolean hasPhases(){return minutes(REM)+minutes(LIGHT)+minutes(DEEP)>0;}
        void add(long from,long to,int type){
            if(to<=from)return;
            Part prev=parts.isEmpty()?null:parts.get(parts.size()-1);
            if(prev!=null&&prev.b==from&&prev.type==type)prev.b=to;
            else parts.add(new Part(from,to,type));
        }
        boolean due(long at,int deadline){
            if(status!=PENDING)return false;
            long time=epoch(day,deadline);
            if(time<b)time=epoch(day.plusDays(1),deadline);
            return at>=time;
        }
    }
    static final class Signal {
        final long t;
        // dB relative to full scale, amplitude spread, envelope periodicity, movement, lux
        final double db,spread,rhythm,move,lux;
        final int screen,windows;
        final int[] tags;
        Signal(long t,double db,double spread,double rhythm,double move,double lux,int screen){
            this(t,db,spread,rhythm,move,lux,screen,new int[5],0);
        }
        Signal(long t,double db,double spread,double rhythm,double move,double lux,int screen,int[] tags,int windows){
            this.t=t;this.db=db;this.spread=spread;this.rhythm=rhythm;this.move=move;this.lux=lux;this.screen=screen;
            this.tags=tags;this.windows=windows;
        }
        double unrelated(){return unit((tags[2]+tags[3]+tags[4])/(double)max(1,windows));}
        double breathing(){return unit((tags[0]+tags[1])/(double)max(1,windows));}
        boolean heard(int category){return windows>=15&&tags[category]>=(category<2?2:1);}
        boolean valid(){return db > -93 && db < -1 && spread>=0;}
    }
    static final class Event {
        final long t;final int what;
        Event(long t,int what){this.t=t;this.what=what;}
    }

    /** Merge transient screen wakes. Preserve actual interruptions separately for the timeline. */
    static List<Part> gaps(List<Event> events){
        List<Part> out=new ArrayList<>();
        long off=0,on=0;
        boolean down=false;
        for(Event e:events){
            if(e.what==OFF||e.what==DOWN){
                if(off==0)off=e.t;
                if(e.what==DOWN)down=true;
            }else if(off!=0){
                on=e.t;
                if(on>off)out.add(new Part(off,on,down?POWER:SCREEN));
                down=false;off=0;
            }
        }
        return out;
    }
    static List<Part> merged(List<Part> raw){
        ArrayList<Part> out=new ArrayList<>();
        for(Part g:raw){
            if(g.b-g.a<2)continue;
            Part prev=out.isEmpty()?null:out.get(out.size()-1);
            long gap=prev==null?999:g.a-prev.b;
            if(prev!=null && (gap<=8 || (gap<=27 && prev.b-prev.a>=40 && g.b-g.a>=35))
                    &&g.b-prev.a<=MAX){
                out.set(out.size()-1,new Part(prev.a,g.b,prev.type|g.type));
            }else out.add(new Part(g.a,g.b,g.type));
        }
        return out;
    }
    static double weight(Night n,LocalDate day){
        long age=day.toEpochDay()-n.day.toEpochDay();
        if(age<=0||!n.trained())return 0;
        boolean same=(n.day.getDayOfWeek().getValue()>5)==(day.getDayOfWeek().getValue()>5);
        return exp(-age/52.)*(same?1:.50);
    }
    static double averageTime(List<Night> history,LocalDate day,boolean start){
        int ref=start?1410:450;
        double sum=0,w=2;
        for(Night n:history){
            double p=weight(n,day);
            if(p<0.001)continue;
            sum+=p*diff(minute(start?n.a:n.b),ref);w+=p;
        }
        return ref+sum/w;
    }

    /** Kernel regression on user-confirmed residuals. Machine approvals never become labels. */
    static int offset(List<Night> history,LocalDate day,boolean start,Night cur){
        int hint=start?cur.hintA:cur.hintB;
        boolean measured=(cur.source&SENSORS)!=0;
        int prior=measured?hint:(start?13:-2);
        double sum=1.6*prior,weights=1.6;
        for(Night n:history){
            if(n.off<=0||n.on<=n.off)continue;
            double w=weight(n,day);
            if(w<.001)continue;
            int original=start?n.hintA:n.hintB;
            long observed=start?n.a-n.off:n.b-n.on;
            if(abs(observed)>150)continue;
            boolean has=(n.source&SENSORS)!=0;
            int timeDiff=diff(minute(start?n.off:n.on),minute(start?cur.off:cur.on));
            w*=.25+.75*exp(-abs(timeDiff)/140.);
            if(measured && has)w*=.32+.68*exp(-abs(hint-original)/18.);
            if(measured!=has)w*=.55;
            sum+=w*(clip(observed,-90,105)+(has&&measured?.55*(hint-original):0));
            weights+=w;
        }
        return roundInt(clip(sum/weights,-95,start?245:105));
    }
    static Part best(LocalDate day, List<Part> intervals, List<Night> history){
        double start=averageTime(history,day,true),end=averageTime(history,day,false);
        Part choice=null;
        double high=1.45;
        for(Part p:intervals){
            if(p.b-p.a<115||p.b-p.a>MAX||!date(p.b).equals(day))continue;
            int ds=abs(diff(minute(p.a),roundInt(start))),de=abs(diff(minute(p.b),roundInt(end)));
            double score=min(510,p.b-p.a)/115.+1.2-(ds+de)/235.0-max(0,p.b-p.a-600)/160.;
            if(de>390&&ds>390)continue;
            if(score>high){high=score;choice=p;}
        }
        return choice;
    }
    static double quantile(double[] v,int n,double q){
        Arrays.sort(v,0,n);
        return v[(int)round(q*(n-1))];
    }
    /** Baselines for the room, phone placement and microphone gain. */
    static double[] baseline(Collection<Signal> data,long start,long end){
        double[] db=new double[data.size()],spread=db.clone(),moves=db.clone(),rhythm=db.clone();
        int n=0;
        for(Signal s:data)if(s.t>=start&&s.t<end&&s.valid()&&s.screen<2){
            db[n]=s.db;spread[n]=s.spread;moves[n]=max(0,s.move);rhythm[n]=s.rhythm;n++;
        }
        if(n<15)return new double[0];
        return new double[]{quantile(db,n,.22),quantile(db,n,.85),quantile(spread,n,.5),
                quantile(spread,n,.87),quantile(moves,n,.85),quantile(rhythm,n,.5)};
    }
    static double[] adapt(double[] cur,List<Night> history,LocalDate day){
        double[] ref=cur.length>0?cur.clone():new double[]{-58,-46,3,8,.014,.3};
        double w=2.2;
        for(int i=0;i<ref.length;i++)ref[i]*=w;
        for(Night n:history){
            long age=day.toEpochDay()-n.day.toEpochDay();
            if(n.base.length!=ref.length||age<=0||age>50||n.status==HIDDEN)continue;
            double k=(n.trained()?1:.55)*exp(-age/12.);
            for(int i=0;i<ref.length;i++)ref[i]+=k*n.base[i];
            w+=k;
        }
        for(int i=0;i<ref.length;i++)ref[i]/=w;
        return ref;
    }
    static double activity(Signal s,double[] ref){
        double noise=unit((s.db-ref[0]-1.2)/max(7,ref[1]-ref[0]+3));
        double bursts=unit((s.spread-ref[2]+1)/max(4,ref[3]-ref[2]+2));
        double move=unit((s.move-.008)/max(.055,ref[4]*2.2));
        double light=unit((s.lux-4)/55.);
        double respiratory=unit(s.breathing()*5);
        double background=unit(s.unrelated()*3);
        double room=(.28*noise+.23*bursts)*(1-.60*respiratory)*(1-.68*background);
        return unit(room+.55*move+.16*light+.21*unit(s.tags[3]/5.)+(s.screen==2?.85:s.screen==1?.24:0));
    }
    /** Find sustained quiet at either boundary, ignoring isolated sound bursts. */
    static int quiet(Map<Long,Signal> samples,long anchor,boolean start,double[] ref){
        int horizon=start?240:95;
        int span=start?16:10;
        int lastActivity=0;
        for(int shift=0;shift<horizon;shift++){
            int n=0,calm=0;
            boolean awake=false;
            for(int j=0;j<span;j++){
                long t=anchor+(start?shift+j:-shift-j-1);
                Signal s=samples.get(t);
                if(s!=null&&s.valid()){
                    n++;
                    if(s.screen==2||s.tags[2]>10||s.tags[3]>8||s.move>.40){
                        awake=true;if(j==0)lastActivity=shift+1;
                    }
                    if(activity(s,ref)<.43&&s.unrelated()<.3&&s.screen!=2)calm++;
                }
            }
            if(!awake&&n>=span-3&&calm>=n-2)return start?shift+5:-shift;
        }
        return start?Math.max(13,lastActivity+5):-Math.max(2,lastActivity);
    }
    static Night predict(Part range,List<Night> history,Map<Long,Signal> samples,List<Part> raw,long now){
        Night n=new Night(date(range.b),range.a,range.b);
        n.off=n.a;n.on=n.b;n.source=range.type;
        n.base=baseline(samples.values(),n.a,n.b);
        if(n.base.length>0)n.source|=SENSORS;
        double[] ref=adapt(n.base,history,n.day);
        n.hintA=quiet(samples,n.off,true,ref);
        n.hintB=quiet(samples,n.on,false,ref);
        n.a+=Math.max(0,offset(history,n.day,true,n));
        n.b=min(now,n.b+offset(history,n.day,false,n));
        if(!date(n.b).equals(n.day))n.b=n.on;
        if(n.total()<55||n.total()>MAX){n.a=n.off;n.b=n.on;}
        analyze(n,history,samples,raw);
        return n;
    }

    /** A weak timing prior. Only completed, previously inferred REM episodes update it. */
    static final class Cycles {
        long anchor;
        double sum,weight;
        Cycles(long start,LocalDate day,List<Night> history){
            for(Night n:history){
                long age=day.toEpochDay()-n.day.toEpochDay();
                if(age<1||age>30||n.base.length==0||n.minutes(UNKNOWN)>.35*n.total())continue;
                anchor=n.a;
                for(int i=0;i+1<n.parts.size();i++){
                    Part p=n.parts.get(i);
                    if(p.type==REM&&p.b-p.a>=6&&n.parts.get(i+1).type!=UNKNOWN)
                        boundary(p.b,.28*exp(-age/9.));
                }
            }
            anchor=start;
        }
        void boundary(long t,double confidence){
            long length=t-anchor;
            if(length<55)return;
            if(length<=138){
                double k=confidence;
                if(weight>0)k*=1./(1+abs(length-sum/weight)/24.);
                sum+=length*k;weight+=k;
            }
            anchor=t;
        }
        double context(long t){
            if(weight<.05)return 0;
            double pos=(t-anchor)/(sum/weight);
            double strength=unit(weight/2.);
            if(pos<0||pos>1.3)return 0;
            // Negative in the middle, positive near a plausible transition. No free-running clock.
            return strength*(unit(1.2-abs(pos-1.)*4)-unit(1.35-abs(pos-.43)*3.6));
        }
    }

    // Score consecutive two-minute windows. No stage is assigned from wall time alone.
    static void analyze(Night n,List<Night> history,Map<Long,Signal> samples,List<Part> raw){
        n.parts.clear();
        Arrays.fill(n.sounds,0);n.listened=0;
        for(Signal s:samples.values())if(s.t>=n.a&&s.t<n.b&&s.valid()&&s.windows>=15){
            n.listened++;
            for(int i=0;i<5;i++)if(s.heard(i))n.sounds[i]++;
        }
        n.base=baseline(samples.values(),n.a,n.b);
        if(n.base.length>0)n.source|=SENSORS;
        else n.source&=~SENSORS;
        double[] ref=adapt(n.base,history,n.day);
        int count=(n.total()+1)/2;
        boolean[] active=new boolean[n.total()];
        for(int i=1;i<raw.size();i++){
            long a=raw.get(i-1).b,b=raw.get(i).a;
            if(b-a<3||b-a>30)continue;
            for(long t=max(n.a,a);t<min(n.b,b);t++)active[(int)(t-n.a)]=true;
        }
        double[][] score=new double[count][4];
        boolean[] observed=new boolean[count];
        double[] ambiguous=new double[count],otherEvidence=new double[count];
        int[] states=new int[count];
        Arrays.fill(states,UNKNOWN);
        for(int i=0;i<count;i++){
            long t=n.a+i*2;
            double act=0,rhy=0,var=0,motion=0,light=0;
            int k=0,awake=0;
            for(int j=0;j<2&&t+j<n.b;j++){
                Signal s=samples.get(t+j);
                if(active[i*2+j]||s!=null&&s.screen==2){active[i*2+j]=true;awake++;continue;}
                if(s==null||!s.valid()||n.base.length==0||s.unrelated()>.28)continue;
                act+=activity(s,ref);
                double resp=unit(s.breathing()*6),background=unit(s.unrelated()*5);
                rhy+=unit(.48+1.6*(s.rhythm-ref[5]))*(.7+.3*resp)*(1-.8*background);
                var+=unit(.4+(s.spread-ref[2])/max(4,ref[3]-ref[2]+2))*(1-.65*background)*(1-.4*resp);
                motion+=unit((s.move-.009)/max(.055,ref[4]*2.2));
                light+=unit((s.lux-3)/50.);
                k++;
            }
            if(awake>0)continue;
            if(k==0||k<2&&t+1<n.b)continue;
            observed[i]=true;
            act/=k;rhy/=k;var/=k;motion/=k;light/=k;
            ambiguous[i]=unit(.35+var-rhy*.42)*(1-unit(motion+.35*light));
            otherEvidence[i]=unit(motion+.5*light);
            double progress=(t-n.a)/(double)max(270,n.total());
            // These are heuristic relative scores, not calibrated clinical probabilities.
            score[i][0]=-1.6+2.7*act+1.5*motion+.60*light;
            score[i][1]=-.45+1.12*progress+1.05*var-.72*rhy-1.6*motion-.8*act
                    -(t-n.a<45?2:0)-(var<.43?1.2:0);
            score[i][2]=.39+.22*act-.2*motion;
            score[i][3]=.72+1.15*rhy-.87*var-1.6*act-1.8*motion-.98*progress
                    -(t-n.a<14?2:0);
            // Reject featureless or saturated windows where no structure is observable.
            if(n.base[1]-n.base[0]<.5&&n.base[3]<.65&&motion<.02)observed[i]=false;
        }
        decodeRuns(observed,score,states);
        Cycles cycles=new Cycles(n.a,n.day,history);
        int rem=0;
        for(int i=0;i<count;i++){
            long t=n.a+2*i;
            if(states[i]==REM)rem+=2;
            else{
                if(rem>=6&&observed[i])cycles.boundary(t,1.3);
                rem=0;
            }
            if(!observed[i])continue;
            double phase=cycles.context(t);
            if(phase<0){
                score[i][0]+=.85*phase*ambiguous[i];
                if(i>0&&states[i-1]==DEEP)score[i][3]-=.24*phase*ambiguous[i];
            }else{
                double corroboration=otherEvidence[i]+(i>0?otherEvidence[i-1]*.45:0);
                score[i][0]+=.78*phase*unit(corroboration);
                score[i][2]+=.24*phase*unit(corroboration)*ambiguous[i];
            }
        }
        n.cycleEvidence=cycles.context(n.b);
        decodeRuns(observed,score,states);
        for(int i=0;i<count;i++){
            long a=n.a+2*i;
            for(int j=0;j<2&&a+j<n.b;j++)n.add(a+j,a+j+1,active[i*2+j]?AWAKE:states[i]);
        }
    }
    static void decodeRuns(boolean[] observed,double[][] score,int[] states){
        int begin=0;
        while(begin<observed.length){
            if(!observed[begin]){begin++;continue;}
            int end=begin+1;while(end<observed.length&&observed[end])end++;
            decode(score,states,begin,end);begin=end;
        }
    }
    // Viterbi smoothing discourages very short episodes and direct REM/deep transitions.
    static void decode(double[][] score,int[] out,int a,int b){
        int[] type={AWAKE,REM,LIGHT,DEEP};
        int[][] prev=new int[b-a][4];
        double[] dp=score[a].clone();
        for(int i=a+1;i<b;i++){
            double[] next=new double[4];
            for(int to=0;to<4;to++){
                double best=-Double.MAX_VALUE;
                for(int from=0;from<4;from++){
                    double cost=from==to?0:from==2||to==2?.82:from==0||to==0?1.25:2.7;
                    if(dp[from]-cost>best){
                        best=dp[from]-cost; prev[i-a][to]=from;
                    }
                }
                next[to]=best+score[i][to];
            }
            dp=next;
        }
        int pick=0;
        for(int j=1;j<4;j++)if(dp[j]>dp[pick])pick=j;
        for(int i=b-1;i>=a;i--){out[i]=type[pick];pick=prev[i-a][pick];}
    }

    static long evening(long at){
        LocalDate d=date(at);
        return (minute(at)<1200?d.minusDays(1):d).toEpochDay();
    }
    static boolean bedtimeWindow(long at){return minute(at)>=1200||minute(at)<360;}
    static boolean shouldStart(long at,long skipped,boolean interactive){
        return !interactive&&bedtimeWindow(at)&&skipped!=evening(at);
    }
    static boolean restartOnUse(long at,boolean automatic,boolean unlocked,boolean finished){
        return automatic&&unlocked&&!finished&&bedtimeWindow(at);
    }
    /** The night ending on day cannot include any time before the most recent unlock.
     * A lit lock screen alone does not count. Keep the final OFF, not the longest gap. */
    static long lastReset(LocalDate day,List<Event> events,long persisted){
        long lower=epoch(day.minusDays(1),1200),upper=epoch(day,360),reset=persisted;
        for(Event e:events){
            if(e.t>=lower&&e.t<upper&&e.what==UNLOCK)reset=Math.max(reset,e.t);
        }
        return reset;
    }
    static Part screenNight(LocalDate day,List<Part> raw,List<Night> history,long reset){
        List<Part> allowed=new ArrayList<>();
        long dawn=epoch(day,360),evening=epoch(day.minusDays(1),1200);
        for(Part p:raw){
            if(p.a<reset||p.a>=epoch(day,1200))continue;
            if(p.a<evening&&p.b<evening)continue;
            allowed.add(p);
        }
        // Filter before merging so even a brief unlock cannot join two attempts.
        List<Part> merged=merged(allowed);
        merged.removeIf(p->p.b<dawn);
        if(reset>0)for(Part p:merged){
            if(p.a>=reset&&p.a<dawn&&p.b>=dawn&&date(p.b).equals(day)&&p.b-p.a>=20&&p.b-p.a<=MAX)return p;
        }
        return best(day,merged,history);
    }

    /** Personal rolling balance. A missing night is not a zero-minute night. */
    static final class Plan {
        final int goal;
        int debt,count,latency,recovery;
        long wake,bed;
        boolean alarm,habit;
        final int[] balances=new int[7],durations=new int[7];
        final LocalDate through;
        Plan(List<Night> history,long at,int target,long nextAlarm,int window){
            goal=target;
            LocalDate today=date(at);
            boolean woke=false;
            for(Night n:history)if(n.status!=HIDDEN&&n.day.equals(today)&&n.b<=at)woke=true;
            through=minute(at)<360&&!woke?today.minusDays(1):today;
            Arrays.fill(durations,-1);
            ArrayList<Integer> times=new ArrayList<>(),delays=new ArrayList<>(),estimated=new ArrayList<>();
            for(Night n:history){
                long age=through.toEpochDay()-n.day.toEpochDay();
                if(n.status==HIDDEN||n.b>at||age<0||age>=28)continue;
                if(age<7)durations[6-(int)age]=n.duration();
                times.add(diff(minute(n.b),480));
                if(n.off>0&&n.a>=n.off&&n.a-n.off<=120){
                    (n.trained()?delays:estimated).add((int)(n.a-n.off));
                }
            }
            for(int i=0;i<7;i++){
                if(durations[i]>=0){
                    count++;
                    debt=Math.max(0,debt+goal-durations[i]);
                }
                balances[i]=debt;
            }
            alarm=nextAlarm>at;
            habit=!alarm&&!times.isEmpty();
            int usual=Math.floorMod(480+median(times,0),1440);
            wake=alarm?nextAlarm-Math.max(0,window):epoch(through.plusDays(1),usual);
            if(alarm&&wake<at)wake=at;
            if(!alarm&&wake<=at)wake=epoch(through.plusDays(2),usual);
            latency=Math.min(60,median(delays.isEmpty()?estimated:delays,15));
            recovery=Math.min(30,roundInt(debt/15.)*5);
            // Subtract real elapsed minutes across a daylight-saving transition.
            bed=Math.floorDiv(wake-goal-latency-recovery,5)*5;
        }
        static int median(List<Integer> data,int fallback){
            if(data.isEmpty())return fallback;
            Collections.sort(data);
            int k=data.size()/2;
            return (data.get(k)+data.get((data.size()-1)/2)+1)/2;
        }
    }

    static long nextWake(long at,int desired){
        LocalDate day=date(at);
        long wake=epoch(day,desired);
        return wake>at?wake:epoch(day.plusDays(1),desired);
    }

    /** Evaluate only completed sensor minutes. Uncertain windows defer to the exact alarm. */
    static boolean favorable(long at,long limit,int window,Night live,Map<Long,Signal> data){
        if(at>=limit||at<limit-window||live.b!=at||live.total()<45||live.base.length==0)return false;
        int good=0;
        boolean changed=false;
        for(Part p:live.parts){
            if(p.b<=at-14)continue;
            if(p.b<=at-4){if(p.type==DEEP||p.type==REM)changed=true;continue;}
            if(p.type!=LIGHT&&p.type!=AWAKE)return false;
            good+=p.b-Math.max(at-4,p.a);
        }
        if(good!=4)return false;
        double evidence=0;
        boolean responsive=false;
        for(long t=at-4;t<at;t++){
            Signal s=data.get(t);
            if(s==null||!s.valid()||s.unrelated()>.1)return false;
            if(s.heard(0)||s.heard(1)||s.move>.035||s.screen==2)responsive=true;
            evidence+=activity(s,live.base);
        }
        // Prefer a transition or sustained movement early. Relax the threshold near the deadline.
        double elapsed=1.-(limit-at)/(double)Math.max(1,window);
        double threshold=(changed?.18:.40-.19*elapsed)-.095*live.cycleEvidence;
        return responsive&&evidence/4>=Math.max(.16,threshold);
    }

    static final class Stats {
        int count,minutes,analyzed;
        long bed,wake;
        final int[] phases=new int[TYPES],sounds=new int[5];
        int listened;
        void add(Night n){
            if(n.status==HIDDEN)return;
            bed+=diff(minute(n.a),0);wake+=diff(minute(n.b),480);
            count++;minutes+=n.duration();
            if(n.hasPhases())analyzed++;
            listened+=n.listened;
            for(int i=0;i<5;i++)sounds[i]+=n.sounds[i];
            for(Part p:n.parts)phases[p.type]+=p.b-p.a;
        }
        int average(){return count==0?0:roundInt((double)minutes/count);}
        int typical(boolean start){return count==0?0:Math.floorMod(roundInt((start?bed:wake)/(double)count)+(start?0:480),1440);}
        int sum(){return minutes+phases[AWAKE];}
    }
}
