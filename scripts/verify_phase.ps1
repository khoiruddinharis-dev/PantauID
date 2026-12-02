param(
    [Parameter(Mandatory = $true)]
    [string]$PhaseName,
    [string]$DeviceSerial = "",
    [string]$PackageName = "com.pantau.cctv"
)

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$EvidenceDir = Join-Path $ProjectRoot "docs\evidence\$PhaseName"
New-Item -ItemType Directory -Force -Path $EvidenceDir | Out-Null

function Resolve-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    $candidates = @(
        "$env:USERPROFILE\.jdks\jbr-21.0.11",
        "C:\Program Files\Android\Android Studio\jbr"
    )
    foreach ($candidate in $candidates) {
        if (Test-Path (Join-Path $candidate "bin\java.exe")) {
            return $candidate
        }
    }
    throw "JAVA_HOME not found. Install JDK 17/21 or set JAVA_HOME."
}

function Resolve-AdbPath {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $sdkCandidates = @(
        $env:ANDROID_HOME,
        $env:ANDROID_SDK_ROOT,
        "$env:LOCALAPPDATA\Android\Sdk"
    ) | Where-Object { $_ }

    foreach ($sdk in $sdkCandidates) {
        $adbExe = Join-Path $sdk "platform-tools\adb.exe"
        if (Test-Path $adbExe) { return $adbExe }
    }
    throw "adb.exe not found. Ensure Android SDK platform-tools is installed."
}

function Invoke-Adb {
    param(
        [string]$AdbPath,
        [string]$Serial,
        [string[]]$Arguments,
        [switch]$AllowNonZero
    )
    $fullArgs = if ($Serial) { @("-s", $Serial) + $Arguments } else { $Arguments }
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = & $AdbPath @fullArgs 2>&1 | ForEach-Object { "$_" }
        $code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $prevPref
    }
    if (-not $AllowNonZero -and $code -ne 0) {
        throw "adb $($fullArgs -join ' ') failed with exit code $code`:`n$($output -join "`n")"
    }
    return [PSCustomObject]@{ ExitCode = $code; Output = $output }
}

function Test-PackageInstalled {
    param(
        [string]$AdbPath,
        [string]$Serial,
        [string]$Package
    )
    $res = Invoke-Adb -AdbPath $AdbPath -Serial $Serial -Arguments @("shell", "pm", "path", $Package) -AllowNonZero
    $joined = $res.Output -join ""
    return ($res.ExitCode -eq 0 -and $joined -match "package:")
}

function Invoke-AdbInstallWithPrewarm {
    param(
        [string]$AdbPath,
        [string]$Serial,
        [string]$ApkPath,
        [string]$Label
    )
    Invoke-Adb -AdbPath $AdbPath -Serial $Serial -Arguments @("shell", "input", "keyevent", "KEYCODE_WAKEUP") -AllowNonZero | Out-Null
    Invoke-Adb -AdbPath $AdbPath -Serial $Serial -Arguments @("shell", "wm", "dismiss-keyguard") -AllowNonZero | Out-Null
    Invoke-Adb -AdbPath $AdbPath -Serial $Serial -Arguments @("shell", "am", "kill-all") -AllowNonZero | Out-Null
    Invoke-Adb -AdbPath $AdbPath -Serial $Serial -Arguments @("shell", "monkey", "-p", "com.miui.securitycenter", "-c", "android.intent.category.LAUNCHER", "1") -AllowNonZero | Out-Null
    Start-Sleep -Seconds 2
    try { [console]::beep(1000, 350) } catch {}
    Write-Host ">>> SILAKAN KETUK INSTAL DI LAYAR TABLET ($Label) <<<" -ForegroundColor Cyan
    return Invoke-Adb -AdbPath $AdbPath -Serial $Serial -Arguments @("install", "--no-streaming", "-r", "-t", $ApkPath) -AllowNonZero
}

function Load-HashCache {
    param([string]$CachePath)
    $map = @{}
    if (Test-Path $CachePath) {
        try {
            $json = Get-Content -Path $CachePath -Raw -Encoding UTF8 | ConvertFrom-Json
            foreach ($prop in $json.PSObject.Properties) {
                $entry = @{}
                foreach ($sub in $prop.Value.PSObject.Properties) {
                    $entry[$sub.Name] = [string]$sub.Value
                }
                $map[$prop.Name] = $entry
            }
        }
        catch {
            Write-Warning "Failed to read hash cache ($CachePath): $($_.Exception.Message). Rebuilding cache."
        }
    }
    return $map
}

function Save-HashCache {
    param(
        [string]$CachePath,
        [hashtable]$CacheMap
    )
    $parent = Split-Path -Parent $CachePath
    if (-not (Test-Path $parent)) { New-Item -ItemType Directory -Force -Path $parent | Out-Null }
    $CacheMap | ConvertTo-Json -Depth 4 | Set-Content -Path $CachePath -Encoding UTF8
}

function Invoke-AdbScreencap {
    param(
        [string]$AdbPath,
        [string]$Serial,
        [string]$OutputPath
    )
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $AdbPath
    $psi.Arguments = "-s $Serial exec-out screencap -p"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true

    $proc = [System.Diagnostics.Process]::Start($psi)
    $ms = New-Object System.IO.MemoryStream
    $proc.StandardOutput.BaseStream.CopyTo($ms)
    $stderr = $proc.StandardError.ReadToEnd()
    $proc.WaitForExit()

    if ($proc.ExitCode -ne 0) {
        $ms.Dispose()
        throw "screencap failed (exit $($proc.ExitCode)): $stderr"
    }

    $bytes = $ms.ToArray()
    $ms.Dispose()
    if ($bytes.Length -lt 1024 -or $bytes[0] -ne 0x89 -or $bytes[1] -ne 0x50 -or $bytes[2] -ne 0x4E -or $bytes[3] -ne 0x47) {
        throw "Invalid PNG screenshot captured at $OutputPath (length=$($bytes.Length))"
    }
    $pngWidth = ([int]$bytes[16] -shl 24) -bor ([int]$bytes[17] -shl 16) -bor ([int]$bytes[18] -shl 8) -bor [int]$bytes[19]
    $pngHeight = ([int]$bytes[20] -shl 24) -bor ([int]$bytes[21] -shl 16) -bor ([int]$bytes[22] -shl 8) -bor [int]$bytes[23]
    [System.IO.File]::WriteAllBytes($OutputPath, $bytes)
    return [PSCustomObject]@{ Width = $pngWidth; Height = $pngHeight; Bytes = $bytes.Length }
}

Write-Host "=== PantauID Phase Gate Verification: $PhaseName ===" -ForegroundColor Cyan

$env:JAVA_HOME = Resolve-JavaHome
$env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
$Adb = Resolve-AdbPath
Write-Host "JAVA_HOME : $env:JAVA_HOME"
Write-Host "ADB       : $Adb"

Write-Host "`n[1/5] Checking physical Xiaomi Redmi Pad 2 ADB connection..." -ForegroundColor Yellow
$devicesRaw = & $Adb devices 2>&1
Write-Host ($devicesRaw -join "`n")

$readyDevices = @()
foreach ($line in $devicesRaw) {
    if ($line -match "^([^\s]+)\s+device$") {
        $readyDevices += $Matches[1]
    }
}

if ($readyDevices.Count -eq 0) {
    throw "No authorized Android device detected via 'adb devices'. Connect Xiaomi Redmi Pad 2 via USB/Wireless ADB and enable USB Debugging."
}

$TargetSerial = if ($DeviceSerial) {
    if ($readyDevices -notcontains $DeviceSerial) {
        throw "Specified DeviceSerial '$DeviceSerial' is not in ready 'adb devices' list."
    }
    $DeviceSerial
} else {
    $usbCandidate = $readyDevices | Where-Object { $_ -notmatch "_adb-tls-connect|_adb-tls-pairing" } | Select-Object -First 1
    if ($usbCandidate) { $usbCandidate } else { $readyDevices[0] }
}

$isEmulator = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "getprop", "ro.kernel.qemu")).Output -join "").Trim()
if ($isEmulator -eq "1") {
    throw "Physical device required (Xiaomi Redmi Pad 2), but emulator '$TargetSerial' was targeted."
}

$manufacturer = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "getprop", "ro.product.manufacturer")).Output -join "").Trim()
$model = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "getprop", "ro.product.model")).Output -join "").Trim()
$marketName = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "getprop", "ro.product.marketname")).Output -join "").Trim()
$androidVer = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "getprop", "ro.build.version.release")).Output -join "").Trim()
$sdkVer = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "getprop", "ro.build.version.sdk")).Output -join "").Trim()
$wmSize = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "size")).Output -join "").Trim()
$wmDensity = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "density")).Output -join "").Trim()

$deviceReport = @(
    "Serial       : $TargetSerial"
    "Manufacturer : $manufacturer"
    "Model        : $model"
    "MarketName   : $marketName"
    "Android      : $androidVer (SDK $sdkVer)"
    "WM Size      : $wmSize"
    "WM Density   : $wmDensity"
) -join "`n"
Write-Host $deviceReport
Set-Content -Path (Join-Path $EvidenceDir "device_info.txt") -Value $deviceReport -Encoding UTF8

if (($manufacturer -notmatch "Xiaomi|Redmi") -and ($model -notmatch "Redmi|Pad") -and ($marketName -notmatch "Redmi Pad 2")) {
    Write-Warning "Connected physical device ($manufacturer $model / $marketName) does not explicitly report Xiaomi/Redmi Pad 2."
}

Push-Location $ProjectRoot
try {
    $gradlew = Join-Path $ProjectRoot "gradlew.bat"

    Write-Host "`n[2/5] Running assembleDebug & lintDebug..." -ForegroundColor Yellow
    & $gradlew assembleDebug lintDebug
    if ($LASTEXITCODE -ne 0) { throw "assembleDebug / lintDebug failed with exit code $LASTEXITCODE" }

    Write-Host "`n[3/5] Running JVM unit tests (testDebugUnitTest)..." -ForegroundColor Yellow
    & $gradlew testDebugUnitTest
    if ($LASTEXITCODE -ne 0) { throw "testDebugUnitTest failed with exit code $LASTEXITCODE" }

    Write-Host "`n[4/5] Building APKs, checking SHA-256 install cache, and running am instrument on Redmi Pad 2..." -ForegroundColor Yellow
    & $gradlew assembleDebug assembleDebugAndroidTest
    if ($LASTEXITCODE -ne 0) { throw "assembleDebug / assembleDebugAndroidTest failed with exit code $LASTEXITCODE" }

    $appApk = Join-Path $ProjectRoot "app\build\outputs\apk\debug\app-debug.apk"
    $testApk = Join-Path $ProjectRoot "app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk"
    if (-not (Test-Path $appApk)) { throw "Debug APK not found at $appApk" }
    if (-not (Test-Path $testApk)) { throw "AndroidTest APK not found at $testApk" }

    $appSha = (Get-FileHash -Path $appApk -Algorithm SHA256).Hash
    $testSha = (Get-FileHash -Path $testApk -Algorithm SHA256).Hash
    $hashCachePath = Join-Path $ProjectRoot "app\build\.last_installed_hashes.json"
    $hashCache = Load-HashCache -CachePath $hashCachePath
    if (-not $hashCache.ContainsKey($TargetSerial)) {
        $hashCache[$TargetSerial] = @{}
    }
    $deviceCache = $hashCache[$TargetSerial]

    $appInstalled = Test-PackageInstalled -AdbPath $Adb -Serial $TargetSerial -Package $PackageName
    $testPackageName = "$PackageName.test"
    $testInstalled = Test-PackageInstalled -AdbPath $Adb -Serial $TargetSerial -Package $testPackageName

    if (-not $appInstalled -or $deviceCache["appSha256"] -ne $appSha) {
        $res = Invoke-AdbInstallWithPrewarm -AdbPath $Adb -Serial $TargetSerial -ApkPath $appApk -Label $PackageName
        Write-Host ($res.Output -join "`n")
        if ($res.ExitCode -ne 0) { throw "Failed to install $appApk (exit $($res.ExitCode))" }
        $deviceCache["appSha256"] = $appSha
        Save-HashCache -CachePath $hashCachePath -CacheMap $hashCache
    } else {
        Write-Host "Skipping $PackageName install (installed & SHA-256 unchanged: $($appSha.Substring(0,12))...)"
    }

    if (-not $testInstalled -or $deviceCache["testSha256"] -ne $testSha) {
        $res = Invoke-AdbInstallWithPrewarm -AdbPath $Adb -Serial $TargetSerial -ApkPath $testApk -Label $testPackageName
        Write-Host ($res.Output -join "`n")
        if ($res.ExitCode -ne 0) { throw "Failed to install $testApk (exit $($res.ExitCode))" }
        $deviceCache["testSha256"] = $testSha
        Save-HashCache -CachePath $hashCachePath -CacheMap $hashCache
    } else {
        Write-Host "Skipping $testPackageName install (installed & SHA-256 unchanged: $($testSha.Substring(0,12))...)"
    }

    $instrumentComponent = "$testPackageName/androidx.test.runner.AndroidJUnitRunner"
    Write-Host "Running: adb -s $TargetSerial shell am instrument -w $instrumentComponent"
    $instRes = Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "instrument", "-w", $instrumentComponent) -AllowNonZero
    $instrumentExit = $instRes.ExitCode
    $instrumentText = ($instRes.Output -join "`n")
    $instrumentPath = Join-Path $EvidenceDir "instrumented_test.txt"
    Set-Content -Path $instrumentPath -Value $instrumentText -Encoding UTF8
    Write-Host $instrumentText

    if ($instrumentExit -ne 0) {
        throw "am instrument exited with code $instrumentExit"
    }
    if ($instrumentText -match "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|INSTRUMENTATION_ABORTED") {
        throw "Instrumented tests reported failures or crash! See $instrumentPath"
    }
    if ($instrumentText -notmatch "OK \((\d+)\s+tests?\)") {
        throw "Instrumented test output did not contain 'OK (N test[s])'! See $instrumentPath"
    }
    $passedCount = [int]$Matches[1]
    if ($passedCount -le 0) {
        throw "Instrumented test count must be > 0, got $passedCount"
    }
    Write-Host "Instrumented tests PASSED: $passedCount test(s)." -ForegroundColor Green

    Write-Host "`n[5/5] Auditing runtime health, memory, and capturing Portrait/Landscape screenshots..." -ForegroundColor Yellow
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("logcat", "-c") | Out-Null
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "input", "keyevent", "KEYCODE_WAKEUP") | Out-Null
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "dismiss-keyguard") | Out-Null
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) -AllowNonZero | Out-Null

    # Portrait capture (rotation 0 on Redmi Pad 2 = 1600x2560)
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "0") | Out-Null
    $launchRes = Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity")
    Write-Host ($launchRes.Output -join "`n")
    Start-Sleep -Seconds 7

    $appPid = ((Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "pidof", $PackageName) -AllowNonZero).Output -join "").Trim()
    if (-not $appPid) {
        throw "Application process $PackageName is not running after launch!"
    }
    Write-Host "Running PID: $appPid"

    $portraitPath = Join-Path $EvidenceDir "portrait.png"
    $portraitMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $portraitPath
    Write-Host "Captured Portrait screenshot -> $portraitPath ($($portraitMeta.Width)x$($portraitMeta.Height))"
    if ($portraitMeta.Width -gt $portraitMeta.Height) {
        throw "Expected Portrait dimensions (width < height) for portrait.png, got $($portraitMeta.Width)x$($portraitMeta.Height)"
    }

    # Landscape capture (rotation 1 on Redmi Pad 2 = 2560x1600)
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null
    Start-Sleep -Seconds 2
    $landscapePath = Join-Path $EvidenceDir "landscape.png"
    $landscapeMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $landscapePath
    Write-Host "Captured Landscape screenshot -> $landscapePath ($($landscapeMeta.Width)x$($landscapeMeta.Height))"
    if ($landscapeMeta.Width -lt $landscapeMeta.Height) {
        throw "Expected Landscape dimensions (width > height) for landscape.png, got $($landscapeMeta.Width)x$($landscapeMeta.Height)"
    }

    if ($PhaseName -eq "phase-4") {
        Write-Host "Capturing Phase 4 YouTube-style player & Snapshots gallery screenshots..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_camera_id", "qa-mux-bbb") | Out-Null
        Start-Sleep -Seconds 8
        $pLandPath = Join-Path $EvidenceDir "player_landscape_twopane.png"
        $pLandMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $pLandPath
        Write-Host "Captured Player Landscape Two-Pane -> $pLandPath ($($pLandMeta.Width)x$($pLandMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "0") | Out-Null
        Start-Sleep -Seconds 3
        $pPortPath = Join-Path $EvidenceDir "player_portrait_stacked.png"
        $pPortMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $pPortPath
        Write-Host "Captured Player Portrait Stacked -> $pPortPath ($($pPortMeta.Width)x$($pPortMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "snapshots") | Out-Null
        Start-Sleep -Seconds 3
        $snapPath = Join-Path $EvidenceDir "snapshots_tab.png"
        $snapMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $snapPath
        Write-Host "Captured Snapshots Tab -> $snapPath ($($snapMeta.Width)x$($snapMeta.Height))"
    }

    if ($PhaseName -eq "phase-5") {
        Write-Host "Capturing Phase 5 Map & Corridor Route screenshots..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_screen", "map_route", "--es", "initial_preset", "preset-jogja") | Out-Null
        Start-Sleep -Seconds 6
        $mLandPath = Join-Path $EvidenceDir "map_route_landscape.png"
        $mLandMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $mLandPath
        Write-Host "Captured Map Route Landscape -> $mLandPath ($($mLandMeta.Width)x$($mLandMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "0") | Out-Null
        Start-Sleep -Seconds 3
        $mPortPath = Join-Path $EvidenceDir "map_route_portrait.png"
        $mPortMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $mPortPath
        Write-Host "Captured Map Route Portrait -> $mPortPath ($($mPortMeta.Width)x$($mPortMeta.Height))"
    }

    if ($PhaseName -eq "phase-6") {
        Write-Host "Capturing Phase 6 Settings & Home Saved Commutes screenshots..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "more") | Out-Null
        Start-Sleep -Seconds 4
        $sLandPath = Join-Path $EvidenceDir "settings_landscape.png"
        $sLandMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $sLandPath
        Write-Host "Captured Settings Landscape -> $sLandPath ($($sLandMeta.Width)x$($sLandMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "0") | Out-Null
        Start-Sleep -Seconds 3
        $sPortPath = Join-Path $EvidenceDir "settings_portrait.png"
        $sPortMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $sPortPath
        Write-Host "Captured Settings Portrait -> $sPortPath ($($sPortMeta.Width)x$($sPortMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "home") | Out-Null
        Start-Sleep -Seconds 3
        $hSavedPath = Join-Path $EvidenceDir "home_saved_commutes.png"
        $hSavedMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $hSavedPath
        Write-Host "Captured Home Saved Commutes -> $hSavedPath ($($hSavedMeta.Width)x$($hSavedMeta.Height))"
    }

    if ($PhaseName -eq "phase-7b") {
        Write-Host "Capturing Phase 7B Bogor Search, Java Toll Mode, and Toll Player Two-Pane screenshots..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "monitor", "--es", "initial_search", "bogor") | Out-Null
        Start-Sleep -Seconds 4
        $bogorPath = Join-Path $EvidenceDir "search_bogor_landscape.png"
        $bogorMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $bogorPath
        Write-Host "Captured Bogor Search Landscape -> $bogorPath ($($bogorMeta.Width)x$($bogorMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
        Start-Sleep -Milliseconds 400
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "monitor", "--es", "initial_category", "toll") | Out-Null
        Start-Sleep -Seconds 4
        $tollPath = Join-Path $EvidenceDir "java_toll_roads_landscape.png"
        $tollMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $tollPath
        Write-Host "Captured Java Toll Roads Landscape -> $tollPath ($($tollMeta.Width)x$($tollMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_camera_id", "first_toll") | Out-Null
        Start-Sleep -Seconds 6
        $tollPlayerPath = Join-Path $EvidenceDir "java_toll_player_twopane.png"
        $tollPlayerMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $tollPlayerPath
        Write-Host "Captured Java Toll Player Two-Pane -> $tollPlayerPath ($($tollPlayerMeta.Width)x$($tollPlayerMeta.Height))"
    }

    if ($PhaseName -eq "phase-7c") {
        Write-Host "Capturing Phase 7C Kota Tangerang, Tangerang Selatan, and Jakarta verification screenshots..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null

        foreach ($pair in @(
            @("kota_tangerang", "filter_kota_tangerang.png"),
            @("tangerang_selatan", "filter_tangerang_selatan.png"),
            @("Jakarta", "filter_jakarta.png")
        )) {
            $cityArg = $pair[0]
            $fileArg = $pair[1]
            Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
            Start-Sleep -Milliseconds 400
            Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "monitor", "--es", "initial_city", $cityArg) | Out-Null
            Start-Sleep -Seconds 5
            $outPath = Join-Path $EvidenceDir $fileArg
            $meta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $outPath
            Write-Host "Captured $cityArg -> $outPath ($($meta.Width)x$($meta.Height))"
        }
    }

    if ($PhaseName -eq "phase-7d") {
        Write-Host "Capturing Phase 7D Zoomed Map Live Preview screenshots & post-close memory audit..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
        Start-Sleep -Milliseconds 400
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_screen", "map_route", "--es", "initial_city", "kota_tangerang", "--es", "initial_map_camera_id", "tol-tangerang-merak-cikupa-entrance") | Out-Null
        Start-Sleep -Seconds 7
        $mapLandPath = Join-Path $EvidenceDir "map_live_preview_landscape.png"
        $mapLandMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $mapLandPath
        Write-Host "Captured Map Live Preview Landscape -> $mapLandPath ($($mapLandMeta.Width)x$($mapLandMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "0") | Out-Null
        Start-Sleep -Seconds 4
        $mapPortPath = Join-Path $EvidenceDir "map_live_preview_portrait.png"
        $mapPortMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $mapPortPath
        Write-Host "Captured Map Live Preview Portrait -> $mapPortPath ($($mapPortMeta.Width)x$($mapPortMeta.Height))"

        # Close preview/screen cleanly via Back so post-close meminfo reflects released ExoPlayer
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "input", "keyevent", "KEYCODE_BACK") | Out-Null
        Start-Sleep -Seconds 2
    }

    if ($PhaseName -eq "phase-8") {
        Write-Host "Capturing Phase 8 Wi-Fi Only & Daily Catalog Auto-Sync Settings screenshots..."
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
        Start-Sleep -Milliseconds 400
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "more") | Out-Null
        Start-Sleep -Seconds 3
        $p8LandPath = Join-Path $EvidenceDir "settings_wifi_and_sync_landscape.png"
        $p8LandMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $p8LandPath
        Write-Host "Captured Settings Phase 8 Landscape -> $p8LandPath ($($p8LandMeta.Width)x$($p8LandMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "0") | Out-Null
        Start-Sleep -Seconds 3
        $p8PortPath = Join-Path $EvidenceDir "settings_wifi_and_sync_portrait.png"
        $p8PortMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $p8PortPath
        Write-Host "Captured Settings Phase 8 Portrait -> $p8PortPath ($($p8PortMeta.Width)x$($p8PortMeta.Height))"
    }

    if ($PhaseName -eq "phase-9") {
        Write-Host "Capturing Phase 9 Light White & Cyan UI Polish screenshots..."
        Copy-Item -Path $portraitPath -Destination (Join-Path $EvidenceDir "polish_pantau_portrait.png") -Force
        Copy-Item -Path $landscapePath -Destination (Join-Path $EvidenceDir "polish_pantau_landscape.png") -Force

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "lock", "1") | Out-Null
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "home") | Out-Null
        Start-Sleep -Seconds 3
        $p9HomePath = Join-Path $EvidenceDir "polish_home_landscape.png"
        $p9HomeMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $p9HomePath
        Write-Host "Captured Home Light Polish -> $p9HomePath ($($p9HomeMeta.Width)x$($p9HomeMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
        Start-Sleep -Milliseconds 400
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_screen", "map_route", "--es", "initial_city", "kota_tangerang", "--es", "initial_map_camera_id", "tol-tangerang-merak-cikupa-entrance") | Out-Null
        Start-Sleep -Seconds 7
        $p9MapPath = Join-Path $EvidenceDir "polish_map_preview_landscape.png"
        $p9MapMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $p9MapPath
        Write-Host "Captured Map Preview Light Polish -> $p9MapPath ($($p9MapMeta.Width)x$($p9MapMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
        Start-Sleep -Milliseconds 400
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_camera_id", "first_toll") | Out-Null
        Start-Sleep -Seconds 6
        $p9PlayerPath = Join-Path $EvidenceDir "polish_player_twopane_landscape.png"
        $p9PlayerMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $p9PlayerPath
        Write-Host "Captured Player Two-Pane Light Polish -> $p9PlayerPath ($($p9PlayerMeta.Width)x$($p9PlayerMeta.Height))"

        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "force-stop", $PackageName) | Out-Null
        Start-Sleep -Milliseconds 400
        Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "am", "start", "-W", "-n", "$PackageName/.MainActivity", "--es", "initial_tab", "more") | Out-Null
        Start-Sleep -Seconds 3
        $p9SettingsPath = Join-Path $EvidenceDir "polish_settings_landscape.png"
        $p9SettingsMeta = Invoke-AdbScreencap -AdbPath $Adb -Serial $TargetSerial -OutputPath $p9SettingsPath
        Write-Host "Captured Settings Light Polish -> $p9SettingsPath ($($p9SettingsMeta.Width)x$($p9SettingsMeta.Height))"
    }

    # Restore orientation settings cleanly
    Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "wm", "user-rotation", "free") | Out-Null

    # Record meminfo & gfxinfo
    $meminfo = (Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "dumpsys", "meminfo", $PackageName) -AllowNonZero).Output
    $meminfoPath = Join-Path $EvidenceDir "meminfo.txt"
    Set-Content -Path $meminfoPath -Value ($meminfo -join "`n") -Encoding UTF8

    $gfxinfo = (Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("shell", "dumpsys", "gfxinfo", $PackageName) -AllowNonZero).Output
    $gfxinfoPath = Join-Path $EvidenceDir "gfxinfo.txt"
    Set-Content -Path $gfxinfoPath -Value ($gfxinfo -join "`n") -Encoding UTF8

    # Logcat crash & ANR audit
    $logcatDump = (Invoke-Adb -AdbPath $Adb -Serial $TargetSerial -Arguments @("logcat", "-d", "-v", "threadtime") -AllowNonZero).Output
    $logcatPath = Join-Path $EvidenceDir "logcat.txt"
    Set-Content -Path $logcatPath -Value ($logcatDump -join "`n") -Encoding UTF8

    $fatalMatches = $logcatDump | Select-String -Pattern "AndroidRuntime|FATAL EXCEPTION|FATAL:E|ANR in $PackageName" | Where-Object {
        $_.Line -match [regex]::Escape($PackageName) -or $_.Line -match "FATAL EXCEPTION" -or $_.Line -match "AndroidRuntime"
    }
    if ($fatalMatches) {
        Write-Host "Detected crash/ANR entries in logcat:" -ForegroundColor Red
        $fatalMatches | ForEach-Object { Write-Host $_.Line -ForegroundColor Red }
        throw "Crash or ANR detected in logcat! See $logcatPath"
    }

    Write-Host "`n=== Phase Gate PASSED for $PhaseName ===" -ForegroundColor Green
    Write-Host "Evidence saved in: $EvidenceDir"
}
finally {
    Pop-Location
}
