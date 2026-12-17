package dev.androiduse;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import org.json.*;

/** Untrusted release metadata never supplies arbitrary download hosts or filenames. */
final class UpdatePolicy {
 static final String API="https://api.github.com/repos/fuba/anautomat/releases/latest";
 static final String RECENT="https://api.github.com/repos/fuba/anautomat/releases?per_page=30";
 private static final Pattern TAG=Pattern.compile("v(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]{0,2})(?:-beta\\.([1-9][0-9]?))?");
 static final int MAX_APK=50*1024*1024;
 final String tag,version,url,checksumUrl,digest;
 final long code,size;
 final boolean beta;
 UpdatePolicy(JSONObject json)throws Exception{this(json,false);}
 UpdatePolicy(JSONObject json,boolean allowBeta)throws Exception{
  tag=json.getString("tag_name");code=versionCode(tag);version=tag.substring(1);
  beta=tag.contains("-beta.");
  if(!Boolean.FALSE.equals(json.get("draft"))||!Boolean.valueOf(beta).equals(json.get("prerelease"))||beta&&!allowBeta)throw new IllegalArgumentException("Unexpected release channel");
  String base="https://github.com/fuba/anautomat/releases/download/"+tag+"/";
  JSONObject apk=asset(json,"anautomat.apk"),sums=asset(json,"SHA256SUMS");
  url=base+"anautomat.apk";checksumUrl=base+"SHA256SUMS";
  if(!url.equals(apk.getString("browser_download_url"))||!checksumUrl.equals(sums.getString("browser_download_url")))throw new IllegalArgumentException("Unexpected asset URL");
  size=apk.getLong("size");if(size<1||size>MAX_APK||sums.getLong("size")<1||sums.getLong("size")>65536)throw new IllegalArgumentException("Unexpected asset size");
  digest=apk.optString("digest","");if(!digest.isEmpty()&&!digest.matches("sha256:[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid digest");
 }
 static long versionCode(String tag){
  Matcher m=TAG.matcher(tag);
  if(!m.matches())throw new IllegalArgumentException("Invalid release version");
  int patch=Integer.parseInt(m.group(3));
  long code=Long.parseLong(m.group(1))*1000000+Long.parseLong(m.group(2))*1000+patch;
  if(code==0||patch>900)throw new IllegalArgumentException("Reserved version code");
  // Keep the stable formula understood by older clients. Slots 901..999
  // precede the next minor or major release and are reserved for its betas.
  if(m.group(4)==null)return code;
  if(patch!=0)throw new IllegalArgumentException("Betas require patch zero");
  return code-100+Integer.parseInt(m.group(4));
 }
 static JSONObject select(JSONObject stable,JSONArray recent)throws Exception{
  long best=new UpdatePolicy(stable).code;
  JSONObject selected=stable;
  for(int i=0;recent!=null&&i<recent.length();i++){
   JSONObject item=recent.optJSONObject(i);
   if(item==null||!Boolean.TRUE.equals(item.opt("prerelease")))continue;
   try{
    UpdatePolicy candidate=new UpdatePolicy(item,true);
    if(candidate.code>best){selected=item;best=candidate.code;}
   }catch(JSONException|IllegalArgumentException invalid){/* Ignore incomplete or unrelated previews. */}
  }
  return selected;
 }
 static JSONObject asset(JSONObject json,String name)throws Exception{
  JSONObject found=null;JSONArray assets=json.getJSONArray("assets");
  for(int i=0;i<assets.length();i++){JSONObject a=assets.getJSONObject(i);if(name.equals(a.optString("name"))){if(found!=null||!"uploaded".equals(a.optString("state")))throw new IllegalArgumentException("Invalid release asset");found=a;}}
  if(found==null)throw new IllegalArgumentException("Missing release asset");return found;
 }
 static String checksum(byte[] bytes){
  String found=null;for(String line:new String(bytes,StandardCharsets.US_ASCII).split("\\r?\\n")){
   if(line.matches("[a-fA-F0-9]{64} [ *]anautomat\\.apk")){if(found!=null)throw new IllegalArgumentException("Duplicate checksum");found=line.substring(0,64).toLowerCase(java.util.Locale.ROOT);}
  }if(found==null)throw new IllegalArgumentException("Missing APK checksum");return found;
 }
 static boolean trusted(String address){try{URI u=new URI(address);String host=u.getHost();return "https".equals(u.getScheme())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&("api.github.com".equals(host)||"github.com".equals(host)||"release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host));}catch(Exception e){return false;}}
}
