package dev.androiduse;

import android.view.accessibility.AccessibilityNodeInfo;

/** Exact, unique, visible targets. Resolve immediately before the operation. */
final class UiTarget {
 static AccessibilityNodeInfo find(AccessibilityNodeInfo root,String target,boolean editable)throws Exception{
  AccessibilityNodeInfo match=lookup(root,target,editable);
  if(match==null)throw new Exception("UI target not found: "+target);
  return match;
 }
 static AccessibilityNodeInfo lookup(AccessibilityNodeInfo root,String target,boolean editable)throws Exception{
  AccessibilityNodeInfo[] found={null};int[] count={0};scan(root,target,editable,0,count,found);
  return found[0];
 }
 static void scan(AccessibilityNodeInfo node,String target,boolean editable,int depth,int[] count,AccessibilityNodeInfo[] found)throws Exception{
  if(node==null)return;if(depth>18||count[0]++>=350)throw new Exception("UI tree exceeds target lookup budget");
  if(node.isVisibleToUser()&&(!editable||node.isEditable())&&matches(node,target)){
   if(found[0]!=null)throw new Exception("UI target is ambiguous: "+target);found[0]=node;
  }
  for(int i=0;i<node.getChildCount();i++)scan(node.getChild(i),target,editable,depth+1,count,found);
 }
 static boolean matches(AccessibilityNodeInfo node,String target){
  if(target.startsWith("id:"))return target.substring(3).equals(node.getViewIdResourceName());
  for(CharSequence value:new CharSequence[]{node.getText(),node.getContentDescription(),node.getHintText()})if(value!=null&&target.contentEquals(value))return true;
  return false;
 }
 // A branch can only be selected by one exact, non-editable visible label.
 static String condition(AccessibilityNodeInfo root,org.json.JSONArray cases)throws Exception{
  if(root==null)throw new Exception("Missing screen");
  java.util.Set<String> labels=new java.util.HashSet<>();
  for(int i=0;i<cases.length();i++)labels.add(cases.getJSONObject(i).getString("when"));
  String[] found={null};
  condition(root,labels,found,0,new int[1]);
  return found[0];
 }
 private static void condition(AccessibilityNodeInfo node,java.util.Set<String> labels,String[] found,int depth,int[] count)throws Exception{
  if(node==null)return;
  if(depth>18||count[0]++>=350)throw new Exception("Incomplete condition scan");
  if(node.isVisibleToUser()){
   if(node.isPassword())throw new Exception("Password screen");
   if(!node.isEditable()&&node.getText()!=null&&labels.contains(node.getText().toString())){
    if(found[0]!=null)throw new Exception("Ambiguous condition");
    found[0]=node.getText().toString();
   }
  }
  for(int i=0;i<node.getChildCount();i++)condition(node.getChild(i),labels,found,depth+1,count);
 }
 static android.graphics.Rect webButton(AccessibilityNodeInfo node){
  if(!node.isEnabled()||!node.isVisibleToUser()||!node.isClickable()||!"android.widget.Button".contentEquals(String.valueOf(node.getClassName())))return null;
  android.graphics.Rect bounds=new android.graphics.Rect();node.getBoundsInScreen(bounds);
  if(bounds.isEmpty())return null;
  AccessibilityNodeInfo parent=node.getParent();
  for(int depth=0;depth<18&&parent!=null;depth++,parent=parent.getParent()){
   if(!parent.isEnabled()||!parent.isVisibleToUser())return null;
   if("android.webkit.WebView".equals(String.valueOf(parent.getClassName()))){
    android.graphics.Rect viewport=new android.graphics.Rect();parent.getBoundsInScreen(viewport);
    return viewport.contains(bounds)?bounds:null;
   }
  }
  return null;
 }
 static void click(AccessibilityNodeInfo node)throws Exception{
  for(int depth=0;node!=null&&depth<8;depth++,node=node.getParent()){
   if(!node.isVisibleToUser()||!node.isEnabled())throw new Exception("UI target is unavailable or disabled");
   if(node.isClickable()){if(!node.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new Exception("Target click rejected");return;}
  }
  throw new Exception("UI target has no clickable control");
 }
 private UiTarget(){}
}
