# 一条命令依次打包拾光 / 极光 / 曙光，三个安装包收集到同一个文件夹。
#
# 为什么不能一条 gradle 命令同时出三个：三个版本靠 -PpyOnly / -PnoPy
# 开关在配置阶段二选一零件，一次调用只能选一种；而且三者共用同一个
# release 输出目录，后编的会把先编的 APK 顶掉。所以这里依次编，
# 每编完一个立刻把 APK 抄走收集，最后三个都在 Release\<时间戳>\ 里。
#
# 日常快速包：powershell -ExecutionPolicy Bypass -File .\tools\build-all.ps1 -Fast
# 正式包：    powershell -ExecutionPolicy Bypass -File .\tools\build-all.ps1
param(
    [switch]$Fast
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$outDir = Join-Path $root "Release\$stamp"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$apkDir = Join-Path $root 'app-mobile\build\outputs\apk\release'

$variants = @(
    # 开关全部显式写死：用户级 gradle.properties 残留 pyOnly/fastRelease 也不会串版。
    @{ Name = '拾光'; Prefix = 'Shiguang_'; Args = @('-PpyOnly=false', '-PnoPy=false') },
    @{ Name = '极光'; Prefix = 'Jiguang_';  Args = @('-PpyOnly=true', '-PnoPy=false') },
    @{ Name = '曙光'; Prefix = 'Shuguang_'; Args = @('-PpyOnly=false', '-PnoPy=true') }
)

$mode = if ($Fast) { '快速包（-PfastRelease=true）' } else { '正式包' }
Write-Host "依次打包三个版本：$mode" -ForegroundColor Cyan
Write-Host "收集目录：$outDir"

$built = @()
$index = 0
foreach ($variant in $variants) {
    $index++
    Write-Host "`n=== [$index/3] $($variant.Name) ===" -ForegroundColor Cyan
    $gradleArgs = @(':app-mobile:assembleRelease') + $variant.Args
    $gradleArgs += if ($Fast) { '-PfastRelease=true' } else { '-PfastRelease=false' }
    & .\gradlew.bat @gradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "$($variant.Name) 编译失败，已停止，不再编后面的。已完成的安装包在 $outDir"
    }
    $apk = Get-ChildItem -Path $apkDir -Filter "$($variant.Prefix)*.apk" |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if (-not $apk) {
        throw "$($variant.Name) 编译报成功但在 $apkDir 找不到 $($variant.Prefix)*.apk"
    }
    Copy-Item -Path $apk.FullName -Destination $outDir -Force
    $copied = Get-Item (Join-Path $outDir $apk.Name)
    $built += $copied
    Write-Host "已收集 $($copied.Name)（$([math]::Round($copied.Length / 1MB, 1)) MB）" -ForegroundColor Green
}

Write-Host "`n三个版本全部打包完成：" -ForegroundColor Cyan
foreach ($file in $built) {
    Write-Host "  $($file.Name)（$([math]::Round($file.Length / 1MB, 1)) MB）"
}
Write-Host "都在这个文件夹里：$outDir"
