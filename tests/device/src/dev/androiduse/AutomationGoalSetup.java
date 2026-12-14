package dev.androiduse;

import android.app.Instrumentation;
import android.os.Bundle;
import org.json.JSONObject;

/** Explicit opt-in demo setup/restore; preserves the user's saved Goal in encrypted storage. */
public final class AutomationGoalSetup extends Instrumentation {
 boolean restore,vision;
 public void onCreate(Bundle options){super.onCreate(options);vision="true".equals(options.getString("vision"));restore="true".equals(options.getString("restore"));start();}
 public void onStart(){Bundle result=new Bundle();int code=-1;try{
  SecureStore saved=new SecureStore(getTargetContext(),"test-saved-goal.enc");
  if(restore){JSONObject record=saved.read();if(record!=null){GoalSettings.goal(getTargetContext(),record.getString("goal"));saved.clear();}}
  else{if(saved.read()!=null)throw new IllegalStateException("Restore the previous demo first");saved.write(new JSONObject().put("goal",GoalSettings.goal(getTargetContext())));
   GoalSettings.goal(getTargetContext(),vision?"On the offline test screen (dev.androiduse.tests) use inspect_screen to read the number drawn in the circle, then use ask_user to ask me which number to add. After I reply, compute the sum. Use a short guarded macro to fill Result and tap Verify. Finish only when PASS is visible. Only interact with this test screen. No other apps, files or communications.":"In the offline Starlark + macro test screen (dev.androiduse.tests), use run_code to define main() in Starlark to calculate the sum of squares from 1 through 100. Use ui.fill(\"Result\", str(total)) and ui.tap(\"Verify\") to generate the guarded macro from that code. Verify the screen shows PASS: 338350 and then finish. Use exact visible labels for ui targets. Only interact with this test screen; no other apps, communications, file access or network actions are authorized. Do not control anautomat's own UI or floating button.");}
  if(!GoalSettings.prefs(getTargetContext()).edit().putString("goal",GoalSettings.goal(getTargetContext())).commit())throw new IllegalStateException("Could not persist test Goal");
  result.putString("stream",restore?"PASS: Original Goal restored\n":"PASS: Offline Starlark/macro test Goal configured\n");
 }catch(Exception e){code=1;result.putString("stream","FAIL: "+e.getClass().getSimpleName()+"\n");}finish(code,result);}
}
