param(
 [string]$Sdk=$env:ANDROID_HOME,
 [string]$Jdk=$env:JAVA_HOME,
 [string]$Out=(Join-Path $PSScriptRoot '..\build'),
 [string]$Keys=(Join-Path $PSScriptRoot '..\signature'),
 [switch]$QA,
 [switch]$Test
)
$ErrorActionPreference='Stop'
function Invoke-BuildTool([string]$Tool, [string[]]$Params) {
    & $Tool @Params
    if($LASTEXITCODE -ne 0){throw "Échec de $Tool ($LASTEXITCODE)"}
}
$Out=[IO.Path]::GetFullPath($Out)
$Keys=[IO.Path]::GetFullPath($Keys)
$Build=Join-Path $Out ('intermediate-'+[guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory -Force -Path $Build,"$Build\gen","$Build\classes","$Build\dex",$Keys | Out-Null
$BT="$Sdk\build-tools\36.0.0"
$Android="$Sdk\platforms\android-36\android.jar"
$Bin="$Jdk\bin"
$src="$PSScriptRoot\src\fr\slipi\app"
if($Test){
    Invoke-BuildTool "$Bin\javac.exe" @('--release','11','-encoding','UTF-8','-d',"$Build\checks","$src\Model.java","$src\Sound.java","$PSScriptRoot\tests\Checks.java")
    Invoke-BuildTool "$Bin\java.exe" @('-cp',"$Build\checks",'fr.slipi.app.Checks')
}
$manifest="$PSScriptRoot\AndroidManifest.xml"
$files=@(Get-ChildItem "$PSScriptRoot\src" -Recurse -Filter '*.java' | ForEach-Object {$_.FullName})
$qaArgs=@()
$dest="$Out\Slipi.apk"
if($QA){
    $dest="$Out\Slipi-qa.apk"
    $xml=(Get-Content -Raw -Encoding utf8 -LiteralPath $manifest).Replace('<application ','<application android:debuggable="true" ').Replace('android:label="Slipi"','android:label="Slipi QA"').Replace('</manifest>','<instrumentation android:name="fr.slipi.app.QA" android:targetPackage="fr.slipi.qa"/></manifest>')
    $manifest="$Build\QA.xml"
    [IO.File]::WriteAllText($manifest,$xml)
    $files+="$PSScriptRoot\tests\QA.java"
    # Show the configured state for layout checks without granting microphone access.
    $files=@($files | Where-Object { $_ -ne "$src\Main.java" })
    $preview=(Get-Content -Raw -Encoding utf8 -LiteralPath "$src\Main.java").Replace('boolean ready=Listen.armed&&permitted();','boolean ready=!history.isEmpty();')
    [IO.File]::WriteAllText("$Build\Main.java",$preview)
    $files+="$Build\Main.java"
    # Same exact-alarm dispatch as production. No sound, vibration or lock-screen takeover.
    $files=@($files | Where-Object { $_ -ne "$src\Ring.java" })
    $silent=(Get-Content -Raw -Encoding utf8 -LiteralPath "$src\Ring.java").Replace('sound();','QA.markAlarm(this);').Replace('.setFullScreenIntent(screen,true)','')
    [IO.File]::WriteAllText("$Build\Ring.java",$silent)
    $files+="$Build\Ring.java"
    $qaArgs=@('--rename-manifest-package','fr.slipi.qa')
    $qaSounds=Join-Path $PSScriptRoot '..\qaAssets'
    if(Test-Path $qaSounds){$qaArgs+=@('-A',$qaSounds)}
}
Invoke-BuildTool "$BT\aapt2.exe" @('compile','--dir',"$PSScriptRoot\res",'-o',"$Build\resources.zip")
Invoke-BuildTool "$BT\aapt2.exe" (@('link','-o',"$Build\app.apk",'-I',$Android,'--manifest',$manifest,'--java',"$Build\gen",'-A',"$PSScriptRoot\assets",'-0','tflite','-0','wav','--auto-add-overlay')+$qaArgs+@("$Build\resources.zip"))
$files+=@(Get-ChildItem "$Build\gen" -Recurse -Filter '*.java' | ForEach-Object {$_.FullName})
$api="$PSScriptRoot\libs\api.jar"
$runtime="$PSScriptRoot\libs\litert.jar"
Invoke-BuildTool "$Bin\javac.exe" (@('--release','11','-encoding','UTF-8','-cp',"$Android;$api;$runtime",'-d',"$Build\classes")+$files)
Invoke-BuildTool "$Bin\jar.exe" @('cf',"$Build\app.jar",'-C',"$Build\classes",'.')
Invoke-BuildTool "$Bin\java.exe" @('-cp',"$BT\lib\d8.jar",'com.android.tools.r8.D8','--min-api','28','--release','--lib',$Android,'--output',"$Build\dex","$Build\app.jar",$api,$runtime)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::Open("$Build\app.apk",'Update')
try{
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$Build\dex\classes.dex",'classes.dex','NoCompression')|Out-Null
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$PSScriptRoot\libs\arm64-v8a\libtensorflowlite_jni.so",'lib/arm64-v8a/libtensorflowlite_jni.so','NoCompression')|Out-Null
} finally {$zip.Dispose()}
Invoke-BuildTool "$BT\zipalign.exe" @('-P','16','-f','4',"$Build\app.apk","$Build\aligned.apk")
$key="$Keys\slipi.p12"
$pw="$Keys\slipi.pwd"
if(!(Test-Path -LiteralPath $key)){
    if(Test-Path -LiteralPath $pw){throw "Conserve le mot de passe existant et restaure le trousseau associé."}
    $rand=[byte[]]::new(32)
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($rand)
    [IO.File]::WriteAllText($pw,[Convert]::ToBase64String($rand))
    Invoke-BuildTool "$Bin\keytool.exe" @('-genkeypair','-keystore',$key,'-storetype','PKCS12','-storepass:file',$pw,'-alias','slipi','-keyalg','RSA','-keysize','3072','-validity','12000','-dname','CN=Slipi Personnel')
}
Invoke-BuildTool "$Bin\java.exe" @('-jar',"$BT\lib\apksigner.jar",'sign','--ks',$key,'--ks-key-alias','slipi','--ks-pass',"file:$pw",'--v4-signing-enabled','false','--out',$dest,"$Build\aligned.apk")
Invoke-BuildTool "$Bin\java.exe" @('-jar',"$BT\lib\apksigner.jar",'verify','--verbose',$dest)
Write-Output $dest
