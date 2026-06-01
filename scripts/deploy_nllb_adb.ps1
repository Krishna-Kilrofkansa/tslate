# Push NLLB CT2 model and Whisper to a connected Android device (debug build).
$ErrorActionPreference = "Stop"

function Get-AdbPath {
    if ($env:ADB) { return $env:ADB }
    $candidates = @(
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
        "$env:USERPROFILE\AppData\Local\Android\Sdk\platform-tools\adb.exe"
    )
    foreach ($p in $candidates) {
        if (Test-Path $p) { return $p }
    }
    return "adb"
}

$Adb = Get-AdbPath

$Root = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $Root "models"))) {
    $Root = "c:\projects\tslate"
}

$Pkg = "com.tslate.app"
$ModelLocal = Join-Path $Root "models\nllb-600m-ct2-int8"
$ModelRemote = "/data/data/$Pkg/files/nllb-600m-ct2-int8"

if (-not (Test-Path (Join-Path $ModelLocal "model.bin"))) {
    Write-Error "Missing model. Run: .\translation-env\Scripts\python.exe scripts\download_nllb_model.py"
}

Write-Host "Using ADB: $Adb"
& $Adb devices

$TmpRemote = "/data/local/tmp/nllb-600m-ct2-int8"

Write-Host "Pushing NLLB model (~600MB) to staging..."
& $Adb shell "rm -rf $TmpRemote && mkdir -p $TmpRemote"
& $Adb push "$ModelLocal/." "$TmpRemote/"

Write-Host "Removing legacy IndicTrans2 files from device (if present)..."
& $Adb shell "run-as $Pkg rm -f files/model.bin files/model.SRC files/model.TGT files/config.json files/source_vocabulary.json files/target_vocabulary.json"
& $Adb shell "run-as $Pkg rm -rf files/indictrans2_ct2"

Write-Host "Copying into app private storage (run-as)..."
& $Adb shell "run-as $Pkg mkdir -p files/nllb-600m-ct2-int8"
& $Adb shell "run-as $Pkg sh -c 'cp -r $TmpRemote/* files/nllb-600m-ct2-int8/'"

$Whisper = Join-Path $Root "models\ggml-tiny.bin"
if (Test-Path $Whisper) {
    Write-Host "Pushing Whisper via staging..."
    & $Adb push $Whisper "/data/local/tmp/ggml-tiny.bin"
    & $Adb shell "run-as $Pkg cp /data/local/tmp/ggml-tiny.bin files/ggml-tiny.bin"
} else {
    Write-Host "Skip Whisper: not found at $Whisper (put ggml-tiny.bin there to deploy STT)"
}

Write-Host "Verifying..."
& $Adb shell "run-as $Pkg ls -la files/nllb-600m-ct2-int8"

Write-Host "Done. Install/run the app and test tap-to-speak."
