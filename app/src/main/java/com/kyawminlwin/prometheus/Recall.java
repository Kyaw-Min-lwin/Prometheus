package com.kyawminlwin.prometheus;

import android.content.*;
import android.database.Cursor;
import java.util.concurrent.TimeUnit;

final class Recall {
    static final int[] DAYS={1,3,7,14,30};
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("recall19",0);}
    static void record(Context c,int id,boolean correct,long now){
        SharedPreferences p=prefs(c);
        int stage=p.getInt("level"+id,0);
        if(correct && p.getLong("at"+id,0)>now)return;
        int next=correct?Math.min(stage+1,DAYS.length-1):0;
        p.edit().putInt("level"+id,next).putLong("at"+id,now+TimeUnit.DAYS.toMillis(correct?DAYS[stage]:1)).apply();
    }
    static final class Snapshot {
        final int[] grade=new int[Atlas.NAMES.length],xp=new int[grade.length];
        final long[] due=new long[grade.length],review=new long[grade.length];
        Snapshot(Context c){
            SharedPreferences p=prefs(c);
            try(Cursor r=UnlockStore.get(c).getReadableDatabase().rawQuery(
                "SELECT skill,grade,xp,due_ms,last_ms FROM skill_progress",null)){
                while(r.moveToNext()){
                    int i=r.getInt(0);
                    if(i<0||i>=grade.length)continue;
                    grade[i]=r.getInt(1);xp[i]=r.getInt(2);due[i]=r.getLong(3);
                    long last=r.getLong(4);
                    review[i]=p.getLong("at"+i,last==0?0:last+TimeUnit.DAYS.toMillis(21));
                }
            }
        }
        boolean ready(int i,long now){
            return (due[i]>0&&due[i]<=now)||(review[i]>0&&review[i]<=now);
        }
        int first(long now){
            for(int i=0;i<grade.length;i++)if(due[i]>0&&due[i]<=now)return i;
            for(int i=0;i<grade.length;i++)if(ready(i,now))return i;
            return -1;
        }
    }
}