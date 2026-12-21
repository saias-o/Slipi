package fr.slipi.app;

import java.util.Arrays;
import static java.lang.Math.*;
import static fr.slipi.app.Model.*;

/** One value per 100 ms in RAM. No PCM or time series of individual sounds is persisted. */
final class Sound {
    private final double[] env=new double[720];
    final int[] tags=new int[5];
    int windows;
    void event(int tag){
        windows++;
        if(tag>=0)tags[tag]++;
    }
    private static float best(float[] s,int... keys){
        float v=0;for(int key:keys)v=Math.max(v,s[key]);return v;
    }
    static int classify(float[] s){
        float speech=best(s,0,1,2,3,4,5,6,9,10,11,12,13,19,20,24,31);
        float motion=best(s,46,47,48,353,355,372,454,460,461,480,481);
        float other=best(s,42,43,44,132,277,279,518,519);
        float snore=s[38],breath=s[36],noise=max(speech,max(motion,other));
        // Do not count speech, rustles or mixed, ambiguous windows as respiration.
        if(noise>=.14f){
            if(noise==speech)return 2;
            if(noise==motion)return 3;
            return 4;
        }
        // A snore requires specific evidence beyond the broader breathing class.
        if(snore>.20f&&snore>noise*1.8f&&snore>=breath*.9f)return 0;
        if(breath>.066f&&breath>noise*2.0f)return 1;
        return -1;
    }
    int size;
    private double sum;
    private int count;
    void append(short[] audio,int len){
        for(int i=0;i<len;i++){
            double x=audio[i];sum+=x*x;
            if(++count==1600){
                if(size<env.length)env[size++]=10*log10((sum/1600+0.01)/(32768.*32768));
                sum=0;count=0;
            }
        }
        Arrays.fill(audio,(short)0);
    }
    Signal finish(long minute,double motion,double lux,int screen){
        if(size<180)return new Signal(minute,-120,0,0,motion,lux,screen);
        double[] sorted=Arrays.copyOf(env,size);
        Arrays.sort(sorted);
        double floor=sorted[size/5], top=sorted[size*9/10];
        double mean=0;
        for(int i=0;i<size;i++){env[i]=clip(env[i],floor-3,top+3);mean+=env[i];}
        mean/=size;
        // A periodic acoustic envelope can also come from fans, other people, etc.
        double rhythm=0;
        for(int lag=20;lag<=70;lag+=2){
            double xy=0,xx=0,yy=0;
            for(int i=lag;i<size;i++){
                double x=env[i]-mean,y=env[i-lag]-mean;
                xy+=x*y;xx+=x*x;yy+=y*y;
            }
            rhythm=max(rhythm,xy/sqrt(1+xx*yy));
        }
        return new Signal(minute,sorted[size/2],top-floor,rhythm,motion,lux,screen,tags,windows);
    }
}
