package com.kyawminlwin.prometheus;

import android.app.*;
import android.content.*;
import android.widget.*;
import java.time.LocalDate;
import java.util.*;
import org.json.*;

final class Training {
    final Activity a;
    final SharedPreferences p;
    Training(Activity a){this.a=a;p=a.getSharedPreferences("training19",0);}
    static JSONObject set(String name,int sets,int reps,double kg)throws JSONException{
        if(name.trim().isEmpty()||name.length()>60||sets<1||sets>100||reps<1||reps>1000
            ||!Double.isFinite(kg)||kg<0||kg>2000)throw new IllegalArgumentException();
        return new JSONObject().put("lift",name.trim()).put("sets",sets).put("reps",reps).put("kg",kg);
    }
    static JSONArray rows(SharedPreferences p,String date){
        try{return new JSONArray(p.getString(date,"[]"));}catch(JSONException e){return new JSONArray();}
    }
    static double volume(JSONArray rows){
        double sum=0;
        for(int i=0;i<rows.length();i++){
            JSONObject r=rows.optJSONObject(i);
            if(r!=null)sum+=r.optInt("sets")*r.optInt("reps")*r.optDouble("kg",0);
        }
        return sum;
    }
    void show(){
        List<String> labels=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        labels.add("Add exercise today");actions.add(this::add);
        labels.add("Body weight & fitness log");actions.add(()->HabitLog.open(a,45,this::show));
        LocalDate today=LocalDate.now();
        for(int d=0;d<30;d++){
            String date=today.minusDays(d).toString();
            JSONArray rows=rows(p,date);
            for(int i=rows.length()-1;i>=0;i--){
                JSONObject r=rows.optJSONObject(i);
                if(r==null)continue;
                int index=i;
                String label=date+" · "+r.optString("lift")+"\n"+r.optInt("sets")+" sets × "+r.optInt("reps")+" reps · "+r.optDouble("kg")+" kg";
                labels.add(label);
                actions.add(()->new AlertDialog.Builder(a).setTitle(label).setMessage("Remove this exercise entry?")
                    .setNegativeButton("Back",(x,y)->show()).setPositiveButton("Remove",(x,y)->{
                        rows.remove(index);p.edit().putString(date,rows.toString()).apply();show();
                    }).show());
            }
        }
        new AlertDialog.Builder(a).setTitle("Training · last 30 days")
            .setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run()).setNegativeButton("Close",null).show();
    }
    void add(){
        LinearLayout form=new LinearLayout(a);form.setOrientation(LinearLayout.VERTICAL);
        EditText[] fields=new EditText[4];
        String[] titles={"Exercise","Sets","Reps per set","Load in kg · 0 for bodyweight"};
        for(int i=0;i<4;i++){
            EditText field=new EditText(a);fields[i]=field;field.setHint(titles[i]);
            if(i>0)field.setInputType(i==3?8194:2);
            form.addView(field);
        }
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Log exercise").setView(scroll)
            .setPositiveButton("Save",null).setNegativeButton("Cancel",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                JSONObject row=set(fields[0].getText().toString(),Integer.parseInt(fields[1].getText().toString()),
                    Integer.parseInt(fields[2].getText().toString()),Double.parseDouble(fields[3].getText().toString().replace(',','.')));
                String date=LocalDate.now().toString();
                p.edit().putString(date,rows(p,date).put(row).toString()).apply();
                dialog.dismiss();show();
            }catch(IllegalArgumentException|JSONException e){
                Toast.makeText(a,"Enter an exercise, positive sets and reps, and a nonnegative load.",Toast.LENGTH_LONG).show();
            }
        });
    }
}