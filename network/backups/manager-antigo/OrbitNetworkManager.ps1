Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[Windows.Forms.Application]::EnableVisualStyles()

$networkRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = Split-Path -Parent $networkRoot
$hostScript = Join-Path $networkRoot 'OrbitServerHost.ps1'
$commandRoot = Join-Path $networkRoot 'manager-commands'
$logRoot = Join-Path $networkRoot 'manager-logs'
[IO.Directory]::CreateDirectory($commandRoot) | Out-Null
[IO.Directory]::CreateDirectory($logRoot) | Out-Null

$servers = [ordered]@{
    velocity = [pscustomobject]@{ Name='Velocity'; Port=25565; Directory=(Join-Path $repoRoot 'velocity'); Arguments='-Xms1G -Xmx1G -XX:+UseG1GC -jar velocity-4.3.1-45.jar' }
    lobby = [pscustomobject]@{ Name='Lobby'; Port=25566; Directory=(Join-Path $networkRoot 'servers\lobby'); Arguments='-Xms2G -Xmx4G -XX:+UseG1GC -jar paper.jar --nogui' }
    smp = [pscustomobject]@{ Name='SMP'; Port=25567; Directory=(Join-Path $networkRoot 'servers\smp'); Arguments='-Xms2G -Xmx6G -XX:+UseG1GC -jar paper.jar --nogui' }
    creative = [pscustomobject]@{ Name='Creative'; Port=25568; Directory=(Join-Path $networkRoot 'servers\creative'); Arguments='-Xms2G -Xmx4G -XX:+UseG1GC -jar paper.jar --nogui' }
    randomkits = [pscustomobject]@{ Name='Random Kits'; Port=25569; Directory=(Join-Path $networkRoot 'servers\randomkits'); Arguments='-Xms2G -Xmx4G -XX:+UseG1GC -jar paper.jar --nogui' }
    bridge = [pscustomobject]@{ Name='The Bridge'; Port=25570; Directory=(Join-Path $networkRoot 'servers\bridge'); Arguments='-Xms1G -Xmx3G -XX:+UseG1GC -jar paper.jar --nogui' }
}
$hostPids = @{}
$serverProcesses = @{}
$playerCache = @{}
$selectedKey = 'velocity'
$probeInFlight = 0

function Get-CommandFile([string]$key) { Join-Path $commandRoot "$key.cmd" }
function Get-HostLogFile([string]$key) { Join-Path $logRoot "$key.log" }
function Get-LogFile([string]$key) { Join-Path $servers[$key].Directory 'logs\latest.log' }

function Test-Port([int]$port) {
    try {
        $client = [Net.Sockets.TcpClient]::new()
        $task = $client.ConnectAsync('127.0.0.1', $port)
        $ok = $task.Wait(120) -and $client.Connected
        $client.Dispose()
        return $ok
    } catch { return $false }
}

function Write-VarInt([IO.Stream]$stream, [int]$value) {
    do {
        $byte = $value -band 127
        $value = $value -shr 7
        if($value -ne 0){ $byte = $byte -bor 128 }
        $stream.WriteByte([byte]$byte)
    } while($value -ne 0)
}

function Read-VarInt([IO.Stream]$stream) {
    $result = 0; $shift = 0
    $deadline = [Diagnostics.Stopwatch]::StartNew()
    do {
        while(-not $stream.DataAvailable){ if($deadline.ElapsedMilliseconds -gt 500){ throw 'Timeout lendo resposta' }; Start-Sleep -Milliseconds 10 }
        $byte = $stream.ReadByte()
        if($byte -lt 0){ throw 'Conexão fechada' }
        $result = $result -bor (($byte -band 127) -shl $shift)
        $shift += 7
        if($shift -gt 35){ throw 'VarInt inválido' }
    } while(($byte -band 128) -ne 0)
    return $result
}

function Write-String([IO.Stream]$stream, [string]$value) {
    $bytes = [Text.Encoding]::UTF8.GetBytes($value)
    Write-VarInt $stream $bytes.Length
    $stream.Write($bytes, 0, $bytes.Length)
}

function Send-Packet([IO.Stream]$stream, [byte[]]$body) {
    $packet = [IO.MemoryStream]::new()
    Write-VarInt $packet $body.Length
    $packet.Write($body, 0, $body.Length)
    $bytes = $packet.ToArray()
    $stream.Write($bytes, 0, $bytes.Length)
    $stream.Flush()
}

function Get-PlayerCount([int]$port) {
    $client = $null
    try {
        $client = [Net.Sockets.TcpClient]::new()
        if(-not $client.ConnectAsync('127.0.0.1', $port).Wait(350)){ return '-' }
        $client.ReceiveTimeout = 500; $client.SendTimeout = 500
        $stream = $client.GetStream()
        $stream.ReadTimeout = 500; $stream.WriteTimeout = 500
        $handshake = [IO.MemoryStream]::new()
        Write-VarInt $handshake 0
        Write-VarInt $handshake 777
        Write-String $handshake '127.0.0.1'
        $handshake.WriteByte([byte](($port -shr 8) -band 255)); $handshake.WriteByte([byte]($port -band 255))
        Write-VarInt $handshake 1
        Send-Packet $stream $handshake.ToArray()
        $request = [IO.MemoryStream]::new(); Write-VarInt $request 0; Send-Packet $stream $request.ToArray()
        [void](Read-VarInt $stream); [void](Read-VarInt $stream)
        $jsonLength = Read-VarInt $stream
        if($jsonLength -le 0 -or $jsonLength -gt 1048576){ return '-' }
        $jsonBytes = [byte[]]::new($jsonLength); $offset = 0
        while($offset -lt $jsonLength){ $read = $stream.Read($jsonBytes, $offset, $jsonLength - $offset); if($read -le 0){ return '-' }; $offset += $read }
        $status = ([Text.Encoding]::UTF8.GetString($jsonBytes) | ConvertFrom-Json)
        return [string]$status.players.online
    } catch { return '-' } finally { if($client){ $client.Dispose() } }
}

function Start-Server([string]$key) {
    $cfg = $servers[$key]
    if(Test-Port $cfg.Port){ return }
    if(-not (Test-Path (Join-Path $cfg.Directory 'paper.jar')) -and $key -ne 'velocity'){ return }
    $commandFile = Get-CommandFile $key
    Remove-Item -LiteralPath $commandFile -Force -ErrorAction SilentlyContinue
    $hostLogFile = Get-HostLogFile $key
    Add-Content -LiteralPath $hostLogFile -Value "`r`n===== $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') iniciar $($cfg.Name) ====="
    $info = [Diagnostics.ProcessStartInfo]::new()
    $info.FileName = 'java'; $info.Arguments = $cfg.Arguments; $info.WorkingDirectory = $cfg.Directory
    $info.UseShellExecute = $false; $info.CreateNoWindow = $true; $info.RedirectStandardInput = $true; $info.RedirectStandardOutput = $true; $info.RedirectStandardError = $true
    $process = [Diagnostics.Process]::new(); $process.StartInfo = $info; $process.EnableRaisingEvents = $true
    $serverKey = $key; $serverLog = $hostLogFile
    $process.add_OutputDataReceived(( {param($sender,$event);if($event.Data){Add-Content -LiteralPath $serverLog -Value $event.Data}} ).GetNewClosure())
    $process.add_ErrorDataReceived(( {param($sender,$event);if($event.Data){Add-Content -LiteralPath $serverLog -Value $event.Data}} ).GetNewClosure())
    $process.add_Exited(( {param($sender,$event);Add-Content -LiteralPath $serverLog -Value "[$(Get-Date -Format 'HH:mm:ss')] Processo finalizado. Código: $($sender.ExitCode)"} ).GetNewClosure())
    if(-not $process.Start()){throw "Não foi possível iniciar $($cfg.Name)"}
    $process.BeginOutputReadLine(); $process.BeginErrorReadLine()
    $hostPids[$key] = $process.Id; $serverProcesses[$key] = $process
    Add-Content -LiteralPath $hostLogFile -Value "[$(Get-Date -Format 'HH:mm:ss')] Java PID: $($process.Id)"
}

function Stop-Server([string]$key) {
    $command = if($key -eq 'velocity'){'end'}else{'stop'}
    $process = $serverProcesses[$key]
    if($process -and -not $process.HasExited){$process.StandardInput.WriteLine($command);$process.StandardInput.Flush()}
    else {Set-Content -LiteralPath (Get-CommandFile $key) -Value $command -Encoding UTF8}
}

function Send-ServerCommand {
    $command = $commandInput.Text.Trim()
    if([string]::IsNullOrWhiteSpace($command)){return}
    $process = $serverProcesses[$selectedKey]
    if($process -and -not $process.HasExited){$process.StandardInput.WriteLine($command);$process.StandardInput.Flush()}
    else {Set-Content -LiteralPath (Get-CommandFile $selectedKey) -Value $command -Encoding UTF8}
    $commandInput.Clear()
    Update-Console
}

$form = [Windows.Forms.Form]::new()
$form.Text = 'Orbit Server Manager'
$form.StartPosition = 'CenterScreen'
$form.Size = [Drawing.Size]::new(980, 650)
$form.MinimumSize = [Drawing.Size]::new(820, 520)
$form.BackColor = [Drawing.Color]::FromArgb(24, 27, 35)

$title = [Windows.Forms.Label]::new()
$title.Text = 'ORBIT SERVER MANAGER'
$title.ForeColor = [Drawing.Color]::FromArgb(190, 120, 255)
$title.Font = [Drawing.Font]::new('Segoe UI', 18, [Drawing.FontStyle]::Bold)
$title.Dock = 'Top'; $title.Height = 48; $title.Padding = [Windows.Forms.Padding]::new(18, 8, 0, 0)

$toolbar = [Windows.Forms.FlowLayoutPanel]::new()
$toolbar.Dock = 'Top'; $toolbar.Height = 48; $toolbar.Padding = [Windows.Forms.Padding]::new(14, 5, 14, 5)
$toolbar.BackColor = [Drawing.Color]::FromArgb(31, 35, 46)

function New-Button([string]$text) {
    $button = [Windows.Forms.Button]::new(); $button.Text = $text; $button.AutoSize = $true
    $button.FlatStyle = 'Flat'; $button.ForeColor = [Drawing.Color]::White; $button.BackColor = [Drawing.Color]::FromArgb(92, 55, 135)
    $button.FlatAppearance.BorderSize = 0; return $button
}
$startAll = New-Button 'Iniciar todos'; $stopAll = New-Button 'Parar todos'; $stopSelected = New-Button 'Parar selecionado'; $refresh = New-Button 'Atualizar'
$toolbar.Controls.AddRange(@($startAll, $stopAll, $stopSelected, $refresh))

$split = [Windows.Forms.SplitContainer]::new()
$split.Dock = 'Fill'; $split.Orientation = 'Horizontal'; $split.SplitterDistance = 310
$form.Controls.Add($split)
$form.Controls.Add($toolbar)
$form.Controls.Add($title)

$grid = [Windows.Forms.DataGridView]::new()
$grid.Dock = 'Fill'; $grid.ReadOnly = $true; $grid.AllowUserToAddRows = $false; $grid.RowHeadersVisible = $false
$grid.BackgroundColor = [Drawing.Color]::FromArgb(24, 27, 35); $grid.BorderStyle = 'None'; $grid.SelectionMode = 'FullRowSelect'; $grid.MultiSelect = $false
$grid.AutoSizeRowsMode = 'None'; $grid.RowTemplate.Height = 24; $grid.ScrollBars = 'Vertical'
foreach($column in @(@('key','Chave',0),@('name','Servidor',180),@('port','Porta',70),@('status','Estado',110),@('players','Players',80),@('pid','PID',80),@('action','Ação',90),@('console','Console',90))){
    $c = [Windows.Forms.DataGridViewTextBoxColumn]::new(); $c.Name=$column[0]; $c.HeaderText=$column[1]; $c.Width=$column[2]; $grid.Columns.Add($c) | Out-Null
}
$grid.Columns['key'].Visible = $false
$split.Panel1.Controls.Add($grid)

$consoleTitle = [Windows.Forms.Label]::new(); $consoleTitle.Text = 'Console: Velocity'; $consoleTitle.Dock='Top'; $consoleTitle.Height=28; $consoleTitle.ForeColor=[Drawing.Color]::White; $consoleTitle.Padding=[Windows.Forms.Padding]::new(8,5,0,0)
$console = [Windows.Forms.RichTextBox]::new(); $console.Dock='Fill'; $console.ReadOnly=$true; $console.BackColor=[Drawing.Color]::FromArgb(12,14,19); $console.ForeColor=[Drawing.Color]::FromArgb(218,218,218); $console.Font=[Drawing.Font]::new('Consolas',9); $console.WordWrap=$false
$commandBar = [Windows.Forms.FlowLayoutPanel]::new(); $commandBar.Dock='Bottom'; $commandBar.Height=38; $commandBar.Padding=[Windows.Forms.Padding]::new(8,5,8,5); $commandBar.BackColor=[Drawing.Color]::FromArgb(24,27,35)
$commandInput = [Windows.Forms.TextBox]::new(); $commandInput.Width=760; $commandInput.Height=24; $commandInput.Font=[Drawing.Font]::new('Consolas',9); $commandInput.BackColor=[Drawing.Color]::FromArgb(12,14,19); $commandInput.ForeColor=[Drawing.Color]::White
$sendCommand = New-Button 'Enviar'; $sendCommand.Height=24
$commandBar.Controls.Add($commandInput); $commandBar.Controls.Add($sendCommand)
$split.Panel2.Controls.Add($console); $split.Panel2.Controls.Add($consoleTitle)
$split.Panel2.Controls.Add($commandBar)

$sendCommand.Add_Click({Send-ServerCommand})
$commandInput.Add_KeyDown({param($sender,$event);if($event.KeyCode -eq [Windows.Forms.Keys]::Enter){$event.SuppressKeyPress=$true;Send-ServerCommand}})

function Update-Console {
    $cfg = $servers[$selectedKey]; $consoleTitle.Text = "Console: $($cfg.Name)"
    $file = Get-LogFile $selectedKey
    if(Test-Path $file){ $text = (Get-Content -LiteralPath $file -Tail 180 -ErrorAction SilentlyContinue) -join "`r`n"; if($console.Text -ne $text){$console.Text=$text; $console.SelectionStart=$console.TextLength; $console.ScrollToCaret()} }
}

function Render-Grid([hashtable]$snapshot) {
    foreach($row in $grid.Rows){
        $key = [string]$row.Cells['key'].Value
        $state = if($snapshot.ContainsKey($key)){$snapshot[$key].State}else{'Offline'}
        $color = if($state -eq 'Online'){[Drawing.Color]::FromArgb(80,210,125)}elseif($state -eq 'Ativando'){[Drawing.Color]::FromArgb(245,190,70)}else{[Drawing.Color]::FromArgb(225,90,100)}
        if($snapshot.ContainsKey($key)){$playerCache[$key]=$snapshot[$key].Players}else{$playerCache[$key]='-'}
        $row.Cells['status'].Value=$state; $row.Cells['status'].Style.ForeColor=$color; $row.Cells['players'].Value=$playerCache[$key]; $row.Cells['action'].Value=if($state -ne 'Offline'){'Parar'}else{'Iniciar'}
        $row.Cells['pid'].Value=if($hostPids.ContainsKey($key)){$hostPids[$key]}else{'-'}
    }
    Update-Console
}

function Probe-Servers {
    $keys=@($servers.Keys)
    foreach($row in $grid.Rows){
        $key=[string]$row.Cells['key'].Value; $cfg=$servers[$key]
        $online=Test-Port $cfg.Port; $alive=$false
        if($hostPids.ContainsKey($key)){try{$alive=-not (Get-Process -Id $hostPids[$key] -ErrorAction Stop).HasExited}catch{$alive=$false}}
        if($online){$state='Online';$color=[Drawing.Color]::FromArgb(80,210,125)}elseif($alive){$state='Ativando';$color=[Drawing.Color]::FromArgb(245,190,70)}else{$state='Offline';$color=[Drawing.Color]::FromArgb(225,90,100)}
        $row.Cells['status'].Value=$state; $row.Cells['status'].Style.ForeColor=$color; $row.Cells['action'].Value=if($state -ne 'Offline'){'Parar'}else{'Iniciar'}; $row.Cells['pid'].Value=if($hostPids.ContainsKey($key)){$hostPids[$key]}else{'-'}
        if($state -ne 'Online'){$playerCache[$key]='-'}
    }
    $script:probeIndex=($script:probeIndex+1)%$keys.Count
    $probeKey=$keys[$script:probeIndex]
    $probeRow=$grid.Rows | Where-Object { [string]$_.Cells['key'].Value -eq $probeKey }
    if($probeRow -and [string]$probeRow.Cells['status'].Value -eq 'Online'){$playerCache[$probeKey]=Get-PlayerCount $servers[$probeKey].Port}
    foreach($row in $grid.Rows){$key=[string]$row.Cells['key'].Value;$row.Cells['players'].Value=if($playerCache.ContainsKey($key)){$playerCache[$key]}else{'-'}}
    Update-Console
}

foreach($key in $servers.Keys){$row=$grid.Rows.Add();$grid.Rows[$row].Cells['key'].Value=$key;$grid.Rows[$row].Cells['name'].Value=$servers[$key].Name;$grid.Rows[$row].Cells['port'].Value=$servers[$key].Port;$grid.Rows[$row].Cells['console'].Value='Abrir';}
$grid.ClearSelection()
$grid.CurrentCell = $grid.Rows[0].Cells['name']
$grid.Rows[0].Selected = $true
$grid.FirstDisplayedScrollingRowIndex = 0
$grid.add_CellClick({param($sender,$event); if($event.RowIndex -lt 0){return}; $key=[string]$grid.Rows[$event.RowIndex].Cells['key'].Value; if($grid.Columns[$event.ColumnIndex].Name -eq 'action'){if($grid.Rows[$event.RowIndex].Cells['action'].Value -eq 'Parar'){Stop-Server $key}else{Start-Server $key}}elseif($grid.Columns[$event.ColumnIndex].Name -eq 'console'){$selectedKey=$key}; Probe-Servers})
$grid.add_SelectionChanged({if($grid.SelectedRows.Count){$selectedKey=[string]$grid.SelectedRows[0].Cells['key'].Value;Update-Console}})
$startAll.Add_Click({
    foreach($row in $grid.Rows){$row.Cells['status'].Value='Ativando';$row.Cells['status'].Style.ForeColor=[Drawing.Color]::FromArgb(245,190,70);$row.Cells['action'].Value='Parar'}
    $form.Refresh()
    foreach($key in @('lobby','smp','creative','randomkits','bridge','velocity')){Start-Server $key}
    Probe-Servers
})
$stopAll.Add_Click({foreach($key in @('lobby','smp','creative','randomkits','bridge','velocity')){Stop-Server $key};foreach($row in $grid.Rows){$row.Cells['status'].Value='Parando';$row.Cells['status'].Style.ForeColor=[Drawing.Color]::FromArgb(245,190,70)};$form.Refresh();Probe-Servers})
$stopSelected.Add_Click({Stop-Server $selectedKey;Probe-Servers})
$refresh.Add_Click({Probe-Servers})

$timer = [Windows.Forms.Timer]::new(); $timer.Interval=1200; $script:probeIndex=-1; $timer.Add_Tick({Probe-Servers}); $timer.Start()
$grid.Rows[0].Selected=$true
$form.Add_Shown({$grid.ClearSelection();$grid.CurrentCell=$grid.Rows[0].Cells['name'];$grid.Rows[0].Selected=$true;$grid.FirstDisplayedScrollingRowIndex=0})
$form.Add_FormClosed({$timer.Stop()})
Render-Grid @{}
Probe-Servers
[void]$form.ShowDialog()
