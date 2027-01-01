param([string]$Tools="$env:ANDROID_HOME\build-tools\35.0.0",
      [string]$Platform="$env:ANDROID_HOME\platforms\android-35\android.jar")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
function Invoke-BuildTool([string]$exe, [string[]]$parameters) {
    & $exe @parameters
    if ($LASTEXITCODE -ne 0) {throw "$exe failed ($LASTEXITCODE)"}
}
if(!(Test-Path $Platform) -or !(Test-Path "$Tools\aapt2.exe")) {throw 'Provide -Tools and -Platform (Android build tools 35.0.0 and platform android-35/android.jar)'}
$work=Join-Path $PSScriptRoot ('work\build-'+[guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory -Force "$work\gen","$work\classes","$work\dex","release" | Out-Null
Invoke-BuildTool "$Tools\aapt2.exe" @('compile','--dir','res','-o',"$work\res.zip")
Invoke-BuildTool "$Tools\aapt2.exe" @('link','-I',$Platform,'--manifest','AndroidManifest.xml','--java',"$work\gen",'-o',"$work\base.apk","$work\res.zip")
$files=(Get-ChildItem src,"$work\gen" -Filter '*.java' -Recurse).FullName
Invoke-BuildTool 'javac' (@('-encoding','UTF-8','-source','8','-target','8','-bootclasspath',"$Platform;$Tools\core-lambda-stubs.jar",'-d',"$work\classes")+$files)
Invoke-BuildTool 'jar' @('cf',"$work\app.jar",'-C',"$work\classes",'.')
Invoke-BuildTool 'java' @('-cp',"$Tools\lib\d8.jar",'com.android.tools.r8.D8','--release','--min-api','23','--lib',$Platform,'--output',"$work\dex","$work\app.jar")
Invoke-BuildTool 'jar' @('uf',"$work\base.apk",'-C',"$work\dex",'classes.dex')
Invoke-BuildTool "$Tools\zipalign.exe" @('-f','4',"$work\base.apk","$work\aligned.apk")
$key="$PSScriptRoot\signing"

if(!(Test-Path $key)){
    New-Item -ItemType Directory $key | Out-Null
    $sid=[System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    Invoke-BuildTool 'icacls.exe' @($key,'/inheritance:r','/grant:r',"*$($sid):(OI)(CI)F")
    $random=New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($random)
    [IO.File]::WriteAllText("$key\pass.txt",[Convert]::ToBase64String($random))
}
if(!(Test-Path "$key\local.p12")){
    Invoke-BuildTool 'keytool' @('-genkeypair','-keystore',"$key\local.p12",'-storetype','PKCS12','-storepass:file',"$key\pass.txt",'-alias','local','-keyalg','RSA','-keysize','3072','-validity','12000','-dname','CN=SSQ Reminder Personal Build')
}
$apk="$PSScriptRoot\release\SsqReminder-1.2.0.apk"
Invoke-BuildTool 'java' @('-jar',"$Tools\lib\apksigner.jar",'sign','--ks',"$key\local.p12",'--ks-pass',"file:$key\pass.txt",'--v4-signing-enabled','false','--out',$apk,"$work\aligned.apk")
Invoke-BuildTool 'java' @('-jar',"$Tools\lib\apksigner.jar",'verify','--verbose','--print-certs',$apk)
Invoke-BuildTool "$Tools\zipalign.exe" @('-c','4',$apk)
Invoke-BuildTool "$Tools\aapt2.exe" @('dump','badging',$apk)
[IO.File]::WriteAllText("$PSScriptRoot\work\buildpath.txt",$work)
Get-FileHash $apk | Format-List
