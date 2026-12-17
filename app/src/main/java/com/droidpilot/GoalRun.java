package com.droidpilot;
import android.content.Context;
import org.json.*;
import java.util.Locale;
final class GoalRun {
 JSONArray dynamic; JSONObject outputs=new JSONObject(); String goal,last="No actions yet"; boolean isInstagram,needsReview; int index,attempts;
 static final String[] INSTA={"Review brand draft and manually research comparable accounts","Open Instagram and navigate to account setup; handle sign-up and verification yourself","Configure profile with approved brand details; save manually","Review first reel script and create media using an external editor","Review and publish manually if desired"};
 static final String[] GENERAL={"Work toward the requested goal using approved actions; verify outcome manually"};
 static GoalRun create(String goal){GoalRun r=new GoalRun();r.goal=goal;String l=goal.toLowerCase(Locale.ROOT);r.isInstagram=(l.contains("instagram")||l.contains("insta"))&&(l.contains("page")||l.contains("account"))&&(l.contains("war")||l.contains("battle"));return r;}
 String[] steps(){if(dynamic!=null){String[] a=new String[dynamic.length()];for(int i=0;i<a.length;i++)a[i]=dynamic.optJSONObject(i).optString("title");return a;}return isInstagram?INSTA:GENERAL;}
 boolean finished(){return index>=steps().length;}
 String current(){return finished()?"Completed (user confirmed)":steps()[index];}
 void recordDispatch(String action,boolean ok){attempts++;needsReview=ok;last=action+(ok?" dispatched; unverified":" rejected");}
 void verify(){needsReview=false;last="User acknowledged last action; inspect current screen for evidence";}
 void advance(){index++;last="User confirmed milestone";}
 static boolean safeProposal(String action,String value){String v=value.toLowerCase(Locale.ROOT);return !action.equals("tap")||!v.matches(".*(sign up|create account|publish|post|share|send|delete|pay|purchase|confirm|submit|save|follow|log in|login|continue|next|agree|verify).*");}
 static boolean sensitiveScreen(String text){return text.toLowerCase(Locale.ROOT).matches("(?s).*(password|verification code|one.time code|credit card|security code|enter your phone|enter your email).*");}
 String summary(){String s="Goal: "+goal+"\nMilestone "+Math.min(index+1,steps().length)+"/"+steps().length+": "+current()+"\nActions: "+attempts+"/25\n"+last;if(dynamic!=null&&!finished()){JSONObject step=dynamic.optJSONObject(index);s+="\nTool: "+step.optString("tool")+"\n"+step.optString("instruction")+"\nOutput: "+outputs.optString(String.valueOf(index),"Not generated");}if(dynamic==null&&isInstagram)s+="\nDraft (not researched): Battleframe Stories | Animated military history | Battles, decisions and consequences | History in 60 seconds. First reel: Why the Berlin Airlift mattered. Verify facts before recording.";return s;}
 void save(Context c){try{JSONObject j=new JSONObject().put("goal",goal).put("instagram",isInstagram).put("review",needsReview).put("index",index).put("attempts",attempts).put("last",last).put("dynamic",dynamic==null?JSONObject.NULL:dynamic).put("outputs",outputs);c.getSharedPreferences("goal",0).edit().putString("run",j.toString()).apply();}catch(JSONException ignored){}}
 static GoalRun load(Context c){try{JSONObject j=new JSONObject(c.getSharedPreferences("goal",0).getString("run",""));GoalRun r=new GoalRun();r.goal=j.getString("goal");r.isInstagram=j.getBoolean("instagram");r.needsReview=j.getBoolean("review");r.index=j.getInt("index");r.attempts=j.getInt("attempts");r.last=j.getString("last");if(!j.isNull("dynamic"))r.dynamic=AgentTools.validate(j.getJSONArray("dynamic"));if(j.optJSONObject("outputs")!=null)r.outputs=j.optJSONObject("outputs");if(r.index<0||r.index>r.steps().length)return null;return r;}catch(Exception e){return null;}}
 static void clear(Context c){c.getSharedPreferences("goal",0).edit().clear().apply();}
}
