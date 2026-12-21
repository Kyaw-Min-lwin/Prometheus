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
public class Build19Test {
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

    @Test public void recallDoesNotAdvanceEarlyAndMissResets(){
        long now=1700000000000L,dayMs=86400000L;
        Recall.record(c,0,true,now);
        Recall.record(c,0,true,now+1);
        assertEquals(now+dayMs,new Recall.Snapshot(c).review[0]);
        Recall.record(c,0,true,now+dayMs);
        assertEquals(now+4*dayMs,new Recall.Snapshot(c).review[0]);
        Recall.record(c,0,false,now+2*dayMs);
        assertEquals(now+3*dayMs,new Recall.Snapshot(c).review[0]);
    }
    @Test public void reportCountsTrainingDaysAndOmitsMissingDays()throws Exception{
        LocalDate end=LocalDate.now();
        JSONArray rows=new JSONArray().put(Training.set("Row",3,8,20)).put(Training.set("Pull up",1,5,0));
        c.getSharedPreferences("training19",0).edit().putString(day,rows.toString()).commit();
        c.getSharedPreferences("personal_logs",0).edit().putInt("score."+day,0).putFloat("hours."+day,7.5f).commit();
        WeekStats stats=new WeekStats(c,end.minusDays(6),end);
        assertEquals(1,stats.gym);
        assertEquals(480,stats.volume,.01);
        assertEquals(1,stats.logged);
        assertEquals(7.5,stats.hours,.01);
        assertEquals(0,new WeekStats(c,end.minusDays(13),end.minusDays(7)).gym);
        assertTrue(ProgressHub.achievement("Test",5,5).contains("Earned"));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectBadWeight()throws Exception{
        Training.set("Bench",2,5,Double.NaN);
    }
    @Test public void mapCoversEverySkill(){
        for(int i=0;i<Atlas.NAMES.length;i++){
            SkillRoute view=SkillRoute.branches(c,i,Atlas.START,id->{});
            assertTrue(view.getChildCount()>=1);
        }
    }
}