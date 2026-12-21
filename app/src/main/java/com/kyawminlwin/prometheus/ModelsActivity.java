package com.kyawminlwin.prometheus;

import android.app.*;
import android.os.Bundle;
import android.text.InputType;
import android.widget.*;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;
import org.json.*;

public final class ModelsActivity extends Activity {
    LinearLayout page;
    int dp(int n){return ViaductNav.dp(this,n);}
    void label(String s,int size){
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(0xfff3e6cb);
        t.setPadding(0,dp(14),0,dp(6));
        if(size>19)t.setTypeface(android.graphics.Typeface.SERIF);
        page.addView(t);
    }
    Button button(String title,Runnable action){
        Button b=new Button(this);
        b.setText(title); b.setAllCaps(false); b.setTextColor(0xffffbb80);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff244038));
        b.setOnClickListener(v->action.run());Folio.control(b);page.addView(b);return b;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView sc=new ScrollView(this);sc.setFitsSystemWindows(true);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20),dp(14),dp(20),dp(42));sc.setBackgroundColor(Folio.INK);sc.addView(page);setContentView(sc);
        home();
    }
    void home(){
        page.removeAllViews();button("‹  Back",this::finish);label("AI & models",32);
        for(boolean chat:new boolean[]{true,false}){
            ReviewEngine e=chat?ReviewEngine.chat(this):ReviewEngine.selected(this);
            String id=chat?e.chatModel(this):e.model(this);
            if(chat)Folio.section(page,"PROVIDERS");
            label(chat?"Chat & planning":"Verification & skill exams",22);
            button(e.label+"  ·  "+id+"   ›",()->new AlertDialog.Builder(this)
                .setTitle("Choose provider").setItems(new String[]{"Gemini","OpenAI"},
                    (d,i)->edit(ReviewEngine.values()[i],chat)).show());
            label(new ProviderKey(this,e).configured()?"Key saved":"API key needed",14);
            if(retiring(id))label("Retires 14 January 2027. Choose a replacement.",15);
        }
        label("Keys are shared between roles for each provider. Tests send a short sample and may use API credit.",15);
    }
    static boolean retiring(String id){return id.matches("gpt-(4o|4[.]1)(-mini)?(-20[0-9-]+)?");}
    void edit(ReviewEngine e,boolean chat){
        page.removeAllViews();button("‹  AI & models",this::home);
        label(e.label,30); label(chat?"Chat & planning":"Verification & skill exams",18);
        ProviderKey key=new ProviderKey(this,e);
        label(key.configured()?"Key saved · leave blank to keep":"API key",15);
        EditText secret=new EditText(this);secret.setSingleLine();
        secret.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        secret.setSaveEnabled(false);secret.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        page.addView(secret);
        label("Model ID",15);
        EditText model=new EditText(this);model.setSingleLine();model.setText(chat?e.chatModel(this):e.model(this));page.addView(model);
        TextView status=new TextView(this);status.setTextColor(0xffffbb80);
        page.addView(status);
        for(boolean list:new boolean[]{true,false}){
            button(list?"Browse models":"Test connection",()->{
                String id=model.getText().toString().trim(), raw=secret.getText().toString().trim();
                if(!list&&!ReviewEngine.validModel(id)){model.setError("Check model ID");return;}
                status.setText("Connecting…");
                new Thread(()->{
                    try{
                        String token=raw.isEmpty()?key.read():e.parseKey(raw);
                        if(list){
                            TreeMap<String,String> found=models(e,token);
                            runOnUiThread(()->{
                                if(isFinishing()||isDestroyed()||!model.isAttachedToWindow())return;
                                status.setText(found.isEmpty()?"No matching models. Enter an ID manually.":"Test compatibility before saving.");
                                String[] ids=found.keySet().toArray(new String[0]);
                                new AlertDialog.Builder(this).setTitle(e.label+" models")
                                  .setItems(found.values().toArray(new String[0]),(d,i)->model.setText(ids[i])).show();
                            });
                        }else{
                            AssistantClient.ask(e,id,token,"Reply with OK.",false);
                            runOnUiThread(()->status.setText("Connected · "+id));
                        }
                    }catch(Exception ex){runOnUiThread(()->status.setText("Check network, key, model access and quota."));}
                }).start();
            });
        }
        button("Save selection",()->{
            String id=model.getText().toString().trim(), raw=secret.getText().toString().trim();
            if(!ReviewEngine.validModel(id)){model.setError("Check model ID");return;}
            try{
                if(!raw.isEmpty())key.save(e.parseKey(raw));
                if(!key.configured()){secret.setError("Enter a key");return;}
                if(chat)e.selectChat(this,id);else e.select(this,id);
                secret.setText("");home();
            }catch(Exception ex){secret.setError("Could not save this key");}
        });
        if(key.configured())button("Remove "+e.label+" key",()->new AlertDialog.Builder(this)
            .setMessage("Remove this key from both roles?").setNegativeButton("Cancel",null)
            .setPositiveButton("Remove",(d,i)->{key.clear();home();}).show());
    }
    static void collect(JSONObject response,boolean google,Map<String,String> result)throws Exception{
        JSONArray data=response.getJSONArray(google?"models":"data");
        for(int i=0;i<data.length();i++){
            JSONObject m=data.getJSONObject(i);
            String id=m.getString(google?"name":"id").replaceFirst("^models/","");
            if(!ReviewEngine.validModel(id))continue;
            if(google){
                JSONArray methods=m.optJSONArray("supportedGenerationMethods");
                if(methods==null||!methods.toString().contains("\"generateContent\""))continue;
            }else if(!id.matches("(gpt-.*|o[0-9].*)")||id.matches(".*(audio|realtime|transcribe|image|tts).*"))continue;
            String date=m.isNull("shutdown_date")?"":m.optString("shutdown_date","");
            result.put(id,id+(date.isEmpty()?(retiring(id)?" · retires Jan 2027":""):" · retires "+date));
        }
    }
    static TreeMap<String,String> models(ReviewEngine e,String key)throws Exception{
        boolean g=e==ReviewEngine.GEMINI;
        TreeMap<String,String> result=new TreeMap<>();
        String suffix="";
        for(int i=0;i<10;i++){
            HttpsURLConnection conn=(HttpsURLConnection)new URL(g?
                "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"+suffix:
                "https://api.openai.com/v1/models").openConnection();
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(12000);conn.setReadTimeout(15000);
            conn.setRequestProperty(g?"x-goog-api-key":"Authorization",g?key:"Bearer "+key);
            try(InputStream in=conn.getInputStream()){
                JSONObject page=new JSONObject(DriveSync.read(in));
                collect(page,g,result);
                String next=page.optString("nextPageToken","");
                if(!g||next.isEmpty())break;
                suffix="&pageToken="+java.net.URLEncoder.encode(next,"UTF-8");
            }finally{conn.disconnect();}
        }
        return result;
    }
}
