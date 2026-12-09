<#
.SYNOPSIS
  Sable-Fly 冒烟测试：一行命令启动开发客户端、自动进入世界、截图、采集运行数据、关闭并生成报告。
.EXAMPLE
  pwsh -NoProfile -File tools/smoke-test.ps1 -Dir .
  pwsh -NoProfile -File tools/smoke-test.ps1 -Dir . -World 26_1_2 -WorldWaitSeconds 25
#>
param(
  [string]$Dir = (Get-Location).Path,
  [string]$World = "",
  [int]$WorldWaitSeconds = 20,
  [int]$BootTimeoutSeconds = 240,
  [string]$OutDir = "",
  [switch]$KeepRunning,
  [switch]$Force
)

$ErrorActionPreference = "Stop"
$startTime = Get-Date
$Dir = (Resolve-Path $Dir).Path
Set-Location $Dir

function Write-Step([string]$msg) { Write-Host ("[" + (Get-Date -Format "HH:mm:ss") + "] " + $msg) }

# ---- DPI aware，保证截图坐标正确 ----
Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
public struct RECT { public int Left; public int Top; public int Right; public int Bottom; }
public class SFWin32 {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr hWnd, out RECT rect);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr hWnd);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);
  [DllImport("user32.dll")] public static extern bool BringWindowToTop(IntPtr hWnd);
  [DllImport("user32.dll")] public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);
}
"@
[void][SFWin32]::SetProcessDPIAware()
Add-Type -AssemblyName System.Drawing

# ---- 读取版本 -> 世界名 ----
$props = @{}
Get-Content (Join-Path $Dir "gradle.properties") | ForEach-Object {
  if ($_ -match "^\s*([A-Za-z0-9_.]+)\s*=\s*(.+?)\s*$") { $props[$Matches[1]] = $Matches[2] }
}
$mcVersion = $props["minecraft_version"]
if (-not $World) { $World = ($mcVersion -replace "\.", "_") }

$git = "C:\Program Files\Git\cmd\git.exe"
$branch = if (Test-Path $git) { (& $git rev-parse --abbrev-ref HEAD 2>$null) } else { "unknown" }
$head = if (Test-Path $git) { (& $git rev-parse --short HEAD 2>$null) } else { "unknown" }

if (-not $OutDir) {
  $stamp = Get-Date -Format "yyyyMMdd-HHmmss"
  $OutDir = Join-Path $Dir (".dsh-ops\smoke\" + $stamp)
}
New-Item -ItemType Directory -Path $OutDir -Force | Out-Null
$gradleLog = Join-Path $OutDir "gradle-run.log"
$gradleErr = Join-Path $OutDir "gradle-run.err.log"

Write-Step ("branch=" + $branch + " head=" + $head + " mc=" + $mcVersion + " world=" + $World)
Write-Step ("out=" + $OutDir)

# ---- 已有游戏实例检查 ----
$existing = Get-Process java -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 }
if ($existing) {
  if (-not $Force) {
    Write-Step ("发现已有游戏窗口 PID=" + (($existing | ForEach-Object { $_.Id }) -join ",") + "，请先关闭，或加 -Force 自动关闭")
    exit 2
  }
  foreach ($p in $existing) { [void]$p.CloseMainWindow() }
  Start-Sleep -Seconds 8
}

# ---- 基线 ----
$crashDir = Join-Path $Dir "runs\client\crash-reports"
$knownCrashes = @()
if (Test-Path $crashDir) { $knownCrashes = @(Get-ChildItem $crashDir -File | ForEach-Object { $_.FullName }) }
$logPath = Join-Path $Dir "runs\client\logs\latest.log"
if (Test-Path $logPath) { Remove-Item $logPath -Force -ErrorAction SilentlyContinue }

# ---- 预置 options.txt：跳过首次启动的无障碍/旁白欢迎界面，否则它会把 quickPlay 挡在主菜单 ----
$optionsPath = Join-Path $Dir "runs\client\options.txt"
New-Item -ItemType Directory -Path (Split-Path $optionsPath) -Force | Out-Null
if (Test-Path $optionsPath) {
  $optLines = @(Get-Content $optionsPath)
  if ($optLines -match "^onboardAccessibility:") {
    $optLines = $optLines -replace "^onboardAccessibility:.*$", "onboardAccessibility:false"
  } else {
    $optLines += "onboardAccessibility:false"
  }
  [System.IO.File]::WriteAllLines($optionsPath, $optLines, (New-Object System.Text.UTF8Encoding($false)))
} else {
  [System.IO.File]::WriteAllText($optionsPath, "onboardAccessibility:false" + [Environment]::NewLine, (New-Object System.Text.UTF8Encoding($false)))
}

# ---- 启动 ----
$env:JAVA_HOME = "C:\Program Files\Zulu\zulu-25"
$cmdPath = Join-Path $OutDir "run.cmd"
$cmdBody = "@echo off`r`ncd /d `"$Dir`"`r`nset `"JAVA_HOME=C:\Program Files\Zulu\zulu-25`"`r`ncall gradlew.bat runClient --offline --console=plain --args=`"--quickPlaySingleplayer $World`"`r`n"
$cmdBody | Set-Content -Path $cmdPath -Encoding ASCII
Write-Step "启动 gradle runClient ..."
$proc = Start-Process -FilePath $cmdPath -WindowStyle Hidden -RedirectStandardOutput $gradleLog -RedirectStandardError $gradleErr -PassThru

# ---- 等待进入世界 ----
$deadline = (Get-Date).AddSeconds($BootTimeoutSeconds)
$state = "BOOTING"
$enteredAt = $null
while ((Get-Date) -lt $deadline) {
  if (Test-Path $crashDir) {
    $earlyCrash = @(Get-ChildItem $crashDir -File | Where-Object { $knownCrashes -notcontains $_.FullName })
    if ($earlyCrash.Count -gt 0) { $state = "CRASHED"; break }
  }
  if (Test-Path $logPath) {
    $raw = Get-Content $logPath -Raw -ErrorAction SilentlyContinue
    if ($raw -match "Server Running: true|Loading terrain|Preparing spawn area|Changing view distance") { $state = "IN_WORLD"; $enteredAt = Get-Date; break }
    if ($raw -match "Game crashed|Stopping!") { $state = "CRASHED_OR_EXITED"; break }
  }
  Start-Sleep -Seconds 3
}
$bootSeconds = if ($enteredAt) { [math]::Round(($enteredAt - $startTime).TotalSeconds, 1) } else { $null }
Write-Step ("状态=" + $state + " 启动耗时=" + $bootSeconds + "s")

if ($state -eq "IN_WORLD") { Start-Sleep -Seconds $WorldWaitSeconds }

# ---- 截图 ----
$shotPath = $null
$shotFull = $null
$gameProc = Get-Process java -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 } | Sort-Object StartTime -Descending | Select-Object -First 1
if ($gameProc) {
  try {
    [SFWin32]::keybd_event(0x12, 0, 0, [UIntPtr]::Zero)
    [SFWin32]::keybd_event(0x12, 0, 2, [UIntPtr]::Zero)
    [void][SFWin32]::ShowWindow($gameProc.MainWindowHandle, 9)
    [void][SFWin32]::BringWindowToTop($gameProc.MainWindowHandle)
    [void][SFWin32]::SetForegroundWindow($gameProc.MainWindowHandle)
    Start-Sleep -Milliseconds 1500
    $rect = New-Object RECT
    [void][SFWin32]::GetWindowRect($gameProc.MainWindowHandle, [ref]$rect)
    $w = $rect.Right - $rect.Left; $h = $rect.Bottom - $rect.Top
    if ($w -gt 100 -and $h -gt 100) {
      $shotPath = Join-Path $OutDir ("screenshot-" + (Get-Date -Format "HHmmss") + ".png")
      $bmp = New-Object System.Drawing.Bitmap $w, $h
      $g = [System.Drawing.Graphics]::FromImage($bmp)
      $g.CopyFromScreen($rect.Left, $rect.Top, 0, 0, (New-Object System.Drawing.Size($w, $h)))
      $bmp.Save($shotPath, [System.Drawing.Imaging.ImageFormat]::Png)
      $g.Dispose(); $bmp.Dispose()
      Write-Step ("截图=" + $shotPath + " (" + $w + "x" + $h + ")")
    }
  } catch { Write-Step ("截图失败: " + $_.Exception.Message) }
} else { Write-Step "截图失败: 未找到游戏窗口" }

# ---- 采集数据 ----
$newCrashes = @()
if (Test-Path $crashDir) {
  $newCrashes = @(Get-ChildItem $crashDir -File | Where-Object { $knownCrashes -notcontains $_.FullName } | ForEach-Object { $_.FullName })
}
$raw = ""
if (Test-Path $logPath) { $raw = Get-Content $logPath -Raw -ErrorAction SilentlyContinue }
$stats = [ordered]@{
  branch = $branch
  head = $head
  minecraft = $mcVersion
  world = $World
  state = $state
  bootSeconds = $bootSeconds
  logLines = ($raw -split "`n").Count
  errorLines = ([regex]::Matches($raw, "\[ERROR\]")).Count
  mixinFailures = ([regex]::Matches($raw, "InvalidInjectionException|InvalidMixinException|MixinApplyError|MixinTransformerError|MixinInitialisationError|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|ClassCastException")).Count
  ctrpRegistered = ([regex]::Matches($raw, "\[ctrp-diag\] registered")).Count
  javaExceptions = ([regex]::Matches($raw, "java\.lang\.|java\.util\.\w+Exception")).Count
  newCrashReports = $newCrashes.Count
  crashFiles = ($newCrashes -join ";")
  screenshot = $shotPath
  gameMemoryMB = if ($gameProc) { [int]($gameProc.WorkingSet64 / 1MB) } else { 0 }
  startedAt = $startTime.ToString("s")
  finishedAt = (Get-Date).ToString("s")
}

# ---- 关闭 ----
if (-not $KeepRunning) {
  if ($gameProc) {
    Write-Step "关闭游戏 ..."
    [void]$gameProc.CloseMainWindow()
    $wdeadline = (Get-Date).AddSeconds(45)
    while ((Get-Date) -lt $wdeadline -and (Get-Process -Id $gameProc.Id -ErrorAction SilentlyContinue)) { Start-Sleep -Seconds 2 }
    if (Get-Process -Id $gameProc.Id -ErrorAction SilentlyContinue) { Stop-Process -Id $gameProc.Id -Force -ErrorAction SilentlyContinue }
  }
  if ($proc -and (Get-Process -Id $proc.Id -ErrorAction SilentlyContinue)) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
}

# ---- 结果 ----
$pass = ($state -eq "IN_WORLD") -and ($stats.mixinFailures -eq 0) -and ($stats.newCrashReports -eq 0)
$stats.pass = $pass
$jsonPath = Join-Path $OutDir "summary.json"
($stats | ConvertTo-Json -Depth 4) | Set-Content -Path $jsonPath -Encoding UTF8

$md = New-Object System.Text.StringBuilder
[void]$md.AppendLine("# Sable-Fly 冒烟测试报告")
[void]$md.AppendLine("")
[void]$md.AppendLine("| 项 | 值 |")
[void]$md.AppendLine("|---|---|")
[void]$md.AppendLine("| 结果 | " + $(if ($pass) { "PASS" } else { "FAIL" }) + " |")
[void]$md.AppendLine("| 分支 / HEAD | " + $branch + " / " + $head + " |")
[void]$md.AppendLine("| 版本 / 世界 | " + $mcVersion + " / " + $World + " |")
[void]$md.AppendLine("| 启动到进世界 | " + $bootSeconds + " s |")
[void]$md.AppendLine("| 日志行数 | " + $stats.logLines + " |")
[void]$md.AppendLine("| ERROR 行 | " + $stats.errorLines + " |")
[void]$md.AppendLine("| Mixin 失败关键字 | " + $stats.mixinFailures + " |")
[void]$md.AppendLine("| 本次新增崩溃报告 | " + $stats.newCrashReports + " |")
[void]$md.AppendLine("| 已注册装配体 | " + $stats.ctrpRegistered + " |")
[void]$md.AppendLine("| 游戏内存 | " + $stats.gameMemoryMB + " MB |")
[void]$md.AppendLine("")
if ($shotPath) { [void]$md.AppendLine("![](" + $shotPath + ")") }
$mdPath = Join-Path $OutDir "summary.md"
($md.ToString()) | Set-Content -Path $mdPath -Encoding UTF8

Write-Step ("RESULT=" + $(if ($pass) { "PASS" } else { "FAIL" }) + "  report=" + $mdPath)
if (-not $pass) { exit 1 }
exit 0
