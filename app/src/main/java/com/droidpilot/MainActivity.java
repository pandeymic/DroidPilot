package com.droidpilot;

import android.app.Activity;
import android.os.*;
import android.content.Intent;
import android.provider.Settings;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import static android.Manifest.permission.*;

public class MainActivity extends Activity {
    static volatile String aiKey="", aiModel="gpt-4.1-mini";
    static volatile boolean openAI;
    static volatile String key="", model="gemini-2.5-flash";
    LinearLayout page;
    TextView state;
    Button toggle;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView label(String s,int size,int color){
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(0,dp(8),0,dp(8)); page.addView(t);
        return t;
    }
    Button button(String text,boolean primary,Runnable action){
        Button b=new Button(this);
        b.setText(text); b.setAllCaps(false);
        b.setTextColor(primary?0xff102033:0xffeff5ff);
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(16)); bg.setColor(primary?0xff67f4d0:0xff22334b);
        b.setBackground(bg);
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,dp(52));
        layout.bottomMargin=dp(10); page.addView(b,layout);
        b.setOnClickListener(v->action.run());
        return b;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff10182a);
        page=new LinearLayout(this); page.setOrientation(1);
        page.setPadding(dp(22),dp(48),dp(22),dp(56));
        scroll.addView(page);setContentView(scroll);
        label("V    /    VOICE CONTROL",15,0xff67f4d0);
        label("Say “Hey V”",34,0xffffffff);
        state=label("",16,0xff67f4d0);
        label("Enable V control, then start listening. Try “Hey V open Settings” in one breath, or pause after “Hey V”.",16,0xffd3dfed);
        button("Open Accessibility settings",false,()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        toggle=button("Start Hey V",true,()->{
            if(WakeService.current!=null){WakeService.current.halt();refresh();}
            else begin();
        });
        button("Go to home screen",false,()->startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)));
        label("How to use V",21,0xffffffff);
        label("“Open WhatsApp”  ·  “Scroll down”  ·  “Go back”  ·  “Go home”  ·  “Recent apps”\n\n“Tap Search” and “Type hello” open a preview for approval. “Cancel” returns to standby. “Stop listening” turns the mic off.",16,0xffd3dfed);
        label("Direct shortcuts",21,0xffffffff);
        label("Try “open Wi-Fi settings”, “open Bluetooth settings” or “open display settings”. V opens the page directly. Change the setting yourself.",16,0xffd3dfed);
        label("Multi-step tasks",21,0xffffffff);
        label("Say “open Settings then scroll down” or “search YouTube for guitar lessons”. You can also tap V, enter a task and choose Run sequence. Searches, taps and typing pause for review. Use Stop task to interrupt.",16,0xffd3dfed);
        label("Run AI task uses your selected provider to plan from visible text. Approve each app before sharing its screens. V checks for changes after every step and stops after eight actions.",15,0xffd3dfed);
        label("Privacy & permissions",21,0xffffffff);
        label("Hands-free English uses the microphone continuously on this device until stopped or the screen turns off. Anyone nearby can trigger navigation. V can read visible text to carry out commands. Avoid private screens. Tap the V bubble for manual controls. Android’s one-shot speech provider may process audio online.",15,0xffd3dfed);
        button("Grant microphone permission",false,()->requestPermissions(new String[]{RECORD_AUDIO},41));
        label("Optional AI planning",21,0xffffffff);
        label("Run AI task shares your goal and visible text with the selected service. Optional window images require separate approval. Other AI tools use Gemini. The key stays in memory. Saved goals remain on this device until cleared.",15,0xffd3dfed);
        EditText k=field("Gemini API key",key);k.setInputType(129);
        EditText m=field("Gemini model ID",model);
        CheckBox provider=new CheckBox(this);
        provider.setText("Use OpenAI for Run AI task");
        provider.setTextColor(0xffffffff);
        provider.setChecked(openAI);
        page.addView(provider);
        EditText alt=field("OpenAI API key",aiKey); alt.setInputType(129);
        EditText mid=field("OpenAI model ID",aiModel);
        button("Apply session settings",false,()->{openAI=provider.isChecked();aiKey=alt.getText().toString().trim();aiModel=mid.getText().toString().trim();key=k.getText().toString().trim();model=m.getText().toString().trim();Toast.makeText(this,"Session settings applied",0).show();});
        label("V 2.0 beta   •   Offline speech by Vosk",13,0xff96abc1);
    }
    EditText field(String hint,String value){
        EditText e=new EditText(this); e.setHint(hint); e.setText(value);
        e.setTextColor(-1);e.setHintTextColor(0xffaabbd0);page.addView(e);return e;
    }
    void begin(){
        if(PilotService.live==null){Toast.makeText(this,"Enable V control in Accessibility first",1).show();return;}
        if(checkSelfPermission(RECORD_AUDIO)!=0 || (Build.VERSION.SDK_INT>=33 && checkSelfPermission(POST_NOTIFICATIONS)!=0)){
            requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{RECORD_AUDIO,POST_NOTIFICATIONS}:new String[]{RECORD_AUDIO},42);
        }else startMic();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==42 && checkSelfPermission(RECORD_AUDIO)==0)startMic();
    }
    void startMic(){
        if(PilotService.live==null)return;
        PilotService.live.cancel(); PilotService.live.showBubble();
        try{startForegroundService(new Intent(this,WakeService.class));}
        catch(RuntimeException e){Toast.makeText(this,"Cannot start microphone",1).show();}
    }
    final Runnable tick=new Runnable(){public void run(){refresh();state.postDelayed(this,800);}};
    void refresh(){
        WakeService w=WakeService.current;
        state.setText(w!=null?w.state:PilotService.live==null?"V control is off":"Ready  •  Microphone off");
        toggle.setText(w!=null?"Stop listening":"Start Hey V");
    }
    @Override protected void onResume(){super.onResume();tick.run();}
    @Override protected void onPause(){state.removeCallbacks(tick);super.onPause();}
}
