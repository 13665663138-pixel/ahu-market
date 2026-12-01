function Initialize-JwtSecret {
    $ErrorActionPreference = 'Stop'
    if (![string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
        $configured = [Convert]::FromBase64String($env:JWT_SECRET)
        if ($configured.Length -lt 64) {
            throw 'JWT_SECRET must contain at least 64 random bytes encoded as Base64.'
        }
        [Array]::Clear($configured, 0, $configured.Length)
        return
    }

    $directory = Join-Path $env:LOCALAPPDATA 'AhuMarket'
    $keyFile = Join-Path $directory 'jwt-secret.dpapi'
    if (!(Test-Path -LiteralPath $keyFile)) {
        [IO.Directory]::CreateDirectory($directory) | Out-Null
        $bytes = [byte[]]::new(64)
        $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
        $secure = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
        [Array]::Clear($bytes, 0, $bytes.Length)
        try { $encrypted = ConvertFrom-SecureString $secure } finally { $secure.Dispose() }
        $temporary = Join-Path $directory ('jwt-' + [guid]::NewGuid().ToString('N') + '.tmp')
        try {
            [IO.File]::WriteAllText($temporary, $encrypted, [Text.UTF8Encoding]::new($false))
            try {
                # 同时启动两个窗口时，复用先完成写入的密钥。
                [IO.File]::Move($temporary, $keyFile)
            } catch [IO.IOException] {
                if (!(Test-Path -LiteralPath $keyFile)) { throw }
            }
        } finally {
            if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary }
            $encrypted = $null
        }
    }

    $saved = ConvertTo-SecureString ([IO.File]::ReadAllText($keyFile))
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($saved)
    try {
        $value = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
        $decoded = [Convert]::FromBase64String($value)
        if ($decoded.Length -lt 64) { throw 'The saved JWT key is too short.' }
        [Array]::Clear($decoded, 0, $decoded.Length)
        $env:JWT_SECRET = $value
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
        $saved.Dispose()
        $value = $null
    }
}
