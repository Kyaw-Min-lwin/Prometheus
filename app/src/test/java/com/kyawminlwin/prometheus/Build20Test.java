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
public class Build20Test {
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

    @Test public void delayedWaterPreservesCadence(){
        java.time.ZonedDateTime now=java.time.ZonedDateTime.parse("2026-12-21T11:02:03Z");
        assertEquals(now.plusHours(3),ReminderSchedule.water(now,660,1320,420,now.toInstant().toEpochMilli()));
        assertEquals(now.plusHours(3),ReminderSchedule.water(now.plusMinutes(5),660,1320,420,now.toInstant().toEpochMilli()));
    }
    @Test public void localMoveKeepsBothDatesInStep(){
        WeekStore week=new WeekStore(c);
        LocalDate tomorrow=LocalDate.now().plusDays(1);
        week.add(tomorrow,600,30,"Read",0,7,1);
        String id=week.day(tomorrow).get(0).id;
        assertTrue(new PlanStore(wallet).move(id,day));
        assertEquals(0,week.day(tomorrow).size());
        assertEquals(day,android.database.DatabaseUtils.stringForQuery(wallet.getReadableDatabase(),
            "SELECT day FROM week_events WHERE id=?",new String[]{id}));
    }
    @Test public void oneVisitWithExerciseCountsOnce()throws Exception{
        c.getSharedPreferences("gym",0).edit().putString("log",new JSONArray().put(new JSONObject()
            .put("time",System.currentTimeMillis())).toString()).commit();
        c.getSharedPreferences("training19",0).edit().putString(day,new JSONArray().put(Training.set("Row",3,5,10)).toString()).commit();
        WeekStats week=new WeekStats(c,LocalDate.now(),LocalDate.now());
        assertEquals(1,week.visits);assertEquals(1,week.gym);
    }
    @Test public void duePracticeAppearsOnToday(){
        Recall.record(c,0,false,System.currentTimeMillis()-90000000L);
        try(org.robolectric.android.controller.ActivityController<MainActivity> page=Robolectric.buildActivity(MainActivity.class).setup()){
            android.widget.Button b=page.get().findViewById(R.id.recall_skill);
            assertEquals(android.view.View.VISIBLE,b.getVisibility());
            assertTrue(b.getText().toString().contains(Atlas.NAMES[0]));
        }
    }
    private <T extends android.app.Activity> void measure(Class<T> cls,int width,int height){
        try(org.robolectric.android.controller.ActivityController<T> page=Robolectric.buildActivity(cls).setup()){
            android.view.View root=page.get().findViewById(android.R.id.content);
            float density=root.getResources().getDisplayMetrics().density;
            int w=Math.round(width*density),h=Math.round(height*density);
            root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(h,1073741824));
            root.layout(0,0,w,h);
            assertEquals(cls.getSimpleName(),w,root.getMeasuredWidth());
            assertTrue(((android.view.ViewGroup)root).getChildAt(0).getMeasuredHeight()>0);
        }
    }
    private void assertPanel(android.app.Activity a,int width,int height){
        android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        android.view.ViewGroup root=dialog.findViewById(android.R.id.content);
        float density=a.getResources().getDisplayMetrics().density;
        int w=Math.round((width-20)*density),h=Math.round((height-64)*density);
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,1073741824),
            android.view.View.MeasureSpec.makeMeasureSpec(h,1073741824));
        root.layout(0,0,w,h);
        android.view.ViewGroup column=(android.view.ViewGroup)root.getChildAt(0);
        android.widget.ScrollView viewport=(android.widget.ScrollView)column.getChildAt(2);
        assertTrue(viewport.getHeight()>100*density);
        android.view.ViewGroup body=(android.view.ViewGroup)viewport.getChildAt(0);
        for(int i=0;i<body.getChildCount();i++){
            android.view.View v=body.getChildAt(i);
            assertTrue(v.getRight()<=w);
            if(v instanceof android.widget.Button){
                assertTrue(v.getHeight()>=47*density);
                android.widget.Button b=(android.widget.Button)v;
                android.text.Layout layout=b.getLayout();
                assertNotNull(layout);
                assertEquals(0,layout.getEllipsisCount(layout.getLineCount()-1));
                assertTrue(layout.getHeight()<=b.getHeight());
            }
        }
        dialog.dismiss();
    }
    private void screens(int w,int h){
        try(org.robolectric.android.controller.ActivityController<MoreActivity> controller=Robolectric.buildActivity(MoreActivity.class).setup()){
            MoreActivity a=controller.get();
            ProgressHub hub=new ProgressHub(a);
            hub.home();assertPanel(a,w,h);
            hub.character();assertPanel(a,w,h);
            hub.habits();assertPanel(a,w,h);
            hub.report(0);assertPanel(a,w,h);
            hub.report(1);assertPanel(a,w,h);
            new CalorieLog(a).show();assertPanel(a,w,h);
            try {
                c.getSharedPreferences("training19",0).edit().putString(day,new JSONArray()
                    .put(Training.set("Long exercise name for checking wrapping at large text size",3,8,25)).toString()).commit();
            }catch(JSONException e){throw new AssertionError(e);}
            new Training(a).show();assertPanel(a,w,h);
        }
        measure(MainActivity.class,w,h);
        measure(PlanActivity.class,w,h);
        measure(WeekActivity.class,w,h);
        measure(AssistantActivity.class,w,h);
        measure(ProjectsScreen.class,w,h);
        measure(SkillsActivity.class,w,h);
        measure(MoreActivity.class,w,h);
        measure(RecordsActivity.class,w,h);
        measure(RecordsSyncActivity.class,w,h);
        measure(SyncActivity.class,w,h);
        measure(ModelsActivity.class,w,h);
        measure(GymActivity.class,w,h);
        measure(ReminderActivity.class,w,h);
    }
    @Test @Config(qualifiers="w360dp-h800dp-xhdpi") public void samsungSize(){screens(360,752);}
    @Test @Config(qualifiers="w320dp-h640dp-xhdpi") public void compactSize(){
        float old=c.getResources().getConfiguration().fontScale;
        try{RuntimeEnvironment.setFontScale(1.3f);screens(320,592);}
        finally{RuntimeEnvironment.setFontScale(old);}
    }
}