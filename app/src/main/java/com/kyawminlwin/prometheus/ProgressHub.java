package com.kyawminlwin.prometheus;

import android.app.*;
import android.content.*;
import android.database.DatabaseUtils;
import java.time.*;

final class ProgressHub {
    final Activity a;
    ProgressHub(Activity a){this.a=a;}
    void home(){
        new AlertDialog.Builder(a).setTitle("Progress")
            .setItems(new String[]{"Character & achievements","Sleep & discipline","Gym & training","Weekly reports","Review queue","Reminder settings"},(d,i)->{
                switch(i){
                    case 0: character();break;
                    case 1: habits();break;
                    case 2: a.startActivity(new Intent(a,GymActivity.class));break;
                    case 3: report(0);break;
                    case 4: a.startActivity(new Intent(a,SkillsActivity.class));break;
                    default:a.startActivity(new Intent(a,ReminderActivity.class));
                }
            }).setNegativeButton("Close",null).show();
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
        new AlertDialog.Builder(a).setTitle("Character · "+xp+" skill XP")
            .setMessage("Highest rank · "+Atlas.NAMES[best]+" "+Atlas.RANKS[s.grade[best]]+
                "\nSkills with progress · "+active+"\nPromotions above starting ranks · "+promotions+
                "\nDue for review · "+ready+"\nTasks submitted · "+tasks+"\n\nAchievements"+
                achievement("First submission",tasks,1)+achievement("Ten submissions",tasks,10)+
                achievement("Seven active days",days,7)+achievement("Across disciplines",active,5)+
                achievement("First promotion",promotions,1)+achievement("Thousand XP",xp,1000))
            .setNegativeButton("Back",(d,i)->home()).setPositiveButton("Skills",(d,i)->a.startActivity(new Intent(a,SkillsActivity.class))).show();
    }
    void habits(){
        LocalDate today=LocalDate.now();
        WeekStats week=new WeekStats(a,today.minusDays(6),today);
        SharedPreferences p=a.getSharedPreferences("personal_logs",0);
        StringBuilder b=new StringBuilder("Sleep · "+WeekStats.avg(week.hours,week.hoursDays," h")+
            "\nDiscipline · "+WeekStats.avg(week.discipline,week.logged,"%")+"\n\nDate · sleep score · discipline");
        for(int i=0;i<7;i++){
            LocalDate date=today.minusDays(i);
            b.append("\n").append(date).append(" · ").append(p.contains("night."+date)?p.getInt("night."+date,0)+"/40":"—")
                .append(" · ").append(p.contains("score."+date)?p.getInt("score."+date,0)+"%":"—");
        }
        new AlertDialog.Builder(a).setTitle("Last seven days").setMessage(b.toString())
            .setNegativeButton("Back",(d,i)->home())
            .setNeutralButton("Sleep",(d,i)->HabitLog.open(a,44,this::habits))
            .setPositiveButton("Discipline",(d,i)->HabitLog.open(a,43,this::habits)).show();
    }
    void report(int offset){
        LocalDate today=LocalDate.now();
        LocalDate start=today.with(DayOfWeek.MONDAY).minusWeeks(offset);
        LocalDate end=offset==0?today:start.plusDays(6);
        WeekStats current=new WeekStats(a,start,end);
        WeekStats previous=new WeekStats(a,start.minusWeeks(1),end.minusWeeks(1));
        AlertDialog.Builder dialog=new AlertDialog.Builder(a).setTitle(offset==0?"Week so far":"Weekly report")
            .setMessage(current.summary()+"\n\nPrevious comparable period\n"+previous.summary()+"\n\n"+current.advice(previous))
            .setNegativeButton("Back",(d,i)->home()).setNeutralButton("Earlier",(d,i)->report(offset+1));
        if(offset>0)dialog.setPositiveButton("Later",(d,i)->report(offset-1));
        dialog.show();
    }
}