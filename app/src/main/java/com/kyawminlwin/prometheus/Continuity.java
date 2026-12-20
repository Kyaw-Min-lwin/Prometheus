package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.text.InputFilter;
import android.widget.EditText;
import android.widget.LinearLayout;

final class Continuity {
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("study_checkpoints", Context.MODE_PRIVATE);
    }

    static String thread(long project, int skill) {
        return project > 0 ? "project_chat_" + project : skill >= 0 ? "study_chat_" + skill : "chat";
    }

    static String project(Context c, long id) {
        for (RecordsStore.Project p : new RecordsStore(UnlockStore.get(c)).projects()) {
            if (p.id != id) continue;
            StringBuilder b = new StringBuilder(p.title).append("\n").append(p.summary)
                    .append("\nDecisions: ").append(p.decisions).append("\nBlockers: ").append(p.blockers)
                    .append("\nNext step: ").append(p.nextStep);
            int n=0;
            for (RecordsStore.VerifiedTask task : new RecordsStore(UnlockStore.get(c)).verifiedTasks(false,id)) {
                if (++n>4) break;
                b.append("\nCredited ").append(task.date).append(" ").append(task.title)
                        .append(" ").append(task.percent).append("%");
            }
            return b.substring(0,Math.min(b.length(),3500));
        }
        return "Project unavailable";
    }

    static String checkpoint(Context c, int i) {
        return prefs(c).getString("entry"+i,"");
    }

    static void save(Context c,int i,String topic,String next) {
        prefs(c).edit().putString("entry"+i,topic.trim()).putString("next"+i,next.trim())
                .putLong("updated"+i,System.currentTimeMillis()).apply();
    }

    static String summary(Context c,int i) {
        int rank=SkillStore.rank(c,i);
        StringBuilder b=new StringBuilder(Atlas.NAMES[i]).append(" · ").append(Atlas.RANKS[rank])
                .append(" · ").append(SkillStore.xp(c,i)).append(" XP\n")
                .append(rank==8 ? "Maintain: " : "Next rank: ").append(Atlas.STEPS[i][Math.min(8,rank+1)]);
        long due=SkillStore.due(c,i);
        if (due>0 && due<=System.currentTimeMillis()) b.append("\nRetention check due");
        String topic=checkpoint(c,i), next=prefs(c).getString("next"+i,"");
        if (!topic.isEmpty()) b.append("\nLast studied: ").append(topic);
        if (!next.isEmpty()) b.append("\nResume at: ").append(next);
        try (Cursor cur=UnlockStore.get(c).getReadableDatabase().rawQuery(
                "SELECT t.title,t.progress FROM plan_tasks t JOIN skill_links l ON t.id=l.task_id "
                +"WHERE l.skill=? AND t.submitted_at IS NOT NULL ORDER BY t.submitted_at DESC LIMIT 2",
                new String[]{String.valueOf(i)})) {
            while(cur.moveToNext()) b.append("\nReported: ").append(cur.getString(0)).append(" ").append(cur.getInt(1)).append("%");
        }
        return b.toString();
    }

    static String recent(Context c) {
        java.util.List<Integer> list=new java.util.ArrayList<>();
        long[] last=new long[Atlas.NAMES.length];
        for(int i=0;i<last.length;i++){
            last[i]=Math.max(SkillStore.last(c,i),prefs(c).getLong("updated"+i,0));
            if(last[i]>0) list.add(i);
        }
        list.sort((a,b)->Long.compare(last[b],last[a]));
        StringBuilder b=new StringBuilder();
        for(int i=0;i<Math.min(list.size(),4);i++) b.append(summary(c,list.get(i))).append("\n");
        return b.length()==0?"No recorded sessions yet.":b.toString();
    }

    static void edit(Activity a,int id,Runnable refresh){
        LinearLayout box=new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int inset=ViaductNav.dp(a,20);
        box.setPadding(inset,0,inset,0);
        EditText topic=new EditText(a),next=new EditText(a);
        topic.setHint("Last concept or lecture");
        next.setHint("Where to resume");
        topic.setText(checkpoint(a,id));
        next.setText(prefs(a).getString("next"+id,""));
        for(EditText field:new EditText[]{topic,next}){
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(300)});
            field.setMaxLines(4);
            box.addView(field);
        }
        new AlertDialog.Builder(a).setTitle(Atlas.NAMES[id]).setView(box)
                .setPositiveButton("Save checkpoint",(d,w)->{
                    save(a,id,topic.getText().toString(),next.getText().toString()); refresh.run();
                }).setNegativeButton("Cancel",null).show();
    }
}
