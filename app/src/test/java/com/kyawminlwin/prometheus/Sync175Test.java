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
public class Sync175Test {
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
    JSONObject add()throws Exception{
        return new JSONObject().put("op","add").put("title","Optics").put("category","Physics")
            .put("estimatedMinutes",25).put("description","Trace rays").put("expectedOutcome","Diagram")
            .put("verificationMethod","Explain the angles");
    }
    JSONObject batch(int seq,JSONObject action)throws Exception{
        return new JSONObject().put("seq",seq).put("id","revision"+seq)
          .put("days",new JSONArray().put(new JSONObject().put("date",day).put("actions",new JSONArray().put(action))))
          .put("events",new JSONArray());
    }
    JSONObject event()throws Exception{
        return new JSONObject().put("minute",600).put("duration",45).put("date",day).put("title","Class")
                .put("kind",1).put("step",7).put("count",3);
    }
    @Test public void duplicateOfflineDeliveryAndConflictingChange()throws Exception{
        JSONObject b=batch(1,add()); b.getJSONArray("events").put(event());
        DriveSync.apply(c,b,false); DriveSync.apply(c,b,false);
        assertEquals(1,new WeekStore(c).day(LocalDate.now().plusWeeks(2)).size());
        PlanStore plans=new PlanStore(wallet);
        assertEquals(1,plans.tasksFor(day).size());
        PlanStore.ScheduledTask item=plans.tasksFor(day).get(0);
        JSONObject edit=new JSONObject().put("op","edit").put("id",item.task.id).put("revision",item.revision)
            .put("title","Optics").put("minutes",25).put("newMinutes",35).put("description","Trace two rays");
        DriveSync.apply(c,batch(2,edit),false);
        assertEquals(35,plans.tasksFor(day).get(0).task.minutes);
        assertThrows(IllegalStateException.class,()->DriveSync.apply(c,batch(3,edit),false));
        assertTrue(plans.start(item.task.id,100));
        edit.put("minutes",35).put("revision",item.revision+1);
        assertThrows(IllegalStateException.class,()->DriveSync.apply(c,batch(3,edit),false));
        DriveSync.apply(c,batch(3,edit),true);
        assertEquals(3,DriveSync.status(c).getInt("lastSeq"));
        assertEquals(0,wallet.read().xp);
    }
    @Test public void rollbackAndPrivacy()throws Exception{
        JSONObject b=batch(1,add()); b.getJSONArray("events").put(event()).put(event());
        assertThrows(IllegalArgumentException.class,()->DriveSync.apply(c,b,false));
        assertTrue(new WeekStore(c).day(LocalDate.now()).isEmpty());
        assertThrows(JSONException.class,()->DriveSync.apply(c,batch(1,add().put("maxXp",99)),false));
        assertThrows(JSONException.class,()->DriveSync.apply(c,batch(2,add()),false));
        assertFalse(DriveSync.status(c).has("skills"));
        DriveSync.prefs(c).edit().putBoolean("extras",true).apply();
        assertEquals(46,DriveSync.status(c).getJSONArray("skills").length());
    }
    @Test public void fileRoundTripAfterUnavailableInbox()throws Exception{
        java.io.File folder=c.getCacheDir();
        java.io.File inbox=new java.io.File(folder,"missing-"+UUID.randomUUID()+".json");
        java.io.File status=java.io.File.createTempFile("status",".json",folder);
        DriveSync.prefs(c).edit().putString("in",android.net.Uri.fromFile(inbox).toString())
            .putString("out",android.net.Uri.fromFile(status).toString()).putBoolean("enabled",true).commit();
        assertFalse(DriveSync.sync(c));
        assertEquals(0,DriveSync.last(DriveSync.db(c)));
        JSONObject message=new JSONObject().put("schema",1).put("batches",new JSONArray().put(batch(1,add())));
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(inbox)){
            out.write(message.toString().getBytes("UTF-8"));
        }
        assertTrue(DriveSync.sync(c));
        assertTrue(DriveSync.sync(c));
        try(java.io.FileInputStream in=new java.io.FileInputStream(status)){
            JSONObject report=new JSONObject(DriveSync.read(in));
            assertEquals(1,report.getInt("lastSeq"));
            assertEquals(1,report.getJSONArray("tasks").length());
            assertFalse(report.getJSONArray("tasks").getJSONObject(0).has("evidence"));
        }
    }

    JSONObject projectOp(String title)throws Exception {
        return new JSONObject().put("op","create").put("title",title)
                .put("summary","Personal planning application")
                .put("decisions","Prototype stages complete\nBuild 17.5 status received")
                .put("blockers","").put("nextStep","Test incoming project");
    }

    JSONObject projectBatch(int seq,JSONObject op)throws Exception{
        return new JSONObject().put("seq",seq).put("id","project-"+seq)
                .put("days",new JSONArray()).put("events",new JSONArray())
                .put("projects",new JSONArray().put(op));
    }

    @Test public void projectsSyncBothDirectionsAndProtectLocalEdits()throws Exception{
        java.io.File inbox=java.io.File.createTempFile("project-in",".json",c.getCacheDir());
        java.io.File status=java.io.File.createTempFile("project-out",".json",c.getCacheDir());
        DriveSync.prefs(c).edit().putString("in",android.net.Uri.fromFile(inbox).toString())
            .putString("out",android.net.Uri.fromFile(status).toString())
            .putBoolean("enabled",true).putBoolean("extras",true).commit();
        JSONObject batch=projectBatch(1,projectOp("Prometheus"));
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(inbox)){
            out.write(new JSONObject().put("schema",1).put("batches",new JSONArray().put(batch))
                    .toString().getBytes("UTF-8"));
        }
        assertTrue(DriveSync.sync(c));
        assertTrue(DriveSync.sync(c));
        RecordsStore records=new RecordsStore(wallet);
        assertEquals(1,records.projects().size());
        RecordsStore.Project p=records.projects().get(0);
        assertEquals("Prometheus",p.title);
        assertTrue(p.decisions.contains("Build 17.5 status received"));
        try(java.io.FileInputStream in=new java.io.FileInputStream(status)){
            JSONObject report=new JSONObject(DriveSync.read(in));
            assertEquals(1,report.getInt("lastSeq"));
            assertEquals("applied",report.getJSONArray("receipts").getJSONObject(0).getString("result"));
            JSONObject project=report.getJSONArray("projectRecords").getJSONObject(0);
            assertEquals(p.id,project.getLong("id"));
            assertEquals(ProjectSync.revision(p),project.getString("revision"));
        }
        JSONObject update=projectOp("Prometheus").put("op","update").put("id",p.id)
            .put("revision",ProjectSync.revision(p)).put("decisions","New progress");
        DriveSync.apply(c,projectBatch(2,update),false);
        assertEquals(p.id,records.projects().get(0).id);
        assertEquals("New progress",records.projects().get(0).decisions);
        assertThrows(IllegalStateException.class,()->DriveSync.apply(c,projectBatch(3,update),false));
        assertThrows(IllegalStateException.class,()->DriveSync.apply(c,projectBatch(3,projectOp("prometheus")),false));
        assertEquals(2,DriveSync.last(DriveSync.db(c)));
        JSONObject mixed=projectBatch(3,projectOp("Another project"));
        mixed.getJSONArray("days").put(new JSONObject().put("date",day)
            .put("actions",new JSONArray().put(add().put("maxXp",999))));
        assertThrows(JSONException.class,()->DriveSync.apply(c,mixed,false));
        assertEquals(1,records.projects().size());
        assertTrue(new PlanStore(wallet).tasksFor(day).isEmpty());
        DriveSync.prefs(c).edit().putBoolean("extras",false).apply();
        assertFalse(DriveSync.status(c).has("projectRecords"));
        assertEquals(0,wallet.read().xp);
        assertEquals(0,wallet.read().points);
    }

    @Test public void settingsAndModelLists()throws Exception{
        ReviewEngine.OPEN_AI.selectChat(c,"gpt-6-luna");
        ReviewEngine.GEMINI.select(c,"gemini-test");
        assertEquals(ReviewEngine.OPEN_AI,ReviewEngine.chat(c));
        assertEquals(ReviewEngine.GEMINI,ReviewEngine.selected(c));
        assertTrue(ModelsActivity.retiring("gpt-4.1-mini"));
        Map<String,String> m=new TreeMap<>();
        ModelsActivity.collect(new JSONObject("{models:[{name:'models/gemini-test',supportedGenerationMethods:['generateContent']},{name:'embed'}]}"),true,m);
        ModelsActivity.collect(new JSONObject("{data:[{id:'gpt-test'},{id:'gpt-realtime'},{id:'embed'}]}"),false,m);
        assertEquals(2,m.size());
        Robolectric.buildActivity(ModelsActivity.class).setup().pause().stop().destroy();
        Robolectric.buildActivity(SyncActivity.class).setup().pause().stop().destroy();
    }
}
