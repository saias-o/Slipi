package fr.slipi.app;

import android.graphics.*;
import android.view.*;
import java.util.*;
import static fr.slipi.app.Art.*;
import static fr.slipi.app.Model.*;
import static fr.slipi.app.Ui.*;
import static java.lang.Math.*;

final class Charts {
    static class Plot extends View {
        final Ui host;
        final Paint p=new Paint(3);
        Plot(Ui ui){
            super(ui);host=ui;p.setTypeface(ui.font(600));p.setTextSize(ui.dp(10.5f));
        }
        float d(float v){return host.dp(v);}
        void label(Canvas c,String s,float x,float y,Paint.Align a,int col){
            p.setTextAlign(a);p.setColor(col);c.drawText(s,x,y-(p.descent()+p.ascent())/2,p);
        }
        void grid(Canvas c,float x,float end,float y){
            p.setColor(0xff303752);p.setStrokeWidth(d(.5f));c.drawLine(x,y,end,y,p);
        }
    }
    static class Hypno extends Plot {
        Night night;final java.util.function.Consumer<Part> selected;
        Hypno(Ui ui,Night n,java.util.function.Consumer<Part> pick){
            super(ui);night=n;selected=pick;
            setContentDescription("Courbe des phases estimées. Toucher pour afficher un horaire.");
            setOnClickListener(v->selected.accept(null));
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()==MotionEvent.ACTION_UP){
                float left=d(82);
                long t=night.a+(long)(unit((e.getX()-left)/(getWidth()-left-d(4)))*(night.total()-1));
                for(Part part:night.parts)if(t>=part.a&&t<part.b){selected.accept(part);return true;}
            }
            return super.onTouchEvent(e);
        }
        @Override public void onDraw(Canvas c){
            float left=d(82),right=getWidth()-d(4),step=(getHeight()-d(46))/4,top=d(10);
            for(int i=0;i<TYPES;i++){
                float y=top+step*i;
                label(c,NAMES[i],0,y,Paint.Align.LEFT,i==UNKNOWN?SOFT:DIM);
                grid(c,left,right,y);
            }
            p.setStrokeCap(Paint.Cap.ROUND);
            int k=0;
            for(Part part:night.parts){
                float x=left+(right-left)*(part.a-night.a)/night.total();
                float end=left+(right-left)*(part.b-night.a)/night.total();
                float y=top+part.type*step;
                if(k>0){
                    float last=top+night.parts.get(k-1).type*step;
                    p.setStrokeWidth(d(1.3f));p.setColor(0x88747ba1);c.drawLine(x,last,x,y,p);
                }
                p.setColor(COL[part.type]);
                if(part.type==UNKNOWN){
                    p.setStrokeWidth(d(2.7f));
                    for(float a=x;a<end;a+=d(6))c.drawLine(a,y,min(a+d(1.7f),end),y,p);
                }else{p.setStrokeWidth(d(4.5f));c.drawLine(x,y,end,y,p);}
                k++;
            }
            p.setStrokeCap(Paint.Cap.BUTT);
            for(int i=0;i<=2;i++){
                label(c,clock(night.a+night.total()*i/2),left+(right-left)*i/2,getHeight()-d(9),
                    i==0?Paint.Align.LEFT:i==2?Paint.Align.RIGHT:Paint.Align.CENTER,SOFT);
            }
        }
    }
    static class Bars extends Plot {
        final int[] values;
        final String[] labels;
        final int focus;
        final int color;
        final java.util.function.IntConsumer onPick;
        Bars(Ui ui,int[] data,String[] names,int idx,int tint,java.util.function.IntConsumer action){
            super(ui);values=data;labels=names;focus=idx;color=tint;onPick=action;
            setClickable(true);
            StringJoiner desc=new StringJoiner(", ");
            for(int i=0;i<data.length;i++)if(data[i]>0)desc.add(names[i]+" "+duration(data[i]));
            setContentDescription(desc.toString());
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()==MotionEvent.ACTION_UP){
                int pick=(int)(unit(e.getX()/(getWidth()-d(32f)))*values.length);
                if(pick<values.length)onPick.accept(pick);
                return true;
            }
            return super.onTouchEvent(e);
        }
        @Override public void onDraw(Canvas c){
            int max=60;
            for(int v:values)max=Math.max(max,v);
            max=(int)ceil(max/120.)*120;
            float w=getWidth()-d(32f),h=getHeight()-d(39),top=d(10),unit=w/values.length;
            for(int j=0;j<=2;j++){
                float y=top+h*j/2;
                grid(c,0,w,y);label(c,(max*(2-j)/120)+" h",getWidth(),y,Paint.Align.RIGHT,SOFT);
            }
            float half=min(d(14),unit*(values.length>18?.36f:.275f));
            for(int i=0;i<values.length;i++){
                float x=unit*(i+.5f),y=top+h*(1-values[i]/(float)max);
                p.setColor(0xff353b59);
                if(values[i]<=0)c.drawCircle(x,top+h,min(half,d(2)),p);
                else{
                    p.setShader(new LinearGradient(0,y,0,top+h,new int[]{i==focus?WHITE:color,alpha(color,i==focus?230:115)},null,Shader.TileMode.CLAMP));
                    rect(c,p,x-half,y,x+half,top+h,half);p.setShader(null);
                }
                if(!labels[i].isEmpty())label(c,labels[i],max(d(5),x),getHeight()-d(8),Paint.Align.CENTER,i==focus?WHITE:DIM);
            }
        }
    }
}
