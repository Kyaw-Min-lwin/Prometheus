package com.kyawminlwin.prometheus;

import android.app.*;
import android.content.*;
import android.widget.*;
import java.time.LocalDate;

final class CalorieLog {
    final Activity activity;
    final SharedPreferences data;
    CalorieLog(Activity a){
        activity=a;
        data=a.getSharedPreferences("calories",Context.MODE_PRIVATE);
    }
    static String summary(SharedPreferences data,LocalDate today){
        int sum=0,count=0;
        for(int i=0;i<30;i++){
            int value=data.getInt(today.minusDays(i).toString(),-1);
            if(value>=0){sum+=value;count++;}
        }
        return count==0?"Tap a date to start logging":count+"/30 days logged · "+Math.round((double)sum/count)+" kcal/day";
    }
    void show(){
        LocalDate today=LocalDate.now();
        int goal=data.getInt("goal",3000);
        String[] rows=new String[31];
        rows[0]="Daily goal · "+goal+" kcal  ›";
        for(int i=0;i<30;i++){
            LocalDate date=today.minusDays(i);
            int value=data.getInt(date.toString(),-1);
            rows[i+1]=(i==0?"Today":date.toString())+"    "+(value<0?"＋ Log":value+" kcal · "+Math.round(100.0*value/goal)+"%");
        }
        Folio panel=new Folio(activity,"Calories");
        Folio.section(panel.body,"LAST 30 DAYS");
        int[] values=new int[30];
        for(int i=0;i<30;i++)values[29-i]=data.getInt(today.minusDays(i).toString(),-1);
        panel.chart(values,goal,summary(data,today)+"\nGoal line · "+goal+" kcal  /  Today at right");
        panel.action(rows[0],()->edit("goal"));
        for(int i=0;i<30;i++){
            String key=today.minusDays(i).toString();
            panel.action(rows[i+1],()->edit(key));
        }
        panel.show();
    }
    void edit(String key){
        boolean goal=key.equals("goal");
        EditText input=new EditText(activity);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("kcal");
        int old=data.getInt(key,goal?3000:-1);
        if(old>=0)input.setText(""+old);
        AlertDialog.Builder builder=new AlertDialog.Builder(activity)
            .setTitle(goal?"Daily goal in kcal":key+" · total kcal")
            .setView(input).setNegativeButton("Back",(d,i)->show()).setPositiveButton("Save",null);
        if(!goal)builder.setNeutralButton("Clear",(d,i)->{data.edit().remove(key).apply();show();});
        AlertDialog dialog=builder.show();
        dialog.getButton(-1).setOnClickListener(v->{
            int value;
            try{value=Integer.parseInt(input.getText().toString());}
            catch(NumberFormatException ex){value=-1;}
            if(value<(goal?1:0)||value>99999){input.setError("Enter a valid whole number");return;}
            data.edit().putInt(key,value).apply();
            dialog.dismiss();
            show();
        });
    }
}
