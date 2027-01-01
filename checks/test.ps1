param([string]$Platform="$env:ANDROID_HOME\platforms\android-35\android.jar",
      [string]$DepsDir="$PSScriptRoot\..\work\deps")
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot\.."
New-Item -ItemType Directory -Force work\tests | Out-Null
$build=Get-Content work\buildpath.txt -Raw
$deps=(Resolve-Path $DepsDir).Path
foreach($aar in (Get-ChildItem $deps -Filter *.aar)){
    $out=Join-Path $deps ($aar.BaseName+'.jar')
    if(!(Test-Path $out)){
        $z=[IO.Compression.ZipFile]::OpenRead($aar.FullName)
        try{[IO.Compression.ZipFileExtensions]::ExtractToFile($z.GetEntry('classes.jar'),$out)}finally{$z.Dispose()}
    }
}
$cp="$build\classes;$deps\android-all-instrumented-15-robolectric-12650502-i7.jar;$deps\*"
javac -proc:none -encoding UTF-8 -cp "$Platform;$cp" -d work\tests checks\Check.java checks\AppTest.java
if($LASTEXITCODE){throw 'tests compile'}
java "-Drobolectric.offline=true" "-Drobolectric.dependency.dir=$deps" -cp "$cp;work\tests" org.junit.runner.JUnitCore cn.ssqtongbao.reminder.AppTest
if($LASTEXITCODE){throw 'tests failed'}
