package com.kyawminlwin.prometheus;

import android.content.Context;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.*;

/** Applies approved project metadata through the existing transactional sync inbox. */
final class ProjectSync {
    private ProjectSync() {}

    private static String text(JSONObject obj, String key,int max,boolean required)throws JSONException {
        Object value=obj.get(key);
        DriveSync.require(value instanceof String);
        String s=((String)value).trim();
        DriveSync.require(s.length()<=max && (!required || !s.isEmpty())
                && !s.matches("(?s).*[\\p{Cc}&&[^\\n\\t\\r]].*"));
        return s;
    }

    static String revision(RecordsStore.Project p)throws Exception {
        String data=new JSONArray().put(p.id).put(p.title).put(p.summary)
                .put(p.decisions).put(p.blockers).put(p.nextStep).toString();
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder(64);
        for(byte b:hash)out.append(String.format(Locale.ROOT,"%02x",b&255));
        return out.toString();
    }

    static void apply(Context c,JSONArray ops)throws Exception {
        DriveSync.require(ops.length()<=20);
        RecordsStore records=new RecordsStore(UnlockStore.get(c));
        for(int i=0;i<ops.length();i++){
            JSONObject op=ops.getJSONObject(i);
            String action=op.getString("op");
            boolean create=action.equals("create");
            DriveSync.require(create || action.equals("update"));
            DriveSync.fields(op,create?"op title summary decisions blockers nextStep":
                    "op id revision title summary decisions blockers nextStep");
            String title=text(op,"title",RecordsStore.TITLE_LIMIT,true);
            long id=0;
            if(!create){
                Object raw=op.get("id");
                DriveSync.require(raw instanceof Integer || raw instanceof Long);
                id=op.getLong("id");
                DriveSync.require(id>0);
                String expected=text(op,"revision",64,true);
                RecordsStore.Project current=null;
                for(RecordsStore.Project p:records.projects())if(p.id==id){current=p;break;}
                if(current==null || !current.title.equals(title) || !revision(current).equals(expected))
                    throw new IllegalStateException("Project changed locally. Refresh project status.");
            }else{
                for(RecordsStore.Project p:records.projects())
                    if(p.title.trim().equalsIgnoreCase(title))
                        throw new IllegalStateException("Project title already exists.");
            }
            records.saveProject(new RecordsStore.Project(id,title,
                    text(op,"summary",RecordsStore.NOTE_LIMIT,false),
                    text(op,"decisions",RecordsStore.NOTE_LIMIT,false),
                    text(op,"blockers",RecordsStore.NOTE_LIMIT,false),
                    text(op,"nextStep",RecordsStore.NOTE_LIMIT,false)));
        }
    }

    static JSONArray status(Context c)throws Exception {
        JSONArray result=new JSONArray();
        for(RecordsStore.Project p:new RecordsStore(UnlockStore.get(c)).projects()){
            if(result.length()>=100)break;
            result.put(new JSONObject().put("id",p.id).put("title",p.title)
                    .put("revision",revision(p)).put("summary",p.summary)
                    .put("decisions",p.decisions).put("blockers",p.blockers)
                    .put("nextStep",p.nextStep)
                    .put("archived",c.getSharedPreferences("project_shelf",0)
                            .getBoolean("archive"+p.id,false)));
        }
        return result;
    }
}
