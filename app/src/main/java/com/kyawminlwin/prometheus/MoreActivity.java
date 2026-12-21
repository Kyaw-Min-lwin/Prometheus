package com.kyawminlwin.prometheus;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** The same access and wallet controller as Today, in a separate settings view. */
public final class MoreActivity extends MainActivity {
    private static final int PAPER=0xfff3e6cb, COPPER=0xffffb77c, MINT=0xffbad3be;
    private int px(int n) { return ViaductNav.dp(this,n); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = findViewById(R.id.more_panel);
        LinearLayout settings = findViewById(R.id.settings_panel);
        Button title = findViewById(R.id.character_sheet);
        title.setBackgroundTintList(null);
        title.setBackground(ripple(new Pass()));
        title.setPadding(px(18),px(18),px(18),px(54));
        title.setTextColor(PAPER);
        title.setLineSpacing(px(3),1);
        title.setTextSize(Folio.narrow(this)?18:21);
        title.setMinHeight(px(148));
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        TextView wallet = findViewById(R.id.wallet_balances);
        wallet.setTextColor(MINT);
        wallet.setTextSize(15);
        wallet.setPadding(0,px(10),0,0);
        int[] ids = {R.id.piano_log,R.id.discipline_log,R.id.sleep_log,R.id.fitness_log};
        int position = panel.indexOfChild(findViewById(ids[0]));
        int columns = getResources().getConfiguration().screenWidthDp >=
                380 * Math.max(1f,getResources().getConfiguration().fontScale) ? 2 : 1;
        LinearLayout line = null;
        for (int i=0; i<ids.length; i++) {
            Button tile = findViewById(ids[i]);
            panel.removeView(tile);
            if (i % columns == 0) {
                line = new LinearLayout(this);
                line.setBaselineAligned(false);
                panel.addView(line,position++,new LinearLayout.LayoutParams(-1,-2));
            }
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0,-1,1);
            cell.setMargins(i%columns==0 ? 0:px(5),px(5), i%columns==columns-1 ? 0:px(5),px(5));
            line.addView(tile,cell);
            style(tile,true);
            tile.setText(new String[]{"Piano","Discipline","Sleep","Workout & weight"}[i]);
            tile.setTextSize(16);
            tile.setCompoundDrawablePadding(px(10));
            Glyph glyph = new Glyph(i);
            glyph.setBounds(0,0,px(25),px(25));
            tile.setCompoundDrawablesRelative(glyph,null,null,null);
        }
        for (int id : new int[]{R.id.buy_allowance,R.id.end_session,R.id.setup_access,
                R.id.choose_app,R.id.blocking_targets,R.id.accessibility_settings,
                R.id.nav_records,R.id.sync,R.id.motion,R.id.history}) {
            Button b = findViewById(id);
            style(b,false);
            Glyph arrow = new Glyph(4);
            arrow.setBounds(0,0,px(16),px(16));
            b.setCompoundDrawablesRelative(null,null,arrow,null);
            b.setCompoundDrawablePadding(px(8));
        }
        TextView heading = new TextView(this);
        heading.setText("Preferences & records");
        heading.setTypeface(Typeface.SERIF);
        heading.setTextColor(PAPER);
        heading.setTextSize(23);
        heading.setPadding(0,px(24),0,px(8));
        settings.addView(heading,settings.indexOfChild(findViewById(R.id.nav_records)));
        int index=settings.indexOfChild(heading)+1;
        Button progress=new Button(this);
        progress.setText("Progress & weekly reports");
        progress.setAllCaps(false);
        settings.addView(progress,index++,new LinearLayout.LayoutParams(-1,-2));
        style(progress,false);
        progress.setOnClickListener(v->new ProgressHub(this).home());
        Button calories=new Button(this);
        calories.setText("Calories · 30-day log");
        calories.setAllCaps(false);
        settings.addView(calories,index++,new LinearLayout.LayoutParams(-1,-2));
        style(calories,false);
        calories.setOnClickListener(v->new CalorieLog(this).show());
        for(Button entry:new Button[]{progress,calories}){
            Glyph arrow=new Glyph(4);arrow.setBounds(0,0,px(16),px(16));
            entry.setCompoundDrawablesRelative(null,null,arrow,null);entry.setCompoundDrawablePadding(px(8));
        }
        for(Class<?> screen:new Class<?>[]{ModelsActivity.class,SyncActivity.class}){
            Button row=new Button(this);
            row.setText(screen==ModelsActivity.class?"AI & models   ›":"Prometheus Sync   ›");
            row.setAllCaps(false);
            settings.addView(row,index++,new LinearLayout.LayoutParams(-1,-2));
            style(row,false);
            row.setOnClickListener(v->startActivity(new android.content.Intent(this,screen)));
        }
        TextView time = findViewById(R.id.allowance_remaining);
        time.setTextColor(COPPER);
        time.setTypeface(Typeface.MONOSPACE);
        time.setTextSize(17);
        for (int id : new int[]{R.id.last_result,R.id.point_history,R.id.service_status}) {
            TextView t = findViewById(id);
            t.setTextSize(14);
            t.setTextColor(MINT);
            t.setPadding(0,px(10),0,px(12));
        }
        TextView recent = findViewById(R.id.recent);
        recent.setTypeface(Typeface.SERIF);
        recent.setTextSize(23);
        int margin = Math.max(px(20), (getResources().getDisplayMetrics().widthPixels-px(580))/2);
        for (int id : new int[]{R.id.more_panel,R.id.buffer_panel,R.id.settings_panel})
            findViewById(id).setPadding(margin,0,margin,0);
    }

    private Drawable ripple(Drawable base) {
        return new RippleDrawable(ColorStateList.valueOf(0x44ffc493),base,null);
    }

    private void style(Button b,boolean tile) {
        GradientDrawable panel = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{tile ? 0xff29473e : 0xff203832,0xff192e29});
        panel.setCornerRadius(px(tile?13:8));
        panel.setStroke(px(1),tile?0xff49695a:0xff304c42);
        b.setBackgroundTintList(null);
        b.setBackground(ripple(panel));
        b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},
                new int[]{0xff8a9f94,PAPER}));
        b.setMinHeight(px(tile?68:54));
        b.setMinimumHeight(px(tile?68:54));
        b.setSingleLine(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(px(12),px(12),px(12),px(12));
        b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        if (!tile) ((LinearLayout.LayoutParams)b.getLayoutParams()).setMargins(0,px(4),0,px(2));
    }

    private abstract static class Ink extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        public void setAlpha(int a) { p.setAlpha(a); }
        public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class Glyph extends Ink {
        final int kind;
        Glyph(int k) { kind=k; }
        @Override public void draw(Canvas c) {
            c.save();
            c.translate(getBounds().left,getBounds().top);
            c.scale(getBounds().width()/24f,getBounds().height()/24f);
            p.setColor(COPPER);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(1.7f);
            switch(kind) {
                case 0:
                    c.drawRoundRect(2,4,22,20,2,2,p);
                    for(int x=7;x<=17;x+=5)c.drawLine(x,4,x,20,p);
                    p.setStrokeWidth(3.5f);
                    c.drawLine(7,5,7,12,p);
                    c.drawLine(17,5,17,12,p);
                    break;
                case 1:
                    c.drawCircle(12,12,9,p);
                    c.drawCircle(12,12,5,p);
                    c.drawLine(12,12,22,2,p);
                    break;
                case 2:
                    c.drawArc(3,3,21,21,22,232,false,p);
                    c.drawArc(9,0,25,16,66,151,false,p);
                    c.drawLine(18,4,18,10,p);
                    c.drawLine(15,7,21,7,p);
                    break;
                case 3:
                    c.drawLine(2,12,22,12,p);
                    for(int x : new int[]{4,20})c.drawLine(x,8,x,16,p);
                    for(int x : new int[]{7,17})c.drawLine(x,5,x,19,p);
                    break;
                default:
                    c.drawLine(9,5,16,12,p);
                    c.drawLine(16,12,9,19,p);
            }
            c.restore();
        }
    }

    /** A brass-edged railway pass. Reserve the bottom band for the skyline. */
    private final class Pass extends Ink {
        final Path clip = new Path();
        final Path ridge = new Path();
        @Override protected void onBoundsChange(Rect r) {
            clip.rewind();
            clip.addRoundRect(0,0,r.width(),r.height(),px(14),px(14),Path.Direction.CW);
            ridge.rewind();
            ridge.moveTo(0,50);
            ridge.lineTo(0,22);
            ridge.lineTo(47,10);
            ridge.lineTo(110,30);
            ridge.lineTo(183,14);
            ridge.lineTo(216,22);
            ridge.lineTo(279,7);
            ridge.lineTo(340,26);
            ridge.lineTo(340,50);
            ridge.close();
        }
        @Override public void draw(Canvas c) {
            c.save();
            c.clipPath(clip);
            c.drawColor(0xff264239);
            c.translate(0,getBounds().height()-px(48));
            c.scale(getBounds().width()/340f,px(48)/50f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xffedb579);
            c.drawCircle(246,19,16,p);
            p.setColor(0xff577263);
            c.drawPath(ridge,p);
            p.setColor(0xff142522);
            c.drawRect(0,25,340,30,p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(6);
            for(int x=-15;x<340;x+=34) c.drawArc(x,29,x+34,68,180,180,false,p);
            c.restore();
            p.setStrokeWidth(px(2));
            p.setColor(0xff997854);
            c.drawPath(clip,p);
        }
    }
}
