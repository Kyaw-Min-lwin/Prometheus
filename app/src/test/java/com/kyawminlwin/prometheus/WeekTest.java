package com.kyawminlwin.prometheus;

import static org.junit.Assert.*;

import android.content.Context;
import java.time.LocalDate;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class WeekTest {
    private final LocalDate day=LocalDate.of(2026,12,28);
    private Context context;
    private UnlockStore wallet;
    private WeekStore week;
    private PlanStore plans;
    @Before public void setup() {
        context=RuntimeEnvironment.getApplication();
        wallet=new UnlockStore(context,null);
        ReflectionHelpers.setStaticField(UnlockStore.class,"instance",wallet);
        week=new WeekStore(context);
        plans=new PlanStore(wallet);
    }
    @After public void close() {
        wallet.close();
        ReflectionHelpers.setStaticField(UnlockStore.class,"instance",null);
    }
    @Test public void repeatedTasksAppearOnceAndPreserveStartedWork() {
        week.add(day,600,30,"Piano",WeekStore.TASK,7,4);
        for(int i=0;i<4;i++) assertEquals(1,plans.tasksFor(day.plusWeeks(i).toString()).size());
        WeekStore.Entry first=week.day(day).get(0);
        assertTrue(plans.start(first.id,1L));
        assertEquals(3,week.remove(first,day,true));
        assertEquals(1,week.day(day).size());
        assertTrue(week.day(day.plusWeeks(1)).isEmpty());
    }
    @Test public void deadlineIsContextAndConflictRollsBackWholeSeries() {
        week.add(day.plusDays(2),600,90,"Lecture",WeekStore.BLOCK,1,1);
        week.add(day.plusDays(2),620,0,"Demo",WeekStore.DUE,1,1);
        assertThrows(IllegalArgumentException.class,() -> week.add(day,610,30,"Gym",WeekStore.TASK,1,7));
        assertTrue(week.day(day).isEmpty());
        assertTrue(plans.tasksFor(day.plusDays(2).toString()).isEmpty());
        String contextText=WeekStore.summary(context,day.toString());
        assertTrue(contextText.contains("10:00–11:30"));
        assertTrue(contextText.contains("Due · Demo"));
    }
    @Test public void fullTimetableRejectsImportedPlanWithoutPartialWrites() throws Exception {
        week.add(day,0,1440,"Fully booked",WeekStore.BLOCK,1,1);
        DailyPlan input=DailyPlan.parse("{\"version\":1,\"date\":\"" + day + "\",\"availableMinutes\":40,"
                + "\"tasks\":[{\"id\":\"abc\",\"title\":\"Calculus\",\"description\":\"Read notes\","
                + "\"category\":\"Maths\",\"estimatedMinutes\":30,\"maxPoints\":25,\"maxXp\":5,"
                + "\"expectedOutcome\":\"Summary\",\"verificationMethod\":\"Show notes\",\"allowPartial\":false}]}");
        assertThrows(android.database.sqlite.SQLiteConstraintException.class,()->plans.importPlan(input));
        assertTrue(plans.tasksFor(day.toString()).isEmpty());
        assertEquals(1,week.day(day).size());
    }

    @Test public void movedTaskStaysMoved() {
        week.add(day,600,30,"Piano",WeekStore.TASK,1,1);
        WeekStore.Entry e=week.day(day).get(0);
        assertTrue(plans.move(e.id,day.plusDays(1).toString()));
        assertTrue(week.day(day).isEmpty());
        assertEquals(e.id,week.day(day.plusDays(1)).get(0).id);
        assertEquals(0,week.remove(e,day.plusDays(1),false));
    }
}
