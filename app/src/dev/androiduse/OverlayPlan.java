package dev.androiduse;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Final Goal result. Only the host resolves a touch into one bounded gesture. */
final class OverlayPlan {
 static final String HELP=" When the user requests an on-screen overlay, finish with show_overlay (terminal action, no done needed). Set package to the exact current target app, mode to pass_through for translations or interactive for controls, and html to a self-contained HTML fragment with inline CSS (max 24000 characters). Use transparent background, vw/vh or percentages, safe margins and readable contrast. Keep the top right 110x60 CSS pixels clear for native controls. No JS, external URLs, forms, inputs, frames, full document tags, close or mode UI. Translate actual visible content. For a controller use <a href=\"anautomat:1\">...</a> linked to the 1-based index in actions, up to 12 single taps or swipes in original screen pixels, one per real press. Use only mappings explicitly requested by the user; ask_user about ambiguous mappings. Never imitate system UI, request secrets or bind sensitive actions. Use null actions otherwise. For local media include <video controls playsinline src=\"/media\"></video> or <audio controls src=\"/media\"></audio> in interactive mode. The user chooses one file locally using the native attachment button. Do not navigate or start media automatically.";
 static final String ORIGIN="https://overlay.invalid/";
 static final String MEDIA=ORIGIN+"media";
 private static final Pattern BLOCKED=Pattern.compile("(?i)<[\\s/!]*(?:html|head|body|base|title|meta|link|script|noscript|iframe|frame|embed|object|form|textarea|input|select|option|button|portal|template|foreignObject|plaintext|xmp)\\b|\\s(?:on[a-z]+|contenteditable|autofocus|autoplay|ping|download|srcdoc|target)\\s*(?:=|/?>)|(?:https?|file|javascript|intent):|content://|@import|\\x00");
 private static final Pattern MEDIA_TAG=Pattern.compile("(?i)<(?:audio|video)\\b");
 final String html,pkg;
 final boolean interactive,media;
 final int width,height;
 final List<JSONObject> controls=new ArrayList<>();
 OverlayPlan(JSONObject action,int w,int h)throws Exception{
  width=w;height=h;
  if(!(action.get("reason") instanceof String)||!(action.get("html") instanceof String)||!(action.get("package") instanceof String))throw new IOException("Missing overlay fields");
  pkg=action.getString("package");html=action.getString("html");
  if(pkg.length()>200||!pkg.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")||pkg.equals("dev.androiduse")||pkg.startsWith("com.android.systemui")||pkg.endsWith(".permissioncontroller")||pkg.endsWith(".packageinstaller")||pkg.equals("com.android.settings"))throw new IOException("Invalid overlay target");
  if(html.length()>24000||html.trim().isEmpty()||BLOCKED.matcher(html).find())throw new IOException("Unsupported overlay markup");
  String mode=action.getString("mode");interactive=mode.equals("interactive");
  if(!interactive&&!mode.equals("pass_through"))throw new IOException("Invalid overlay mode");
  media=MEDIA_TAG.matcher(html).find();
  if(!action.isNull("actions")){
   JSONArray list=action.getJSONArray("actions");
   if(list.length()>12||!interactive)throw new IOException("Invalid overlay bindings");
   for(int i=0;i<list.length();i++){
    JSONObject a=list.getJSONObject(i);
    String type=a.getString("type");
    if(!(type.equals("tap")||type.equals("swipe"))||(!a.isNull("expect_package")&&!pkg.equals(a.getString("expect_package"))))throw new IOException("Invalid controller action");
    Protocol.validatePrimitive(a,w,h);
    JSONObject binding=new JSONObject().put("type",type);
    if(!a.isNull("expect_text")){
     if(!(a.get("expect_text") instanceof String)||a.getString("expect_text").length()>256)throw new IOException("Invalid overlay guard");
     binding.put("expect_text",a.getString("expect_text"));
    }
    for(String k:type.equals("tap")?new String[]{"x","y"}:new String[]{"x","y","x2","y2"})binding.put(k,a.getInt(k));
    controls.add(binding);
   }
  }
 }
 JSONObject binding(String url){
  if(url==null||!url.matches("anautomat:(?:[1-9]|1[0-2])"))return null;
  int index=Integer.parseInt(url.substring("anautomat:".length()))-1;
  return index<controls.size()?controls.get(index):null;
 }
 String document(boolean attached){
  String mediaStyle=attached?"":"video[src='/media'],audio[src='/media']{visibility:hidden!important}";
  return "<!doctype html><html><head><meta charset=utf-8><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; img-src data:; media-src "+MEDIA+" data:; base-uri 'none'; form-action 'none'; frame-src 'none'; object-src 'none'\">"
   +"<meta name=viewport content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\"><style>html,body{margin:0;background:transparent!important;font:16px sans-serif;user-select:none;-webkit-user-select:none}a{color:inherit;text-decoration:none;touch-action:manipulation}video,audio{max-width:100%}"+mediaStyle+"</style></head><body>"+html+"</body></html>";
 }
}
