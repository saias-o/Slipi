package fr.slipi.app;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import static fr.slipi.app.Art.*;
import static fr.slipi.app.Model.*;

public final class Rise extends Ui {
    final Runnable tick=new Runnable(){
        public void run(){
            if(!Ring.ringing){finishAndRemoveTask();return;}
            time.setText(clock(now()));handler.postDelayed(this,800);
        }
    };
    TextView time;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        setShowWhenLocked(true);setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout l=col();l.setBackgroundColor(BG);
        add(l,new Landscape(this,false),MATCH,0,1.3f);
        add(l,center("Bonjour",25,WHITE,700));gap(l,8);
        time=add(l,center(clock(now()),54,LILAC,800));
        add(l,center(Ring.early?"Réveil en douceur":"C’est l’heure de se lever",15,DIM,550));
        add(l,new Space(this),MATCH,0,.4f);
        LinearLayout control=add(l,col());pad(control,28,14,28,58);
        add(control,button("Arrêter le réveil","check",true,v->{Ring.stop(this);finishAndRemoveTask();}));
        install(l,()->{});handler.post(tick);
    }
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}
