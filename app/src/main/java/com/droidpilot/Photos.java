package com.droidpilot;
import android.graphics.*;
import android.text.Html;
import org.json.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
final class Photos {
 static class Asset { Bitmap bitmap; String credit; Asset(Bitmap b,String c){bitmap=b;credit=c;} }
 static String meta(JSONObject m,String k){JSONObject v=m.optJSONObject(k);return v==null?"":Html.fromHtml(v.optString("value"),Html.FROM_HTML_MODE_LEGACY).toString().trim();}
 static Asset find(String query)throws Exception{
  String url="https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=8&gsrsearch="+URLEncoder.encode(query,"UTF-8")+"&prop=imageinfo&iiprop=url%7Cextmetadata%7Cmime&iiurlwidth=1080";
  JSONObject q=new JSONObject(new String(Research.fetch(url,null,null,2000000),StandardCharsets.UTF_8)).optJSONObject("query");if(q==null)return null;JSONObject pages=q.optJSONObject("pages");if(pages==null)return null;
  java.util.List<JSONObject> ordered=new java.util.ArrayList<>();java.util.Iterator<String> it=pages.keys();while(it.hasNext())ordered.add(pages.getJSONObject(it.next()));ordered.sort(java.util.Comparator.comparingInt(p->p.optInt("index",999)));
  for(JSONObject p:ordered){JSONArray infos=p.optJSONArray("imageinfo");if(infos==null||infos.length()==0)continue;JSONObject info=infos.getJSONObject(0),m=info.optJSONObject("extmetadata");if(m==null||!info.optString("mime").equals("image/jpeg"))continue;String license=meta(m,"LicenseShortName"),artist=meta(m,"Artist"),licenseUrl=meta(m,"LicenseUrl"),page=info.optString("descriptionurl");if(!license.matches("CC BY (2\\.0|2\\.5|3\\.0|4\\.0)")||artist.isEmpty()||licenseUrl.isEmpty()||page.isEmpty())continue;
   byte[] bytes=Research.fetch(info.optString("thumburl"),null,null,8000000);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(o.outWidth<=0||o.outHeight<=0||o.outWidth>12000||o.outHeight>12000)continue;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1800)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(b!=null)return new Asset(b,p.optString("title")+" — "+artist+" — "+license+" — "+licenseUrl+" — "+page+" (cropped)");
  }return null;
 }
}
