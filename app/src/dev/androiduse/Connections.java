package dev.androiduse;

import android.content.Context;
import java.io.IOException;
import org.json.*;

/** Keep the two credentials independent. A failed connection never changes the active account. */
final class Connections {
 private static Connections instance;
 static synchronized Connections get(Context context){
  if(instance==null)instance=new Connections(context.getApplicationContext(), "openai-api.enc");
  return instance;
 }
 final ChatGptAuth chat;
 final SecureStore store;
 final Context context;
 private JSONObject api;
 private boolean useApi;
 private long revision;
 volatile boolean editing,loading;
 volatile String error="";
 Connections(Context c,String filename){
  context=c;chat=ChatGptAuth.get(c);store=new SecureStore(c,filename);
  try{api=store.read();useApi=api!=null&&api.optBoolean("selected");}
  catch(Exception e){error=I18n.text(c,"auth_read_failed");}
 }
 synchronized boolean apiSelected(){return useApi;}
 synchronized String tier(){return useApi?api.optString("service_tier",""):"";}
 synchronized void tier(long expected,String value)throws Exception{
  if(!useApi||busy()||expected!=revision||!(value.isEmpty()||value.equals("fast")||value.equals("ultrafast")&&ModelCatalog.ultra(model())))
   throw new IOException("Invalid API speed selection");
  commit(new JSONObject(api.toString()).put("service_tier",value));
 }
 synchronized boolean hasKey(){return api!=null;}
 synchronized boolean connected(){return useApi?api!=null:chat.connected();}
 synchronized String model(){return useApi?api.optString("model"):chat.model();}
 synchronized JSONArray models(){return useApi?api.optJSONArray("models"):chat.models();}
 boolean busy(){return editing||loading||chat.signingIn;}
 synchronized String status(){
  if(loading)return I18n.text(context,"loading_models");
  if(!error.isEmpty())return error;
  return useApi?I18n.text(context,"api_configured"):chat.status;
 }
 synchronized String apiToken()throws IOException{
  if(!useApi||api==null)throw new IOException(I18n.text(context,"auth_changed"));
  return api.optString("key");
 }
 // A planner may never pick up credentials from a replacement connection.
 synchronized long revision(){return revision;}
 synchronized void requireSelection(long expected,boolean apiMode,String id)throws IOException{
  if(expected!=revision||apiMode!=useApi||!id.equals(model()))throw new IOException(I18n.text(context,"auth_changed"));
 }
 String token(long expected,boolean apiMode,String id)throws Exception{
  synchronized(this){
   requireSelection(expected,apiMode,id);
   if(apiMode)return apiToken();
  }
  // Refresh can make a network request. Keep it outside the UI's lock.
  String token=chat.accessToken();
  requireSelection(expected,false,id);
  return token;
 }
 private void commit(JSONObject next)throws Exception{
  store.write(next);api=next;useApi=next.getBoolean("selected");revision++;error="";
 }
 synchronized void select(boolean keyMode)throws Exception{
  if(useApi==keyMode)return;
  if(api==null)throw new IOException("Missing API key");
  commit(new JSONObject(api.toString()).put("selected",keyMode));
 }
 synchronized void forget(){
  store.clear();api=null;useApi=false;revision++;error="";
 }
 synchronized void choose(JSONArray expected,int index)throws Exception{
  if(busy()||expected==null||models()!=expected)return;
  String id=expected.getJSONObject(index).getString("slug");
  if(!useApi){chat.selectModel(id);revision++;error="";return;}
  selectApiModel(id);
 }
 synchronized void selectApiModel(String id)throws Exception{
  if(!useApi||busy())throw new IOException(I18n.text(context,"auth_changed"));
  ModelCatalog.checkId(id);
  JSONObject next=new JSONObject(api.toString());
  JSONArray models=next.getJSONArray("models");
  if(!ModelCatalog.contains(models,id))models.put(ModelCatalog.entry(id,id));
  if(!id.equals(model()))next.remove("service_tier");
  commit(next.put("model",id));
 }
 void configure(String key,String model)throws Exception{
  if(!ModelCatalog.validKey(key))throw new IOException("Invalid key");
  if(!model.isEmpty())ModelCatalog.checkId(model);
  // A restricted key may have permission to call Responses but not to list models.
  JSONArray list=model.isEmpty()?ModelCatalog.parse(OpenAiHttp.json(Protocol.RESOURCE+"/models","GET",key,null,null),true):new JSONArray();
  saveApi(key,model,list);
 }
 synchronized void saveApi(String key,String id,JSONArray list)throws Exception{
  if(id.isEmpty()&&api!=null&&ModelCatalog.contains(list,api.optString("model")))id=api.getString("model");
  if(id.isEmpty()&&list.length()>0)id=list.getJSONObject(0).getString("slug");
  if(id.isEmpty())throw new IOException(I18n.text(context,"no_models"));
  if(!ModelCatalog.contains(list,id))list.put(ModelCatalog.entry(id,id));
  commit(new JSONObject().put("key",key).put("selected",true).put("models",list).put("model",id));
 }
 void reload()throws Exception{
  String key;long expected;
  synchronized(this){key=useApi?apiToken():null;expected=revision;}
  if(key==null){chat.loadModels();error="";return;}
  JSONArray list=ModelCatalog.parse(OpenAiHttp.json(Protocol.RESOURCE+"/models","GET",key,null,null),true);
  synchronized(this){
   if(!useApi||expected!=revision)return;
   if(list.length()==0)throw new IOException(I18n.text(context,"no_models"));
   String id=model();
   if(!ModelCatalog.contains(list,id))list.put(ModelCatalog.entry(id,id));
   commit(new JSONObject(api.toString()).put("models",list));
  }
 }
 String message(Exception error,boolean apiMode){
  if(apiMode&&error instanceof OpenAiHttp.Failure){
   OpenAiHttp.Failure f=(OpenAiHttp.Failure)error;
   if(f.code==401)return I18n.text(context,"key_rejected");
   if(f.code==403)return I18n.text(context,"api_forbidden");
   if(f.code==400||f.code==404)return I18n.text(context,"model_incompatible");
   if("insufficient_quota".equals(f.errorCode))return I18n.text(context,"api_quota");
  }
  return ChatGptAuth.safeError(error);
 }
}
