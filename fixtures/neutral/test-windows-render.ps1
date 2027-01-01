# Parse generated scripts and exercise the renamed asset/path helpers with no network or registry access.
param([Parameter(Mandatory=$true)][string]$Scripts)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
foreach ($file in Get-ChildItem -LiteralPath $Scripts -Filter '*.ps1') {
    $tokens = $null
    $errors = $null
    $source = [System.Management.Automation.Language.Parser]::ParseFile($file.FullName, [ref]$tokens, [ref]$errors)
    if ($errors.Count) { throw ($errors -join [Environment]::NewLine) }
    if ($file.Name -eq 'install-windows.ps1') {
        foreach ($declaration in $source.EndBlock.Statements) {
            if ($declaration -is [System.Management.Automation.Language.FunctionDefinitionAst]) {
                . ([ScriptBlock]::Create($declaration.Extent.Text))
            }
        }
    }
}
function Invoke-RestMethod {
    param($Method, $Uri, $Headers, $TimeoutSec)
    if ($Uri -cne 'https://api.github.com/repos/example-org/example-project/releases/latest') { throw "Unexpected endpoint: $Uri" }
    return @{
        draft = $false; prerelease = $false; tag_name = 'v1.2.3'; assets = @(
            [pscustomobject]@{
                name = 'sample-tool-v1.2.3-windows-x64.tar.gz'
                browser_download_url = 'https://github.com/example-org/example-project/releases/download/v1.2.3/sample-tool-v1.2.3-windows-x64.tar.gz'
                state = 'uploaded'; size = 123; digest = 'sha256:' + ('a' * 64)
            }
        )
    }
}
$asset = Get-SampleToolAsset 'windows-x64'
if ($asset.Entry -cne 'sample-tool-v1.2.3-windows-x64/sample-tool.exe') { throw 'Wrong executable member' }
if ((Get-SampleToolUserPathUpdate 'C:\keep' 'C:\Example Space\bin') -cne 'C:\keep;C:\Example Space\bin') { throw 'Wrong PATH append' }
if ($null -ne (Get-SampleToolUserPathUpdate 'C:\keep;C:\Example Space\bin' 'C:\Example Space\bin')) { throw 'Duplicate PATH' }
if ((Get-SampleToolUserPathRemoval 'C:\keep;C:\Example Space\bin' 'C:\Example Space\bin') -cne 'C:\keep') { throw 'Wrong PATH removal' }
Write-Host 'Neutral Windows generated parser, exact GitHub asset and idempotent PATH helpers passed.'
