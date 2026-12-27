$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
. "$PSScriptRoot/environment.ps1"
Set-Location $root
. "$PSScriptRoot/version.ps1"
foreach ($case in @{'1.6.1'=1006001; '1.7.0-beta.1'=1006901; '1.7.0-beta.99'=1006999; '1.7.0'=1007000; '2.0.0-beta.1'=1999901}.GetEnumerator()) {
 if ((Get-AnautomatVersionCode $case.Key) -ne $case.Value) { throw "Unexpected version code for $($case.Key)" }
}
foreach ($bad in @('0.0.0','1.6.901','1.6.1-beta.1','1.7.0-beta.0','1.7.0-beta.01','1.7.0-beta.100','1.7.0-rc.1','1.7.0-BETA.1')) {
 try { Get-AnautomatVersionCode $bad | Out-Null } catch { continue }
 throw "Accepted invalid version $bad"
}
New-Item -ItemType Directory -Force build\test-deps,build\test-classes | Out-Null
& $python scripts/ci-security.py download --name json
if ($LASTEXITCODE -ne 0) { throw 'Verified test dependency download failed' }
Copy-Item build/tools/json.jar build/test-deps/json.jar -Force
& "$jdk\bin\javac.exe" -encoding UTF-8 -cp 'build/test-deps/json.jar' -d build\test-classes app\src\dev\androiduse\OverlayPlan.java app\src\dev\androiduse\ModelCatalog.java app\src\dev\androiduse\GameButtons.java app\src\dev\androiduse\DecisionPlan.java app\src\dev\androiduse\FrameHistory.java app\src\dev\androiduse\VisionBox.java app\src\dev\androiduse\PlannerAction.java app\src\dev\androiduse\ScreenSettle.java app\src\dev\androiduse\Observation.java app\src\dev\androiduse\WorkspacePolicy.java app\src\dev\androiduse\AutomationJson.java app\src\dev\androiduse\SandboxEngine.java app\src\dev\androiduse\MacroPlan.java app\src\dev\androiduse\MacroExecution.java app\src\dev\androiduse\UpdatePolicy.java app\src\dev\androiduse\TickerState.java app\src\dev\androiduse\GoalControlState.java app\src\dev\androiduse\AuthReturnPage.java app\src\dev\androiduse\InferenceRetry.java app\src\dev\androiduse\OpenAiHttp.java app\src\dev\androiduse\Protocol.java app\src\dev\androiduse\UsageMeter.java app\src\dev\androiduse\StepBudget.java app\src\dev\androiduse\LogFormat.java tests\ProtocolTest.java tests\AutomationTest.java
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& "$jdk\bin\java.exe" -cp 'build/test-classes;build/test-deps/json.jar' dev.androiduse.ProtocolTest
if ($LASTEXITCODE -ne 0) { throw 'Protocol tests failed' }

& "$jdk\bin\java.exe" -Xmx128m -cp 'build/test-classes;build/test-deps/json.jar' dev.androiduse.AutomationTest
if ($LASTEXITCODE -ne 0) { throw 'Automation security tests failed' }

& "$PSScriptRoot/test-starlark.ps1"
