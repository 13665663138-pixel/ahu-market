function Initialize-MailSettings {
    param([string]$SettingsPath = (Join-Path $env:LOCALAPPDATA 'AhuMarket\mail-settings.json'))
    $ErrorActionPreference = 'Stop'
    if (!(Test-Path -LiteralPath $SettingsPath)) { return }
    $settings = [IO.File]::ReadAllText($SettingsPath) | ConvertFrom-Json
    if ($settings.Username -notmatch '^[^\s@]+@qq\.com$') {
        throw 'Saved sender address is invalid. Run configure-mail.cmd again.'
    }
    $secure = ConvertTo-SecureString $settings.EncryptedCode
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $code = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
        if ($code -notmatch '^[A-Za-z0-9]{16}$') {
            throw 'Saved QQ SMTP authorization code is invalid. Run configure-mail.cmd again.'
        }
        $env:QQ_MAIL_USERNAME = $settings.Username
        $env:QQ_MAIL_AUTH_CODE = $code
        $env:PASSWORD_RESET_ENABLED = 'true'
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
        $secure.Dispose()
        $code = $null
    }
}
