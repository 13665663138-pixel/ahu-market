param(
    [ValidateSet('All', 'Frontend', 'Backend', 'Check')]
    [string]$Mode = 'All'
)

$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..\..')).Path
$frontend = Join-Path $project 'frontend\campus-secondhand'
$backend = Join-Path $project 'afterend\campussecondhand'
$shell = (Get-Process -Id $PID).Path
$maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
if (!$maven) { $maven = 'D:\Maven\apache-maven-3.10.0-bin\apache-maven-3.10.0\bin\mvn.cmd' }

function Test-LocalPort([int]$Port) {
    $socket = [Net.Sockets.TcpClient]::new()
    try {
        $connection = $socket.ConnectAsync('127.0.0.1', $Port)
        return $connection.Wait(1000) -and $socket.Connected
    } catch {
        return $false
    } finally {
        $socket.Dispose()
    }
}

try {
    if ($Mode -eq 'Check') {
        "MySQL80=$((Get-Service MySQL80).Status)"
        "FrontendListening=$(Test-LocalPort 5173)"
        "BackendListening=$(Test-LocalPort 8081)"
        if (!(Test-Path -LiteralPath (Join-Path $frontend 'node_modules\vite\bin\vite.js'))) {
            throw 'Frontend dependencies are missing.'
        }
        if (!(Test-Path -LiteralPath (Join-Path $backend 'pom.xml'))) {
            throw 'Backend project was not found.'
        }
        exit 0
    }

    if ($Mode -eq 'Frontend') {
        # Frontend build tools do not need backend or provider credentials.
        foreach ($item in @(Get-ChildItem Env: | Where-Object { $_.Name -match '(?i)(PASSWORD|SECRET|TOKEN|API_KEY|AUTH_CODE|MYSQL_PWD)' })) {
            Remove-Item -LiteralPath ('Env:' + $item.Name) -ErrorAction SilentlyContinue
        }
        $Host.UI.RawUI.WindowTitle = '校园二手平台－前端（使用期间保持打开）'
        Set-Location -LiteralPath $frontend
        & npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
        exit $LASTEXITCODE
    }

    if ($Mode -eq 'Backend') {
        . (Join-Path $PSScriptRoot 'Initialize-JwtSecret.ps1')
        Initialize-JwtSecret
        . (Join-Path $PSScriptRoot 'Initialize-MailSettings.ps1')
        Initialize-MailSettings
        $Host.UI.RawUI.WindowTitle = '校园二手平台－后端（使用期间保持打开）'
        if (!$env:SPRING_DATASOURCE_PASSWORD) {
            Write-Host '请输入 MySQL root 密码。启动后请保持这个窗口打开。'
            $secret = Read-Host 'MySQL root password' -AsSecureString
            $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
            try {
                $env:SPRING_DATASOURCE_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
            } finally {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
                $secret.Dispose()
            }
        } else {
            Write-Host '使用本次数据库更新提供的临时连接信息。启动后请保持窗口打开。'
        }
        $env:SPRING_DATASOURCE_USERNAME = 'root'
        $env:SPRING_SQL_INIT_MODE = 'never'
        $env:SERVER_ADDRESS = '127.0.0.1'
        $env:SERVER_PORT = '8081'
        if (!$env:QQ_MAIL_USERNAME) { $env:QQ_MAIL_USERNAME = 'local-test@example.invalid' }
        if (!$env:QQ_MAIL_AUTH_CODE) { $env:QQ_MAIL_AUTH_CODE = 'disabled-local-test' }
        Set-Location -LiteralPath $backend
        try {
            & $maven '-DskipTests' 'spring-boot:run'
        } finally {
            Remove-Item Env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue
        }
        exit $LASTEXITCODE
    }

    if ((Get-Service MySQL80).Status -ne 'Running') {
        $principal = [Security.Principal.WindowsPrincipal]::new([Security.Principal.WindowsIdentity]::GetCurrent())
        if (!$principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
            Start-Process -FilePath $shell -Verb RunAs -WindowStyle Normal `
                -ArgumentList @('-NoProfile', '-NoExit', '-File', ('"' + $PSCommandPath + '"'))
            exit 0
        }
        Start-Service MySQL80
        (Get-Service MySQL80).WaitForStatus('Running', [TimeSpan]::FromSeconds(30))
    }
    foreach ($item in @(@{Port=5173; Mode='Frontend'}, @{Port=8081; Mode='Backend'})) {
        if (!(Test-LocalPort $item.Port)) {
            Start-Process -FilePath $shell -WindowStyle Normal -ArgumentList @(
                '-NoProfile', '-NoExit', '-File', ('"' + $PSCommandPath + '"'), '-Mode', $item.Mode)
        }
    }
    Write-Host '如果弹出后端窗口，请在那里输入 MySQL root 密码。'
    Write-Host '启动可能需要几十秒。使用期间保持前端、后端窗口打开。'
    Write-Host '登录地址 http://127.0.0.1:5173/login'
    $ready = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        try {
            $response = Invoke-RestMethod 'http://127.0.0.1:5173/api/products/list' -TimeoutSec 2
            if ($response.code -eq 200) { $ready = $true; break }
        } catch { }
        Start-Sleep -Seconds 1
    }
    if ($ready) {
        Write-Host '前后端和数据库已接通，现在可以登录网站。' -ForegroundColor Green
        Write-Host '请在浏览器打开 http://127.0.0.1:5173/login'
    } else {
        Write-Host '尚未验证连接成功。请查看后端窗口的提示。' -ForegroundColor Yellow
    }
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
}
