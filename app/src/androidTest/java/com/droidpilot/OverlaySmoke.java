package com.droidpilot;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.function.Predicate;

public class OverlaySmoke extends Instrumentation {
    UiAutomation ui;
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    String shell(String cmd) throws Exception {
        try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(cmd))) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
    void require(boolean ok,String msg) { if(!ok) throw new AssertionError(msg); }
    AccessibilityNodeInfo scan(AccessibilityNodeInfo n, Predicate<AccessibilityNodeInfo> p) {
        if(n==null)return null;
        if(n.isVisibleToUser() && p.test(n))return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo r=scan(n.getChild(i),p);if(r!=null)return r;}
        return null;
    }
    AccessibilityNodeInfo find(boolean overlay, Predicate<AccessibilityNodeInfo> p) {
        long end=SystemClock.uptimeMillis()+40000;
        do {
            for(AccessibilityWindowInfo w:ui.getWindows()){
                if(overlay != (w.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY))continue;
                AccessibilityNodeInfo r=scan(w.getRoot(),n->"com.droidpilot".contentEquals(n.getPackageName()==null?"":n.getPackageName()) && p.test(n));
                if(r!=null)return r;
            }
            SystemClock.sleep(400);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Expected node missing, overlay="+overlay+" windows="+ui.getWindows());
    }
    boolean label(AccessibilityNodeInfo n,String s){return n.getText()!=null && s.equalsIgnoreCase(n.getText().toString());}
    void click(AccessibilityNodeInfo n){require(n.isEnabled() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Click failed: "+n);}
    void pass(String s){System.out.println("PASS: "+s);}
    String decode(Voice engine,String sample,boolean active) throws Exception {
        try(InputStream in=getContext().getAssets().open(sample+".pcm")){
            byte[] audio=in.readAllBytes();
            String result="";
            for(int offset=0;offset<audio.length;offset+=Voice.FRAME_BYTES){
                int end=Math.min(offset+Voice.FRAME_BYTES,audio.length);
                byte[] chunk=java.util.Arrays.copyOfRange(audio,offset,end);
                result=engine.feed(chunk,chunk.length,active,end==audio.length);
                if(!result.isEmpty())break;
            }
            System.out.println("Audio "+sample+" -> "+result);
            return result;
        }
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            AccessibilityServiceInfo info=ui.getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            ui.setServiceInfo(info);
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            shell("am force-stop com.google.android.apps.nexuslauncher");
            shell("am start -W -n com.droidpilot/.MainActivity");
            find(false,n->label(n,"Open Accessibility settings"));
            pass("app starts");
            shell("settings put secure enabled_accessibility_services com.droidpilot/com.droidpilot.PilotService");
            shell("settings put secure accessibility_enabled 1");
            shell("am start -W -a android.settings.DEVICE_INFO_SETTINGS");
            click(find(true,n->label(n,"V")));
            AccessibilityNodeInfo field=find(true,n->"V command input".contentEquals(n.getContentDescription()==null?"":n.getContentDescription()));
            pass("floating V panel opened");
            Bundle value=new Bundle();
            value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Open Settings");
            require(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,value),"Command entry failed");
            find(true,n->"V command input".contentEquals(n.getContentDescription()==null?"":n.getContentDescription()) && label(n,"Open Settings"));
            pass("command entered");
            click(find(true,n->label(n,"Fast local plan")));
            find(true,n->n.getText()!=null && n.getText().toString().contains("Proposed: open settings"));
            pass("local planning");
            require(!mainSettings(),"Settings already foreground before approval");
            click(find(true,n->label(n,"Approve one action") && n.isEnabled()));
            long end=SystemClock.uptimeMillis()+30000;
            while(!mainSettings() && SystemClock.uptimeMillis()<end)SystemClock.sleep(400);
            require(mainSettings(),"Main Settings did not become foreground after approval");
            pass("approved action opened main Settings");
            require(Voice.inline("hey vee open settings").equals("open settings"),"Inline wake");
            require(Voice.inline("hey v open youtube and search for music").equals("open youtube and search for music"),"Lost search");
            require(Voice.inline("hey v pay").isEmpty()&&Voice.inline("say hey v open settings").isEmpty(),"False inline wake");
            PilotService.Snapshot proof=new PilotService.Snapshot();
            proof.items.put(new org.json.JSONObject().put("label","Network & internet"));
            require(TaskFlow.evidence(proof,"Network & internet")&&!TaskFlow.evidence(proof,"Network"),"Partial evidence");
            proof.sensitive=true;
            require(!TaskFlow.evidence(proof,"Network & internet"),"Private evidence");
            require(!Voice.isWake("hey") && !Voice.isWake("hey v pay"),"Loose wake match");
            require(!GoalRun.safeProposal("tap","Pay"),"Unsafe tap");
            require(Planner.local("open WhatsApp").getString("value").equals("WhatsApp"),"App name");
            try(Voice voice=new Voice(getTargetContext())){
                require(!Voice.isWake(decode(voice,"hello world",false)),"False wake");
                String together=decode(voice,"hey vee open settings",false);
                require(Voice.inline(together).equals("open settings"),"Combined wake failed: "+together+" "+voice.wakeDiagnostic);
                String wake=decode(voice,"hey vee",false);
                require(Voice.isWake(wake),"Wake phrase failed: "+wake);
                runOnMainSync(()->PilotService.live.voiceCard("Listening…","Voice test"));
                find(true,n->label(n,"Dismiss"));
                String command=decode(voice,"open settings",true);
                require(command.equals("open settings"),"Command recognition failed: "+command);
                shell("am start -W -a android.settings.DEVICE_INFO_SETTINGS");
                require(!mainSettings(),"Expected device info");
                runOnMainSync(()->PilotService.live.voiceCommand(command));
                long limit=SystemClock.uptimeMillis()+15000;
                while(!mainSettings() && SystemClock.uptimeMillis()<limit)SystemClock.sleep(300);
                require(mainSettings(),"Voice command did not open Settings");
                click(find(true,n->label(n,"Dismiss")));
                find(true,n->label(n,"V"));
            }
            require(TaskFlow.parse("open YouTube and search for red & blue").size()==1,"Shortcut");
            require(TaskFlow.url("youtube","red & blue").getQueryParameter("search_query").equals("red & blue"),"URL encoding");
            boolean refused=false;
            try{TaskFlow.parse("open settings then tap Pay");}catch(Exception expected){refused=true;}
            require(refused,"Reject risky sequence before launch");
            long[] observed=new long[3],review=new long[3],dispatch=new long[3];
            for(int trial=0;trial<3;trial++){
            shell("am start -W -a android.settings.DEVICE_INFO_SETTINGS");
            long started=SystemClock.elapsedRealtime();
            runOnMainSync(()->PilotService.live.voiceCommand("open settings then tap Network & internet"));
            find(true,n->label(n,"Approve step"));
            observed[trial]=SystemClock.elapsedRealtime()-started;
            int index=trial;
            runOnMainSync(()->{
                TaskFlow flow=PilotService.live.flow;
                review[index]=flow.reviewMs;
                dispatch[index]=flow.dispatchMs;
            });
            require(mainSettings(),"Second step ran without approval");
            if(trial<2){
                click(find(true,n->label(n,"Stop task")));
                find(true,n->label(n,"V"));
            }
            }
            click(find(true,n->label(n,"Approve step")));
            find(true,n->n.getText()!=null&&n.getText().toString().contains("Sequence ended"));
            require(!mainSettings(),"Tap did not navigate");
            click(find(true,n->label(n,"Dismiss")));
            // A deterministic planner verifies the cloud control loop without sending real screens.
            java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
            runOnMainSync(()->{
                MainActivity.key="test-only";
                PilotService.live.brain=(key,model,task,pkg,items)->calls.incrementAndGet()==1?
                    Planner.make("back",""):Planner.make("done",calls.get()==2?"Reached settings":"Network & internet");
                PilotService.live.startTask("Return to Settings",true);
            });
            find(true,n->label(n,"Allow this app"));
            require(calls.get()==0,"Planned before consent");
            click(find(true,n->label(n,"Allow this app")));
            find(true,n->n.getText()!=null&&n.getText().toString().contains("Reached settings"));
            require(calls.get()==3&&mainSettings(),"No fresh planning after navigation");
            click(find(true,n->label(n,"Dismiss")));
            runOnMainSync(()->{
                MainActivity.key="";
                PilotService.live.brain=Planner::remote;
                PilotService.live.startTask("search google for test then go home",false);
            });
            find(true,n->label(n,"Approve step"));
            click(find(true,n->label(n,"Stop task")));
            find(true,n->label(n,"V"));
            require(mainSettings(),"Cancelled search executed");
            require(PilotService.destination("wi fi settings").getAction().equals(android.provider.Settings.ACTION_WIFI_SETTINGS),"Wi-Fi route");
            require(PilotService.destination("WhatsApp")==null,"Preserve launcher routing");
            long directStart=SystemClock.elapsedRealtime();
            runOnMainSync(()->PilotService.live.voiceCommand("open display settings"));
            boolean display=false;
            while(!display&&SystemClock.elapsedRealtime()-directStart<10000){
                for(AccessibilityWindowInfo w:ui.getWindows()){
                    if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                    AccessibilityNodeInfo root=w.getRoot();
                    if(root!=null&&"com.android.settings".contentEquals(root.getPackageName()==null?"":root.getPackageName())&&
                       scan(root,n->label(n,"Brightness level")||label(n,"Adaptive brightness"))!=null)display=true;
                }
                if(!display)SystemClock.sleep(50);
            }
            require(display,"Direct display settings navigation failed");
            long directMs=SystemClock.elapsedRealtime()-directStart;
            result.putString("stream","DIRECT_PASS display_visible_ms="+directMs+" VOICE_PASS SMOKE_PASS FLOW_PASS settings_to_review_ms="+java.util.Arrays.toString(observed)+" internal_review_ms="+java.util.Arrays.toString(review)+" dispatch_ms="+java.util.Arrays.toString(dispatch));

            finish(-1,result);
        }catch(Throwable t){result.putString("stream",android.util.Log.getStackTraceString(t));finish(0,result);}
    }
    boolean mainSettings() throws Exception {
        // Verify the actual visible Settings home content, not a version-specific activity name.
        for(AccessibilityWindowInfo w:ui.getWindows()){
            if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION || !w.isActive())continue;
            AccessibilityNodeInfo root=w.getRoot();
            if(root==null || !"com.android.settings".contentEquals(root.getPackageName()==null?"":root.getPackageName()))continue;
            if(scan(root,n->label(n,"Network & internet"))!=null &&
               scan(root,n->label(n,"Connected devices"))!=null &&
               scan(root,n->label(n,"Apps"))!=null)return true;
        }
        return false;
    }
}
