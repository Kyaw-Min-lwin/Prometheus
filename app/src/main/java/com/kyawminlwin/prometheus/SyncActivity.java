package com.kyawminlwin.prometheus;

import android.app.*;
import android.app.job.JobScheduler;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.*;
import org.json.JSONObject;

public final class SyncActivity extends Activity {
    LinearLayout page;
    SharedPreferences p;
    int dp(int n){return ViaductNav.dp(this,n);}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        p=DriveSync.prefs(this);
        ScrollView s=new ScrollView(this);s.setFitsSystemWindows(true);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20),dp(16),dp(20),dp(40));s.setBackgroundColor(Folio.INK);s.addView(page);setContentView(s);
        render();
    }
    void line(String s,int size){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);
        v.setTextColor(0xfff3e6cb);v.setPadding(0,dp(12),0,dp(12));
        if(size>=22)v.setTypeface(android.graphics.Typeface.SERIF);
        page.addView(v);
    }
    void action(String s,Runnable run){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);
        b.setTextColor(0xffffb77c);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff234239));
        b.setOnClickListener(v->run.run());Folio.control(b);page.addView(b);
    }
    void render(){
        if(isFinishing()||isDestroyed())return;
        page.removeAllViews();
        action("‹  More",this::finish);line("Prometheus Sync",29);
        boolean active=DriveSync.enabled(this);
        line("Approved inbox changes update your plans and project metadata automatically. Status includes task titles, progress, the week and sync receipts. Excludes keys, chats and evidence.",15);
        if(!active){
            line("Open the file picker menu and choose Drive → My Drive → Prometheus Sync. Select each original file once.",16);
            action((p.contains("in")?"✓  ":"")+"plan_inbox.json",()->pick(1));
            action((p.contains("out")?"✓  ":"")+"app_status.json",()->pick(2));
        }
        CheckBox extras=new CheckBox(this);extras.setText("Include project workspace notes, achievements, ranks and study checkpoints");
        extras.setChecked(p.getBoolean("extras",false));
        extras.setOnCheckedChangeListener((v,on)->p.edit().putBoolean("extras",on).apply());
        Folio.section(page,"STATUS SHARING");extras.setTextColor(Folio.PAPER);extras.setMinHeight(dp(52));page.addView(extras);
        if(active){
            line("Automatic sync enabled",18);
            action("Sync now",this::runSync);
            if(p.contains("pending")){
                String raw=p.getString("pending","");
                line(p.getString("conflict",""),16);
                action("Review conflict",()->new AlertDialog.Builder(this).setTitle("Pending changes")
                    .setMessage(raw.substring(0,Math.min(4500,raw.length())))
                    .setNegativeButton("Retry later",null)
                    .setPositiveButton("Keep local · skip batch",(d,i)->DriveSync.worker.execute(()->{
                        if(!raw.equals(p.getString("pending","")))return;
                        try{
                            DriveSync.apply(this,new JSONObject(raw),true);
                            DriveSync.log(this,"Kept local plan");
                            p.edit().remove("pending").remove("conflict").apply();
                        }catch(Exception ex){DriveSync.log(this,"Correct the inbox sequence before retrying");}
                        runOnUiThread(this::render);
                    })).show());
            }
        }else if(p.contains("in")&&p.contains("out")){
            action("Enable two-way sync",()->{
                p.edit().putBoolean("enabled",true).apply();
                DriveSync.schedule(this,true);runSync();
            });
        }
        if(p.contains("in")||p.contains("out"))action("Disconnect files",this::disconnect);
        line("Sync history",22);line(p.getString("history","No sync yet"),14);
    }
    void runSync(){
        page.removeAllViews();line("Syncing…",22);
        DriveSync.worker.execute(()->{
            if(!DriveSync.sync(this)&&DriveSync.enabled(this))DriveSync.schedule(this,false);
            runOnUiThread(this::render);
        });
    }
    void disconnect(){
        p.edit().putBoolean("enabled",false).apply();
        JobScheduler jobs=getSystemService(JobScheduler.class);
        jobs.cancel(DriveSync.PERIODIC);jobs.cancel(DriveSync.RETRY);
        for(String k:new String[]{"in","out"})if(p.contains(k))release(k);
        p.edit().remove("conflict").remove("pending").remove("extras").apply();
        render();
    }
    void release(String k){
        try{getContentResolver().releasePersistableUriPermission(Uri.parse(p.getString(k,"")),k.equals("in") ? Intent.FLAG_GRANT_READ_URI_PERMISSION : (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));}
        catch(SecurityException ignored){}
        p.edit().remove(k).apply();
    }
    void pick(int code){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|
                Intent.FLAG_GRANT_READ_URI_PERMISSION|(code==2?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0)),code);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        String k=request==1?"in":"out",name=request==1?"plan_inbox.json":"app_status.json";
        try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor==null||!cursor.moveToFirst()||!name.equals(cursor.getString(0)))throw new SecurityException();
            getContentResolver().takePersistableUriPermission(uri,request==1 ? Intent.FLAG_GRANT_READ_URI_PERMISSION : (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
            if(p.contains(k)&&!uri.toString().equals(p.getString(k,"")))release(k);
            p.edit().putString(k,uri.toString()).apply();
            render();
        }catch(Exception e){Toast.makeText(this,"Choose "+name+" in Drive with persistent "+(request==1?"read":"write")+" access.",Toast.LENGTH_LONG).show();}
    }
}
