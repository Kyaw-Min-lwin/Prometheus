package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class WeekActivity extends Activity {
    private WeekStore store;
    private LocalDate first;
    private LinearLayout page;
    private ScrollView scroll;
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("EEE d MMM",Locale.UK);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store=new WeekStore(this);
        String saved=state==null ? getIntent().getStringExtra("day") : state.getString("day");
        select(saved==null ? LocalDate.now() : LocalDate.parse(saved));
        page=column();
        scroll=new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(0xff142522);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void select(LocalDate date) { first=date.minusDays(date.getDayOfWeek().getValue()-1); }
    @Override protected void onSaveInstanceState(Bundle b) {
        b.putString("day",first.toString());
        super.onSaveInstanceState(b);
    }
    @Override protected void onResume() { super.onResume(); render(); }

    private int px(int n) { return Math.round(getResources().getDisplayMetrics().density*n); }
    private LinearLayout column() {
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(18),px(14),px(18),px(24));
        return box;
    }

    private TextView item(LinearLayout parent,String label,int size,Runnable action) {
        TextView t=new TextView(this);
        t.setText(label);
        t.setTextSize(size);
        t.setTextColor(action==null ? 0xfff3e6cb : 0xffffb77c);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(px(8),px(8),px(8),px(8));
        if(size>=21) t.setTypeface(Typeface.SERIF);
        if(action!=null) {
            t.setMinimumHeight(px(48));
            t.setBackgroundResource(android.R.drawable.list_selector_background);
            t.setOnClickListener(v -> action.run());
            t.setFocusable(true);
        }
        if(parent.getOrientation()==LinearLayout.HORIZONTAL)
            parent.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        else parent.addView(t,-1,-2);
        return t;
    }

    private void jump(LocalDate day) { select(day); render(); scroll.scrollTo(0,0); }

    private void render() {
        page.removeAllViews();
        item(page,"‹   Today",16,this::finish);
        item(page,"Week of "+first.format(DAY),Folio.narrow(this)?24:29,null);
        LinearLayout bar=new LinearLayout(this);
        page.addView(bar);
        item(bar,"‹ Earlier",15,() -> jump(first.minusWeeks(1)));
        item(bar,"Pick date",15,() -> new DatePickerDialog(this,
                (v,y,m,d) -> jump(LocalDate.of(y,m+1,d)),first.getYear(),
                first.getMonthValue()-1,first.getDayOfMonth()).show());
        item(bar,"Later ›",15,() -> jump(first.plusWeeks(1)));
        for(int i=0;i<7;i++) {
            LocalDate day=first.plusDays(i);
            LinearLayout box=new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(px(6),px(4),px(6),px(4));
            Folio.card(box,day.equals(LocalDate.now()));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=px(10);
            page.addView(box,lp);
            item(box,day.format(DAY)+(day.equals(LocalDate.now())?" · Today":"")+"   ›",21,() -> open(day,null));
            for(WeekStore.Entry event:store.day(day)) {
                item(box,event.label(),16,() -> details(day,event))
                        .setTextColor(event.kind==WeekStore.DUE ? 0xffffaa88 :
                                event.kind==WeekStore.BLOCK ? 0xffb3d8c2 : 0xfff3e6cb);
            }
            item(box,"+ Task, fixed time or deadline",15,() -> add(day));
        }
    }

    private void open(LocalDate day,String id) {
        startActivity(new Intent(this,PlanActivity.class).putExtra("day",day.toString()).putExtra("focus",id));
    }

    private void details(LocalDate day,WeekStore.Entry e) {
        if(e.series==null) { open(day,e.id); return; }
        AlertDialog.Builder prompt=new AlertDialog.Builder(this).setTitle(e.label());
        if(e.kind==WeekStore.TASK) prompt.setPositiveButton("Task",(d,w) -> open(day,e.id));
        prompt.setNegativeButton("Close",null).setNeutralButton("Remove…",(d,w) ->
            new AlertDialog.Builder(this).setTitle("Remove "+e.name+"?")
                .setMessage("Started, moved, revised and linked tasks stay in your records.")
                .setNegativeButton("Cancel",null)
                .setNeutralButton("This one",(dialog,id) -> remove(day,e,false))
                .setPositiveButton("This and later",(dialog,id) -> remove(day,e,true)).show()).show();
    }

    private void remove(LocalDate day,WeekStore.Entry e,boolean series) {
        int removed=store.remove(e,day,series);
        Toast.makeText(this,removed+" removed",Toast.LENGTH_SHORT).show();
        render();
    }

    private Spinner choices(LinearLayout box,String... labels) {
        Spinner field=new Spinner(this);
        field.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        field.setMinimumHeight(px(56));box.addView(field,-1,-2);
        return field;
    }

    private void add(LocalDate day) {
        LinearLayout form=column();
        Spinner kind=choices(form,"Task · add to plan","Fixed time · class or shift","Deadline · due time");
        EditText name=new EditText(this);
        name.setHint("Title");
        name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        form.addView(name);
        int[] at={540};
        Button time=new Button(this);
        time.setText("09:00");
        time.setOnClickListener(v -> new TimePickerDialog(this,(picker,h,m) -> {
            at[0]=60*h+m;
            time.setText(WeekStore.clock(at[0]));
        },at[0]/60,at[0]%60,true).show());
        Folio.control(time);form.addView(time);
        item(form,"Minutes (ignored for deadlines)",14,null);
        EditText minutes=new EditText(this);
        minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        minutes.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        minutes.setText("30");
        form.addView(minutes);
        Spinner repeat=choices(form,"Once","Daily · 7 days","Daily · 28 days",
                "Weekly · 4 weeks","Weekly · 12 weeks","Weekly · 52 weeks");
        item(form,"Tasks appear in the daily plan. Fixed times and deadlines are calendar markers.",14,null);
        ScrollView viewport=new ScrollView(this);
        viewport.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(day.format(DAY)).setView(viewport)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int k=kind.getSelectedItemPosition(),r=repeat.getSelectedItemPosition();
            int[] count={1,7,28,4,12,52};
            try {
                int duration=k==WeekStore.DUE ? 0 : Integer.parseInt(minutes.getText().toString());
                store.add(day,at[0],duration,name.getText().toString(),k,r<3?1:7,count[r]);
                dialog.dismiss();
                render();
            } catch(NumberFormatException ex) {
                minutes.setError("Enter whole minutes");
            } catch(IllegalArgumentException ex) {
                Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();
            } catch(SQLiteException ex) {
                Toast.makeText(this,"Could not save this series.",Toast.LENGTH_LONG).show();
            }
        });
    }
}
