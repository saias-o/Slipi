package fr.slipi.app;

import android.app.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static fr.slipi.app.Art.*;
import static fr.slipi.app.Model.*;

abstract class Ui extends Activity {
    static final int MATCH=-1,WRAP=-2;
    static final Locale FR=Locale.FRANCE;
    final Handler handler=new Handler(Looper.getMainLooper());
    final Map<Integer,Typeface> fonts=new HashMap<>();
    int top,bottom;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    static String fmt(String pattern,Object...args){return String.format(FR,pattern,args);}
    static String stamp(int t){t=Math.floorMod(t,1440);return fmt("%02d:%02d",t/60,t%60);}
    static String clock(long t){return stamp(minute(t));}
    static String duration(int m){
        if(m<60)return m+" min";
        return fmt("%d h %02d",m/60,m%60);
    }
    static String nights(int size){return size+(size==1?" nuit":" nuits");}
    static String day(LocalDate d,String pattern){return d.format(DateTimeFormatter.ofPattern(pattern,FR));}
    static String capital(String s){return s.substring(0,1).toUpperCase(FR)+s.substring(1);}
    static String nightDate(Night n){
        if(date(n.a).equals(n.day))return capital(day(n.day,"EEEE d MMMM"));
        return "Du "+day(date(n.a),date(n.a).getMonth()==n.day.getMonth()?"d":"d MMM")+" au "+day(n.day,"d MMMM");
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(1280|512);
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
        top=dp(30);bottom=dp(20);
    }
    void install(View root,Runnable resized){
        root.setOnApplyWindowInsetsListener((v,in)->{
            int t=in.getSystemWindowInsetTop(),d=in.getSystemWindowInsetBottom();
            if(t!=top||d!=bottom){top=t;bottom=d;v.post(resized);}
            v.setPadding(in.getSystemWindowInsetLeft(),0,in.getSystemWindowInsetRight(),0);
            return in;
        });
        setContentView(root);
    }
    Typeface font(int weight){
        if(!fonts.containsKey(weight)){
            try{fonts.put(weight,new Typeface.Builder(getAssets(),"manrope.ttf").setFontVariationSettings("'wght' "+weight).build());}
            catch(Exception e){fonts.put(weight,Typeface.create(Typeface.DEFAULT,weight,false));}
        }
        return fonts.get(weight);
    }
    TextView text(String s,float size,int color,int weight){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        t.setTypeface(font(weight));t.setTextColor(color);t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setLineSpacing(dp(2),1f);return t;
    }
    TextView center(String s,float size,int color,int weight){
        TextView t=text(s,size,color,weight);t.setGravity(Gravity.CENTER);return t;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.START);
        l.setBaselineAligned(false);return l;
    }
    LinearLayout col(){return box(false);}
    LinearLayout row(){return box(true);}
    int size(int dim){return dim>0?dp(dim):dim;}
    <V extends View> V add(LinearLayout parent,V v,int w,int h,float weight){
        parent.addView(v,new LinearLayout.LayoutParams(size(w),size(h),weight));return v;
    }
    <V extends View> V add(LinearLayout parent,V v){return add(parent,v,MATCH,WRAP,0);}
    <V extends View> V flex(LinearLayout parent,V v){return add(parent,v,0,WRAP,1);}
    void gap(LinearLayout parent,int n){
        boolean horizontal=parent.getOrientation()==LinearLayout.HORIZONTAL;
        add(parent,new Space(this),horizontal?n:1,horizontal?1:n,0);
    }
    void line(LinearLayout parent){
        View l=new View(this);l.setBackgroundColor(EDGE);parent.addView(l,new LinearLayout.LayoutParams(MATCH,Math.max(1,dp(.65f))));
    }
    GradientDrawable shape(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    void touch(View v,Drawable d,View.OnClickListener action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24ffffff),d,null));
        v.setOnClickListener(action);v.setFocusable(true);
    }
    LinearLayout card(LinearLayout parent,int x,int y){
        LinearLayout l=add(parent,col());l.setBackground(shape(CARD,23));pad(l,x,y);return l;
    }
    ImageView icon(String name,int color,int size){
        ImageView v=new ImageView(this);
        v.setImageDrawable(new Glyph(name,color));v.setScaleType(ImageView.ScaleType.FIT_XY);
        v.setMinimumWidth(dp(size));v.setMinimumHeight(dp(size));return v;
    }
    View round(String name,int color,int bg,int width,int glyph,String label,View.OnClickListener action){
        FrameLayout f=new FrameLayout(this);
        f.setMinimumWidth(dp(width));f.setMinimumHeight(dp(width));
        f.addView(icon(name,color,glyph),new FrameLayout.LayoutParams(dp(glyph),dp(glyph),Gravity.CENTER));
        f.setContentDescription(label);
        if(action!=null)touch(f,shape(bg,100),action);else f.setBackground(shape(bg,100));
        return f;
    }
    LinearLayout button(String title,String glyph,boolean primary,View.OnClickListener action){
        LinearLayout b=row();b.setGravity(Gravity.CENTER);b.setMinimumHeight(dp(primary?54:49));
        int color=primary?INK:LILAC;
        if(glyph!=null){add(b,icon(glyph,color,20),20,20,0);gap(b,9);}
        add(b,center(title,15,color,750),WRAP,WRAP,0);
        GradientDrawable bg=shape(primary?LILAC:LO,19);
        if(primary){bg.setColors(new int[]{0xffd5c7ff,0xffb5b4ff});bg.setOrientation(GradientDrawable.Orientation.TL_BR);}
        touch(b,bg,action);pad(b,10,9);return b;
    }
    TextView link(String title,int color,View.OnClickListener action){
        TextView t=center(title,14,color,700);t.setMinHeight(dp(46));touch(t,shape(0,16),action);return t;
    }
    LinearLayout item(LinearLayout parent,String glyph,int tint,String title,String desc,View.OnClickListener onClick){
        LinearLayout r=add(parent,row());pad(r,15,12);r.setMinimumHeight(dp(68));
        if(glyph!=null){
            add(r,round(glyph,tint,alpha(tint,25),40,21,title,null),40,40,0);gap(r,13);
        }
        LinearLayout copy=flex(r,col());add(copy,text(title,14.7f,WHITE,700));
        if(desc!=null&&!desc.isEmpty()){gap(copy,3);add(copy,text(desc,12.5f,DIM,500));}
        if(onClick!=null){
            gap(r,7);add(r,icon("right",SOFT,16),16,16,0);touch(r,shape(0,18),onClick);
        }
        return r;
    }
    void section(LinearLayout parent,String s){
        gap(parent,22);add(parent,text(s,18,WHITE,750));gap(parent,12);
    }
    void foot(LinearLayout p,String s){gap(p,9);TextView t=add(p,text(s,12.5f,DIM,500));t.setLineSpacing(dp(3),1f);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void timePicker(int time,java.util.function.IntConsumer done){
        new TimePickerDialog(this,(v,h,m)->done.accept(h*60+m),time/60,time%60,true).show();
    }
    Dialog sheet(String title,java.util.function.BiConsumer<Dialog,LinearLayout> build){
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView sv=new ScrollView(this);sv.setVerticalScrollBarEnabled(false);
        LinearLayout l=col();pad(l,22,12,22,24);
        LinearLayout grip=add(l,row());grip.setGravity(Gravity.CENTER);
        View handle=add(grip,new View(this),34,4,0);handle.setBackground(shape(0xff505777,20));
        gap(l,19);add(l,text(title,23,WHITE,800));gap(l,16);
        build.accept(d,l);
        sv.addView(l);sv.setBackground(shape(0xff161c32,28));
        d.setContentView(sv);
        Window win=d.getWindow();win.setBackgroundDrawable(new ColorDrawable(0x00000000));
        win.setGravity(Gravity.BOTTOM);win.setDimAmount(.62f);win.setNavigationBarColor(BG);
        d.show();
        win.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(16),dp(520)),WRAP);
        WindowManager.LayoutParams lp=win.getAttributes();lp.y=dp(9);win.setAttributes(lp);
        return d;
    }
    void info(String title,String detail){
        sheet(title,(d,l)->{
            add(l,text(detail,14.5f,DIM,500)).setLineSpacing(dp(4),1);gap(l,20);
            add(l,button("Compris",null,true,v->d.dismiss()));
        });
    }
}
