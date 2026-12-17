package com.droidpilot;
import org.json.*;
import java.util.*;
final class AgentTools {
 static final Set<String> TYPES=new HashSet<>(Arrays.asList("draft","device","manual","research","carousel"));
 static JSONArray plan(String key,String model,String goal)throws Exception {
  JSONObject r=Planner.request(key,model,"Decompose the user goal into 1 to 8 ordered milestones. Return JSON only: {steps:[{tool: draft|device|manual|research|carousel, title: string, instruction: string}]}. draft generates text only; device proposes one approved Android UI action at a time; research retrieves Google Search grounded facts and sources; manual requires the human to perform the task. carousel creates actual graphic PNG slides and captions (no photos or live research); use it for requested social carousel deliverables. Put account creation, verification, publishing, payments, sending, security changes and video or photographic generation into manual milestones. Never claim any task was completed. User goal: "+goal);
  return validate(r.getJSONArray("steps"));
 }
 static JSONArray validate(JSONArray steps)throws JSONException {
  if(steps.length()<1||steps.length()>8)throw new JSONException("Invalid step count");
  JSONArray clean=new JSONArray();
  for(int i=0;i<steps.length();i++){JSONObject s=steps.getJSONObject(i);String tool=s.getString("tool"),title=s.getString("title").trim(),instruction=s.getString("instruction").trim();if(!TYPES.contains(tool)||title.isEmpty()||title.length()>120||instruction.isEmpty()||instruction.length()>1200)throw new JSONException("Invalid milestone");clean.put(new JSONObject().put("tool",tool).put("title",title).put("instruction",instruction));}return clean;
 }
 static String textTool(String key,String model,String goal,JSONObject step)throws Exception {
  String tool=step.getString("tool");if(tool.equals("research"))return Research.run(key,model,goal+"\n"+step.getString("instruction"));if(!tool.equals("draft")&&!tool.equals("research"))throw new IllegalArgumentException();
  JSONObject r=Planner.request(key,model,"Return JSON only {text:string}. Produce "+(tool.equals("research")?"a research checklist with search queries and facts to verify. You have no web access; do not invent sources or claim research was performed.":"a useful text draft. Do not claim to have generated images, video or taken external actions.")+" Keep under 3500 characters. Goal: "+goal+"\nMilestone: "+step.getString("instruction"));
  String out=r.getString("text").trim();if(out.isEmpty()||out.length()>5000)throw new JSONException("Invalid output");return out;
 }
}
