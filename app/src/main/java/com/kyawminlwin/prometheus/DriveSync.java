package com.kyawminlwin.prometheus;

import android.app.job.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.concurrent.*;
import org.json.*;

final class DriveSync {
    static final int PERIODIC=1751, RETRY=1752;
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static volatile long changed;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("drive175",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static void schedule(Context c,boolean periodic){
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        JobInfo.Builder b=new JobInfo.Builder(periodic?PERIODIC:RETRY,new ComponentName(c,SyncJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true);
        if(periodic)b.setPeriodic(15*60*1000L);
        else if(jobs.getPendingJob(RETRY)!=null)return;
        jobs.schedule(b.build());
    }
    static String read(InputStream in)throws IOException{
        if(in==null)throw new IOException();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){
            if(out.size()+n>2097152)throw new IOException();
            out.write(buf,0,n);
        }
        return out.toString("UTF-8");
    }
    static void log(Context c,String message){
        SharedPreferences p=prefs(c);
        String s=LocalDateTime.now().withNano(0).toString().replace('T',' ')+"   "+message+"\n"+p.getString("history","");
        p.edit().putString("history",s.substring(0,Math.min(s.length(),1600))).apply();
    }
    static SQLiteDatabase db(Context c){
        SQLiteDatabase db=UnlockStore.get(c).getWritableDatabase();
        db.execSQL("CREATE TABLE IF NOT EXISTS drive_log(seq INTEGER PRIMARY KEY,batch TEXT UNIQUE,result TEXT)");
        return db;
    }
    static long last(SQLiteDatabase db){
        return DatabaseUtils.longForQuery(db,"SELECT COALESCE(MAX(seq),0) FROM drive_log",null);
    }
    static void require(boolean ok)throws JSONException{if(!ok)throw new JSONException("Invalid sync data");}
    static void fields(JSONObject o,String names)throws JSONException{
        String[] keys=names.split(" ");
        require(o.length()==keys.length);
        for(String k:keys)require(o.has(k)&&!o.isNull(k));
    }
    static int number(JSONObject o,String key)throws JSONException{
        require(o.get(key) instanceof Integer);
        return o.getInt(key);
    }
    static void apply(Context c,JSONObject batch,boolean skip)throws Exception{
        SQLiteDatabase db=db(c);
        fields(batch,"seq id days events"+(batch.has("projects")?" projects":"")+(batch.has("removeEvents")?" removeEvents":""));
        int seq=number(batch,"seq");
        String id=batch.getString("id");
        require(id.matches("[A-Za-z0-9_-]{1,80}")&&seq>0);
        db.beginTransaction();
        try{
            if(seq<=last(db)){
                require(DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM drive_log WHERE seq=? AND batch=?",
                    new String[]{String.valueOf(seq),id})==1);
                db.setTransactionSuccessful();return;
            }
            require(seq==last(db)+1);
            if(!skip){
                JSONArray days=batch.getJSONArray("days"),events=batch.getJSONArray("events");
                JSONArray projects=batch.has("projects")?batch.getJSONArray("projects"):new JSONArray();
                WeekStore w=new WeekStore(db);
                JSONArray remove=batch.has("removeEvents")?batch.getJSONArray("removeEvents"):new JSONArray();
                require(remove.length()<=120);
                for(int i=0;i<remove.length();i++){
                    JSONObject e=remove.getJSONObject(i);
                    fields(e,"id date title minute duration kind");
                    require(db.delete("week_events","kind<>0 AND id=? AND day=? AND title=? AND minute=? AND duration=? AND kind=?",
                        new String[]{e.getString("id"),LocalDate.parse(e.getString("date")).toString(),e.getString("title"),
                        ""+number(e,"minute"),""+number(e,"duration"),""+number(e,"kind")})==1);
                }
                require(remove.length()+days.length()+events.length()+projects.length()>0 && days.length()<=31 && events.length()<=60);
                ProjectSync.apply(c,projects);
                for(int i=0;i<days.length();i++){
                    JSONObject d=days.getJSONObject(i);
                    PlanActions.parse(d.toString(),d.getString("date")).apply(c);
                }
                int total=0;
                for(int i=0;i<events.length();i++){
                    JSONObject e=events.getJSONObject(i);
                    fields(e,"date minute duration title kind step count");
                    int count=number(e,"count");
                    total+=count;require(total<=120 && e.get("title") instanceof String);
                    w.add(LocalDate.parse(e.getString("date")),number(e,"minute"),number(e,"duration"),
                        e.getString("title"),number(e,"kind"),number(e,"step"),count);
                }
            }
            db.execSQL("INSERT INTO drive_log VALUES(?,?,?)",new Object[]{seq,id,skip?"skipped":"applied"});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        changed++;
    }
    static JSONObject status(Context c)throws Exception{
        SQLiteDatabase db=db(c);
        JSONObject out=new JSONObject().put("schema",1).put("state","connected")
            .put("updated",OffsetDateTime.now().toString()).put("lastSeq",last(db))
            .put("capabilities",new JSONArray().put("plans").put("project_metadata_v1").put("plan_removal_v1"));
        JSONArray receipts=new JSONArray(),tasks=new JSONArray(),skills=new JSONArray();
        try(Cursor r=db.rawQuery("SELECT seq,batch,result FROM drive_log ORDER BY seq DESC LIMIT 40",null)){
            while(r.moveToNext())receipts.put(new JSONObject().put("seq",r.getLong(0)).put("id",r.getString(1)).put("result",r.getString(2)));
        }
        LocalDate today=LocalDate.now();
        JSONArray occurrences=new JSONArray();
        out.put("eventRecords",occurrences);
        WeekStore weekStore=new WeekStore(db);
        PlanStore plans=new PlanStore(UnlockStore.get(c));
        for(int i=-7;i<=21;i++){
            String day=today.plusDays(i).toString();
            for(WeekStore.Entry e:weekStore.day(today.plusDays(i)))
                if(e.kind!=0)occurrences.put(new JSONObject().put("id",e.id).put("date",day).put("title",e.name)
                    .put("minute",e.start).put("duration",e.length).put("kind",e.kind));
            for(PlanStore.ScheduledTask t:plans.tasksFor(day)){
                tasks.put(new JSONObject().put("date",day).put("id",t.task.id).put("title",t.task.title)
                    .put("minutes",t.task.minutes).put("revision",t.revision).put("progress",t.progress)
                    .put("state",t.submittedAt!=null?"submitted":t.paused()?"paused":t.startedAt!=null?"started":"planned"));
            }
        }
        if(prefs(c).getBoolean("extras",false)){
            for(int i=0;i<Atlas.NAMES.length;i++)
                skills.put(new JSONObject().put("name",Atlas.NAMES[i]).put("rank",Atlas.RANKS[SkillStore.rank(c,i)])
                    .put("xp",SkillStore.xp(c,i)));
            out.put("skills",skills).put("projects",ProjectHistory.summary(c)).put("learning",Continuity.recent(c))
                .put("projectRecords",ProjectSync.status(c));
        }
        return out.put("tasks",tasks).put("receipts",receipts).put("week",WeekStore.summary(c,today.toString()));
    }
    static boolean sync(Context c){
        if(!enabled(c))return true;
        SharedPreferences p=prefs(c);
        ContentResolver files=c.getContentResolver();
        try{
            JSONObject inbox;
            String output=p.getString("out","");
            String input=p.getString("in","");
            require(!input.equals(output));
            try(InputStream in=files.openInputStream(Uri.parse(input))){
                inbox=new JSONObject(read(in));
            }
            fields(inbox,"schema batches");require(number(inbox,"schema")==1);
            JSONArray batches=inbox.getJSONArray("batches");
            String conflict="";
            int applied=0;
            for(int i=0;i<batches.length();i++){
                JSONObject b=batches.getJSONObject(i);
                if(!enabled(c)||!input.equals(p.getString("in","")))return true;
                long before=last(db(c));
                try{apply(c,b,false);}
                catch(Exception invalid){
                    conflict="Review batch "+b.optInt("seq")+" · "+b.optString("id").substring(0,Math.min(80,b.optString("id").length()))
                        +". Check revisions, project titles, locked tasks, format and timetable.";
                    p.edit().putString("pending",b.toString()).putString("conflict",conflict).commit();
                    break;
                }
                if(last(db(c))>before)applied++;
            }
            if(conflict.isEmpty())p.edit().remove("pending").remove("conflict").apply();
            if(!enabled(c)||!output.equals(p.getString("out","")))return true;
            byte[] data=status(c).put("conflict",conflict).toString().getBytes(StandardCharsets.UTF_8);
            try(OutputStream out=files.openOutputStream(Uri.parse(output),"wt")){
                if(out==null)throw new IOException();
                out.write(data);
            }
            log(c,"Status written · "+applied+" applied"+(conflict.isEmpty()?"":" · needs review"));
            return true;
        }catch(Exception ex){
            log(c,"Sync incomplete · retrying. Check Drive access and inbox format.");
            return false;
        }
    }
}
