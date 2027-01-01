$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot\.."
try {
    New-Item -ItemType Directory -Force work\offline | Out-Null
    javac -encoding UTF-8 -d work\offline src\Draw.java checks\Check.java
    if ($LASTEXITCODE) {throw 'Compilation failed'}
    java "-Dfixture=true" -cp work\offline cn.ssqtongbao.reminder.Check
    if ($LASTEXITCODE) {throw 'Checks failed'}
} finally {
    Pop-Location
}
