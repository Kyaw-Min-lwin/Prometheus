package com.kyawminlwin.prometheus;

import android.app.*;
import android.content.*;
import android.database.DatabaseUtils;
import java.time.*;

final class ProgressHub {
    final Activity a;
    ProgressHub(Activity a){this.a=a;}
    void home(){
        Folio f=new Folio(a,"Progress");
        Folio.section(f.body,"PROGRESSION");
        f.action("Character & achievements",this::character);
        f.action("Skill review queue",()->a.startActivity(new Intent(a,SkillsActivity.class)));
        Folio.section(f.body,"DAILY LOGS");
        f.action("Sleep & discipline",this::habits);
        f.action("Gym & training",()->a.startActivity(new Intent(a,GymActivity.class)));
        f.action("Calories",()->new CalorieLog(a).show());
        Folio.section(f.body,"WEEKLY REVIEW");
        f.action("Weekly reports",()->report(0));
        f.action("Reminder settings",()->a.startActivity(new Intent(a,ReminderActivity.class)));
        f.show();
    }
    static String achievement(String title,long count,int goal){
        return "\n"+title+" · "+(count>=goal?"Earned":count+"/"+goal);
    }
    void character(){
        Recall.Snapshot s=new Recall.Snapshot(a);
        int active=0,promotions=0,ready=0,best=0;
        long now=System.currentTimeMillis();
        for(int i=0;i<s.grade.length;i++){
            if(s.grade[i]>s.grade[best])best=i;
            if(s.xp[i]>0||s.grade[i]>Atlas.START[i])active++;
            promotions+=Math.max(0,s.grade[i]-Atlas.START[i]);
            if(s.ready(i,now))ready++;
        }
        android.database.sqlite.SQLiteDatabase db=UnlockStore.get(a).getReadableDatabase();
        long xp=DatabaseUtils.longForQuery(db,"SELECT COALESCE(SUM(amount),0) FROM skill_awards",null);
        long tasks=DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM plan_tasks WHERE submitted_at IS NOT NULL",null);
        long days=DatabaseUtils.longForQuery(db,"SELECT COUNT(DISTINCT date(at_ms/1000,'unixepoch','localtime')) FROM skill_awards WHERE amount>0",null);
        Folio f=new Folio(a,"Character");
        f.body.addView(new RankSeal(a,s.grade[best]));
        Folio.section(f.body,"HIGHEST RANK");
        f.label(Atlas.NAMES[best]+" · "+Atlas.RANKS[s.grade[best]]+"\n"+xp+" skill XP · "+active+" skills with progress"+
            "\n"+promotions+" promotions · "+ready+" reviews due\n"+tasks+" tasks submitted");
        Folio.section(f.body,"ACHIEVEMENTS");
        f.label((achievement("First submission",tasks,1)+achievement("Ten submissions",tasks,10)+
            achievement("Seven active days",days,7)+achievement("Across disciplines",active,5)+
            achievement("First promotion",promotions,1)+achievement("Thousand XP",xp,1000)).trim());
        f.action("Explore skills",()->a.startActivity(new Intent(a,SkillsActivity.class)));
        f.action("‹  Progress",this::home);
        f.show();
    }
    void habits(){
        LocalDate today=LocalDate.now();
        WeekStats week=new WeekStats(a,today.minusDays(6),today);
        SharedPreferences p=a.getSharedPreferences("personal_logs",0);
        Folio f=new Folio(a,"Sleep & discipline");
        f.action("Log sleep",()->HabitLog.open(a,44,this::habits));
        f.action("Log discipline",()->HabitLog.open(a,43,this::habits));
        Folio.section(f.body,"LAST 7 DAYS  /  TODAY AT RIGHT");
        int[] nights=new int[7],scores=new int[7];
        StringBuilder detail=new StringBuilder();
        for(int i=0;i<7;i++){
            LocalDate date=today.minusDays(i);
            int night=nights[6-i]=p.getInt("night."+date,-1);
            int score=scores[6-i]=p.getInt("score."+date,-1);
            detail.append(date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM",java.util.Locale.UK)))
                .append("   ·   ").append(night<0?"—":night+"/40").append("   ·   ").append(score<0?"—":score+"%").append("\n");
        }
        f.chart(nights,40,"Sleep score · "+WeekStats.avg(week.sleepPoints,week.nights,"/40"));
        f.label("Duration · "+WeekStats.avg(week.hours,week.hoursDays," h"));
        f.chart(scores,100,"Discipline · "+WeekStats.avg(week.discipline,week.logged,"%"));
        Folio.section(f.body,"DATE   /   SLEEP   /   DISCIPLINE");
        f.label(detail.toString().trim());
        f.action("‹  Progress",this::home);f.show();
    }
    void report(int offset){
        LocalDate today=LocalDate.now();
        LocalDate start=today.with(DayOfWeek.MONDAY).minusWeeks(offset);
        LocalDate end=offset==0?today:start.plusDays(6);
        WeekStats current=new WeekStats(a,start,end);
        WeekStats previous=new WeekStats(a,start.minusWeeks(1),end.minusWeeks(1));
        Folio f=new Folio(a,offset==0?"Week so far":"Weekly report");
        Folio.section(f.body,"SELECTED PERIOD");
        f.label(current.summary());Folio.scale(f.body,current.submitted,current.tasks);
        Folio.section(f.body,"PREVIOUS WEEK  /  SAME DAYS");
        f.label(previous.summary());Folio.scale(f.body,previous.submitted,previous.tasks);
        Folio.section(f.body,"NEXT STEP");
        f.label(current.advice(previous));
        if(offset>0)f.action("Later week  ›",()->report(offset-1));
        f.action("‹  Earlier week",()->report(offset+1));
        f.action("‹  Progress",this::home);
        f.show();
    }
}