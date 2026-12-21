package com.kyawminlwin.prometheus;
import android.app.*;
import android.graphics.*;
import android.view.View;

final class RankSeal extends View {
    final int rank;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path shape=new Path();
    RankSeal(Activity a,int rank){
        super(a);this.rank=rank;
        setContentDescription("Rank "+Atlas.RANKS[rank]+", tier "+(rank+1)+" of 9");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setMinimumHeight((int)(104*getResources().getDisplayMetrics().density));
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float radius=Math.min(getWidth(),getHeight())*.45f;
        canvas.translate(getWidth()/2f,getHeight()/2f);
        shape.rewind();
        for(int i=0;i<2*(rank+5);i++){
            double a=i*Math.PI/(rank+5);
            float r=i%2==0?radius:radius*.81f;
            float x=(float)Math.sin(a)*r,y=-(float)Math.cos(a)*r;
            if(i==0)shape.moveTo(x,y);else shape.lineTo(x,y);
        }
        shape.close();
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xff142522);canvas.drawPath(shape,paint);
        paint.setColor(rank>=6?0xffffb77c:0xffb9d8bc);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(radius*.05f);
        canvas.drawPath(shape,paint);canvas.drawCircle(0,0,radius*.68f,paint);
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(radius*.5f);paint.setFakeBoldText(true);
        canvas.drawText(Atlas.RANKS[rank],0,radius*.17f,paint);
    }
    static void promote(Activity a,int rank,String message){
        RankSeal seal=new RankSeal(a,rank);
        new AlertDialog.Builder(a).setTitle("Rank earned").setView(seal).setMessage(message)
            .setPositiveButton("Continue",null).show();
        if(ViaductNav.motion(a)&&android.animation.ValueAnimator.areAnimatorsEnabled()){
            seal.setScaleX(.5f);seal.setScaleY(.5f);seal.setRotation(-25);
            seal.animate().scaleX(1).scaleY(1).rotation(0).setDuration(550).start();
        }
    }
}