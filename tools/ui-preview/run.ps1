param([string]$JavaBin = '')
$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
if (-not $JavaBin) {
    $JavaBin = Split-Path (Get-Command javac.exe -ErrorAction Stop).Source
}
Push-Location $taskRoot
try {
    $taskSources = @(Get-ChildItem -LiteralPath $PSScriptRoot -Recurse -Filter '*.java' | ForEach-Object FullName)
    & (Join-Path $JavaBin 'javac.exe') -encoding UTF-8 --release 21 -d build/tmp/graph-ui-preview @taskSources src/main/java/cn/howxu/kubejshandcopy/RecipeGraphView.java
    if ($LASTEXITCODE -ne 0) { throw 'UI preview compilation failed.' }
    & (Join-Path $JavaBin 'java.exe') '-Djava.awt.headless=true' -classpath build/tmp/graph-ui-preview cn.howxu.kubejshandcopy.GraphUiPreview
    if ($LASTEXITCODE -ne 0) { throw 'UI preview checks failed.' }
} finally {
    Pop-Location
}
