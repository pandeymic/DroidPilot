package com.droidpilot;
import android.accessibilityservice.AccessibilityService; import android.accessibilityservice.GestureDescription; import android.content.Intent; import android.graphics.Path; import android.graphics.PixelFormat; import android.os.*; import android.view.*; import android.view.accessibility.*; import android.widget.*; import org.json.*; import java.util.*;
public class PilotService extends AccessibilityService {
 static PilotService live;
 interface Brain { JSONObject plan(String key,String model,String goal,String pkg,JSONArray items) throws Exception; }
 Brain brain=Planner::remote;
 TaskFlow flow;
 void startTask(String words,boolean ai){
    String goal=words.trim();
    if(goal.isEmpty()||goal.length()>1500){status.setText("Enter a short task.");return;}
    if(ai&&MainActivity.key.isEmpty()){status.setText("Add a Gemini key in V to use AI tasks.");return;}
    List<JSONObject> actions=null;
    if(!ai)try{actions=TaskFlow.parse(goal);}catch(Exception e){
        showPanel(goal);
        status.setText("Try “open Settings then scroll down” or choose Run AI task.");
        return;
    }
    new TaskFlow(this,goal,actions).begin();
 }

 boolean card;
 void hideCard(){if(card){card=false;showBubble();}}
 void voiceCard(String title,String detail){
    if(!card){
        base(false);
        card=true;
        panel.setBackgroundColor(0xff10182a);
        WindowManager.LayoutParams params=(WindowManager.LayoutParams)overlay.getLayoutParams();
        params.gravity=Gravity.CENTER;
        params.y=0;
        params.width=Math.min(getResources().getDisplayMetrics().widthPixels-48,
            Math.round(320*getResources().getDisplayMetrics().density));
        wm.updateViewLayout(overlay,params);
        status=new TextView(this);
        status.setTextSize(19);
        status.setTextColor(0xff67f4d0);
        status.setGravity(Gravity.CENTER);
        status.setPadding(16,24,16,24);
        panel.addView(status);
        button("Dismiss",()->{if(WakeService.current!=null)WakeService.current.sleepMode();else hideCard();});
        button("Stop listening",()->{if(WakeService.current!=null)WakeService.current.halt();else hideCard();});
    }
    status.setText("V   •   "+title+"\n"+detail);
 }
 void voiceCommand(String words){
    if(flow!=null)return;
    if(words.matches("(?i).*\\s+then\\s+.*")||words.startsWith("search ")||words.contains(" and search for ")){
        startTask(words,false);return;
    }
    if(words.startsWith("ask v ")||words.startsWith("ask vee ")){
        showPanel(words.substring(words.indexOf(' ',4)+1));
        status.setText("Choose Run AI task to review screen sharing.");return;
    }
    try{
        JSONObject action=Planner.local(words);
        String kind=action.getString("action");
        if(kind.equals("tap")||kind.equals("type")){
            if(WakeService.current!=null)WakeService.current.sleepMode();
            else hideCard();
            showPanel(words);
            goalMode=false;
            planTask(false,words);
            return;
        }
        if(!Planner.valid(action)||(!screenIndependent(action)&&!safe(snapshot()))){
            voiceCard("Unavailable","Try another command on a non-sensitive screen.");
            return;
        }
        boolean ok=act(action);
        voiceCard(ok?"Listening…":"Unavailable",words);
    }catch(Exception e){showPanel(words);status.setText("Review your goal and choose Run AI task.");}
 }
 static Intent destination(String label){
    String action;
    switch(label.toLowerCase(Locale.ROOT).replace("-","").replace(" ","")){
        case "settings": action=android.provider.Settings.ACTION_SETTINGS;break;
        case "wifisettings":case "wirelessinternetsettings":action=android.provider.Settings.ACTION_WIFI_SETTINGS;break;
        case "networksettings":case "internetsettings":action=android.provider.Settings.ACTION_WIRELESS_SETTINGS;break;
        case "bluetoothsettings":action=android.provider.Settings.ACTION_BLUETOOTH_SETTINGS;break;
        case "displaysettings":case "brightnesssettings":action=android.provider.Settings.ACTION_DISPLAY_SETTINGS;break;
        case "soundsettings":case "volumesettings":action=android.provider.Settings.ACTION_SOUND_SETTINGS;break;
        case "locationsettings":action=android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS;break;
        case "appsettings":case "appssettings":action=android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS;break;
        case "storagesettings":action=android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS;break;
        case "batterysaversettings":action=android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS;break;
        default:return null;
    }
    return new Intent(action);
 }
 boolean openApp(String label){
    Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    android.content.pm.PackageManager pm=getPackageManager();
    Intent match=null;
    for(android.content.pm.ResolveInfo item:pm.queryIntentActivities(query,0)){
        String name=item.loadLabel(pm).toString();
        if(!name.replace(" ","").equalsIgnoreCase(label.replace(" ","")))continue;
        if(match!=null)return false;
        match=new Intent(query).setClassName(item.activityInfo.packageName,item.activityInfo.name);
    }
    if(match==null)return false;
    startActivity(match.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
    return true;
 }
 android.speech.SpeechRecognizer recognizer; android.speech.tts.TextToSpeech tts; boolean ttsReady=false, voiceReply=false; Button voiceButton; Spinner voiceLanguage; int voiceSession=0;
 void stopVoice(){voiceSession++;if(recognizer!=null){recognizer.cancel();recognizer.destroy();recognizer=null;}if(voiceButton!=null)voiceButton.setText("Speak command");}
 void speak(String message){if(ttsReady&&tts!=null&&voiceReply)tts.speak(message,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"pilot-"+SystemClock.elapsedRealtime());}
 void listen(){
 if(WakeService.current!=null)WakeService.current.halt();
 if(recognizer!=null){stopVoice();status.setText("Listening stopped");return;}
 cancel();if(tts!=null)tts.stop();
 if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){status.setText("Grant microphone permission in V app first.");return;}
 if(!android.speech.SpeechRecognizer.isRecognitionAvailable(this)){status.setText("No speech recognition provider installed.");return;}
 final int session=++voiceSession;final String language=voiceLanguage.getSelectedItemPosition()==1?"hi-IN":"en-IN";
 try{recognizer=android.speech.SpeechRecognizer.createSpeechRecognizer(this);
 recognizer.setRecognitionListener(new android.speech.RecognitionListener(){
 public void onReadyForSpeech(Bundle b){if(session==voiceSession&&expanded)status.setText("Listening…");}
 public void onBeginningOfSpeech(){} public void onRmsChanged(float f){} public void onBufferReceived(byte[] b){} public void onEndOfSpeech(){if(session==voiceSession&&expanded)status.setText("Recognizing…");}
 public void onError(int e){if(session!=voiceSession)return;stopVoice();if(expanded)status.setText("Speech recognition error "+e+". Tap Speak command to retry.");}
 public void onResults(Bundle b){if(session!=voiceSession)return;ArrayList<String> words=b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);stopVoice();if(!expanded)return;if(words==null||words.isEmpty()){status.setText("No speech recognized. Try again.");return;}input.setText(words.get(0));status.setText("Voice captured. Review text, then choose local or AI plan.");}
 public void onPartialResults(Bundle b){} public void onEvent(int e,Bundle b){}
 });
 Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,language);i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS,1);voiceButton.setText("Stop listening");status.setText("Starting microphone…");recognizer.startListening(i);
 }catch(Exception e){stopVoice();status.setText("Microphone unavailable. Check permission and speech provider.");}
 }
 GoalRun run; boolean goalMode=false; WindowManager wm; View overlay; LinearLayout panel; EditText input; TextView status; Button approve; boolean expanded=false; long planStart; java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor(); java.util.concurrent.Future<?> job; int generation=0; JSONObject pending; String pendingScreen; final Handler h=new Handler(Looper.getMainLooper());
 @Override protected void onServiceConnected(){live=this;wm=(WindowManager)getSystemService(WINDOW_SERVICE);run=GoalRun.load(this);tts=new android.speech.tts.TextToSpeech(this,result->{ttsReady=result==android.speech.tts.TextToSpeech.SUCCESS;if(ttsReady&&tts!=null)tts.setLanguage(java.util.Locale.forLanguageTag("en-IN"));});showBubble();}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){
    TaskFlow task=flow;
    if(task!=null && !getPackageName().contentEquals(e.getPackageName()==null?"":e.getPackageName()))
        task.screenEvent();
 } @Override public void onInterrupt(){if(flow!=null)flow.stop();if(WakeService.current!=null)WakeService.current.halt();cancel();} @Override public void onDestroy(){live=null;if(WakeService.current!=null)WakeService.current.halt();cancel();if(tts!=null){tts.stop();tts.shutdown();tts=null;}worker.shutdownNow();remove();super.onDestroy();}
 void cancel(){if(flow!=null){h.removeCallbacks(flow.expire);flow.cancelProbe();flow=null;}stopVoice();generation++;if(job!=null){job.cancel(true);job=null;}pending=null;if(approve!=null)approve.setEnabled(false);}
 void remove(){stopVoice();voiceButton=null;if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;panel=null;}}
 void base(boolean focus){remove();panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(16,12,16,12);panel.setBackgroundColor(0xffe5edff);WindowManager.LayoutParams p=new WindowManager.LayoutParams(focus?Math.min(getResources().getDisplayMetrics().widthPixels-24,720):-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,focus?WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL:WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);if(focus)p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN;p.setTitle(focus?"DroidPilotPanel":"DroidPilotBubble");p.gravity=Gravity.TOP|Gravity.END;p.y=80;if(focus){ScrollView scroll=new ScrollView(this);scroll.addView(panel);overlay=scroll;p.height=getResources().getDisplayMetrics().heightPixels*3/4;}else overlay=panel;wm.addView(overlay,p);}
 Button button(String label,Runnable r){Button b=new Button(this);b.setText(label);panel.addView(b);b.setOnClickListener(v->r.run());return b;}
 void showBubble(){expanded=false;base(false);button("V",()->showPanel(run==null?"":run.goal));}
 void showPanel(String task){if(WakeService.current!=null)WakeService.current.sleepMode();android.util.Log.i("DroidPilotUI","Panel opened");expanded=true;base(true);input=new EditText(this);input.setTextColor(0xff172033);input.setHintTextColor(0xff536078);input.setHint("Instruction / goal / carousel request");input.setContentDescription("V command input");input.setSingleLine(true);input.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){if(pending!=null)cancel();}public void afterTextChanged(android.text.Editable e){}});input.setText(task);panel.addView(input);status=new TextView(this);status.setTextColor(0xff172033);panel.addView(status);button("Fast local plan",()->{goalMode=false;planTask(false,input.getText().toString());});button("Run sequence",()->startTask(input.getText().toString(),false));button("Run AI task",()->startTask(input.getText().toString(),true));button("AI plan (send visible text)",()->{goalMode=false;planTask(true,input.getText().toString());});button("Start / resume goal",()->{cancel();if(run==null&&!input.getText().toString().trim().isEmpty()){run=GoalRun.create(input.getText().toString().trim());run.save(this);}showGoal();});button("Generate AI milestones (goal text only)",()->dynamicPlan());button("Next goal action (AI)",()->nextStep());button("Confirm last action result",()->{cancel();if(run!=null&&run.needsReview){run.verify();run.save(this);}showGoal();});button("Finish current milestone",()->finishMilestone());button("Show goal / draft",()->showGoal());button("Create carousel images",()->createCarousel(false));button("Research + photo carousel (online)",()->createCarousel(true));button("Copy last carousel captions",()->{String t=getSharedPreferences("creator",0).getString("last","");if(!t.isEmpty())((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Carousel captions",t));});button("Clear saved goal",()->{cancel();run=null;goalMode=false;GoalRun.clear(this);status.setText("Goal cleared");});approve=new Button(this);approve.setText("Approve one action");approve.setOnClickListener(v->execute());panel.addView(approve,2);approve.setEnabled(false);voiceButton=button("Speak command",()->listen());panel.removeView(voiceButton);panel.addView(voiceButton,6);voiceLanguage=new Spinner(this);voiceLanguage.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"English (India)","Hindi (India)"}));panel.addView(voiceLanguage,7);CheckBox spoken=new CheckBox(this);spoken.setText("Spoken feedback");spoken.setTextColor(0xff172033);spoken.setChecked(voiceReply);spoken.setOnCheckedChangeListener((v,checked)->{voiceReply=checked;if(!checked&&tts!=null)tts.stop();});panel.addView(spoken,8);Button minimize=button("Stop / minimize",()->{cancel();showBubble();});panel.removeView(minimize);panel.addView(minimize,4);if(run!=null)status.setText(run.summary());}
 void showGoal(){cancel();status.setText(run==null?"No saved goal":run.summary());}
 void finishMilestone(){if(run==null||run.finished()||run.needsReview){status.setText("Review pending action or start a goal first");return;}if(confirmIndex!=run.index){confirmIndex=run.index;status.setText("If you completed this milestone yourself, press Finish current milestone again:\n"+run.current());return;}confirmIndex=-1;cancel();run.advance();run.save(this);showGoal();}
 int confirmIndex=-1;
 void dynamicPlan(){cancel();if(run!=null){status.setText("Clear saved goal first");return;}String goal=input.getText().toString().trim(),key=MainActivity.key,model=MainActivity.model;if(goal.isEmpty()||goal.length()>4000||key.isEmpty()){status.setText("Enter goal and configure Gemini key");return;}int token=generation;status.setText("Generating milestones…");job=worker.submit(()->{try{JSONArray steps=AgentTools.plan(key,model,goal);h.post(()->{if(token!=generation||!expanded)return;run=GoalRun.create(goal);run.dynamic=steps;run.save(this);showGoal();});}catch(Exception e){error(token,e);}});}
 void nextStep(){cancel();if(run==null||run.finished()||run.needsReview||run.attempts>=25){status.setText("No available action; review goal");return;}goalMode=true;String step=run.current();if(run.dynamic!=null){JSONObject m=run.dynamic.optJSONObject(run.index);String tool=m.optString("tool");if(tool.equals("manual")){showGoal();return;}if(tool.equals("carousel")){status.setText("Use a carousel creation button to generate slides.");return;}if(tool.equals("draft")||tool.equals("research")){generateOutput(m);return;}step=m.optString("instruction");}planTask(true,"Goal: "+run.goal+"\nMilestone: "+step+"\nPrevious result: "+run.last);}
 void generateOutput(JSONObject m){String key=MainActivity.key,model=MainActivity.model;if(key.isEmpty()){status.setText("Set Gemini key first");return;}int token=generation,index=run.index;GoalRun target=run;status.setText("Generating text…");job=worker.submit(()->{try{String result=AgentTools.textTool(key,model,target.goal,m);h.post(()->{if(token!=generation||!expanded||run!=target||run.index!=index)return;try{run.outputs.put(String.valueOf(index),result);run.save(this);showGoal();}catch(JSONException e){error(token,e);}});}catch(Exception e){error(token,e);}});}
 void createCarousel(boolean online){cancel();String goal=input.getText().toString().trim(),key=MainActivity.key,model=MainActivity.model;if(goal.isEmpty()||goal.length()>4000||key.isEmpty()){status.setText("Enter carousel request and set Gemini key first");return;}int token=generation;GoalRun target=run;int index=target==null?-1:target.index;status.setText("Creating slides; no screen data sent…");job=worker.submit(()->{try{String research=online?Research.run(key,model,goal):"";JSONArray posts=CarouselTool.plan(key,model,goal,research);if(Thread.currentThread().isInterrupted())return;String result=CarouselTool.export(this,posts,online)+(online?"\n"+research:"");getSharedPreferences("creator",0).edit().putString("last",result).apply();h.post(()->{if(token!=generation||!expanded)return;if(run!=null&&run==target&&run.index==index&&run.dynamic!=null&&!run.finished()&&"carousel".equals(run.dynamic.optJSONObject(index).optString("tool"))){try{run.outputs.put(String.valueOf(index),result);run.save(this);}catch(JSONException ignored){}}status.setText(result);});}catch(Exception e){error(token,e);}});}
 void error(int token,Exception e){h.post(()->{if(token==generation&&expanded)status.setText("Failed: "+e.getClass().getSimpleName()+". Check settings and try again.");});}
 static class Snapshot{String pkg="";JSONArray items=new JSONArray();boolean sensitive=false,truncated=false;private String encoded,signature;
    String labels(){if(encoded==null)encoded=items.toString();return encoded;}
    String signature(){if(signature==null)signature=pkg+labels();return signature;}}
 AccessibilityWindowInfo appWindow(){AccessibilityWindowInfo best=null;for(AccessibilityWindowInfo w:getWindows()){int type=w.getType();if(type!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;if(best==null||w.getLayer()>best.getLayer())best=w;}return best;}
 AccessibilityNodeInfo appRoot(){
    AccessibilityWindowInfo best=appWindow();
    if(best==null)return getRootInActiveWindow();
    if(Build.VERSION.SDK_INT>=33)return best.getRoot(
        AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_HYBRID|AccessibilityNodeInfo.FLAG_PREFETCH_UNINTERRUPTIBLE);
    return best.getRoot();
 }
 Snapshot snapshot(){Snapshot s=new Snapshot();AccessibilityNodeInfo root=appRoot();if(root==null)return s;s.pkg=String.valueOf(root.getPackageName());walk(root,s,0);return s;}
 void walk(AccessibilityNodeInfo n,Snapshot s,int depth){if(n==null)return;if(n.isPassword()||(Build.VERSION.SDK_INT>=34&&n.isAccessibilityDataSensitive()))s.sensitive=true;if(depth>30){s.truncated=true;return;}String label=n.getText()!=null?n.getText().toString():n.getContentDescription()!=null?n.getContentDescription().toString():"";if(!n.isPassword()&&s.items.length()<100&&n.isVisibleToUser()&&(!label.isEmpty()||n.isEditable()||n.isScrollable()))try{s.items.put(new JSONObject().put("label",label.substring(0,Math.min(180,label.length()))).put("clickable",n.isClickable()).put("editable",n.isEditable()).put("scrollable",n.isScrollable()));}catch(Exception ignored){}for(int i=0;i<n.getChildCount();i++)walk(n.getChild(i),s,depth+1);}
 boolean safe(Snapshot s){return !s.pkg.isEmpty()&&!s.pkg.equals(getPackageName())&&!s.sensitive&&!GoalRun.sensitiveScreen(s.labels());}
 void planTask(boolean cloud,String task){cancel();int token=generation;planStart=SystemClock.elapsedRealtime();if(!cloud){try{JSONObject a=Planner.local(task);if(screenIndependent(a)){receive(token,null,a);return;}Snapshot local=snapshot();if(!safe(local)){status.setText("No usable app screen. Open an app and retry; sensitive screens are blocked.");return;}receive(token,local,a);}catch(Exception e){status.setText("Try tap LABEL, type TEXT, scroll down, back, home, open settings");}return;}Snapshot s=snapshot();if(!safe(s)){status.setText("No usable app screen or sensitive screen");return;}String key=MainActivity.key,model=MainActivity.model;if(key.isEmpty()){status.setText("Set Gemini key first");return;}status.setText("Planning…");job=worker.submit(()->{try{JSONObject a=Planner.remote(key,model,task,s.pkg,s.items);h.post(()->receive(token,s,a));}catch(Exception e){error(token,e);}});}
 boolean screenIndependent(JSONObject a){return "recents".equals(a.optString("action"))||"open".equals(a.optString("action"))||"home".equals(a.optString("action"));}
 void receive(int token,Snapshot s,JSONObject a){if(token!=generation||!expanded)return;String action=a.optString("action"),value=a.optString("value");if(!Planner.valid(a)||!GoalRun.safeProposal(action,value)){status.setText("Unsupported action or manual checkpoint");return;}if(action.equals("done")){status.setText(value);return;}pending=a;pendingScreen=s==null?null:s.signature();long elapsed=SystemClock.elapsedRealtime()-planStart;android.util.Log.i("DroidPilotLatency","plan ms="+elapsed);status.setText("Proposed: "+action+" "+value+"\nPlan: "+elapsed+" ms. Approve only if correct.");approve.setEnabled(true);speak("Action proposed. Review the screen and approve only if correct.");}
 void execute(){if(pending==null)return;JSONObject a=pending;String before=pendingScreen,task=input.getText().toString();boolean inGoal=goalMode;cancel();int token=generation;((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);showBubble();h.post(()->{if(token!=generation)return;if(!screenIndependent(a)){Snapshot s=snapshot();if(!safe(s)||before==null||!before.equals(s.signature())){showPanel(task);status.setText("Screen changed. Plan again.");return;}}long start=SystemClock.elapsedRealtime();boolean ok=act(a);if(inGoal&&run!=null){run.recordDispatch(a.optString("action"),ok);run.save(this);}long elapsed=SystemClock.elapsedRealtime()-start;android.util.Log.i("DroidPilotLatency","dispatch ms="+elapsed+" accepted="+ok);speak(ok?"Action dispatched. Check the result.":"Action unavailable.");Toast.makeText(this,ok?"Dispatched in "+elapsed+" ms; verify result":"Action unavailable",Toast.LENGTH_SHORT).show();});}
 boolean act(JSONObject a){String action=a.optString("action"),value=a.optString("value");try{switch(action){case "recents":return performGlobalAction(GLOBAL_ACTION_RECENTS);case "back":return performGlobalAction(GLOBAL_ACTION_BACK);case "home":return performGlobalAction(GLOBAL_ACTION_HOME);case "open":Intent i=destination(value);if(i!=null){startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}else if(openApp(value))return true;else if(value.equals("youtube"))i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.youtube.com/"));else if(value.equals("chrome"))i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.google.com/")).setPackage("com.android.chrome");else if(value.equals("instagram"))i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.instagram.com/")).setPackage("com.instagram.android");else return false;i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);return true;case "tap":return clickUnique(appRoot(),value);case "type":AccessibilityNodeInfo root=appRoot(),focus=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);if(focus==null||focus.isPassword()||!focus.isEditable())return false;Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);return focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b);case "scroll":List<AccessibilityNodeInfo> nodes=new ArrayList<>();collectScroll(appRoot(),nodes,0);if(nodes.size()==1&&nodes.get(0).performAction(value.equals("down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;int w=getResources().getDisplayMetrics().widthPixels,ht=getResources().getDisplayMetrics().heightPixels;Path p=new Path();boolean down=value.equals("down");p.moveTo(w*.5f,ht*(down?.75f:.3f));p.lineTo(w*.5f,ht*(down?.3f:.75f));return dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,250)).build(),null,null);default:return false;}}catch(Exception e){return false;}}
 void collectScroll(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30||out.size()>1)return;if(n.isVisibleToUser()&&n.isScrollable()&&n.isEnabled())out.add(n);for(int i=0;i<n.getChildCount();i++)collectScroll(n.getChild(i),out,depth+1);}
 void matches(AccessibilityNodeInfo n,String target,List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30)return;String t=n.getText()==null?"":n.getText().toString(),d=n.getContentDescription()==null?"":n.getContentDescription().toString();if(n.isVisibleToUser()&&!n.isPassword()&&(target.equalsIgnoreCase(t)||target.equalsIgnoreCase(d)))out.add(n);for(int i=0;i<n.getChildCount();i++)matches(n.getChild(i),target,out,depth+1);}
 boolean clickUnique(AccessibilityNodeInfo root,String label){List<AccessibilityNodeInfo> found=new ArrayList<>();matches(root,label,found,0);if(found.size()!=1)return false;AccessibilityNodeInfo n=found.get(0);for(int i=0;i<8&&n!=null;i++,n=n.getParent())if(n.isClickable()&&n.isEnabled())return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);return false;}
}
