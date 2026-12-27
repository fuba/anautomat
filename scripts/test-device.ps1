param([string]$Serial='emulator-5556',[switch]$MonitorTrial,[switch]$GameTrials,[switch]$ProjectionTrial,[switch]$MotionTrial,[switch]$AutomationOnly,[switch]$ReversePixels,[switch]$LivePixels,[switch]$LiveThroughput,[switch]$LiveLoop,[switch]$LiveTerra,[switch]$LiveChoice,[switch]$LiveReact,[switch]$SequentialSurvey,[switch]$BoundDispatch,[switch]$OfflineDispatch,[switch]$LiveDispatch,[switch]$OfflineSurvey,[switch]$LiveSurvey,[switch]$OfflineLaunch,[switch]$LiveDisplay,[switch]$LiveForm,[switch]$CompareTransport,[switch]$PrepareGoal,[switch]$PrepareVisionGoal,[switch]$PrepareOverlayGoal,[switch]$PrepareTranslationGoal,[switch]$RestoreGoal)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
. "$PSScriptRoot/environment.ps1"
$bt="$sdk\build-tools\36.0.0"
$env:JAVA_HOME=$jdk
$env:PATH="$jdk\bin;$env:PATH"
function Run([string]$tool,[string[]]$arguments){& $tool @arguments;if($LASTEXITCODE -ne 0){throw "$tool failed"}}
Set-Location $root
$appClasses=(Get-Content build/current-classes.txt -Raw).Trim()
$testCompile=Join-Path $root ('build/device-tests/run-'+[Guid]::NewGuid().ToString('N'))
$testClasses=Join-Path $testCompile 'classes';$testDex=Join-Path $testCompile 'dex'
New-Item -ItemType Directory -Force $testClasses,$testDex | Out-Null
$assetArgs=@('-A','tests/benchmark');if(Test-Path build/update-test-assets){$assetArgs+=@('-A','build/update-test-assets')}
Run "$bt\aapt2.exe" (@('link','-o','build/device-tests/base.apk','--manifest','tests/device/AndroidManifest.xml','-I',"$sdk/platforms/android-36/android.jar")+$assetArgs)
Run "$jdk\bin\javac.exe" @('-encoding','UTF-8','-source','11','-target','11','-cp',"$sdk/platforms/android-36/android.jar;$appClasses",'-d',$testClasses,'tests/device/src/dev/androiduse/DeviceTests.java','tests/device/src/dev/androiduse/WorkspaceDeviceTests.java','tests/device/src/dev/androiduse/AutomationDeviceTests.java','tests/device/src/dev/androiduse/AutomationFixture.java','tests/device/src/dev/androiduse/AutomationGoalSetup.java','tests/device/src/dev/androiduse/GameTrials.java','tests/device/src/dev/androiduse/UiTargetTests.java')
Run "$jdk\bin\jar.exe" @('cf','build/device-tests/classes.jar','-C',$testClasses,'.')
Run "$bt\d8.bat" @('--lib',"$sdk/platforms/android-36/android.jar",'--min-api','30','--output',$testDex,'build/device-tests/classes.jar')
Run "$jdk\bin\jar.exe" @('uf','build/device-tests/base.apk','-C',$testDex,'classes.dex')
Run "$bt\zipalign.exe" @('-f','4','build/device-tests/base.apk','build/device-tests/aligned.apk')
Run "$bt\apksigner.bat" @('sign','--ks','build/debug.keystore','--ks-pass','pass:android','--out','build/device-tests/tests.apk','build/device-tests/aligned.apk')
Run "$sdk\platform-tools\adb.exe" @('-s',$Serial,'install','-r','build/device-tests/tests.apk')
if($MonitorTrial){
 if((& "$sdk/platform-tools/adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 $output=& "$sdk/platform-tools/adb.exe" -s $Serial shell am instrument -w -e monitor true dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch 'PASS: monitor'){throw 'Monitor trial failed'}
 return
}
if($GameTrials){
 $output=& "$sdk/platform-tools/adb.exe" -s $Serial shell am instrument -w -e trials true dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch 'PASS: game trials'){throw 'Game trials failed'}
 return
}
if($LivePixels -or $ReversePixels){
 if((& "$sdk\platform-tools\adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e pixels true -e reverse $ReversePixels.ToString().ToLower() dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch 'Live pixels verified'){throw 'Live pixel benchmark failed'}
 return
}
if($LiveChoice -or $LiveTerra -or $LiveLoop -or $LiveThroughput){
 if((& "$sdk\platform-tools\adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e choice true -e throughput $LiveThroughput.ToString().ToLower() -e loop $LiveLoop.ToString().ToLower() -e terra $LiveTerra.ToString().ToLower() dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch 'Live choice verified'){throw 'Live choice benchmark failed'}
 return
}
if($LiveReact){
 if((& "$sdk\platform-tools\adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e react true dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch 'Live branch plan ms='){throw 'Live branch benchmark failed'}
 return
}
if($LiveDispatch -or $OfflineDispatch -or $BoundDispatch -or $ProjectionTrial -or $MotionTrial){
 if((& "$sdk\platform-tools\adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 if($BoundDispatch -or $ProjectionTrial -or $MotionTrial){
  $adb="$sdk\platform-tools\adb.exe"
  $service='dev.androiduse/dev.androiduse.AgentService'
  function Restore-TestAccessibility {
   if((& $adb -s $Serial shell settings get secure enabled_accessibility_services).Trim() -ne $service){throw 'Enable only anautomat on the dedicated emulator'}
   if(!(& $adb -s $Serial shell dumpsys accessibility | Select-String 'Bound services:.*anautomat')){
    try{
     & $adb -s $Serial shell settings delete secure enabled_accessibility_services | Out-Null
     Start-Sleep -Milliseconds 500
    }finally{
     & $adb -s $Serial shell settings put secure enabled_accessibility_services $service
     & $adb -s $Serial shell settings put secure accessibility_enabled 1
    }
   }
  }
  # Instrumentation restarts the target process, leaving the test service marked crashed.
  $log=New-TemporaryFile
  try{
   $extra=if($MotionTrial){"-e projection true -e offline true"}elseif($ProjectionTrial){"-e projection true"}else{"-e dispatch true -e offline true -e bound true"}
   $test=Start-Process -FilePath $adb -ArgumentList "-s $Serial shell am instrument -w $extra dev.androiduse.tests/dev.androiduse.UiTargetTests" -WindowStyle Hidden -PassThru -RedirectStandardOutput $log.FullName
   Start-Sleep -Milliseconds 2100
   Restore-TestAccessibility
   if(!$test.WaitForExit(160000)){throw 'Dispatch timed out'}
   $output=Get-Content -LiteralPath $log.FullName
   if($test.ExitCode -ne 0){throw 'Instrumentation failed'}
  }finally{
   if(!$test -or $test.HasExited){Remove-Item -LiteralPath $log.FullName}
   Restore-TestAccessibility
  }
 }else{
  $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e dispatch true -e offline $OfflineDispatch.ToString().ToLower() dev.androiduse.tests/dev.androiduse.UiTargetTests
 }
 $output
 $expected=if($MotionTrial){"Motion verified"}elseif($ProjectionTrial){'Projection verified'}else{'Dispatch verified'}
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch $expected){throw 'Dispatch failed'}
 return
}
if($LiveSurvey -or $SequentialSurvey -or $OfflineSurvey){
 if((& "$sdk\platform-tools\adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e survey true -e offline $OfflineSurvey.ToString().ToLower() -e sequential $SequentialSurvey.ToString().ToLower() dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch 'Survey verified'){throw 'Live survey failed'}
 return
}
if($LiveDisplay -or $OfflineLaunch){
 if((& "$sdk\platform-tools\adb.exe" -s $Serial emu avd name)[0].Trim() -ne 'AndroidUse_Test'){throw 'Dedicated emulator required'}
 $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e display true -e offline $OfflineLaunch.ToString().ToLower() dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 $expected=if($OfflineLaunch){'Launch path verified'}else{'Live display verified'}
 if($LASTEXITCODE -ne 0 -or ($output -join ' ') -notmatch $expected){throw 'Display benchmark failed'}
 return
}
if($LiveForm -or $CompareTransport){
 $output=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e live true -e compare $CompareTransport.ToString().ToLower() dev.androiduse.tests/dev.androiduse.UiTargetTests
 $output
 if($LASTEXITCODE -ne 0 -or ($output -join "`n") -notmatch 'Live .* total=[0-9]+'){throw 'Live form benchmark failed'}
 return
}
if($PrepareGoal -or $PrepareVisionGoal -or $PrepareOverlayGoal -or $PrepareTranslationGoal -or $RestoreGoal){
 & "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w -e overlay $PrepareOverlayGoal.ToString().ToLower() -e translation $PrepareTranslationGoal.ToString().ToLower() -e vision $PrepareVisionGoal.ToString().ToLower() -e restore $RestoreGoal.ToString().ToLower() dev.androiduse.tests/dev.androiduse.AutomationGoalSetup
 if($LASTEXITCODE -ne 0){throw 'Goal setup failed'}
 return
}
if(!$AutomationOnly){
 $testOutput=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w dev.androiduse.tests/dev.androiduse.DeviceTests
 $testOutput
 if ($LASTEXITCODE -ne 0 -or ($testOutput -join "`n") -notmatch 'PASS: Android Keystore') { throw 'Device tests failed' }
}
$targetOutput=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w dev.androiduse.tests/dev.androiduse.UiTargetTests
$targetOutput
if($LASTEXITCODE -ne 0 -or ($targetOutput -join "`n") -notmatch 'PASS: exact labels'){throw 'UI target device tests failed'}
$automationOutput=& "$sdk\platform-tools\adb.exe" -s $Serial shell am instrument -w dev.androiduse.tests/dev.androiduse.AutomationDeviceTests
$automationOutput
if ($LASTEXITCODE -ne 0 -or ($automationOutput -join "`n") -notmatch 'PASS: isolated UID') { throw 'Automation device tests failed' }
