package dev.androiduse;

import android.app.Instrumentation;
import android.os.Bundle;
import org.json.JSONObject;

/** Explicit opt-in demo setup/restore; preserves the user's saved Goal in encrypted storage. */
public final class AutomationGoalSetup extends Instrumentation {
 boolean restore,vision,overlay,translation;
 public void onCreate(Bundle options){super.onCreate(options);vision="true".equals(options.getString("vision"));overlay="true".equals(options.getString("overlay"));translation="true".equals(options.getString("translation"));restore="true".equals(options.getString("restore"));start();}
 public void onStart(){Bundle result=new Bundle();int code=-1;try{
  SecureStore saved=new SecureStore(getTargetContext(),"test-saved-goal.enc");
  if(restore){JSONObject record=saved.read();if(record!=null){GoalSettings.goal(getTargetContext(),record.getString("goal"));saved.clear();}}
  else{if(saved.read()!=null)throw new IllegalStateException("Restore the previous demo first");saved.write(new JSONObject().put("goal",GoalSettings.goal(getTargetContext())));
   GoalSettings.goal(getTargetContext(),vision?"On the offline test screen (dev.androiduse.tests) use inspect_screen to read the number drawn in the circle, then use ask_user to ask me which number to add. After I reply, compute the sum. Use a short guarded macro to fill Result and tap Verify. Finish only when PASS is visible. Only interact with this test screen. No other apps, files or communications.":"In the offline Starlark + macro test screen (dev.androiduse.tests), use run_code to define main() in Starlark to calculate the sum of squares from 1 through 100. Use ui.fill(\"Result\", str(total)) and ui.tap(\"Verify\") to generate the guarded macro from that code. Verify the screen shows PASS: 338350 and then finish. Use exact visible labels for ui targets. Only interact with this test screen; no other apps, communications, file access or network actions are authorized. Do not control anautomat's own UI or floating button.");}
  if(!restore&&overlay)GoalSettings.goal(getTargetContext(),"Use show_overlay on this offline test app only. Build an interactive transparent page. Place a white-on-black pill anchor labeled Check at bottom center, 15% from bottom, binding anautomat:1 to a single tap at the center of the underlying Verify button. Include a compact local video player with controls and /media at 53% from the top, centered, width 60vw, height 20vh, plus an audio player with controls and /media at 74% from the top. Keep the rest transparent. No other actions. Do not select files.");
  if(!restore&&translation)GoalSettings.goal(getTargetContext(),"Use show_overlay to show a pass-through Japanese translation of the visible instruction on this test app. Place the translation in a compact dark rounded caption over the English instruction, with white text. Keep the page transparent elsewhere. No controls or other actions.");
  if(!GoalSettings.prefs(getTargetContext()).edit().putString("goal",GoalSettings.goal(getTargetContext())).commit())throw new IllegalStateException("Could not persist test Goal");
  result.putString("stream",restore?"PASS: Original Goal restored\n":"PASS: Offline fixture Goal configured\n");
 }catch(Exception e){code=1;result.putString("stream","FAIL: "+e.getClass().getSimpleName()+"\n");}finish(code,result);}
}
