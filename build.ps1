param(
    [Parameter(Mandatory = $true)]
    [string[]]$Jars
)

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$build = Join-Path $root 'build\classes'
$dist = Join-Path $root 'dist'

foreach ($jar in $Jars) {
    if (-not (Test-Path -LiteralPath $jar)) {
        throw "JAR nicht gefunden: $jar"
    }
}

$cp = ($Jars -join [IO.Path]::PathSeparator)

if (Test-Path -LiteralPath $build) {
    Remove-Item -LiteralPath $build -Recurse -Force
}

New-Item -ItemType Directory -Force -Path $build | Out-Null
New-Item -ItemType Directory -Force -Path $dist | Out-Null

$sources = Get-ChildItem -LiteralPath (Join-Path $root 'src\main\java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
$sourcesFile = Join-Path $root 'build\sources.txt'
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $sourcesFile) | Out-Null
$sources | Set-Content -LiteralPath $sourcesFile -Encoding UTF8

& javac --release 21 -cp $cp -d $build "@$sourcesFile"
if ($LASTEXITCODE -ne 0) {
    throw "javac fehlgeschlagen"
}

Copy-Item -Path (Join-Path $root 'src\main\resources\*') -Destination $build -Recurse -Force
& jar --create --file (Join-Path $dist 'InfiniteDamage.jar') -C $build .
if ($LASTEXITCODE -ne 0) {
    throw "jar fehlgeschlagen"
}

Write-Host "Gebaut: $(Join-Path $dist 'InfiniteDamage.jar')"
