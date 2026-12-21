package fr.slipi.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.time.temporal.*;
import java.util.*;
import static fr.slipi.app.Art.*;
import static fr.slipi.app.Model.*;

public final class Main extends Ui {
    Store db;
    LinearLayout root,body;
    ScrollView scroll;
    List<Night> history=new ArrayList<>();
    LocalDate selected;
    int tab=0,previous=0;
    int period=0,metric=-1,picked=-1;
    LocalDate anchor=LocalDate.now(),month=LocalDate.now().withDayOfMonth(1);
    boolean visible,wasRunning,wasArmed,manualRequest,detailFromLast;
    long pausedAt;
    boolean morning(){
        return minute(now())>=360&&minute(now())<840&&!Listen.running;
    }
    void showRecent(){
        if(morning()&&!history.isEmpty()&&history.get(0).day.equals(LocalDate.now()))tab=5;
    }
    Runnable afterNotification;
    private Object backHandler;
    private void updateBack(){
        if(Build.VERSION.SDK_INT<33)return;
        if(tab!=0&&backHandler==null){
            android.window.OnBackInvokedCallback callback=this::onBackPressed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
            backHandler=callback;
        }else if(tab==0&&backHandler!=null){
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback)backHandler);
            backHandler=null;
        }
    }
    final Runnable tick=new Runnable(){
        long last;
        @Override public void run(){
            long at=now();
            if(wasRunning!=Listen.running||wasArmed!=Listen.armed||last!=0&&at!=last){
                wasArmed=Listen.armed;
                if(wasRunning&&!Listen.running&&tab==0&&morning()){selected=null;tab=5;}
                wasRunning=Listen.running;
                refresh();
            }
            last=at;
            if(visible)handler.postDelayed(this,1500);
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        db=Store.get(this);wasRunning=Listen.running;
        root=col();root.setBackgroundColor(BG);
        if(b!=null){
            homeTab=b.getInt("homeTab");detailFromLast=b.getBoolean("detailFromLast");tab=b.getInt("tab");period=b.getInt("period");previous=b.getInt("previous");
            if(b.containsKey("select"))selected=LocalDate.parse(b.getString("select"));
            anchor=LocalDate.parse(b.getString("anchor",anchor.toString()));
            month=LocalDate.parse(b.getString("month",month.toString()));
        }
        install(root,()->render(true));
        Alarm.schedule(this);
        history=db.all();if(b==null)showRecent();render(false);
        if("alarm".equals(getIntent().getAction()))root.post(this::alarmSheet);
    }
    @Override public void onNewIntent(Intent i){
        super.onNewIntent(i);
        if("alarm".equals(i.getAction()))alarmSheet();
        else {tab=0;selected=null;showRecent();render(false);}
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("homeTab",homeTab);b.putBoolean("detailFromLast",detailFromLast);b.putInt("tab",tab);b.putInt("period",period);b.putInt("previous",previous);
        b.putString("anchor",anchor.toString());b.putString("month",month.toString());
        if(selected!=null)b.putString("select",selected.toString());
    }
    @Override protected void onResume(){
        super.onResume();
        if(pausedAt>0&&now()-pausedAt>=30&&(tab==0||tab==5)){
            history=db.all();tab=0;showRecent();render(false);
        }
        visible=true;refresh();handler.removeCallbacks(tick);handler.post(tick);
        if(auto()&&!Listen.armed&&db.prefs.getBoolean("intro",false)&&permitted()&&!manualRequest){
            handler.post(()->{if(visible&&!Listen.armed)arm();});
        }
    }
    @Override protected void onPause(){pausedAt=now();super.onPause();visible=false;handler.removeCallbacks(tick);}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public void onBackPressed(){
        if(tab==3){tab=previous;render(false);}
        else if(tab==4){tab=detailFromLast?5:2;selected=null;detailFromLast=false;render(false);}
        else if(tab==2){tab=5;render(false);}
        else if(tab==1){tab=homeTab;render(false);}
        else if(tab!=0){tab=0;selected=null;render(false);}
        else super.onBackPressed();
    }
    void refresh(){
        Store.worker.execute(()->{
            db.sync();
            runOnUiThread(()->{if(!isDestroyed()){history=db.all();render(true);}});
        });
    }
    Night find(LocalDate when){for(Night n:history)if(n.day.equals(when))return n;return null;}
    int homeTab=0;
    LinearLayout[] navItems=new LinearLayout[3];
    int[] dest={0,5,1};
    String[] navGlyphs={"moon","calendar","chart"};
    private final class Feed extends ScrollView {
        LinearLayout first,debt,charts;
        private int restoreY;
        private boolean layoutReady;
        Feed(int y){super(Main.this);restoreY=y;}
        @Override protected void onMeasure(int w,int h){
            int available=MeasureSpec.getSize(h);
            if(first!=null&&available>0&&MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED){
                if(first.getMinimumHeight()!=available)first.setMinimumHeight(available);
                if(charts.getMinimumHeight()!=available)charts.setMinimumHeight(available);
            }
            super.onMeasure(w,h);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            super.onLayout(changed,l,t,r,b);
            if(!layoutReady){
                layoutReady=true;
                int dest=restoreY;
                if(charts!=null&&dest<0)dest=charts.getTop();
                if(dest>0)scrollTo(0,dest);
                select(getScrollY());
            }
        }
        @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
            super.onScrollChanged(x,y,oldX,oldY);
            if(layoutReady)select(y);
        }
        void select(int y){
            if(this!=scroll||charts==null||charts.getTop()==0)return;
            int dest=y>=charts.getTop()-getHeight()*.21f?1:homeTab;
            if(tab!=dest){
                tab=dest;paintNav();updateBack();
            }
        }
    }
    void render(boolean keep){
        updateBack();
        int y=keep&&scroll!=null?scroll.getScrollY():tab==1?-1:0;
        if(tab==0||tab==5)homeTab=tab;
        root.removeAllViews();
        Feed feed=new Feed(y);
        scroll=feed;scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);scroll.setFillViewport(true);
        add(root,scroll,MATCH,0,1);
        LinearLayout full=col();scroll.addView(full,new FrameLayout.LayoutParams(MATCH,WRAP));
        body=col();pad(body,20,0,20,18);
        if(tab==0||tab==1||tab==5){
            feed.first=add(full,col());
            Night n=homeTab==5&&!history.isEmpty()?history.get(0):null;
            home(feed.first,n);
            add(feed.first,new Space(this),MATCH,0,1);
            LinearLayout cue=add(feed.first,row());cue.setGravity(Gravity.CENTER);cue.setMinimumHeight(dp(43));
            ImageView down=add(cue,icon("right",SOFT,19),19,19,0);down.setRotation(90);
            cue.setContentDescription("Faire défiler vers la dette et les statistiques");
            touch(cue,shape(0,20),v->feed.smoothScrollTo(0,feed.debt.getTop()-top));
            gap(feed.first,7);
            feed.debt=add(full,col());pad(feed.debt,20,16,20,0);
            debtPreview(feed.debt);
            feed.charts=add(full,col());body=feed.charts;body.setPadding(dp(20),top,dp(20),dp(26));
            stats();
        }else{
            if(tab==4&&find(selected)!=null)detail(full,find(selected));
            else{
                full.setPadding(0,top,0,0);add(full,body);
                if(tab==2||tab==4)journal();else preferences();
            }
        }
        if(tab!=3)nav();
        else body.setPadding(dp(20),0,dp(20),bottom+dp(24));
    }
    void debtPreview(LinearLayout parent){
        Plan p=plan();
        LinearLayout panel=card(parent,17,17);
        LinearLayout r=add(panel,row());
        flex(r,text("Dette de sommeil",18,WHITE,750));
        add(r,icon("right",SOFT,16),16,16,0);
        gap(panel,7);
        if(p.count>0){
            add(panel,text(duration(p.debt),30,p.debt>0?PEACH:MINT,800));
            gap(panel,6);
        }else{
            add(panel,text("Après ta première nuit",15,LILAC,650));gap(panel,8);
        }
        add(panel,text("7 derniers jours   ·   Objectif de "+duration(p.goal)+" par nuit",12.5f,DIM,550));
        touch(panel,shape(CARD,23),v->debtSheet());
    }
    boolean afterMidnight(){return minute(now())<360;}
    String tonightName(){return Listen.running?"En cours":afterMidnight()?"Cette nuit":"Ce soir";}
    void nav(){
        LinearLayout bottomBox=add(root,col());bottomBox.setBackgroundColor(0xff101529);
        line(bottomBox);LinearLayout bar=add(bottomBox,row());
        bar.setPadding(dp(6),dp(7),dp(6),bottom+dp(7));
        String[] names={tonightName(),"Dernière nuit","Stats"};
        for(int i=0;i<3;i++){
            int id=dest[i];
            LinearLayout b=navItems[i]=flex(bar,col());b.setGravity(Gravity.CENTER_HORIZONTAL);
            touch(b,shape(0,20),v->{
                Feed feed=(Feed)scroll;
                if(feed.charts!=null&&(id==homeTab||id==1)){
                    feed.smoothScrollTo(0,id==1?feed.charts.getTop():0);return;
                }
                tab=id;selected=null;detailFromLast=false;
                if(id==1){anchor=LocalDate.now();picked=-1;}
                render(false);
            });
            pad(b,0,4);
            add(b,icon(navGlyphs[i],SOFT,23),23,23,0);
            gap(b,4);add(b,center(names[i],12,SOFT,550));
        }
        paintNav();
    }
    void paintNav(){
        for(int i=0;i<3;i++){
            LinearLayout item=navItems[i];if(item==null)continue;
            boolean selected=tab==dest[i]||dest[i]==5&&(tab==2||tab==4);
            int tint=selected?LILAC:SOFT;
            item.setSelected(selected);
            ((ImageView)item.getChildAt(0)).setImageDrawable(new Glyph(navGlyphs[i],tint));
            TextView label=(TextView)item.getChildAt(2);
            label.setTextColor(tint);label.setTypeface(font(selected?800:550));
        }
    }
    View settingsButton(){
        return round("gear",WHITE,0x24ffffff,42,21,"Réglages",v->{previous=tab;tab=3;render(false);});
    }
    void header(String title,boolean back,View right){
        gap(body,10);LinearLayout r=add(body,row());
        if(back){add(r,round("back",WHITE,CARD,42,21,"Retour",v->onBackPressed()),42,42,0);gap(r,12);}
        flex(r,text(title,26,WHITE,800));
        if(right!=null)add(r,right,42,42,0);
        gap(body,21);
    }
    String dateSpan(LocalDate a,LocalDate b){
        if(a.equals(b))return capital(day(b,"EEEE d MMMM"));
        return "Du "+day(a,a.getMonth()==b.getMonth()?"d":"d MMM")+" au "+day(b,"d MMMM");
    }
    void home(LinearLayout full,Night n){
        boolean latest=homeTab==5,live=homeTab==0&&Listen.running;
        Plan p=plan();
        LocalDate start=live?LocalDate.ofEpochDay(evening(Listen.started)):p.through;
        String dates=latest?(n==null?"":nightDate(n)):dateSpan(start,start.plusDays(1));
        String title=latest?"Dernière nuit":live?"Nuit en cours":tonightName();
        int heroHeight=latest?251:278;
        FrameLayout hero=new FrameLayout(this);
        full.addView(hero,new LinearLayout.LayoutParams(MATCH,top+dp(heroHeight)));
        hero.addView(new Landscape(this,true),new FrameLayout.LayoutParams(MATCH,MATCH));
        LinearLayout overlay=col();overlay.setPadding(dp(22),top+dp(7),dp(21),0);
        hero.addView(overlay,new FrameLayout.LayoutParams(MATCH,MATCH));
        LinearLayout head=add(overlay,row());
        add(head,icon("brand",LILAC,26),26,26,0);gap(head,7);
        flex(head,text("Slipi",23,WHITE,800)).setLetterSpacing(-.04f);
        if(latest){
            LinearLayout journal=add(head,row(),WRAP,42,0);
            add(journal,icon("calendar",WHITE,17),17,17,0);gap(journal,7);
            add(journal,text("Journal",13,WHITE,700),WRAP,WRAP,0);
            touch(journal,shape(0x24ffffff,24),v->{month=LocalDate.now().withDayOfMonth(1);tab=2;render(false);});
            pad(journal,14,0);
        }else add(head,settingsButton(),42,42,0);
        gap(overlay,19);
        TextView heading=add(overlay,text(title,latest||live?29:33,WHITE,800));
        heading.setLetterSpacing(-.035f);heading.setShadowLayer(dp(8),0,1,0x55232750);
        gap(overlay,4);
        if(!dates.isEmpty())add(overlay,text(dates,14,0xffeeeaff,600));
        add(full,body);
        if(latest){
            if(n==null){
                gap(body,28);add(body,center("Aucune nuit enregistrée",21,WHITE,750));
                gap(body,10);add(body,center("Ton premier bilan apparaîtra ici.",14,DIM,550));
                gap(body,24);add(body,button("Ajouter une nuit","plus",false,v->edit(null,LocalDate.now())));
                return;
            }
            gap(body,5);
            add(body,center("Sommeil estimé",15,DIM,600));
            TextView big=add(body,center(duration(n.duration()),45,WHITE,800));big.setLetterSpacing(-.04f);
            gap(body,21);
            LinearLayout c=card(body,17,16);
            times(c,clock(n.a),clock(n.b));gap(c,13);line(c);gap(c,8);
            add(c,link("Corriger les horaires",LILAC,v->edit(n,n.day)));
            gap(body,12);
            add(body,link("Voir les phases et les sons  ›",DIM,v->{detailFromLast=true;selected=n.day;tab=4;render(false);}));
            return;
        }
        if(live){
            gap(body,24);
            add(body,center("Suivi en cours depuis "+clock(Listen.started),20,WHITE,750));
            footCenter(body,"Micro et capteurs actifs");
            gap(body,22);add(body,button("Terminer la nuit","stop",false,v->finishNight()));
            gap(body,16);nextAlarm();
            return;
        }
        boolean ready=Listen.armed&&permitted();
        if(!ready){
            gap(body,9);
            add(body,center(auto()?"Activer les nuits automatiques":"Suivi en pause",21,WHITE,800));
            gap(body,11);add(body,center("Après 20 h, Slipi analyse les sons et les mouvements à la mise en veille. Aucun audio n’est conservé.",14,DIM,500));
            gap(body,20);add(body,button("Autoriser le suivi","moon",true,v->enable()));
            gap(body,20);nextAlarm();
        }else{
            gap(body,13);
            LinearLayout bedtime=add(body,col());
            bedtime.setGravity(Gravity.CENTER_HORIZONTAL);
            touch(bedtime,shape(0,22),v->planSheet());
            add(bedtime,center("Coucher conseillé",15,DIM,600));
            TextView big=add(bedtime,center(clock(p.bed),54,WHITE,750));big.setLetterSpacing(-.045f);
            gap(body,24);nextAlarm();
            gap(body,21);
            LinearLayout status=add(body,row());status.setGravity(Gravity.CENTER);
            View dot=add(status,new View(this),7,7,0);dot.setBackground(shape(MINT,4));gap(status,9);
            String label=db.prefs.getLong("skip",-1)==evening(now())&&bedtimeWindow(now())?"Suivi terminé pour cette nuit":
                bedtimeWindow(now())?"Suivi à la prochaine mise en veille":"Suivi automatique dès 20 h";
            add(status,center(label,13.3f,MINT,600),WRAP,WRAP,0);
        }
        if(db.prefs.getBoolean("micError",false))footCenter(body,"Micro indisponible. Vérifie l’accès dans Android.");
    }
    void nextAlarm(){
        long t=Wake.target(this);
        boolean today=t>0&&date(t).equals(LocalDate.now());
        String heading=t==0?"Prochain réveil":today?"Réveil aujourd’hui":"Réveil demain";
        String display=t==0?"Non programmé":!Wake.possible(this)?"Autorisation requise":
            (Wake.window(this)>0?clock(t-Wake.window(this))+" – ":"")+clock(t);
        item(card(body,0,2),"clock",PEACH,heading,display,v->alarmSheet());
    }
    void detail(LinearLayout full,Night n){
        full.setPadding(0,top,0,0);add(full,body);
        header("Détail de la nuit",true,null);
        add(body,text(nightDate(n),16,DIM,650));gap(body,11);
        LinearLayout panel=card(body,17,15);
        times(panel,clock(n.a),clock(n.b));gap(panel,13);line(panel);gap(panel,11);
        if(n.status==PENDING){
            LinearLayout actions=add(panel,row());
            flex(actions,button("Corriger","edit",false,v->edit(n,n.day)));gap(actions,10);
            flex(actions,button("Valider","check",true,v->{db.confirm(n);history=db.all();render(true);toast("Nuit validée");}));
            gap(panel,8);add(panel,center("Validation automatique à "+stamp(db.deadline()),12.5f,DIM,500));
        }else{
            LinearLayout r=add(panel,row());
            flex(r,text(status(n),13,MINT,650));
            add(r,link("Corriger",LILAC,v->edit(n,n.day)),80,36,0);
        }
        phases(n);
        String source=n.off==0?"Saisie manuelle":(n.source&POWER)!=0?"Arrêt du téléphone":(n.source&SCREEN)!=0?"Activité de l’écran":"Session de nuit";
        if(n.base.length>0)source+=" · micro et capteurs";
        foot(body,source);
        if(n.off!=0)foot(body,"Intervalle observé de "+clock(n.off)+" à "+clock(n.on)+".");
        gap(body,10);add(body,link("Supprimer cette nuit",0xffffa7ab,v->remove(n)));
    }
    void footCenter(LinearLayout l,String s){
        gap(l,11);TextView t=add(l,center(s,12.5f,DIM,500));pad(t,8,0);
    }
    Plan plan(){
        return new Plan(history,now(),db.prefs.getInt("goal",480),Wake.target(this),Wake.window(this));
    }
    void planSheet(){
        Plan p=plan();
        sheet("Coucher conseillé",(d,l)->{
            add(l,center(clock(p.bed),38,LILAC,800));
            String basis=p.alarm?(Wake.window(this)>0?"Premier réveil possible":"Alarme programmée"):
                p.habit?"Réveil habituel":"Repère sans alarme";
            gap(l,14);pair(l,basis,clock(p.wake));pair(l,"Objectif de sommeil",duration(p.goal));
            pair(l,"Temps pour t’endormir",duration(p.latency));
            if(p.recovery>0)pair(l,"Avance liée à la dette",duration(p.recovery));
            foot(l,p.alarm?"Le conseil ne modifie pas ton alarme.":"Aucune sonnerie n’est programmée.");
            gap(l,17);add(l,button("Modifier l’objectif","edit",false,v->{d.dismiss();goalSheet(true);}));
            add(l,link("Fermer",DIM,v->d.dismiss()));
        });
    }
    void pair(LinearLayout parent,String name,String value){
        LinearLayout r=add(parent,row());pad(r,0,7);
        flex(r,text(name,14,DIM,550));add(r,text(value,15,WHITE,700),WRAP,WRAP,0);
    }
    void debtSheet(){
        Plan p=plan();
        sheet("Dette de sommeil",(d,l)->{
            pair(l,"Sur les 7 derniers jours",p.count>0?duration(p.debt):"—");
            if(p.count==0)foot(l,"Elle apparaîtra après ta première nuit.");
            else{
                gap(l,9);
                LinearLayout hdr=add(l,row());
                flex(hdr,text("Réveil",12,SOFT,600));
                add(hdr,text("Sommeil",12,SOFT,600),88,WRAP,0);
                add(hdr,text("Dette",12,SOFT,600),67,WRAP,0);
                for(int i=0;i<7;i++)if(p.durations[i]>=0){
                    LinearLayout h=add(l,row());pad(h,0,5);
                    flex(h,text(capital(day(p.through.minusDays(6-i),"EEE d MMM")),13,DIM,600));
                    add(h,text(duration(p.durations[i]),13,WHITE,650),88,WRAP,0);
                    add(h,text(duration(p.balances[i]),13,p.balances[i]>0?PEACH:MINT,650),67,WRAP,0);
                }
            }
            foot(l,"Les nuits courtes augmentent l’écart avec ton objectif. Les nuits plus longues le réduisent. Les jours sans données sont ignorés.");
            foot(l,"Le coucher conseillé avance d’environ un tiers de l’écart, dans la limite de 30 min.");
            gap(l,16);add(l,button("Objectif  ·  "+duration(p.goal),"edit",false,v->{d.dismiss();goalSheet(false);}));
            add(l,link("Fermer",DIM,v->d.dismiss()));
        });
    }
    void goalSheet(boolean returnToPlan){
        int[] goal={db.prefs.getInt("goal",480)};
        sheet("Objectif par nuit",(d,l)->{
            LinearLayout r=add(l,row());
            TextView value=center(duration(goal[0]),30,LILAC,800);
            TextView note=center("",13.5f,DIM,550);
            Runnable change=()->{
                value.setText(duration(goal[0]));
                Plan p=new Plan(history,now(),goal[0],Wake.target(this),Wake.window(this));
                note.setText("Coucher vers "+clock(p.bed)+(p.count>0?"  ·  Dette de "+duration(p.debt):""));
            };
            add(r,round("minus",WHITE,LO,47,19,"Retirer 15 minutes",v->{goal[0]=Math.max(180,goal[0]-15);change.run();}),47,47,0);
            flex(r,value);
            add(r,round("plus",WHITE,LO,47,19,"Ajouter 15 minutes",v->{goal[0]=Math.min(840,goal[0]+15);change.run();}),47,47,0);
            gap(l,12);add(l,note);change.run();
            foot(l,"Ton objectif sert à recalculer la dette des sept derniers jours et le conseil de ce soir. Il ne change ni tes nuits ni tes alarmes.");
            gap(l,17);add(l,button("Enregistrer","check",true,v->{
                db.prefs.edit().putInt("goal",goal[0]).apply();d.dismiss();render(true);
                if(returnToPlan)planSheet();
            }));
            add(l,link("Annuler",DIM,v->d.dismiss()));
        });
    }
    void times(LinearLayout panel,String start,String end){
        LinearLayout h=add(panel,row());
        for(int i=0;i<2;i++){
            if(i==1){View sep=add(h,new View(this),1,38,0);sep.setBackgroundColor(EDGE);gap(h,17);}
            LinearLayout side=flex(h,col()),r=add(side,row());
            add(r,icon(i==0?"moon":"sun",i==0?LILAC:PEACH,16),16,16,0);gap(r,6);
            flex(r,text(i==0?"Endormissement":"Réveil",12,DIM,550));
            gap(side,4);add(side,text(i==0?start:end,23,WHITE,750));
        }
    }
    String status(Night n){
        switch(n.status){
            case CONFIRMED:return "Validée";
            case EDITED:return n.off==0?"Ajoutée":"Corrigée";
            case AUTO:return "Validée auto.";
            default:return "À valider";
        }
    }
    static final String LIMITS="Les phases sont des hypothèses basées sur les sons, les mouvements du téléphone et la lumière disponible. Ce ne sont pas des mesures de l’activité cérébrale. Le sommeil paradoxal est particulièrement incertain.\n\nLes bruits de la pièce et les autres personnes peuvent fausser le résultat. Cette courbe ne permet aucun diagnostic. Les périodes sans signal exploitable apparaissent en pointillés.";
    static final String[] SOUNDS={"Ronflements","Respiration","Voix","Déplacements","Autres bruits"};
    void phases(Night n){
        section(body,"Phases estimées");
        LinearLayout c=card(body,15,16);
        if(!n.hasPhases()){
            add(c,text("Phases indéterminées",15,WHITE,750));
            foot(c,n.base.length==0?"Lance l’analyse au coucher. L’écran seul ne permet pas de distinguer les phases.":"Les signaux de cette nuit sont insuffisants pour distinguer les phases.");
            gap(c,12);
        }
        Charts.Hypno plot=new Charts.Hypno(this,n,p->{
            if(p==null)intervals(n);
            else toast(NAMES[p.type]+"  ·  "+clock(p.a)+" – "+clock(p.b)+"  ·  "+duration((int)(p.b-p.a)));
        });
        add(c,plot,MATCH,164,0);gap(c,14);
        Stats s=new Stats();s.add(n);
        breakdown(c,s,false);
        gap(c,8);line(c);
        add(c,link("Voir tous les horaires",LILAC,v->intervals(n)));
        foot(body,"Estimation expérimentale à partir du téléphone. Le sommeil paradoxal est très incertain.");
        add(body,link("Comment lire cette courbe ?",DIM,v->info("Lire la courbe",LIMITS)));
        if(n.listened>0)sounds(s,n);
    }
    void intervals(Night n){
        sheet("Détail des phases",(d,l)->{
            add(l,text(nightDate(n)+" · estimations",13,DIM,550));gap(l,14);
            for(Part p:n.parts){
                LinearLayout r=add(l,row());pad(r,0,9);
                add(r,text(clock(p.a)+" – "+clock(p.b),13,WHITE,550),108,WRAP,0);
                flex(r,text(NAMES[p.type],13,COL[p.type],700));
                add(r,text(duration((int)(p.b-p.a)),12.5f,DIM,550),WRAP,WRAP,0);line(l);
            }
            gap(l,12);add(l,button("Fermer",null,false,v->d.dismiss()));
        });
    }
    void breakdown(LinearLayout c,Stats s,boolean selectable){
        int total=s.sum();
        for(int i=0;i<TYPES;i++){
            int id=i;
            LinearLayout r=add(c,row());pad(r,3,selectable?10:6);
            View dot=add(r,new View(this),9,9,0);dot.setBackground(shape(COL[i],5));gap(r,10);
            flex(r,text(NAMES[i],13.5f,metric==i&&selectable?LILAC:WHITE,650));
            TextView time=add(r,text(duration(s.phases[i]),13.5f,WHITE,650),WRAP,WRAP,0);
            TextView pct=add(r,text(total==0?"—":Math.round(100.*s.phases[i]/total)+" %",12.5f,DIM,550),52,WRAP,0);
            pct.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            if(selectable)touch(r,shape(metric==i?LO:0,10),v->{metric=metric==id?-1:id;picked=-1;render(false);});
        }
    }
    void sounds(Stats s,Night n){
        section(body,"Sons de la nuit");
        LinearLayout c=card(body,17,14);
        for(int i=0;i<SOUNDS.length;i++){
            int id=i;LinearLayout r=add(c,row());pad(r,0,8);
            flex(r,text(SOUNDS[i],14,WHITE,650));
            add(r,text(s.sounds[i]+" min",13.5f,i<2?MINT:DIM,600),WRAP,WRAP,0);
            if(n!=null&&s.sounds[i]>0){
                gap(r,7);add(r,icon("right",SOFT,14),14,14,0);
                touch(r,shape(0,8),v->soundMoments(n,id));
            }
        }
        foot(c,"Minutes avec détection sur "+duration(s.listened)+" d’écoute. Plusieurs sons peuvent coïncider.");
        foot(body,"Sons possibles dans la pièce, toutes personnes confondues. Le micro ne mesure pas la respiration.");
    }
    void soundMoments(Night n,int id){
        Map<Long,Signal> data=db.samples(n.a,n.b);
        sheet(SOUNDS[id],(d,l)->{
            add(l,text("Créneaux où ce son a été repéré, à la minute près.",13.5f,DIM,550));gap(l,14);
            StringJoiner text=new StringJoiner("     ·     ");long start=0;
            for(long t=n.a;t<=n.b;t++){
                Signal s=data.get(t);
                if(s!=null&&s.valid()&&s.heard(id)){if(start==0)start=t;}
                else if(start>0){text.add(clock(start)+" – "+clock(t));start=0;}
            }
            add(l,text(text.toString(),14,WHITE,600)).setLineSpacing(dp(6),1);
            gap(l,16);add(l,button("Fermer",null,false,v->d.dismiss()));
        });
    }
    void journal(){
        header("Journal",true,round("plus",LILAC,LO,42,21,"Ajouter une nuit",v->edit(null,LocalDate.now())));
        LocalDate today=LocalDate.now();
        navigate(capital(day(month,"MMMM yyyy")),month.plusMonths(1).isAfter(today),step->{month=month.plusMonths(step);render(false);});
        gap(body,20);
        LinearLayout c=card(body,0,2);
        int count=0;
        for(Night n:history)if(YearMonth.from(n.day).equals(YearMonth.from(month))){
            if(count++>0)line(c);
            LinearLayout r=add(c,row());pad(r,15,15);touch(r,shape(0,18),v->{selected=n.day;tab=4;render(false);});
            LinearLayout copy=flex(r,col());
            add(copy,text(capital(day(n.day,"EEEE d")),15,WHITE,750));
            gap(copy,4);add(copy,text(clock(n.a)+" – "+clock(n.b),13,DIM,550));
            LinearLayout more=add(r,col(),WRAP,WRAP,0);
            more.setGravity(Gravity.END);
            add(more,text(duration(n.duration()),16,LILAC,750),WRAP,WRAP,0);
            gap(more,4);add(more,text(status(n),12,n.status==PENDING?PEACH:SOFT,550),WRAP,WRAP,0);
            gap(r,11);add(r,icon("right",SOFT,15),15,15,0);
        }
        if(count==0){
            pad(c,16,24);add(c,center("Aucune nuit ce mois-ci",16,WHITE,700));
            gap(c,7);add(c,center("Tu peux ajouter une nuit passée.",14,DIM,500));
        }else foot(body,"Chaque nuit est classée à la date du réveil. Touche-la pour corriger ses horaires.");
        gap(body,14);add(body,button("Ajouter une nuit","plus",false,v->edit(null,month.equals(today.withDayOfMonth(1))?today:month)));
    }
    void navigate(String caption,boolean disabled,java.util.function.IntConsumer done){
        LinearLayout r=add(body,row());
        add(r,round("left",LILAC,CARD,42,17,"Précédent",v->done.accept(-1)),42,42,0);
        flex(r,center(caption,15,WHITE,700));
        add(r,round("right",disabled?0xff535c7d:LILAC,CARD,42,17,"Suivant",disabled?null:v->done.accept(1)),42,42,0);
    }
    void segments(LinearLayout p,String[] items,int active,java.util.function.IntConsumer select){
        LinearLayout r=add(p,row());pad(r,4,4);r.setBackground(shape(CARD,16));
        for(int i=0;i<items.length;i++){
            int id=i;
            TextView label=flex(r,center(items[i],12.5f,i==active?INK:DIM,i==active?800:600));
            label.setMinHeight(dp(38));label.setSelected(i==active);
            touch(label,shape(i==active?LILAC:0,12),v->select.accept(id));
        }
    }
    void stats(){
        header("Statistiques",false,settingsButton());
        segments(body,new String[]{"Semaine","Mois","Année","Tout"},period,i->{period=i;anchor=LocalDate.now();picked=-1;tab=1;render(false);});
        gap(body,15);
        LocalDate today=LocalDate.now();
        LocalDate first=period==0?anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)):
            period==1?anchor.withDayOfMonth(1):period==2?anchor.withDayOfYear(1):
            history.isEmpty()?today.withDayOfYear(1):history.get(history.size()-1).day.withDayOfYear(1);
        LocalDate until=period==0?first.plusDays(7):period==1?first.plusMonths(1):
            period==2?first.plusYears(1):today.plusYears(1).withDayOfYear(1);
        if(period<3){
            String label=period==0?day(first,"d MMM")+" – "+day(until.minusDays(1),"d MMM yyyy"):capital(day(first,period==1?"MMMM yyyy":"yyyy"));
            navigate(label,until.isAfter(today),step->{
                anchor=period==0?first.plusWeeks(step):period==1?first.plusMonths(step):first.plusYears(step);
                picked=-1;tab=1;render(false);
            });
        }else add(body,center("Depuis le début",15,WHITE,700));
        gap(body,13);
        int bins=period==0?7:period==1?first.lengthOfMonth():period==2?12:until.getYear()-first.getYear();
        Stats[] groups=new Stats[bins];Stats s=new Stats();
        String[] labels=new String[bins];int[] values=new int[bins];
        for(int i=0;i<bins;i++){
            groups[i]=new Stats();
            labels[i]=period==0?new String[]{"L","M","M","J","V","S","D"}[i]:period==1?(i%5==0&&i<29?""+(i+1):""):
             period==2?"JFMAMJJASOND".substring(i,i+1):bins<8?""+(first.getYear()+i):i%3==0?"’"+(first.getYear()+i)%100:"";
        }
        for(Night n:history)if(!n.day.isBefore(first)&&n.day.isBefore(until)){
            int index=period==0?n.day.getDayOfWeek().getValue()-1:period==1?n.day.getDayOfMonth()-1:period==2?n.day.getMonthValue()-1:n.day.getYear()-first.getYear();
            groups[index].add(n);s.add(n);
        }
        for(int i=0;i<bins;i++){
            Stats g=groups[i];
            values[i]=metric<0?g.average():g.count==0?0:roundInt(g.phases[metric]/(double)g.count);
        }
        LinearLayout chart=card(body,17,17);
        if(s.count==0){
            add(chart,center("Aucune nuit sur cette période",15,WHITE,700));
            gap(chart,12);add(chart,new Charts.Bars(this,values,labels,-1,LILAC,i->{}),MATCH,145,0);
            gap(chart,12);add(chart,button("Ajouter une nuit","plus",false,v->edit(null,until.isAfter(today)?today:first)));
            foot(body,"Les durées et les phases apparaîtront ici après ta première nuit.");
            return;
        }
        if(picked>=bins)picked=-1;
        String subject=metric<0?"Sommeil":NAMES[metric];
        String which=picked<0?"Moyenne par nuit":period<2?capital(day(first.plusDays(picked),"EEEE d MMM")):
            period==2?capital(day(first.plusMonths(picked),"MMMM")):Integer.toString(first.getYear()+picked);
        add(chart,text(subject+"  ·  "+which,13,DIM,600));
        LinearLayout r=add(chart,row());
        int val=picked>=0?values[picked]:metric<0?s.average():roundInt(s.phases[metric]/(double)s.count);
        int groupSize=picked<0?s.count:groups[picked].count;
        flex(r,text(groupSize==0?"—":duration(val),31,WHITE,800));
        add(r,text(nights(groupSize),13,DIM,550),WRAP,WRAP,0);
        gap(chart,12);
        add(chart,new Charts.Bars(this,values,labels,picked,metric<0?LILAC:COL[metric],i->{picked=picked==i?-1:i;render(true);}),MATCH,145,0);
        if(metric>=0)add(chart,link("Revenir au sommeil total",LILAC,v->{metric=-1;picked=-1;render(false);}));
        gap(chart,14);line(chart);gap(chart,14);
        times(chart,stamp(s.typical(true)),stamp(s.typical(false)));
        foot(chart,"Sommeil cumulé  ·  "+duration(s.minutes));
        section(body,"Phases estimées");
        LinearLayout c=card(body,14,14);
        breakdown(c,s,true);
        foot(c,"Cumuls sur "+nights(s.count)+", dont "+nights(s.analyzed)+" avec phases. Touche une phase pour voir son évolution.");
        foot(body,"Les pourcentages incluent les éveils et les périodes indéterminées. Les durées de sommeil excluent les éveils détectés.");
        if(s.listened>0)sounds(s,null);
    }
    void edit(Night old,LocalDate initial){
        LocalDate[] date={initial};
        int[] times={old==null?1380:minute(old.a),old==null?420:minute(old.b)};
        sheet(old==null?"Ajouter une nuit":"Corriger la nuit",(d,l)->{
            add(l,text("Date du réveil",13,DIM,600));
            TextView when=add(l,link(capital(day(date[0],"EEEE d MMMM yyyy")),WHITE,null));
            when.setBackground(shape(LO,14));when.setEnabled(old==null);
            if(old==null)when.setOnClickListener(v->{
                LocalDate sel=date[0];
                DatePickerDialog cal=new DatePickerDialog(this,(view,y,m,a)->{
                    date[0]=LocalDate.of(y,m+1,a);when.setText(capital(day(date[0],"EEEE d MMMM yyyy")));
                },sel.getYear(),sel.getMonthValue()-1,sel.getDayOfMonth());
                cal.getDatePicker().setMaxDate(System.currentTimeMillis());cal.show();
            });
            gap(l,13);LinearLayout r=add(l,row());
            TextView recap=center("",13,DIM,550);
            Runnable update=()->{
                int len=Math.floorMod(times[1]-times[0],1440);
                recap.setText((times[0]>times[1]?"Coucher la veille":"Coucher le même jour")+"  ·  "+duration(len));
            };
            for(int i=0;i<2;i++){
                int k=i;if(i>0)gap(r,10);
                LinearLayout co=flex(r,col());
                add(co,center(i==0?"Endormissement":"Réveil",12.5f,DIM,600));gap(co,6);
                TextView t=add(co,center(stamp(times[i]),24,LILAC,750));t.setMinHeight(dp(62));
                touch(t,shape(LO,16),v->timePicker(times[k],value->{times[k]=value;t.setText(stamp(value));update.run();}));
            }
            gap(l,10);add(l,recap);update.run();gap(l,16);
            add(l,button("Enregistrer","check",true,v->{
                long a=epoch(times[0]>times[1]?date[0].minusDays(1):date[0],times[0]),b=epoch(date[0],times[1]);
                if(b>now()){toast("Le réveil est encore à venir.");return;}
                if(b<=a||b-a>MAX){toast("Vérifie les heures. Une nuit doit durer entre 1 min et 16 h.");return;}
                if(old==null&&find(date[0])!=null){toast("Cette nuit existe déjà. Corrige-la depuis le journal.");return;}
                for(Night n:history)if(!n.day.equals(date[0])&&a<n.b&&b>n.a){toast("Ces horaires recouvrent une autre nuit.");return;}
                v.setEnabled(false);
                Store.worker.execute(()->{
                    db.edit(old,date[0],a,b);
                    runOnUiThread(()->{
                        if(isDestroyed())return;
                        d.dismiss();history=db.all();
                        if(old==null||tab==4){if(old==null)detailFromLast=false;tab=4;selected=date[0];month=selected.withDayOfMonth(1);}
                        render(false);toast("Nuit enregistrée");
                    });
                });
            }));
            add(l,link("Annuler",DIM,v->d.dismiss()));
        });
    }
    void remove(Night n){
        sheet("Supprimer cette nuit ?",(d,l)->{
            add(l,text(nightDate(n)+"\nSes horaires et estimations seront retirés du journal et de l’apprentissage.",14,DIM,500));
            gap(l,20);add(l,button("Supprimer",null,true,v->{db.erase(n);d.dismiss();history=db.all();tab=2;selected=null;render(false);}));
            add(l,link("Annuler",DIM,v->d.dismiss()));
        });
    }
    void preferences(){
        header("Réglages",true,null);
        int trained=0,profiles=0;
        for(Night n:history){if(n.trained())trained++;if(n.base.length>0)profiles++;}
        LinearLayout c=card(body,0,1);
        boolean enabled=Listen.armed&&permitted();
        item(c,"moon",LILAC,"Nuits automatiques",enabled?"Activées · dès 20 h":"Activer le suivi",v->{
            if(!enabled){enable();return;}
            sheet("Nuits automatiques",(d,l)->{
                add(l,text("Entre 20 h et 6 h, chaque déverrouillage annule la tentative en cours. L’analyse reprend à la prochaine mise en veille. Une notification seule ne coupe pas la nuit.",14,DIM,550));
                foot(l,"L’endormissement peut être plus tardif que cette dernière mise en veille. Le micro est coupé hors analyse.");
                foot(l,"À partir de 6 h, 8 min d’utilisation continue terminent le suivi. L’alarme Slipi ou un arrêt manuel le terminent aussi. Après un redémarrage, ouvre Slipi pour réarmer le suivi.");
                gap(l,15);
                add(l,button("Garder le suivi actif",null,true,b->d.dismiss()));
                add(l,link("Désactiver les nuits automatiques",PEACH,b->{
                    d.dismiss();db.prefs.edit().putBoolean("auto",false).apply();
                    startService(new Intent(this,Listen.class).setAction(Listen.DISARM));
                    Alarm.schedule(this);handler.postDelayed(()->render(true),500);
                }));
            });
        });line(c);
        item(c,"clock",PEACH,"Réveil intelligent",alarmText(),v->alarmSheet());line(c);
        item(c,"star",LILAC,"Objectif de sommeil",duration(db.prefs.getInt("goal",480))+" par nuit",v->goalSheet(false));line(c);
        item(c,"phone",MINT,"Historique de l’écran",db.usesScreen()?"Activé · suivi de secours":"Facultatif · retrouver les nuits passées",v->screenAccess());line(c);
        item(c,"audio",LILAC,Listen.running?"Terminer la nuit":"Démarrage manuel",Listen.running?"Micro et capteurs actifs":"Pour un autre horaire",v->{if(Listen.running)finishNight();else startNight();});line(c);
        item(c,"check",LILAC,"Validation automatique","Chaque soir à "+stamp(db.deadline()),v->timePicker(db.deadline(),t->{
            if(t<16*60){toast("Choisis une heure entre 16 h et minuit.");return;}
            db.prefs.edit().putInt("deadline",t).apply();Alarm.schedule(this);refresh();
        }));
        section(body,"Apprentissage");
        LinearLayout learn=card(body,17,15);
        add(learn,text(nights(trained)+" de référence",16,WHITE,750));
        foot(learn,"Tes validations et corrections ajustent les horaires. La validation automatique n’apprend pas à Slipi à répéter ses propres erreurs.");
        gap(learn,15);line(learn);gap(learn,15);
        add(learn,text(nights(profiles)+" avec capteurs",16,WHITE,750));
        foot(learn,"Slipi adapte ses seuils au bruit ambiant et aux mouvements. Les cycles déjà estimés aident à interpréter un son ambigu. Vers la fin d’un cycle, d’autres signes d’éveil doivent le confirmer.");
        add(learn,link("Limites des estimations",LILAC,v->info("Les phases",LIMITS)));
        section(body,"Tes données");
        LinearLayout data=card(body,0,2);
        item(data,"lock",MINT,"Confidentialité","Sur cet appareil uniquement",v->info("Confidentialité",
            "Aucun compte ni accès à Internet. Slipi traite les sons en mémoire, sans sauvegarder d’audio ni transcrire les voix.\n\nL’appli conserve les horaires, les phases et des résumés par minute dans sa base privée. Le suivi de l’écran ne retient aucun nom d’application.\n\nLa suppression d’une nuit garde seulement sa date pour éviter qu’elle revienne. Effacer l’historique supprime aussi ces dates et réinitialise les réglages."));
        line(data);item(data,"export",LILAC,"Exporter en CSV","Horaires, phases et sons par nuit",v->{
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/csv").putExtra(Intent.EXTRA_TITLE,"Slipi-"+LocalDate.now()+".csv");
            startActivityForResult(i,70);
        });
        line(data);item(data,"info",DIM,"À propos","Slipi 1.3",v->info("Slipi","Application personnelle sans réseau.\n\nModèle sonore YAMNet, TensorFlow et Google Research. Exécution LiteRT sous licence Apache 2.0.\n\nPolice Manrope, The Manrope Project Authors, licence SIL OFL 1.1. Les licences sont fournies avec l’application."));
        gap(body,10);add(body,link("Effacer toutes mes données",0xffffa7ab,v->{
            if(Listen.running||Ring.ringing){toast("Termine d’abord l’analyse ou le réveil.");return;}
            sheet("Tout effacer ?",(d,l)->{
                add(l,text("Le journal, les relevés, les réglages et l’apprentissage seront supprimés. Le réveil sera désactivé. Cette action est définitive.",14,DIM,550));
                gap(l,20);add(l,button("Effacer définitivement",null,true,b->{
                    Wake.disable(this);Wake.prefs(this).edit().clear().apply();
                    stopService(new Intent(this,Listen.class));db.clear();Alarm.schedule(this);history.clear();d.dismiss();tab=0;selected=null;render(false);
                }));
                add(l,link("Annuler",DIM,b->d.dismiss()));
            });
        }));
    }
    @Override protected void onActivityResult(int request,int result,Intent i){
        super.onActivityResult(request,result,i);
        if(request!=70||result!=RESULT_OK||i==null||i.getData()==null)return;
        Uri uri=i.getData();
        Store.worker.execute(()->{
            try(Writer w=new OutputStreamWriter(getContentResolver().openOutputStream(uri),"UTF-8")){
                w.write("\ufeffdate_reveil;endormissement;reveil;sommeil_min;statut;eveil_min;paradoxal_estime_min;leger_estime_min;indetermine_min;profond_estime_min;min_avec_ronflements;min_avec_respiration;min_avec_voix;min_avec_deplacement;min_avec_autres_sons;analyse_son_min\n");
                for(Night n:db.all()){
                    w.write(n.day+";"+local(n.a).toOffsetDateTime()+";"+local(n.b).toOffsetDateTime()+";"+n.duration()+";"+status(n));
                    for(int j=0;j<TYPES;j++)w.write(";"+n.minutes(j));
                    for(int value:n.sounds)w.write(";"+value);
                    w.write(";"+n.listened+"\n");
                }
                w.flush();runOnUiThread(()->toast("Export terminé"));
            }catch(Exception e){runOnUiThread(()->toast("Échec de l’export"));}
        });
    }
    void screenAccess(){
        boolean enabled=db.usesScreen();
        sheet("Suivi de l’écran",(d,l)->{
            add(l,text("Avec l’accès aux données d’utilisation, Slipi repère les longues périodes d’écran éteint et les redémarrages. Il peut retrouver jusqu’à cinq nuits récentes selon les données disponibles.",14,DIM,500));
            foot(l,"Android donne un accès plus large. Slipi utilise seulement les événements liés à l’écran, au déverrouillage et à l’alimentation. Si le téléphone est éteint, l’analyse et le réveil ne fonctionnent pas.");
            gap(l,19);
            add(l,button(enabled?"Désactiver le suivi":"Activer le suivi","phone",true,v->{
                d.dismiss();db.prefs.edit().putBoolean("screen",!enabled).apply();
                if(!enabled&&!db.allowed())openUsage();else refresh();
            }));
            if(enabled)add(l,link("Gérer l’autorisation Android",LILAC,v->{d.dismiss();openUsage();}));
            add(l,link("Fermer",DIM,v->d.dismiss()));
        });
    }
    Uri app(){return Uri.parse("package:"+getPackageName());}
    void openUsage(){
        try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,app()));}
        catch(Exception ex){startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}
    }
    void notifications(Runnable done){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            afterNotification=done;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},31);
        }else done.run();
    }
    boolean auto(){return db.prefs.getBoolean("auto",true);}
    boolean permitted(){
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
            &&getSystemService(NotificationManager.class).areNotificationsEnabled();
    }
    void enable(){
        manualRequest=false;
        db.prefs.edit().putBoolean("auto",true).putBoolean("intro",true).remove("skip").apply();
        begin();
    }
    void arm(){
        if(!permitted())return;
        try{
            startForegroundService(new Intent(this,Listen.class).setAction(Listen.ARM));
            Alarm.schedule(this);handler.postDelayed(()->{if(!isDestroyed())render(true);},450);
        }catch(RuntimeException e){toast("Rouvre Slipi pour activer le suivi.");}
    }
    void startNight(){
        manualRequest=true;
        if(db.prefs.getBoolean("intro",false))begin();
        else sheet("Analyse de nuit",(d,l)->{
            add(l,text("Pose le téléphone près du lit, micro dégagé. Laisse-le alimenté si nécessaire. Le suivi utilise de la batterie.",14.5f,WHITE,600));
            foot(l,"Le micro, le mouvement et la lumière aident à estimer tes horaires et les phases. Les sons sont traités sur place. Seuls des indicateurs par minute sont conservés.");
            foot(l,"Arrête l’analyse au réveil depuis la notification. Elle s’arrête aussi au déclenchement du réveil Slipi, ou après 14 h au maximum.");
            gap(l,20);add(l,button("Continuer","audio",true,v->{d.dismiss();db.prefs.edit().putBoolean("intro",true).apply();begin();}));
            add(l,link("Annuler",DIM,v->{manualRequest=false;d.dismiss();}));
        });
    }
    void begin(){
        notifications(()->{
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)listen();
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},32);
        });
    }
    void listen(){
        if(!manualRequest){arm();return;}
        manualRequest=false;
        try{
            startForegroundService(new Intent(this,Listen.class));
            handler.postDelayed(()->{if(!isDestroyed()){wasRunning=Listen.running;render(false);}},700);
        }catch(RuntimeException e){toast("Impossible de démarrer. Vérifie le micro.");}
    }
    void finishNight(){
        if(!Listen.running)return;
        startService(new Intent(this,Listen.class).setAction(Listen.STOP));
        if(now()-Listen.started<20)toast("Session trop courte pour estimer une nuit.");
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        boolean granted=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
        if(!granted){
            manualRequest=false;afterNotification=null;
            sheet("Autorisation nécessaire",(d,l)->{
                add(l,text(code==31?"Active les notifications pour voir et arrêter le suivi ou le réveil.":"Le micro est nécessaire pour analyser la nuit. Le suivi de l’écran reste disponible séparément.",14,DIM,550));
                gap(l,18);add(l,button("Réglages Android",null,true,v->{d.dismiss();startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app()));}));
                add(l,link("Fermer",DIM,v->d.dismiss()));
            });return;
        }
        if(code==31&&afterNotification!=null){Runnable r=afterNotification;afterNotification=null;handler.post(r);}
        if(code==32)handler.post(this::listen);
    }
    String alarmText(){
        long t=Wake.target(this);
        if(t==0)return "Désactivé";
        if(!Wake.possible(this))return "Autorisation requise";
        return (Wake.window(this)>0?clock(t-Wake.window(this))+" – ":"")+clock(t)+(Wake.repeat(this)?" · chaque jour":date(t).equals(LocalDate.now())?" · aujourd’hui":" · demain");
    }
    void alarmSheet(){
        int[] time={Wake.time(this)},window={Wake.window(this)};
        boolean[] repeat={Wake.repeat(this)};
        boolean set=Wake.target(this)!=0;
        sheet("Réveil intelligent",(d,l)->{
            add(l,center("Touche l’heure limite pour la modifier",13.5f,DIM,600));
            TextView hour=add(l,center(stamp(time[0]),43,LILAC,800));
            TextView range=add(l,center("",14,WHITE,600));
            Runnable update=()->{
                hour.setText(stamp(time[0]));
                long t=nextWake(now(),time[0]);
                String date=date(t).equals(LocalDate.now())?"Aujourd’hui":"Demain";
                range.setText(date+(window[0]==0?" à "+clock(t):" entre "+clock(t-window[0])+" et "+clock(t)));
            };
            touch(hour,shape(0,16),v->timePicker(time[0],value->{time[0]=value;update.run();}));update.run();
            gap(l,19);add(l,text("Avance maximale",13,DIM,650));gap(l,7);
            LinearLayout options=add(l,col());
            int[] choices={0,15,30,60};
            Runnable draw=new Runnable(){public void run(){
                options.removeAllViews();
                int selected=0;for(int i=0;i<choices.length;i++)if(window[0]==choices[i])selected=i;
                segments(options,new String[]{"Fixe","15 min","30 min","1 h"},selected,i->{window[0]=choices[i];run();update.run();});
            }};draw.run();
            gap(l,13);
            LinearLayout row=add(l,row());flex(row,text("Tous les jours",14,WHITE,650));
            Switch daily=add(row,new Switch(this),WRAP,WRAP,0);daily.setChecked(repeat[0]);
            daily.setOnCheckedChangeListener((b,x)->repeat[0]=x);row.setOnClickListener(v->daily.toggle());
            foot(l,"Slipi peut te réveiller plus tôt si les capteurs suggèrent un sommeil léger ou un éveil. Sans analyse ou en cas de doute, le réveil sonne à l’heure limite.");
            if(getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_ALARM)==0){
                gap(l,8);add(l,text("Volume des alarmes à zéro. Augmente-le pour entendre le réveil.",13,PEACH,700));
            }
            if(Build.VERSION.SDK_INT>=34&&!getSystemService(NotificationManager.class).canUseFullScreenIntent()){
                add(l,link("Autoriser l’écran de réveil",LILAC,v->{
                    try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,app()));}
                    catch(Exception e){toast("Autorisation indisponible sur cet appareil.");}
                }));
            }
            gap(l,14);add(l,button(set?"Enregistrer":"Activer le réveil","clock",true,v->{
                d.dismiss();
                notifications(()->{
                    if(!Wake.possible(this)&&Build.VERSION.SDK_INT>=31){
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,app()));toast("Autorise les alarmes, puis réactive le réveil.");return;
                    }
                    if(!Ring.visible(this)){
                        toast("Active les notifications de réveil.");
                        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));return;
                    }
                    if(Wake.arm(this,time[0],repeat[0],window[0],now()))toast("Réveil activé · "+alarmText());
                    else toast("Réveil non programmé. Vérifie les autorisations.");
                    render(true);
                });
            }));
            if(set)add(l,link("Désactiver le réveil",0xffffadb2,v->{Wake.disable(this);d.dismiss();render(true);}));
            else add(l,link("Annuler",DIM,v->d.dismiss()));
        });
    }
}
