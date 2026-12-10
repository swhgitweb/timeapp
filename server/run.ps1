# 一键启动后端（无需 IDE）
# 用法：在 server 目录执行 .\run.ps1

$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'E:\Study\JAVA\JDK\jdk17.0.21_0'
$jar = Join-Path $PSScriptRoot 'target\focus-server-0.1.0.jar'

if (-not (Test-Path $jar)) {
    Write-Host "未找到 $jar，请先构建：mvn -DskipTests package"
    exit 1
}

Write-Host "启动后端：$jar"
& "$env:JAVA_HOME\bin\java.exe" -jar $jar