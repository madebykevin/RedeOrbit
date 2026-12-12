# Cria (ou recria) a tarefa agendada do Windows que roda o backup todo dia às 04:30.
# Não roda sozinho: execute uma vez, em um PowerShell, depois de criar o arquivo de credenciais do MariaDB (Ajuda-Orbit\BACKUP.md).
#   .\network\agendar-backup.ps1            cria a tarefa
#   .\network\agendar-backup.ps1 -Remover   remove a tarefa
param([string]$Hora = '04:30', [switch]$Remover)
$nome = 'OrbitBackup'
if ($Remover) { Unregister-ScheduledTask -TaskName $nome -Confirm:$false; Write-Host "Tarefa $nome removida."; return }
$script = Join-Path $PSScriptRoot 'backup.ps1'
$acao = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$script`" -Tipo auto"
$gatilho = New-ScheduledTaskTrigger -Daily -At $Hora
$cfg = New-ScheduledTaskSettingsSet -StartWhenAvailable -ExecutionTimeLimit (New-TimeSpan -Hours 3) -MultipleInstances IgnoreNew
Register-ScheduledTask -TaskName $nome -Action $acao -Trigger $gatilho -Settings $cfg -Description 'Backup diário da Rede Orbit com rotação (network\backup.ps1).' -Force | Out-Null
Write-Host "Tarefa $nome criada: todo dia às $Hora. Teste agora com: Start-ScheduledTask -TaskName $nome"
