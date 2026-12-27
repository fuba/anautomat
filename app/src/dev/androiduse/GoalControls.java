package dev.androiduse;

import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.view.*;
import android.widget.*;

/** Shared session controls with a conversation dock and a standalone overlay layout. */
final class GoalControls extends LinearLayout {
 final EditText goal;
 final ImageButton voice,primary,stop;
 final TextView detail,question;
 final LinearLayout reply,composer;
 final EditText answer;
 final CheckBox saveAnswer,clips,decisions;
 final WorkspacePicker workspace;
 final ModelPicker picker;
 AgentService.Question displayed;
 boolean syncing;
 final Runnable leaveOverlay;
 final boolean overlay;
 EditText instruction;
 ImageButton send;
 LinearLayout inputRow;
 private boolean updating;
 GoalControls(Context context,boolean overlay,Runnable leaveOverlay){
  super(context);this.overlay=overlay;this.leaveOverlay=leaveOverlay;setOrientation(VERTICAL);
  workspace=overlay?new WorkspacePicker(context):null;
  composer=Ui.column(context);goal=Ui.input(context,GoalSettings.goal(context));GoalSettings.bind(goal);
  picker=new ModelPicker(context);
  reply=Ui.column(context);question=Ui.text(context,"",16,Ui.TEXT,true);
  answer=Ui.input(context,"");answer.setMinLines(1);answer.setMaxLines(4);
  answer.setSaveEnabled(false);answer.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  answer.setHint(I18n.text(context,"answer_hint"));answer.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
  answer.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void afterTextChanged(android.text.Editable s){}
   public void onTextChanged(CharSequence s,int start,int before,int count){
    if(!syncing&&displayed!=null){displayed.draft=s.toString();updateSubmit();}
   }
  });
  saveAnswer=new CheckBox(context);saveAnswer.setText(I18n.text(context,"save_answer"));
  saveAnswer.setTextColor(Ui.TEXT);saveAnswer.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
  saveAnswer.setOnCheckedChangeListener((v,checked)->{if(displayed!=null)displayed.save=checked;});
  voice=Ui.icon(context,"ic_microphone",I18n.text(context,"voice_goal"),()->{leaveOverlay.run();context.startActivity(new Intent(context,VoiceActivity.class).putExtra("job",WorkspaceBook.get(context).jobId()).putExtra("return_to_overlay",overlay).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));});
  primary=Ui.icon(context,"ic_play",I18n.text(context,"run_goal"),this::activate);
  primary.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),Ui.shape(context,Ui.ACCENT,14,false),null));primary.setImageTintList(ColorStateList.valueOf(0xffffffff));
  stop=Ui.icon(context,"ic_stop",I18n.text(context,"stop_goal"),()->{AgentService service=AgentService.instance;if(service!=null)service.stopGoal(I18n.text(context,"user_stopped"));refresh();});
  detail=Ui.text(context,"",12,Ui.MUTED,false);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
  buildInstruction(context);
  clips=new CheckBox(context);clips.setText(I18n.text(context,"clip_allow"));
  clips.setTextSize(12);clips.setTextColor(Ui.TEXT);clips.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
  clips.setSaveEnabled(false);clips.setFilterTouchesWhenObscured(true);
  clips.setOnClickListener(v->{
   AgentService service=AgentService.instance;
   if(service!=null&&!WorkspaceBook.locked())
    service.clipDraftJob=clips.isChecked()?WorkspaceBook.get(context).jobId():"";
  });
  if(overlay)buildOverlay(context);else buildDock(context);
  decisions=new CheckBox(context);decisions.setText(I18n.text(context,"decision_pick"));
  decisions.setTextSize(12);decisions.setTextColor(Ui.TEXT);decisions.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
  decisions.setSaveEnabled(false);decisions.setFilterTouchesWhenObscured(true);
  decisions.setOnClickListener(v->{
   AgentService service=AgentService.instance;
   if(service!=null&&!WorkspaceBook.locked())
    service.decisionDraftJob=decisions.isChecked()?WorkspaceBook.get(context).jobId():"";
  });
  composer.addView(decisions);
  composer.addView(clips);
  refresh();
 }
 private void buildInstruction(Context c){
  instruction=Ui.input(c,"");instruction.setHint(I18n.text(c,"extra_input"));
  instruction.setSaveEnabled(false);instruction.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
  send=Ui.icon(c,"ic_send",I18n.text(c,"send_instruction"),()->{
   AgentService a=AgentService.instance;
   if(a==null||a.pending!=null||!WorkspaceBook.locked()||Connections.get(c).busy())return;
   String draft=instruction.getText().toString();
   if(!draft.equals(a.instructionDraft)||draft.trim().isEmpty()){refresh();return;}
   boolean running=a.running;
   a.instruct(draft);
   instruction.clearFocus();c.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
   refresh();
   if(overlay&&running)leaveOverlay.run();
  });
  instruction.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int i,int count,int after){}
   public void afterTextChanged(android.text.Editable s){}
   public void onTextChanged(CharSequence s,int start,int before,int count){
    AgentService a=AgentService.instance;
    if(!updating&&a!=null&&WorkspaceBook.locked()&&a.pending==null)a.instructionDraft=s.toString();
    enable(send,!s.toString().trim().isEmpty());
   }
  });
  inputRow=new LinearLayout(c);inputRow.setGravity(Gravity.CENTER_VERTICAL);
  inputRow.addView(instruction,new LayoutParams(0,-2,1));
  inputRow.addView(send,new LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
  instruction.setMinLines(1);instruction.setMaxLines(3);instruction.setTextSize(16);
  instruction.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
 }
 private void buildOverlay(Context context){
  addView(workspace);addView(composer);Ui.label(composer,"GOAL");composer.addView(goal);Ui.gap(composer,12);
  LayoutParams sendSize=(LayoutParams)send.getLayoutParams();sendSize.leftMargin=Ui.dp(context,8);
  addView(inputRow);addView(picker);reply.addView(question);Ui.gap(reply,8);reply.addView(answer);reply.addView(saveAnswer);
  addView(reply);Ui.gap(this,10);
  LinearLayout row=new LinearLayout(context);
  LinearLayout.LayoutParams side=new LinearLayout.LayoutParams(Ui.dp(context,50),Ui.dp(context,50));side.rightMargin=Ui.dp(context,10);row.addView(voice,side);
  LinearLayout.LayoutParams center=new LinearLayout.LayoutParams(0,Ui.dp(context,50),1);center.rightMargin=Ui.dp(context,10);row.addView(primary,center);row.addView(stop,new LinearLayout.LayoutParams(Ui.dp(context,50),Ui.dp(context,50)));addView(row);Ui.gap(this,16);
  detail.setMaxLines(5);detail.setPadding(Ui.dp(context,14),Ui.dp(context,12),Ui.dp(context,14),Ui.dp(context,12));detail.setBackground(Ui.shape(context,Ui.FIELD,16,true));addView(detail);
 }
 private void buildDock(Context c){
  setBackground(Ui.shape(c,Ui.SURFACE,22,true));
  int p=Ui.dp(c,8);setPadding(p,p,p,p);
  for(EditText field:new EditText[]{goal,instruction,answer}){
   field.setMinLines(1);field.setMaxLines(3);field.setTextSize(16);field.setBackground(null);
   field.setPadding(p,p,p,p);field.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  }
  goal.setHint(I18n.text(c,"goal_hint"));
  composer.addView(goal);reply.addView(answer);
  addView(composer);addView(inputRow);addView(reply);
  LinearLayout actions=new LinearLayout(c);actions.setGravity(Gravity.CENTER_VERTICAL);
  actions.addView(voice,new LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
  detail.setBackground(null);detail.setPadding(p,0,p,0);detail.setMaxLines(2);
  actions.addView(detail,new LayoutParams(0,-2,1));
  saveAnswer.setTextSize(12);actions.addView(saveAnswer,new LayoutParams(0,-2,1));
  actions.addView(stop,new LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
  LayoutParams play=new LayoutParams(Ui.dp(c,48),Ui.dp(c,48));play.leftMargin=p;
  actions.addView(primary,play);addView(actions);
  for(ImageButton b:new ImageButton[]{voice,stop,send})b.setBackground(Ui.shape(c,Ui.FIELD,24,false));
  primary.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),Ui.shape(c,Ui.TEXT,24,false),null));
 }
 void activate(){
  AgentService service=AgentService.instance;if(service==null)return;
  if(mode(service)!=GoalControlState.Mode.RUNNING){goal.clearFocus();((android.view.inputmethod.InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(goal.getWindowToken(),0);}
  if(overlay)workspace.close();
  switch(mode(service)){
   case QUESTION:
    if(displayed!=service.pending||displayed.draft.trim().isEmpty()||Connections.get(getContext()).busy())return;
    answer.clearFocus();leaveOverlay.run();service.answer(displayed);break;
   case RUNNING:service.pauseGoal(I18n.text(getContext(),"pause_menu"));break;
   case PAUSED:leaveOverlay.run();service.resumeGoal();break;
   case LIMIT:leaveOverlay.run();service.continueGoal();break;
   default:leaveOverlay.run();service.startGoal(goal.getText().toString());break;
  }
  refresh();
 }
 void refresh(){
  Context context=getContext();AgentService service=AgentService.instance;GoalControlState.Mode mode=mode(service);boolean active=mode!=GoalControlState.Mode.IDLE;
  if(overlay)workspace.refresh(active);
  decisions.setVisibility(!active&&service!=null&&Connections.get(context).apiSelected()?VISIBLE:GONE);
  if(!active&&service!=null)decisions.setChecked(!service.decisionDraftJob.isEmpty()&&service.decisionDraftJob.equals(WorkspaceBook.get(context).jobId()));
  clips.setVisibility(active||service==null?GONE:VISIBLE);
  if(!active&&service!=null)clips.setChecked(!service.clipDraftJob.isEmpty()&&service.clipDraftJob.equals(WorkspaceBook.get(context).jobId()));
  if(active&&!goal.getText().toString().equals(service.goal))goal.setText(service.goal);
  goal.setEnabled(!active);enable(voice,!active);
  boolean asking=mode==GoalControlState.Mode.QUESTION;
  picker.refresh(mode==GoalControlState.Mode.RUNNING);
  reply.setVisibility(asking?VISIBLE:GONE);composer.setVisibility(asking?GONE:VISIBLE);
  if(overlay&&asking)picker.setVisibility(GONE);
  if(overlay&&goal.getMaxLines()!=(active?2:5)){goal.setMinLines(active?1:3);goal.setMaxLines(active?2:5);}
  voice.setVisibility(asking||overlay&&active?GONE:VISIBLE);
  if(overlay&&asking&&displayed!=service.pending)post(()->{
   if(isAttachedToWindow()&&displayed!=null)reply.requestRectangleOnScreen(new android.graphics.Rect(0,0,reply.getWidth(),reply.getHeight()),true);
  });
  displayed=asking?service.pending:null;
  String draft=asking?displayed.draft:"";
  if(!draft.contentEquals(answer.getText())){syncing=true;answer.setText(draft);answer.setSelection(draft.length());syncing=false;}
  if(asking){question.setText(displayed.text);saveAnswer.setChecked(displayed.save);}
  else question.setText("");
  String action=asking?"send_answer":mode==GoalControlState.Mode.RUNNING?"pause":mode==GoalControlState.Mode.PAUSED?"resume":mode==GoalControlState.Mode.LIMIT?"continue_goal":"run_goal";
  primary.setImageResource(context.getResources().getIdentifier(asking?"ic_send":mode==GoalControlState.Mode.RUNNING?"ic_pause":"ic_play","drawable",context.getPackageName()));primary.setContentDescription(I18n.text(context,action));primary.setTooltipText(I18n.text(context,action));
  Connections auth=Connections.get(context);boolean ready=service!=null&&auth.connected()&&!auth.model().isEmpty()&&!auth.busy();
  enable(primary,mode==GoalControlState.Mode.RUNNING||ready&&(active||!goal.getText().toString().trim().isEmpty()));enable(stop,active);if(asking)updateSubmit();
  String state=asking?"awaiting_answer":mode==GoalControlState.Mode.RUNNING?"running":mode==GoalControlState.Mode.PAUSED?"paused":mode==GoalControlState.Mode.LIMIT?"limit_reached":"idle";
  String message=asking?"":service==null?I18n.text(context,"accessibility_required"):!auth.connected()?I18n.text(context,"please_sign_in"):auth.model().isEmpty()?I18n.text(context,"load_models"):AgentService.status.split("\n")[0];
  inputRow.setVisibility(active&&!asking?VISIBLE:GONE);
  String extra=active?service.instructionDraft:"";
  if(!extra.contentEquals(instruction.getText())){updating=true;instruction.setText(extra);instruction.setSelection(extra.length());updating=false;}
  enable(send,active&&!asking&&!extra.trim().isEmpty()&&!auth.busy());
  if(!overlay){
   composer.setVisibility(active?GONE:VISIBLE);
   saveAnswer.setVisibility(asking?VISIBLE:GONE);detail.setVisibility(asking?GONE:VISIBLE);
   voice.setVisibility(active?GONE:VISIBLE);stop.setVisibility(active?VISIBLE:GONE);
   String subtitle=active?I18n.text(context,state)+I18n.text(context,"step_status",service.step):
     !ready?message:auth.model();
   detail.setText(subtitle);detail.setContentDescription(subtitle);
   return;
  }
  String recording=active?" • "+I18n.text(context,service.recordingState()):"";
  detail.setText(I18n.text(context,state)+(service==null?"":I18n.text(context,"step_status",service.step)+recording+(service.usage().isEmpty()?"":"\n"+service.usage()))+(message.isEmpty()?"":"\n"+message));
 }
 private void updateSubmit(){
  Connections config=Connections.get(getContext());
  enable(primary,displayed!=null&&!displayed.draft.trim().isEmpty()&&config.connected()&&!config.busy());
 }
 private static GoalControlState.Mode mode(AgentService service){return service!=null&&service.pending!=null?GoalControlState.Mode.QUESTION:service==null?GoalControlState.Mode.IDLE:GoalControlState.mode(service.running,service.paused,service.limitReached);}
 private static void enable(View view,boolean enabled){view.setEnabled(enabled);view.setAlpha(enabled?1f:.3f);}
}
