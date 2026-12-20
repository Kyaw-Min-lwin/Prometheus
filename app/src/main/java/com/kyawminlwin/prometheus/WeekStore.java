package com.kyawminlwin.prometheus;

import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class WeekStore {
    static final int TASK = 0, BLOCK = 1, DUE = 2;
    private final SQLiteDatabase db;

    WeekStore(Context context) {
        this(UnlockStore.get(context).getWritableDatabase());
    }

    WeekStore(SQLiteDatabase database) {
        db = database;
        db.execSQL("CREATE TABLE IF NOT EXISTS week_events (id TEXT PRIMARY KEY, series TEXT NOT NULL,"
                + " day TEXT NOT NULL, minute INTEGER NOT NULL, duration INTEGER NOT NULL,"
                + " title TEXT NOT NULL, kind INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS week_day ON week_events(day,minute)");
    }

    static String clock(int m) {
        return String.format(Locale.UK,"%02d:%02d",m/60,m%60);
    }

    static final class Entry {
        final int kind, start, length;
        final String id, series, name;
        Entry(Cursor c) {
            id=c.getString(0);
            series=c.getString(1);
            kind=c.getInt(2);
            start=c.getInt(3);
            length=c.getInt(4);
            name=c.getString(5);
        }
        String label() {
            String when=start<0 ? "" : clock(start)+(kind==DUE ? "" : "–"+clock(start+length))+"   ";
            return when+(kind==DUE ? "Due · " : kind==BLOCK ? "Fixed · " : "")+name
                    +(start<0 ? " · "+length+" min" : "");
        }
    }

    List<Entry> day(LocalDate date) {
        // Read the live task date and title, including any changes made by Chat.
        String iso=date.toString();
        List<Entry> list=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT * FROM (SELECT id,series,kind,minute,duration,title FROM week_events "
                + "WHERE day=? AND kind<>0 UNION ALL SELECT t.id,e.series,0,COALESCE(e.minute,-1),"
                + "t.minutes,t.title FROM plan_tasks t LEFT JOIN week_events e ON e.id=t.id "
                + "WHERE t.scheduled_date=?) ORDER BY minute<0,minute,title",new String[]{iso,iso})) {
            while(c.moveToNext()) list.add(new Entry(c));
        }
        return list;
    }

    boolean fits(String iso) {
        int minutes=0, end=0, tasks=0, planned=0;
        for (Entry item : day(LocalDate.parse(iso))) {
            if(item.kind==DUE) continue;
            minutes+=item.length;
            if(item.kind==TASK){ tasks++; planned+=item.length; }
            if(item.start<0) continue;
            if(item.start<end) return false;
            end=item.start+item.length;
        }
        return end<=1440 && minutes<=1440 && tasks<=50 && planned<=DatabaseUtils.longForQuery(db,
                "SELECT COALESCE((SELECT available_minutes FROM daily_plans WHERE plan_date=?),1440)",new String[]{iso});
    }

    static String summary(Context context,String isoDay) {
        WeekStore store=new WeekStore(context);
        LocalDate first=LocalDate.parse(isoDay);
        StringBuilder s=new StringBuilder();
        for(int i=0;i<7;i++) {
            LocalDate date=first.plusDays(i);
            for(Entry e:store.day(date)) {
                if(s.length()>3000) return s.append("Additional entries omitted").toString();
                s.append(date).append("  ").append(e.label()).append('\n');
            }
        }
        return s.length()==0 ? "Nothing scheduled in the next seven days from "+first : s.toString();
    }

    void add(LocalDate first,int minute,int duration,String title,int kind,int step,int count) {
        String name=title.trim();
        if(name.isEmpty() || name.length()>120 || minute<0 || minute>=1440 || duration<0
                || minute+duration>1440 || kind<0 || kind>2 || (kind==DUE)!=(duration==0)
                || count<1 || count>52 || (step!=1 && step!=7))
            throw new IllegalArgumentException("Enter a title and a duration that fits in one day.");
        String series=UUID.randomUUID().toString();
        db.beginTransaction();
        try {
            for(int i=0;i<count;i++) {
                LocalDate date=first.plusDays((long)i*step);
                String[] args={date.toString()};
                int used=duration;
                for(Entry existing:day(date)) {
                    if(existing.kind==DUE) continue;
                    used+=existing.length;
                    if(kind!=DUE && existing.start>=0 && existing.start<minute+duration
                            && existing.start+existing.length>minute)
                        throw new IllegalArgumentException(date+" overlaps "+existing.name);
                }
                if(kind!=DUE && used>1440) throw new IllegalArgumentException("No room on "+date);
                String id=UUID.randomUUID().toString();
                db.execSQL("INSERT INTO week_events VALUES(?,?,?,?,?,?,?)",
                        new Object[]{id,series,date.toString(),minute,duration,name,kind});
                if(kind!=TASK) continue;
                db.execSQL("INSERT OR IGNORE INTO daily_plans(plan_date,available_minutes) VALUES(?,1440)",args);
                long available=DatabaseUtils.longForQuery(db,
                        "SELECT available_minutes FROM daily_plans WHERE plan_date=?",args);
                long planned=DatabaseUtils.longForQuery(db,
                        "SELECT COALESCE(SUM(minutes),0) FROM plan_tasks WHERE scheduled_date=?",args);
                if(planned+duration>available || DatabaseUtils.longForQuery(db,
                        "SELECT COUNT(*) FROM plan_tasks WHERE scheduled_date=?",args)>=50)
                    throw new IllegalArgumentException("Plan is full on "+date);
                db.execSQL("INSERT INTO plan_tasks(id,scheduled_date,position,title,description,category,minutes,"
                        + "max_points,max_xp,outcome,verification,allow_partial) "
                        + "SELECT ?,?,COALESCE(MAX(position),-1)+1,?,?,'Routine',?,?,?,?,?,1 "
                        + "FROM plan_tasks WHERE scheduled_date=?",new Object[]{id,args[0],name,
                        clock(minute)+"–"+clock(minute+duration)+" · "+name,duration,duration,duration,
                        name,"Describe what you did and give a concrete result or example.",args[0]});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    int remove(Entry entry,LocalDate from,boolean series) {
        if(entry.series==null) return 0;
        db.beginTransaction();
        try {
            String where=series ? "series=? AND day>=?" : "id=?";
            String[] args=series ? new String[]{entry.series,from.toString()} : new String[]{entry.id};
            int count=0;
            try(Cursor c=db.rawQuery("SELECT id,kind FROM week_events WHERE "+where,args)) {
                List<String> ids=new ArrayList<>();
                while(c.moveToNext()) ids.add(c.getString(0));
                for(String id:ids) {
                    String[] key={id};
                    if(entry.kind==TASK) {
                        // Protect started, linked, moved and revised work.
                        if(db.delete("plan_tasks","id=? AND started_at IS NULL AND revision=1 "
                                +"AND scheduled_date=(SELECT day FROM week_events WHERE id=plan_tasks.id) "
                                +"AND NOT EXISTS (SELECT 1 FROM record_links WHERE task_id=plan_tasks.id) "
                                +"AND NOT EXISTS (SELECT 1 FROM skill_links WHERE task_id=plan_tasks.id)",key)==0) continue;
                    }
                    count+=db.delete("week_events","id=?",key);
                }
            }
            db.setTransactionSuccessful();
            return count;
        } finally { db.endTransaction(); }
    }
}
