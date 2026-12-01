param([switch]$StartProject)
$ErrorActionPreference = 'Stop'
$binaryDirectory = 'C:\Users\admin\Desktop\mysql-8.0.41-winx64\mysql-8.0.41-winx64\bin'
$mysql = Join-Path $binaryDirectory 'mysql.exe'
$dump = Join-Path $binaryDirectory 'mysqldump.exe'
$database = 'waste_recycle_platform'
$arguments = @('--no-defaults', '--protocol=TCP', '--host=127.0.0.1', '--port=3306', '--user=root',
    '--default-character-set=utf8mb4', '--batch', '--skip-column-names', ('--database=' + $database))
$originalPassword = $env:MYSQL_PWD

function Invoke-DatabaseQuery([string]$Query) {
    $rows = & $mysql @arguments ('--execute=' + $Query) 2>$null
    if ($LASTEXITCODE -ne 0) { throw '数据库检查失败，未继续执行。请检查本机MySQL服务及密码。' }
    return $rows
}
function Test-ReportTable {
    $engine = Invoke-DatabaseQuery "SELECT ENGINE FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='product_reports'"
    if ($engine -ne 'InnoDB') { throw '举报表不是预期的事务存储引擎，已停止；没有更改原表。' }
    $columns = @(Invoke-DatabaseQuery "SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='product_reports' ORDER BY ORDINAL_POSITION")
    $expected = @('id','product_id','reporter_id','product_title','product_description','reason','details','status','reviewer_id','review_note','created_time','reviewed_time')
    if (($columns -join ',') -ne ($expected -join ',')) { throw '举报表结构与预期不符，已停止；没有覆盖原表。' }
    $unique = @(Invoke-DatabaseQuery "SELECT INDEX_NAME FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='product_reports' AND NON_UNIQUE=0 GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='reporter_id,product_id'")
    if ($unique.Count -ne 1) { throw '举报表唯一索引检查未通过，请人工检查。' }
}
function Start-LocalProject {
    if (!$StartProject) { return }
    $previous = $env:SPRING_DATASOURCE_PASSWORD
    try {
        # Reuse this one password entry only in child process environments; never persist the root password.
        $env:SPRING_DATASOURCE_PASSWORD = $env:MYSQL_PWD
        $entry = Join-Path $PSScriptRoot '..\start-local.cmd'
        Start-Process -FilePath $entry -WorkingDirectory (Split-Path -Parent $PSScriptRoot) -WindowStyle Normal | Out-Null
        Write-Host '已启动项目，本次无需重复输入数据库密码。使用期间保持运行窗口打开。' -ForegroundColor Green
    } finally { $env:SPRING_DATASOURCE_PASSWORD = $previous }
}
try {
    if (!(Test-Path -LiteralPath $mysql) -or !(Test-Path -LiteralPath $dump)) { throw '未找到本机MySQL客户端。' }
    $migrationPath = Join-Path $PSScriptRoot 'add-product-reports.sql'
    $sql = [regex]::Replace([IO.File]::ReadAllText($migrationPath), '(?m)^\s*--[^\r\n]*', '').Trim()
    $statements = @($sql.Split(';') | Where-Object { ![string]::IsNullOrWhiteSpace($_) })
    if ($statements.Count -ne 1 -or $statements[0] -notmatch '^CREATE\s+TABLE\s+product_reports\s*\(' -or $sql -match '(?i)\b(DROP|TRUNCATE|DELETE|UPDATE|ALTER|INSERT)\b') {
        throw '数据库更新文件不是预期的单条新增表语句，已停止。'
    }
    Write-Host '只为本机校园二手平台新增举报表。先检查，再备份，不修改已有表或已有记录。'
    Write-Host '请在本窗口输入MySQL root密码；不会保存密码，也不要发到聊天里。'
    $secure = Read-Host 'MySQL root password' -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { $env:MYSQL_PWD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer); $secure.Dispose() }
    if ((Invoke-DatabaseQuery 'SELECT DATABASE()') -ne $database) { throw '目标数据库不符。' }
    $tables = @(Invoke-DatabaseQuery "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_TYPE='BASE TABLE'")
    foreach ($required in @('users','products','orders','favorites','messages','categories')) {
        if ($tables -notcontains $required) { throw '目标数据库缺少项目基础表，已停止。' }
    }
    if ($tables -contains 'product_reports') {
        Test-ReportTable
        Write-Host '举报表已经存在且结构检查通过，无需重复更新。' -ForegroundColor Green
        Start-LocalProject
        exit 0
    }
    $nonTransactional = [int](Invoke-DatabaseQuery "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_TYPE='BASE TABLE' AND ENGINE<>'InnoDB'")
    if ($nonTransactional -ne 0) { throw '数据库含非InnoDB表，需先采用适合这些表的备份方式；未修改数据库。' }
    $backupDirectory = Join-Path $env:LOCALAPPDATA 'AhuMarket\backups'
    [IO.Directory]::CreateDirectory($backupDirectory) | Out-Null
    $backup = Join-Path $backupDirectory ('before-reports-' + (Get-Date -Format yyyyMMdd-HHmmss) + '-' + [guid]::NewGuid().ToString('N') + '.sql')
    Write-Host '正在备份整个项目数据库，请稍候…'
    & $dump '--no-defaults' '--protocol=TCP' '--host=127.0.0.1' '--port=3306' '--user=root' '--default-character-set=utf8mb4' `
        '--single-transaction' '--routines' '--events' '--triggers' '--no-tablespaces' '--set-gtid-purged=OFF' ('--result-file=' + $backup) $database 2>$null
    if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $backup) -or (Get-Item -LiteralPath $backup).Length -lt 1024) {
        throw '完整备份未成功，取消新增举报表；原数据库没有改动。'
    }
    Write-Host ('备份已保存到：' + $backup)
    Invoke-DatabaseQuery $sql | Out-Null
    Test-ReportTable
    Write-Host '举报表已新增并检查通过。原来的商品、用户和订单记录均保留。' -ForegroundColor Green
    Start-LocalProject
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
} finally {
    $env:MYSQL_PWD = $originalPassword
}
