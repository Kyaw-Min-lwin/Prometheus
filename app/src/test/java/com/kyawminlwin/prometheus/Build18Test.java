package com.kyawminlwin.prometheus;

import static org.junit.Assert.*;
import android.content.Context;
import java.time.LocalDate;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class Build18Test {
    Context c;
    UnlockStore wallet;
    String day=LocalDate.now().toString();
    @Before public void start(){
        c=RuntimeEnvironment.getApplication();
        wallet=new UnlockStore(c,null);
        ReflectionHelpers.setStaticField(UnlockStore.class,"instance",wallet);
    }
    @After public void end(){
        wallet.close();ReflectionHelpers.setStaticField(UnlockStore.class,"instance",null);
    }

    @Test public void correctTuesday() throws Exception {
        LocalDate mon=LocalDate.now().with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY));
        LocalDate tue=mon.plusDays(1);
        WeekStore w=new WeekStore(c);
        w.add(tue,600,30,"Study",0,7,1);
        w.add(tue,700,30,"Obsolete",0,7,1);
        w.add(tue,800,30,"Shift",1,7,2);
        JSONObject snapshot=DriveSync.status(c);
        JSONArray actions=new JSONArray();
        JSONArray tasks=snapshot.getJSONArray("tasks");
        for(int i=0;i<tasks.length();i++){
            JSONObject task=tasks.getJSONObject(i);
            task.remove("state");task.remove("progress");task.remove("date");
            if(task.getString("title").equals("Study")) task.put("op","move").put("to",mon.toString());
            else task.put("op","drop");
            actions.put(task);
        }
        JSONObject batch=new JSONObject().put("seq",1).put("id","correct")
            .put("days",new JSONArray().put(new JSONObject().put("date",tue.toString()).put("actions",actions)))
            .put("events",new JSONArray()).put("removeEvents",new JSONArray().put(snapshot.getJSONArray("eventRecords").get(0)));
        DriveSync.apply(c,batch,false);
        DriveSync.apply(c,batch,false);
        assertEquals(0,w.day(tue).size());
        assertEquals(1,w.day(mon).size());
        assertEquals(600,w.day(mon).get(0).start);
        assertEquals(1,w.day(tue.plusDays(7)).size());
    }
    @Test public void waterSpacing(){
        java.time.ZonedDateTime now=java.time.ZonedDateTime.parse("2026-12-21T11:00:00Z");
        assertEquals(now.plusHours(3),ReminderSchedule.water(now,660,1320,420,0));
        assertEquals(now.plusDays(1),ReminderSchedule.water(now.plusHours(9),660,1320,420,0));
    }
    @Test public void averageSkipsMissing(){
        android.content.SharedPreferences data=c.getSharedPreferences("testLog",0);
        LocalDate today=LocalDate.now();
        data.edit().putInt(day,3000).putInt(today.minusDays(29).toString(),2000)
            .putInt(today.minusDays(30).toString(),500).commit();
        assertTrue(CalorieLog.summary(data,today).contains("2500 kcal"));
    }
}