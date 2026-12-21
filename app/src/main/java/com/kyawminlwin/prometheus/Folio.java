package com.kyawminlwin.prometheus;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.content.res.ColorStateList;

/** Shared typography, instrument scales and scrollable detail panels. */
final class Folio {
    static final int PAPER=0xfff3e6cb, COPPER=0xffffb77c, MINT=0xffbdd7cb, INK=0xff142522;
    static int px(View v,int n){return Math.round(v.getResources().getDisplayMetrics().density*n);}
    static boolean narrow(Activity a){
        android.content.res.Configuration c=a.getResources().getConfiguration();
        return c.screenWidthDp<350||c.fontScale>1.15f;
    }
    static void card(View v,boolean accent){
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{accent?0xff2c493d:0xff203a33,0xff192d28});
        shape.setStroke(px(v,1),accent?0xffa67e52:0xff425f54);
        shape.setCornerRadius(px(v,12));
        v.setBackground(shape);
    }
    static void control(Button b){
        int pad=px(b,12);
        b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setMinimumHeight(px(b,50));b.setMinHeight(px(b,50));
        b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        b.setTextSize(16);b.setSingleLine(false);
        b.setPadding(pad,px(b,10),pad,px(b,10));
        b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},new int[]{0xff93aba0,PAPER}));
        b.setBackgroundTintList(null);
        card(b,false);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffb77c),b.getBackground(),null));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,px(b,4),0,px(b,4));b.setLayoutParams(lp);
    }
    static void copy(TextView t){
        t.setTextColor(MINT);t.setTextSize(16);
        t.setLineSpacing(px(t,2),1);
        t.setPadding(0,px(t,7),0,px(t,7));
    }
    static TextView title(LinearLayout box,String text){
        TextView t=new TextView(box.getContext());
        t.setText(text);t.setTypeface(Typeface.SERIF);t.setTextSize(27);t.setTextColor(PAPER);
        t.setPadding(0,px(t,8),0,px(t,10));
        if(android.os.Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);
        box.addView(t,-1,-2);
        return t;
    }
    static void section(LinearLayout box,String label){
        TextView t=new TextView(box.getContext());
        t.setText(label);t.setTextColor(COPPER);t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(13);t.setLetterSpacing(.06f);
        t.setPadding(0,px(t,14),0,px(t,6));box.addView(t,-1,-2);
    }
    static void scale(LinearLayout box,int done,int total){
        if(total<=0)return;
        ProgressBar line=new ProgressBar(box.getContext(),null,android.R.attr.progressBarStyleHorizontal);
        line.setMax(total);line.setProgress(done);
        line.setProgressTintList(ColorStateList.valueOf(COPPER));
        line.setContentDescription(done+" of "+total+" submitted");
        box.addView(line,-1,px(line,12));
    }
    final Activity host;
    final Dialog dialog;
    final LinearLayout body;
    Folio(Activity a,String title){
        host=a;dialog=new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(INK);
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(bar,16),px(bar,4),px(bar,6),px(bar,4));
        TextView heading=title(bar,title);heading.setTextSize(23);
        heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button close=new Button(a,null,android.R.attr.borderlessButtonStyle);
        close.setText("Close");close.setTextColor(COPPER);close.setAllCaps(false);
        close.setOnClickListener(v->dialog.dismiss());bar.addView(close);
        root.addView(bar,-1,-2);
        View rule=new View(a);rule.setBackgroundColor(0xff466357);root.addView(rule,-1,px(rule,1));
        ScrollView scroll=new ScrollView(a);
        body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(px(body,16),px(body,8),px(body,16),px(body,26));
        scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);
    }
    void show(){
        dialog.show();
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(INK));
        w.setLayout(Math.min(px(body,540),px(body,host.getResources().getConfiguration().screenWidthDp-20)),
            px(body,Math.max(190,host.getResources().getConfiguration().screenHeightDp-64)));
    }
    void label(String value){
        TextView t=new TextView(host);copy(t);t.setText(value);body.addView(t,-1,-2);
    }
    void action(String label,Runnable action){
        Button b=new Button(host);control(b);b.setText(label);
        b.setOnClickListener(v->{dialog.dismiss();action.run();});body.addView(b);
    }
    void chart(int[] values,int target,String caption){
        label(caption);
        View v=new Plot(host,values,target);
        body.addView(v,-1,px(v,92));
    }
    /** Data are ordered oldest first. Blank columns are missing observations. */
    static final class Plot extends View {
        final int[] values;
        final int target,ceiling;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Plot(Activity a,int[] data,int goal){
            super(a);values=data;target=goal;
            int high=Math.max(1,goal);
            for(int value:data)high=Math.max(high,value);
            ceiling=high;card(this,false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas c){
            float x=px(this,10),y=px(this,10),h=getHeight()-2*y,w=getWidth()-2*x;
            float step=w/values.length;
            pen.setStrokeWidth(px(this,1));
            pen.setColor(0xff476358);
            for(int i=0;i<=4;i++)c.drawLine(x,y+i*h/4,x+w,y+i*h/4,pen);
            for(int i=0;i<values.length;i++){
                float center=x+(i+.5f)*step;
                if(values[i]<0){pen.setColor(0xff76968a);c.drawCircle(center,y+h,px(this,1),pen);continue;}
                float top=y+h-h*values[i]/ceiling;
                pen.setColor(i==values.length-1?COPPER:MINT);
                c.drawRect(center-step*.3f,top,center+step*.3f,y+h,pen);
                c.drawCircle(center,top,px(this,2),pen);
            }
            if(target>0){
                pen.setColor(COPPER);
                float at=y+h-h*target/ceiling;
                for(float left=x;left<x+w;left+=px(this,8))c.drawLine(left,at,left+px(this,4),at,pen);
            }
        }
    }
}