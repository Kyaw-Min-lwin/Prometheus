package com.kyawminlwin.prometheus;

import android.content.*;
import android.database.Cursor;
import java.time.LocalDate;
import java.util.Locale;

final class WeekStats {
    int visits,tasks,submitted,gym,nights,logged,food,discipline,kcal,hoursDays,sleepPoints;
    double hours,volume;
    final LocalDate start,end;
    WeekStats(Context c,LocalDate start,LocalDate end){
        this.start=start;this.end=end;
        SharedPreferences habits=c.getSharedPreferences("personal_logs",0);
        SharedPreferences calories=c.getSharedPreferences("calories",0);
        SharedPreferences training=c.getSharedPreferences("training19",0);
        java.util.Set<LocalDate> attended=new java.util.HashSet<>();
        org.json.JSONArray checkins=Training.rows(c.getSharedPreferences("gym",0),"log");
        for(int i=0;i<checkins.length();i++){
            org.json.JSONObject row=checkins.optJSONObject(i);
            if(row==null || row.optLong("time")<=0)continue;
            LocalDate day=java.time.Instant.ofEpochMilli(row.optLong("time")).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            if(!day.isBefore(start)&&!day.isAfter(end))attended.add(day);
        }
        visits=attended.size();
        for(LocalDate day=start;!day.isAfter(end);day=day.plusDays(1)){
            String date=day.toString();
            if(habits.contains("night."+date)){nights++;sleepPoints+=habits.getInt("night."+date,0);}
            if(habits.contains("hours."+date)){hoursDays++;hours+=habits.getFloat("hours."+date,0);}
            if(habits.contains("score."+date)){logged++;discipline+=habits.getInt("score."+date,0);}
            if(calories.contains(date)){food++;kcal+=calories.getInt(date,0);}
            org.json.JSONArray rows=Training.rows(training,date);
            if(rows.length()>0){attended.add(day);volume+=Training.volume(rows);}
        }
        gym=attended.size();
        try(Cursor r=UnlockStore.get(c).getReadableDatabase().rawQuery(
            "SELECT COUNT(*),COUNT(submitted_at) FROM plan_tasks WHERE scheduled_date BETWEEN ? AND ?",
            new String[]{start.toString(),end.toString()})){
            if(r.moveToFirst()){tasks=r.getInt(0);submitted=r.getInt(1);}
        }
    }
    static String avg(double sum,int count,String unit){
        return count==0?"no logs":String.format(Locale.UK,"%.1f%s (%d logged)",sum/count,unit,count);
    }
    String summary(){
        return start+" – "+end+"\nTasks submitted · "+submitted+"/"+tasks+
            "\nTraining · "+gym+" days ("+visits+" checked in) · "+Math.round(volume)+" kg lifted"+
            "\nSleep · "+avg(hours,hoursDays," h")+"\nSleep score · "+avg(sleepPoints,nights,"/40")+
            "\nDiscipline · "+avg(discipline,logged,"%")+"\nCalories · "+avg(kcal,food," kcal");
    }
    String advice(WeekStats before){
        if(tasks>0&&submitted<tasks)return "Review "+(tasks-submitted)+" unsubmitted tasks before adding more work.";
        if(gym<before.gym)return "Training days fell from "+before.gym+" to "+gym+". Reserve a session in the next plan.";
        if(logged>0&&before.logged>0&&discipline/(double)logged<before.discipline/(double)before.logged)
            return "Discipline dipped. Review the missed commitments in your daily logs.";
        if(food==0)return "Log your daily calorie totals to see your weekly average.";
        return "Keep your routine and choose one skill to revisit.";
    }
}