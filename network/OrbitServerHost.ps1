[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string]$ServerName,
    [Parameter(Mandatory)] [string]$ServerDirectory,
    [Parameter(Mandatory)] [string]$JavaArguments,
    [Parameter(Mandatory)] [string]$CommandFile,
    [Parameter(Mandatory)] [string]$LogFile
)

$ErrorActionPreference = 'Stop'
[IO.Directory]::CreateDirectory($ServerDirectory) | Out-Null
[IO.Directory]::CreateDirectory((Split-Path -Parent $CommandFile)) | Out-Null
[IO.Directory]::CreateDirectory((Split-Path -Parent $LogFile)) | Out-Null
Remove-Item -LiteralPath $CommandFile -Force -ErrorAction SilentlyContinue
Add-Content -LiteralPath $LogFile -Value "[$(Get-Date -Format 'HH:mm:ss')] Host iniciado: $ServerName"

$info = [Diagnostics.ProcessStartInfo]::new()
$info.FileName = 'java'
$info.Arguments = $JavaArguments
$info.WorkingDirectory = $ServerDirectory
$info.UseShellExecute = $false
$info.CreateNoWindow = $true
$info.RedirectStandardInput = $true
$info.RedirectStandardOutput = $true
$info.RedirectStandardError = $true
$process = [Diagnostics.Process]::new()
$process.StartInfo = $info
$process.EnableRaisingEvents = $true
$process.add_OutputDataReceived({ param($sender, $event) if($event.Data){ Add-Content -LiteralPath $LogFile -Value $event.Data } })
$process.add_ErrorDataReceived({ param($sender, $event) if($event.Data){ Add-Content -LiteralPath $LogFile -Value $event.Data } })
if(-not $process.Start()){ throw "Não foi possível iniciar $ServerName" }
$process.BeginOutputReadLine()
$process.BeginErrorReadLine()
Add-Content -LiteralPath $LogFile -Value "[$(Get-Date -Format 'HH:mm:ss')] Java PID: $($process.Id)"

try {
    while(-not $process.HasExited){
        if(Test-Path -LiteralPath $CommandFile){
            $command = (Get-Content -LiteralPath $CommandFile -Raw -ErrorAction SilentlyContinue).Trim()
            Remove-Item -LiteralPath $CommandFile -Force -ErrorAction SilentlyContinue
            if($command){
                Add-Content -LiteralPath $LogFile -Value "> $command"
                $process.StandardInput.WriteLine($command)
                $process.StandardInput.Flush()
            }
        }
        Start-Sleep -Milliseconds 250
    }
} finally {
    Add-Content -LiteralPath $LogFile -Value "[$(Get-Date -Format 'HH:mm:ss')] Host finalizado. Código: $($process.ExitCode)"
    $process.Dispose()
}
