# Збирає LinkUp-Setup-<версія>.exe у target\installer. Версію бере з UpdateService.CURRENT_VERSION.
#   .\build.ps1 -Stub <setup-stub.exe або попередній LinkUp-Setup-*.exe>
param(
    [Parameter(Mandatory)][string]$Stub,
    [string]$Jdk = 'C:\Program Files\Java\jdk-23',
    [string]$Runtime = "$env:USERPROFILE\.jdks\openjdk-23.0.2"
)
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$app = Split-Path $here
$out = "$app\target\installer"
$root = "$out\root"
$env:JAVA_HOME = $Jdk
$version = [regex]::Match((Get-Content "$app\src\main\java\edu\linkup\utils\UpdateService.java" -Raw), 'CURRENT_VERSION = "([^"]+)"').Groups[1].Value
if (-not $version) { throw 'CURRENT_VERSION?' }

function Invoke-Step([scriptblock]$Run) { & $Run; if ($LASTEXITCODE) { throw "Крок не вдався: $Run" } }

if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force "$root\app", "$root\runtime" | Out-Null
Push-Location $app
try {
    if (Test-Path target\classes) { Remove-Item target\classes -Recurse -Force }   # без залишків видалених класів
    Invoke-Step { .\mvnw.cmd -q -o compile }
    Invoke-Step { .\mvnw.cmd -q -o dependency:build-classpath '-DincludeScope=runtime' "-Dmdep.outputFile=$out\cp.txt" }
} finally { Pop-Location }
Invoke-Step { & "$Jdk\bin\java.exe" '-Dfile.encoding=UTF-8' "$here\FatJar.java" "$app\target\classes" "$out\cp.txt" "$root\app\LinkUp.jar" }

# Власна Java: без засобів розробника
Copy-Item "$Runtime\*" "$root\runtime" -Recurse -Exclude jmods, include
Get-ChildItem "$root\runtime\bin\*.exe" | Where-Object Name -notin 'java.exe', 'javaw.exe', 'keytool.exe' | Remove-Item
Remove-Item "$root\runtime\lib\src.zip", "$root\runtime\lib\ct.sym" -ErrorAction SilentlyContinue
Copy-Item "$root\runtime\bin\javaw.exe" "$root\runtime\bin\LinkUp.exe"
Copy-Item "$here\LinkUp.ico" "$root\LinkUp.ico"
Invoke-Step { node "$here\pack.mjs" $Stub $root $version "$out\LinkUp-Setup-$version.exe" }
Get-FileHash "$out\LinkUp-Setup-$version.exe", "$root\app\LinkUp.jar" -Algorithm SHA256 | Format-List Path, Hash
