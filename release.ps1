# Publishes a new version. Every installed app offers it the next time it is opened.
# Usage: .\release.ps1 -Version 0.3.0 -Notes "What is new, in one or two sentences"
param(
    [Parameter(Mandatory)] [ValidatePattern('^\d+\.\d+\.\d+$')] [string] $Version,
    [Parameter(Mandatory)] [string] $Notes
)
$ErrorActionPreference = 'Stop'
$repo = 'Sarthakx27/node-it'
Set-Location $PSScriptRoot

# Without the real key, installed apps would refuse the update.
if (-not (Test-Path keystore.properties)) { throw 'keystore.properties is missing' }

$gradleFile = Join-Path $PSScriptRoot 'app\build.gradle.kts'
$original = [IO.File]::ReadAllText($gradleFile)
$code = [int][regex]::Match($original, 'versionCode = (\d+)').Groups[1].Value + 1
$updated = $original -replace 'versionCode = \d+', "versionCode = $code" -replace 'versionName = "[^"]*"', "versionName = `"$Version`""
[IO.File]::WriteAllText($gradleFile, $updated)

try {
    .\gradlew.bat assembleRelease testDebugUnitTest lintDebug --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'The build or its checks failed, so nothing was published' }

    $folder = Join-Path $PSScriptRoot 'build\release'
    New-Item -ItemType Directory -Force $folder | Out-Null
    Copy-Item app\build\outputs\apk\release\app-release.apk "$folder\node-it.apk"
    $json = @{ versionCode = $code; versionName = $Version; notes = $Notes } | ConvertTo-Json
    [IO.File]::WriteAllText("$folder\update.json", $json)

    git commit -q -m "Release $Version" app/build.gradle.kts
    if ($LASTEXITCODE -ne 0) { throw 'Saving the new version number in Git failed' }
    $original = $updated
    git push -q
    if ($LASTEXITCODE -ne 0) { throw 'Uploading the code to GitHub failed' }

    gh release create "v$Version" "$folder\node-it.apk" "$folder\update.json" --repo $repo --title "Node it $Version" --notes $Notes
    if ($LASTEXITCODE -ne 0) { throw 'Publishing on GitHub failed' }
} catch {
    [IO.File]::WriteAllText($gradleFile, $original)
    throw
}
"Published $Version (build $code)"
