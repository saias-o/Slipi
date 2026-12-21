package fr.slipi.app;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.Random;
import static java.lang.Math.*;
import static fr.slipi.app.Model.*;

final class Art {
    static final int BG=0xff0e1224, CARD=0xff191f37, LO=0xff242b48, EDGE=0xff2a3150;
    static final int WHITE=0xfff4f3ff, DIM=0xffb1b8d5, SOFT=0xff929bbb, LILAC=0xffc7baff;
    static final int PEACH=0xffffc79f, MINT=0xff83dbca, PINK=0xfff6a8cc, INK=0xff211d42;
    static final int[] COL={PEACH,0xffe399d7,0xff8bd5ee,0xff9ca5c3,0xff9286ff};
    static final String[] NAMES={"Éveil","Paradoxal","Léger","Indéterminé","Profond"};
    static int alpha(int color,int a){return (color&0xffffff)|(a<<24);}
    static void rect(Canvas c,Paint p,float l,float t,float r,float b,float radius){c.drawRoundRect(l,t,r,b,radius,radius,p);}
    static void star(Canvas c,Paint p,float x,float y,float s){
        Path a=new Path();
        a.moveTo(x,y-s);a.quadTo(x+s*.08f,y-s*.12f,x+s*.84f,y);
        a.quadTo(x+s*.08f,y+s*.12f,x,y+s);
        a.quadTo(x-s*.08f,y+s*.12f,x-s*.84f,y);
        a.quadTo(x-s*.08f,y-s*.12f,x,y-s);c.drawPath(a,p);
    }
    static void moon(Canvas c,Paint p,float x,float y,float size){
        c.save();c.translate(x,y);c.scale(size/24f,size/24f);c.translate(-12,-12);
        Path m=new Path();m.moveTo(11,1);
        m.cubicTo(5,1.3f,.6f,6,.6f,12.1f);
        m.cubicTo(.6f,18.3f,5.6f,23.2f,11.9f,23.2f);
        m.cubicTo(17.5f,23.2f,22.2f,19.1f,23,13.8f);
        m.cubicTo(13.1f,19.5f,4.7f,9.3f,11,1);
        m.close();c.drawPath(m,p);c.restore();
    }

    /** A scalable sky, mountain lake and pines. Coordinates follow the device aspect ratio. */
    static final class Landscape extends View {
        final boolean aside;
        Landscape(Context context,boolean aside){super(context);this.aside=aside;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void gradient(Paint p,int[] colors,float[] stops,float from,float to){
            p.setShader(new LinearGradient(0,from,0,to,colors,stops,Shader.TileMode.CLAMP));
        }
        void glow(Canvas c,Paint p,float x,float y,float rad,int color){
            p.setShader(new RadialGradient(x,y,rad,new int[]{color,alpha(color,0)},null,Shader.TileMode.CLAMP));
            c.drawCircle(x,y,rad,p);p.setShader(null);
        }
        void ridge(Canvas c,Paint p,Random rnd,int color,float[] y,float jag){
            Path q=new Path();q.moveTo(0,330);q.lineTo(0,y[0]);
            for(int i=1;i<=372;i++){
                double v=i*(y.length-1)/372.;
                int k=min(y.length-2,(int)v);
                float height=(float)(y[k]+(v-k)*(y[k+1]-y[k]))+rnd.nextFloat()*jag;
                q.lineTo(i,height);
            }
            q.lineTo(372,330);q.close();p.setColor(color);c.drawPath(q,p);
        }
        void fir(Canvas c,Paint p,Random rnd,int col,float x,float y,float h){
            p.setColor(col);
            Path t=new Path();t.moveTo(x,y-h);
            for(int sign:new int[]{1,-1}){
                if(sign==-1)t.moveTo(x,y-h);
                for(int i=1;i<=10;i++){
                    float a=i*.089f,ww=h*(.012f+a*.174f)*sign;
                    t.lineTo(x+ww*.64f,y-h+a*h-h*.054f);
                    t.lineTo(x+ww*(.8f+rnd.nextFloat()*.33f),y-h+a*h);
                    t.lineTo(x+ww*.38f,y-h+a*h-h*.025f);
                }
                t.lineTo(x,y-h*.13f);t.close();
            }
            c.drawPath(t,p);c.drawRect(x-h*.012f,y-h*.75f,x+h*.012f,y,p);
        }
        @Override protected void onDraw(Canvas c){
            float h=getHeight(),w=getWidth();
            if(h==0||w==0)return;
            c.save();c.scale(w/372,h/326);
            Paint p=new Paint(3);Random rnd=new Random(381);
            gradient(p,new int[]{0xff11162f,0xff242952,0xff51548b,0xffac86a7,0xfff2ada0,0xff665e94},
                new float[]{0,.29f,.49f,.615f,.703f,1},0,326);c.drawRect(0,0,372,326,p);p.setShader(null);
            float mx=aside?285:192,my=aside?147:137;
            glow(c,p,mx,207,211,0x55d694dc);
            glow(c,p,mx,220,88,0x91ffc69b);
            for(int i=0;i<165;i++){
                float sx=rnd.nextFloat()*372,sy=rnd.nextFloat()*214;
                if(hypot(sx-mx,sy-my)<35||sy<28||(sy<91&&(sx<120||sx>304))||(aside&&sx<204&&sy>80&&sy<195))continue;
                p.setColor(alpha(0xfffff4df,60+rnd.nextInt(170)));
                if(i%18==0)star(c,p,sx,sy,1.7f+rnd.nextFloat()*1.9f);
                else c.drawCircle(sx,sy,.23f+rnd.nextFloat()*.67f,p);
            }
            float starX=aside?211:86;
            p.setStrokeWidth(.8f);
            p.setShader(new LinearGradient(starX,145,starX+48,117,0xbbfcf0fd,0x00ffffff,Shader.TileMode.CLAMP));
            c.drawLine(starX,145,starX+48,117,p);p.setShader(null);p.setColor(0xfff8ecff);c.drawCircle(starX,145,.9f,p);
            glow(c,p,mx,my,88,0x52ffcee9);glow(c,p,mx,my,46,0x92ffdcaf);
            c.save();c.translate(mx,my);
            float sy=326/h*min(w/372,h/326),sx=372/w*min(w/372,h/326);
            c.scale(sx,sy);c.rotate(-14);
            gradient(p,new int[]{0xfffffae0,0xffffdda8},null,-28,28);moon(c,p,0,0,57);
            p.setShader(null);p.setColor(0xffffecce);star(c,p,16,-14,5.7f);star(c,p,28,-1,2.4f);
            c.restore();
            // Soft wisps along the horizon.
            for(int i=0;i<38;i++){
                float x=rnd.nextFloat()*430-50,y=177+rnd.nextFloat()*48;
                p.setColor(alpha(0xffffcfcc,6+rnd.nextInt(24)));
                c.drawOval(x,y,x+12+rnd.nextInt(80),y+.5f+rnd.nextFloat()*1.8f,p);
            }
            ridge(c,p,rnd,0xff746594,new float[]{180,190,185,198,200,210,207,215,220,215,205,208,198,202,191,183,187,172},2);
            ridge(c,p,rnd,0xff504e80,new float[]{196,206,214,220,212,218,225,230,224,216,216,204,205,197},2);
            ridge(c,p,rnd,0xff383963,new float[]{197,207,219,221,232,235,239,235,231,223,212,200,186},3);
            // Lake and reflection of the moon.
            gradient(p,new int[]{0xff87779c,0xff484374,0xff242944,0xff13162c},null,236,319);c.drawRect(0,236,372,327,p);p.setShader(null);
            for(int i=0;i<250;i++){
                float y=236+rnd.nextFloat()*65;
                float x=(float)(mx+rnd.nextGaussian()*(7+(y-232)*.66));
                float a=2+rnd.nextFloat()*19;
                p.setColor(alpha(0xffffceba,(int)((330-y)*rnd.nextFloat()*1.4)));
                rect(c,p,x-a/2,y,x+a/2,y+.3f+rnd.nextFloat()*.67f,.5f);
            }
            for(int side=0;side<=1;side++){
                c.save();if(side==1){c.translate(372,0);c.scale(-1,1);}
                for(int i=0;i<130;i++){
                    float x=rnd.nextFloat()*125;float y=242-16*(1-x/125);
                    fir(c,p,rnd,0xff242948,x,y,(rnd.nextFloat()*15+6)*(1.2f-x/120));
                }
                p.setColor(0xff242948);Path coast=new Path();
                coast.moveTo(0,221);coast.lineTo(76,234);coast.lineTo(144,242);coast.lineTo(0,243);coast.close();c.drawPath(coast,p);
                c.restore();
            }
            // A small cabin with warm windows.
            p.setColor(0xff222340);c.drawRect(74,223,95,238,p);
            Path roof=new Path();roof.moveTo(71,224);roof.lineTo(78,215);roof.lineTo(91,215);roof.lineTo(98,224);roof.close();
            p.setColor(0xff181e38);c.drawPath(roof,p);c.drawRect(91,214,93,222,p);
            p.setColor(0xff454064);c.drawLine(71,224,78,215,p);c.drawLine(78,215,91,215,p);
            glow(c,p,83,228,15,0x60ffb669);
            p.setColor(0xffffc887);c.drawRect(78,226,80,229,p);c.drawRect(85,226,88,230,p);c.drawRect(91,226,93,229,p);
            for(int i=0;i<8;i++){p.setColor(alpha(0xffffcd9e,100-i*9));c.drawRect(77+rnd.nextInt(10),243+i*1.52f,92,243.5f+i*1.52f,p);}
            for(int side=0;side<=1;side++){
                c.save();if(side==1){c.translate(372,0);c.scale(-1,1);}
                for(int layer=0;layer<2;layer++){
                    int col=layer==0?0xff181e39:BG;
                    for(int i=0;i<44;i++){
                        float x=rnd.nextFloat()*128, y=244+x*.35f+layer*16;
                        float ht=(rnd.nextFloat()*66+18)*(1.20f-x/119)*(side==0?.79f:1)+layer*6;
                        fir(c,p,rnd,col,x,y,max(6,ht));
                    }
                    p.setColor(col);Path co=new Path();
                    co.moveTo(0,233+layer*16);co.lineTo(75,260+layer*16);co.lineTo(175,296+layer*16);
                    co.lineTo(216,326);co.lineTo(0,326);co.close();c.drawPath(co,p);
                }
                c.restore();
            }
            if(aside)glow(c,p,75,175,145,0x78121539);
            gradient(p,new int[]{0x000e1224,BG},null,260,321);c.drawRect(0,260,372,327,p);
            c.restore();
        }
    }

    static class Glyph extends Drawable {
        final String name;int color;
        Glyph(String name,int color){this.name=name;this.color=color;}
        @Override public void setAlpha(int a){color=alpha(color,a);}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void draw(Canvas c){
            c.save();
            Rect b=getBounds();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
            Paint p=new Paint(3);p.setColor(color);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(1.75f);p.setStyle(Paint.Style.STROKE);
            switch(name){
                case "brand":case "moon":
                    c.translate(1,1);c.scale(.91f,.91f);
                    if(name.equals("brand"))p.setStyle(Paint.Style.FILL);
                    moon(c,p,12,12,22);
                    p.setStyle(Paint.Style.FILL);if(name.equals("brand"))p.setColor(PEACH);star(c,p,17.4f,6,5);break;
                case "gear":
                    Path gear=new Path();
                    for(int i=0;i<8;i++)for(int j=0;j<4;j++){
                        double a=(i*45+j*11.25+5.625)*PI/180;
                        float r=j==1||j==2?10.3f:8.5f,x=(float)(12+r*cos(a)),y=(float)(12+r*sin(a));
                        if(i==0&&j==0)gear.moveTo(x,y);else gear.lineTo(x,y);
                    }
                    gear.close();c.drawPath(gear,p);c.drawCircle(12,12,3.3f,p);break;
                case "chart":
                    p.setStrokeWidth(2.4f);c.drawLine(4,20,4,12,p);c.drawLine(9.3f,20,9.3f,5,p);
                    c.drawLine(14.7f,20,14.7f,10,p);c.drawLine(20,20,20,3,p);break;
                case "calendar":
                    rect(c,p,3,5,21,21,4);c.drawLine(7.5f,3,7.5f,7,p);c.drawLine(16.5f,3,16.5f,7,p);c.drawLine(3,10,21,10,p);
                    p.setStyle(Paint.Style.FILL);c.drawCircle(8,15,1.4f,p);c.drawCircle(12,15,1.4f,p);c.drawCircle(16,15,1.4f,p);break;
                case "clock":
                    c.drawCircle(12,13,8,p);c.drawLine(12,9,12,13,p);c.drawLine(12,13,15,15,p);
                    c.drawLine(3,5,6,2.5f,p);c.drawLine(18,2.5f,21,5,p);
                    c.drawLine(7,20,6,22,p);c.drawLine(17,20,18,22,p);break;
                case "audio":
                    float[] heights={2,5,9,4,7,2};p.setStrokeWidth(2.2f);
                    for(int i=0;i<6;i++)c.drawLine(2+4*i,12-heights[i],2+4*i,12+heights[i],p);break;
                case "phone":
                    rect(c,p,5,2,19,22,3);c.drawLine(10,18.5f,14,18.5f,p);break;
                case "minus":c.drawLine(4,12,20,12,p);break;
                case "plus":c.drawLine(12,4,12,20,p);c.drawLine(4,12,20,12,p);break;
                case "right":case "left":
                    if(name.equals("left"))c.rotate(180,12,12);c.drawLine(9,5,16,12,p);c.drawLine(16,12,9,19,p);break;
                case "check":c.drawLine(4,13,9,18,p);c.drawLine(9,18,20,6,p);break;
                case "back":c.drawLine(4,12,21,12,p);c.drawLine(4,12,11,5,p);c.drawLine(4,12,11,19,p);break;
                case "edit":
                    Path pen=new Path();pen.moveTo(4,16);pen.lineTo(16.5f,3.5f);pen.lineTo(20.5f,7.5f);pen.lineTo(8,20);
                    pen.lineTo(3,21);pen.close();c.drawPath(pen,p);c.drawLine(14,6,18,10,p);break;
                case "sun":
                    c.drawArc(6,10,18,22,180,180,false,p);c.drawLine(2,16,22,16,p);c.drawLine(6,20,18,20,p);
                    for(int i=0;i<3;i++){c.drawLine(12,4,12,6.5f,p);c.rotate(i==0?50:-100,12,16);}break;
                case "info":c.drawCircle(12,12,9,p);c.drawLine(12,11,12,16,p);c.drawPoint(12,7.5f,p);break;
                case "lock":rect(c,p,4,10,20,21,3);c.drawArc(7,2,17,13,180,180,false,p);
                    c.drawLine(7,7,7,10,p);c.drawLine(17,7,17,10,p);c.drawLine(12,14,12,17,p);break;
                case "stop":p.setStyle(Paint.Style.FILL);rect(c,p,5,5,19,19,3);break;
                case "star":p.setStyle(Paint.Style.FILL);star(c,p,10,13,10);star(c,p,19,5,4);break;
                case "export":c.drawLine(12,2,12,16,p);c.drawLine(7,11,12,16,p);c.drawLine(12,16,17,11,p);c.drawLine(4,21,20,21,p);break;
            }
            c.restore();
        }
    }
}
