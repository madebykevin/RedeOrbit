[CmdletBinding()]
param(
    [string]$ConfigPath,
    [switch]$Test
)
# Gerenciador de servidores da Rede Orbit.
# Lista os servidores de servers.json, mostra o estado de cada um e dá um console por servidor.
# Os processos Java ficam presos a este programa: ao fechá-lo, ele pede para parar tudo com segurança.
$ErrorActionPreference = 'Stop'
$script:Root = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $ConfigPath) { $ConfigPath = Join-Path $script:Root 'servers.json' }
$script:LogDir = Join-Path $script:Root 'manager-logs'
[IO.Directory]::CreateDirectory($script:LogDir) | Out-Null

function Write-ManagerLog([string]$message) {
    try { Add-Content -LiteralPath (Join-Path $script:LogDir 'manager.log') -Value ("[{0}] {1}" -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $message) -Encoding UTF8 } catch { }
}

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

if (-not ('OrbitProc' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Collections.Concurrent;
using System.Diagnostics;
using System.IO;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;

public sealed class OrbitProc
{
    public readonly ConcurrentQueue<string> Lines = new ConcurrentQueue<string>();
    private Process proc;
    private StreamWriter input;
    private readonly object gate = new object();
    public int Pid;
    public DateTime StartedAt;
    public volatile bool Exited;
    public int ExitCode;
    public volatile bool Ready;
    public volatile bool StopRequested;
    public volatile bool RestartRequested;
    public string Error;

    [DllImport("kernel32.dll")] private static extern uint GetConsoleCP();
    [DllImport("kernel32.dll")] private static extern bool SetConsoleCP(uint cp);

    public bool Start(string file, string args, string dir)
    {
        try
        {
            ProcessStartInfo psi = new ProcessStartInfo(file, args);
            psi.WorkingDirectory = dir;
            psi.UseShellExecute = false;
            psi.CreateNoWindow = true;
            psi.RedirectStandardInput = true;
            psi.RedirectStandardOutput = true;
            psi.RedirectStandardError = true;
            psi.StandardOutputEncoding = Encoding.UTF8;
            psi.StandardErrorEncoding = Encoding.UTF8;
            // Com o console em UTF-8 (65001) o .NET injeta um BOM na primeira linha enviada ao servidor.
            // Troca temporariamente a página de código só durante a criação do processo.
            uint oldCp = 0; bool changed = false;
            try { oldCp = GetConsoleCP(); if (oldCp == 65001) changed = SetConsoleCP(1252); } catch { }
            Process p;
            try { p = Process.Start(psi); }
            finally { if (changed) { try { SetConsoleCP(oldCp); } catch { } } }
            proc = p;
            Pid = p.Id;
            StartedAt = DateTime.Now;
            input = new StreamWriter(p.StandardInput.BaseStream, new UTF8Encoding(false));
            input.AutoFlush = true;
            Thread t1 = new Thread(delegate() { Pump(p.StandardOutput); });
            Thread t2 = new Thread(delegate() { Pump(p.StandardError); });
            t1.IsBackground = true; t2.IsBackground = true;
            t1.Start(); t2.Start();
            Thread w = new Thread(delegate()
            {
                p.WaitForExit();
                t1.Join(3000); t2.Join(3000);
                try { ExitCode = p.ExitCode; } catch { }
                Exited = true;
            });
            w.IsBackground = true;
            w.Start();
            return true;
        }
        catch (Exception ex)
        {
            Error = ex.Message;
            Exited = true;
            return false;
        }
    }

    private void Pump(StreamReader r)
    {
        try { string l; while ((l = r.ReadLine()) != null) Lines.Enqueue(l); }
        catch { }
    }

    public bool Send(string cmd)
    {
        lock (gate)
        {
            if (Exited || input == null) return false;
            try { input.WriteLine(cmd); return true; }
            catch { return false; }
        }
    }

    public void Kill()
    {
        StopRequested = true;
        try
        {
            ProcessStartInfo k = new ProcessStartInfo("taskkill", "/PID " + Pid + " /T /F");
            k.CreateNoWindow = true;
            k.UseShellExecute = false;
            Process.Start(k);
        }
        catch { try { proc.Kill(); } catch { } }
    }

    public void Dispose()
    {
        try { if (proc != null) proc.Dispose(); } catch { }
    }
}

public sealed class PortProbe
{
    public volatile bool Open;
    public volatile int Players = -1;
    private volatile bool busy;

    public void Run(int port, bool players)
    {
        if (busy) return;
        busy = true;
        ThreadPool.QueueUserWorkItem(delegate(object o)
        {
            try
            {
                bool open = IsOpen(port);
                if (!open) Players = -1;
                else if (players) Players = Query(port);
                Open = open;
            }
            catch { }
            finally { busy = false; }
        });
    }

    public static bool IsOpen(int port)
    {
        TcpClient c = new TcpClient();
        try
        {
            IAsyncResult ar = c.BeginConnect("127.0.0.1", port, null, null);
            if (!ar.AsyncWaitHandle.WaitOne(250)) return false;
            c.EndConnect(ar);
            return true;
        }
        catch { return false; }
        finally { try { c.Close(); } catch { } }
    }

    public static int Query(int port)
    {
        try
        {
            using (TcpClient c = new TcpClient())
            {
                IAsyncResult ar = c.BeginConnect("127.0.0.1", port, null, null);
                if (!ar.AsyncWaitHandle.WaitOne(300)) return -1;
                c.EndConnect(ar);
                c.ReceiveTimeout = 800;
                c.SendTimeout = 800;
                NetworkStream s = c.GetStream();
                MemoryStream hs = new MemoryStream();
                WriteVar(hs, 0);
                WriteVar(hs, 760);
                byte[] host = Encoding.UTF8.GetBytes("127.0.0.1");
                WriteVar(hs, host.Length);
                hs.Write(host, 0, host.Length);
                hs.WriteByte((byte)(port >> 8));
                hs.WriteByte((byte)(port & 255));
                WriteVar(hs, 1);
                Packet(s, hs.ToArray());
                Packet(s, new byte[] { 0 });
                ReadVar(s);
                ReadVar(s);
                int jl = ReadVar(s);
                if (jl <= 0 || jl > 1000000) return -1;
                byte[] buf = new byte[jl];
                int off = 0;
                while (off < jl)
                {
                    int n = s.Read(buf, off, jl - off);
                    if (n <= 0) return -1;
                    off += n;
                }
                Match m = Regex.Match(Encoding.UTF8.GetString(buf), "\"online\"\\s*:\\s*(\\d+)");
                return m.Success ? int.Parse(m.Groups[1].Value) : -1;
            }
        }
        catch { return -1; }
    }

    private static void WriteVar(Stream s, int v)
    {
        uint u = (uint)v;
        do
        {
            byte b = (byte)(u & 127);
            u >>= 7;
            if (u != 0) b |= 128;
            s.WriteByte(b);
        } while (u != 0);
    }

    private static int ReadVar(Stream s)
    {
        int result = 0, shift = 0, b;
        do
        {
            b = s.ReadByte();
            if (b < 0) throw new IOException("fim");
            result |= (b & 127) << shift;
            shift += 7;
            if (shift > 35) throw new IOException("varint");
        } while ((b & 128) != 0);
        return result;
    }

    private static void Packet(Stream s, byte[] body)
    {
        MemoryStream m = new MemoryStream();
        WriteVar(m, body.Length);
        m.Write(body, 0, body.Length);
        byte[] all = m.ToArray();
        s.Write(all, 0, all.Length);
        s.Flush();
    }
}

public static class OrbitNative
{
    [DllImport("user32.dll")] private static extern bool SetProcessDPIAware();
    public static void DpiAware() { try { SetProcessDPIAware(); } catch { } }
}
'@
}

# ---------- configuração ----------
$configFull = (Resolve-Path -LiteralPath $ConfigPath).Path
$configDir = Split-Path -Parent $configFull
$cfg = Get-Content -LiteralPath $configFull -Raw -Encoding UTF8 | ConvertFrom-Json
$script:Java = if ($cfg.java) { [string]$cfg.java } else { 'java' }
$script:JavaFlags = ($script:Java -match 'java')
$script:Servers = [ordered]@{}
foreach ($e in $cfg.servers) {
    $dir = if ([IO.Path]::IsPathRooted([string]$e.dir)) { [string]$e.dir } else { Join-Path $configDir ([string]$e.dir) }
    $script:Servers[[string]$e.key] = [pscustomobject]@{
        Key = [string]$e.key; Name = [string]$e.name; Port = [int]$e.port
        Dir = [IO.Path]::GetFullPath($dir); Args = [string]$e.args
        Stop = $(if ($e.stop) { [string]$e.stop } else { 'stop' })
        Proc = $null; Probe = (New-Object PortProbe); Status = 'Parado'; Crashed = $false; LastCode = $null
        PendingStart = $null; PendingRestart = $false; ExitedAt = [datetime]::MinValue
        NextProbe = [datetime]::MinValue; ProbeCount = 0
        Rtb = $null; Card = $null; Dot = $null; NameLbl = $null; StatusLbl = $null; DetailLbl = $null
        BtnStart = $null; BtnRestart = $null; BtnStop = $null
        ShownStatus = ''; ShownDetail = ''
        History = (New-Object 'System.Collections.Generic.List[string]'); HistPos = 0
    }
}
if ($script:Servers.Count -eq 0) { throw "Nenhum servidor em $configFull" }
$script:Selected = @($script:Servers.Keys)[0]
$script:Closing = $false
$script:ForceClose = $false
$script:CloseDeadline = [datetime]::MaxValue

# ---------- aparência ----------
function Col([string]$hex) { [Drawing.ColorTranslator]::FromHtml($hex) }
$script:StatusColor = @{ 'Parado' = '#8b949e'; 'Iniciando' = '#e3b341'; 'Online' = '#3fb950'; 'Parando' = '#f0883e'; 'Reiniciando' = '#58a6ff'; 'Caiu' = '#f85149'; 'Externo' = '#39c5cf' }
$script:StatusLabel = @{ 'Externo' = 'Online (externo)' }
$script:KindColor = @{ 'info' = '#c9d1d9'; 'warn' = '#e3b341'; 'err' = '#ff7b72'; 'cmd' = '#79c0ff'; 'mgr' = '#a5a5ff'; 'hist' = '#6e7681' }
$script:AnsiRx = [regex]::new("\x1B\[[0-9;?]*[A-Za-z]")
$script:DoneRx = [regex]::new('Done \(\d')

function Get-LineKind([string]$t) {
    if ($t.StartsWith('[Gerenciador]')) { return 'mgr' }
    if ($t.StartsWith('> ')) { return 'cmd' }
    if ($t -match '(?:/|\s)(?:ERROR|FATAL|SEVERE)\]' -or $t -match '^\s+at \S' -or $t -match 'Exception') { return 'err' }
    if ($t -match '(?:/|\s)WARN(?:ING)?\]') { return 'warn' }
    return 'info'
}

function Add-ConsoleLine($s, [string]$text, [string]$kind = 'auto') {
    $text = $script:AnsiRx.Replace($text, '').TrimEnd("`r")
    if ($kind -eq 'auto') { $kind = Get-LineKind $text }
    $rtb = $s.Rtb
    if ($rtb.TextLength -gt 600000) { $rtb.Select(0, 200000); $rtb.SelectedText = '' }
    $rtb.SelectionStart = $rtb.TextLength
    $rtb.SelectionLength = 0
    $rtb.SelectionColor = Col $script:KindColor[$kind]
    $rtb.AppendText($text + "`n")
}

function Format-Span([TimeSpan]$t) {
    if ($t.TotalHours -ge 24) { return ('{0}d {1}h' -f [int]$t.TotalDays, $t.Hours) }
    if ($t.TotalHours -ge 1) { return ('{0}h {1:00}m' -f [int][math]::Floor($t.TotalHours), $t.Minutes) }
    return ('{0}m {1:00}s' -f $t.Minutes, $t.Seconds)
}

# ---------- ações ----------
function Start-ManagedServer($s) {
    if ($s.Proc) { return }
    if ($s.Probe.Open) { Add-ConsoleLine $s '[Gerenciador] A porta já está em uso por outro processo. Feche o outro servidor primeiro.' 'mgr'; return }
    if (-not (Test-Path -LiteralPath $s.Dir)) { Add-ConsoleLine $s "[Gerenciador] Pasta não encontrada: $($s.Dir)" 'mgr'; $s.Crashed = $true; return }
    $javaArgs = $s.Args
    if ($script:JavaFlags) { $javaArgs = '-Dfile.encoding=UTF-8 -Dstdin.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 ' + $javaArgs }
    $p = New-Object OrbitProc
    Add-ConsoleLine $s "[Gerenciador] Iniciando $($s.Name)..." 'mgr'
    if (-not $p.Start($script:Java, $javaArgs, $s.Dir)) {
        Add-ConsoleLine $s "[Gerenciador] Falha ao iniciar: $($p.Error)" 'mgr'
        $s.Crashed = $true
        return
    }
    $s.Proc = $p; $s.Crashed = $false; $s.PendingStart = $null; $s.PendingRestart = $false
}

function Stop-ManagedServer($s, [bool]$restart = $false) {
    $p = $s.Proc
    if (-not $p -or $p.StopRequested) { return }
    $p.StopRequested = $true
    $p.RestartRequested = $restart
    Add-ConsoleLine $s "[Gerenciador] Enviando '$($s.Stop)'..." 'mgr'
    if (-not $p.Send($s.Stop)) { Add-ConsoleLine $s '[Gerenciador] Não consegui enviar o comando de parada. Use Forçar.' 'mgr' }
}

function Stop-ForceServer($s) {
    if (-not $s.Proc) { return }
    Add-ConsoleLine $s '[Gerenciador] Forçando encerramento do processo.' 'mgr'
    $s.Proc.RestartRequested = $false
    $s.Proc.Kill()
}

function Restart-ManagedServer($s) {
    if ($s.Proc) { Stop-ManagedServer $s $true }
    elseif (-not $s.PendingStart) { Start-ManagedServer $s }
}

function Start-AllServers {
    $delay = 0.0
    $order = @($script:Servers.Values | Where-Object { $_.Key -ne 'velocity' }) + @($script:Servers.Values | Where-Object { $_.Key -eq 'velocity' })
    foreach ($s in $order) {
        if ($s.Proc -or $s.PendingStart -or $s.Probe.Open) { continue }
        $s.PendingStart = (Get-Date).AddSeconds($delay)
        $s.PendingRestart = $false
        $delay += 1.5
    }
}

function Stop-AllServers {
    foreach ($s in $script:Servers.Values) {
        $s.PendingStart = $null
        if ($s.Proc) { Stop-ManagedServer $s $false }
    }
}

function Send-ServerCommand($s, [string]$text) {
    $t = $text.Trim()
    if (-not $t -or -not $s.Proc) { return }
    if ($t.StartsWith('/')) { $t = $t.Substring(1) }
    if ($t -ieq $s.Stop -or $t -ieq 'stop') { $s.Proc.StopRequested = $true }
    Add-ConsoleLine $s "> $t" 'cmd'
    if (-not $s.Proc.Send($t)) { Add-ConsoleLine $s '[Gerenciador] Não foi possível enviar o comando.' 'mgr' }
    if ($s.History.Count -eq 0 -or $s.History[$s.History.Count - 1] -ne $t) { $s.History.Add($t) }
    $s.HistPos = $s.History.Count
}

# ---------- ciclo principal ----------
function Get-ServerStatus($s, [datetime]$now) {
    $p = $s.Proc
    if ($p) {
        if ($p.RestartRequested) { return 'Reiniciando' }
        if ($p.StopRequested) { return 'Parando' }
        if ($p.Ready) { return 'Online' }
        return 'Iniciando'
    }
    if ($s.PendingStart) { if ($s.PendingRestart) { return 'Reiniciando' } else { return 'Iniciando' } }
    if ($s.Probe.Open -and ($now - $s.ExitedAt).TotalSeconds -gt 4) { return 'Externo' }
    if ($s.Crashed) { return 'Caiu' }
    return 'Parado'
}

function Get-ServerDetail($s, [string]$status, [datetime]$now) {
    $p = $s.Proc
    switch ($status) {
        'Online' {
            $d = "porta $($s.Port)"
            if ($s.Probe.Players -ge 0) { $d += " · $($s.Probe.Players) online" }
            return "$d · $(Format-Span ($now - $p.StartedAt))"
        }
        'Iniciando' { if ($p) { return "carregando há $(Format-Span ($now - $p.StartedAt))" } else { return "porta $($s.Port) · na fila para iniciar" } }
        'Parando' { return 'salvando e encerrando...' }
        'Reiniciando' { return 'reinicia ao encerrar' }
        'Caiu' { if ($null -ne $s.LastCode) { return "encerrou com código $($s.LastCode)" } else { return 'não foi possível iniciar' } }
        'Externo' { return "porta $($s.Port) · iniciado por fora" }
        default { return "porta $($s.Port)" }
    }
}

function Set-ButtonLook($button, [bool]$enabled, [string]$onColor) {
    $button.Enabled = $enabled
    if ($enabled) { $button.BackColor = Col $onColor; $button.ForeColor = Col '#ffffff' }
    else { $button.BackColor = Col '#2b3038'; $button.ForeColor = Col '#6e7681' }
}

function Update-ServerCard($s, [string]$status, [string]$detail) {
    $color = Col $script:StatusColor[$status]
    $label = if ($script:StatusLabel.ContainsKey($status)) { $script:StatusLabel[$status] } else { $status }
    $s.Dot.ForeColor = $color
    $s.StatusLbl.ForeColor = $color
    $s.StatusLbl.Text = $label
    $s.DetailLbl.Text = $detail
    Set-ButtonLook $s.BtnStart ($status -in 'Parado', 'Caiu') '#238636'
    Set-ButtonLook $s.BtnRestart ($status -in 'Iniciando', 'Online') '#1f6feb'
    $busy = ($status -in 'Parando', 'Reiniciando') -and $s.Proc
    $s.BtnStop.Text = $(if ($busy) { 'Forçar' } else { 'Parar' })
    Set-ButtonLook $s.BtnStop (($status -in 'Iniciando', 'Online') -or $busy) '#da3633'
}

function Update-SelectionUi {
    $s = $script:Servers[$script:Selected]
    foreach ($o in $script:Servers.Values) { $o.Card.BackColor = Col $(if ($o.Key -eq $script:Selected) { '#2b3342' } else { '#20242c' }) }
    $label = if ($script:StatusLabel.ContainsKey($s.Status)) { $script:StatusLabel[$s.Status] } else { $s.Status }
    $script:ConsoleTitle.Text = "Console  ·  $($s.Name)  ·  $label"
    $script:ConsoleTitle.ForeColor = Col $script:StatusColor[$s.Status]
    $can = [bool]$s.Proc
    $script:InputBox.Enabled = $can
    $script:SendButton.Enabled = $can
}

function Select-Server([string]$key) {
    if (-not $script:Servers.Contains($key)) { return }
    $script:Selected = $key
    $s = $script:Servers[$key]
    $s.Rtb.BringToFront()
    if ($script:AutoScroll.Checked) { $s.Rtb.SelectionStart = $s.Rtb.TextLength; $s.Rtb.ScrollToCaret() }
    Update-SelectionUi
    if ($script:InputBox.Enabled) { $script:InputBox.Focus() | Out-Null }
}

function Invoke-Tick {
    $now = Get-Date
    foreach ($s in $script:Servers.Values) {
        $p = $s.Proc
        if ($p) {
            $n = 0; $line = $null
            while ($n -lt 400 -and $p.Lines.TryDequeue([ref]$line)) {
                $n++
                $clean = $script:AnsiRx.Replace($line, '')
                if (-not $p.Ready -and $script:DoneRx.IsMatch($clean)) { $p.Ready = $true }
                Add-ConsoleLine $s $clean
            }
            if ($n -gt 0 -and $s.Key -eq $script:Selected -and $script:AutoScroll.Checked) { $s.Rtb.SelectionStart = $s.Rtb.TextLength; $s.Rtb.ScrollToCaret() }
            if ($p.Exited -and $p.Lines.IsEmpty) {
                $code = $p.ExitCode
                $wantedRestart = $p.RestartRequested
                $wasStopped = $p.StopRequested
                Add-ConsoleLine $s "[Gerenciador] Servidor encerrado (código $code)." 'mgr'
                $p.Dispose()
                $s.Proc = $null; $s.LastCode = $code; $s.ExitedAt = $now
                $s.Probe.Open = $false; $s.Probe.Players = -1
                if ($wantedRestart -and -not $script:Closing) { $s.PendingStart = $now.AddSeconds(1.5); $s.PendingRestart = $true; $s.Crashed = $false }
                else { $s.Crashed = ($code -ne 0 -and -not $wasStopped) }
                $p = $null
            }
        }
        if ($s.PendingStart -and -not $s.Proc -and $now -ge $s.PendingStart) {
            $s.PendingStart = $null
            if (-not $script:Closing) { Start-ManagedServer $s }
        }
        if ($now -ge $s.NextProbe) {
            $s.ProbeCount++
            $s.Probe.Run($s.Port, ($s.ProbeCount % 2 -eq 0))
            $s.NextProbe = $now.AddSeconds(2)
        }
        if ($s.Proc -and -not $s.Proc.Ready -and -not $s.Proc.StopRequested -and $s.Probe.Open) { $s.Proc.Ready = $true }
        $status = Get-ServerStatus $s $now
        $detail = Get-ServerDetail $s $status $now
        $s.Status = $status
        if ($status -ne $s.ShownStatus -or $detail -ne $s.ShownDetail) {
            Update-ServerCard $s $status $detail
            $s.ShownStatus = $status; $s.ShownDetail = $detail
            if ($s.Key -eq $script:Selected) { Update-SelectionUi }
        }
    }
    if ($script:Closing) {
        $alive = @($script:Servers.Values | Where-Object { $_.Proc })
        if ($alive.Count -eq 0) { $script:ForceClose = $true; $script:Form.Close(); return }
        if ($now -gt $script:CloseDeadline) { foreach ($s in $alive) { Stop-ForceServer $s }; $script:CloseDeadline = [datetime]::MaxValue }
    }
}

# ---------- interface ----------
[OrbitNative]::DpiAware()
[Windows.Forms.Application]::EnableVisualStyles()
[Windows.Forms.Application]::SetUnhandledExceptionMode('CatchException')
[Windows.Forms.Application]::add_ThreadException({ param($sender, $e) Write-ManagerLog ("Exceção: " + $e.Exception.ToString()) })
$fontUi = New-Object Drawing.Font('Segoe UI', 10)
$fontBold = New-Object Drawing.Font('Segoe UI Semibold', 11.5)
$fontSmall = New-Object Drawing.Font('Segoe UI', 8.5)
$fontMono = New-Object Drawing.Font('Consolas', 10)

function New-Label([string]$text, $font, [string]$color) {
    $l = New-Object Windows.Forms.Label
    $l.Text = $text; $l.Font = $font; $l.ForeColor = Col $color; $l.AutoSize = $false; $l.BackColor = [Drawing.Color]::Transparent
    return $l
}
function New-FlatButton([string]$text, [int]$w, [int]$h, [string]$bg) {
    $b = New-Object Windows.Forms.Button
    $b.Text = $text; $b.Size = New-Object Drawing.Size($w, $h); $b.FlatStyle = 'Flat'
    $b.FlatAppearance.BorderSize = 0; $b.UseVisualStyleBackColor = $false
    $b.BackColor = Col $bg; $b.ForeColor = Col '#ffffff'; $b.Font = $fontUi; $b.Cursor = 'Hand'
    return $b
}
function New-Table([int]$cols, [int]$rows) {
    $t = New-Object Windows.Forms.TableLayoutPanel
    $t.Dock = 'Fill'; $t.ColumnCount = $cols; $t.RowCount = $rows; $t.Margin = New-Object Windows.Forms.Padding(0)
    return $t
}
function Add-Style($table, [string]$axis, [string]$type, [single]$size) {
    if ($axis -eq 'col') { [void]$table.ColumnStyles.Add((New-Object Windows.Forms.ColumnStyle($type, $size))) }
    else { [void]$table.RowStyles.Add((New-Object Windows.Forms.RowStyle($type, $size))) }
}

$handlerSelect = { param($sender, $e) Select-Server ([string]$sender.Tag) }
$handlerStart = { param($sender, $e) Start-ManagedServer $script:Servers[[string]$sender.Tag]; Select-Server ([string]$sender.Tag) }
$handlerRestart = {
    param($sender, $e)
    $s = $script:Servers[[string]$sender.Tag]
    Select-Server $s.Key
    Restart-ManagedServer $s
}
$handlerStop = {
    param($sender, $e)
    $s = $script:Servers[[string]$sender.Tag]
    Select-Server $s.Key
    if (-not $s.Proc) { return }
    if ($s.Proc.StopRequested) {
        $r = [Windows.Forms.MessageBox]::Show("O servidor $($s.Name) ainda está encerrando.`nForçar o encerramento pode perder dados que ainda não foram salvos.`n`nForçar mesmo assim?", 'Orbit', 'YesNo', 'Warning')
        if ($r -eq 'Yes') { Stop-ForceServer $s }
    } else { Stop-ManagedServer $s $false }
}

function New-ServerCard($s) {
    $card = New-Object Windows.Forms.Panel
    $card.Size = New-Object Drawing.Size(428, 78); $card.Margin = New-Object Windows.Forms.Padding(0, 0, 0, 8)
    $card.BackColor = Col '#20242c'; $card.Cursor = 'Hand'; $card.Tag = $s.Key
    $card.Add_Click($handlerSelect)
    $dot = New-Label ([string][char]0x25CF) (New-Object Drawing.Font('Segoe UI', 16)) '#8b949e'
    $dot.Location = New-Object Drawing.Point(10, 14); $dot.Size = New-Object Drawing.Size(28, 36); $dot.Tag = $s.Key
    $name = New-Label $s.Name $fontBold '#e6edf3'
    $name.Location = New-Object Drawing.Point(40, 8); $name.Size = New-Object Drawing.Size(150, 24); $name.Tag = $s.Key
    $status = New-Label 'Parado' $fontUi '#8b949e'
    $status.Location = New-Object Drawing.Point(40, 32); $status.Size = New-Object Drawing.Size(150, 20); $status.Tag = $s.Key
    $detail = New-Label '' $fontSmall '#8b949e'
    $detail.Location = New-Object Drawing.Point(40, 54); $detail.Size = New-Object Drawing.Size(180, 18); $detail.Tag = $s.Key
    foreach ($c in @($dot, $name, $status, $detail)) { $c.Cursor = 'Hand'; $c.Add_Click($handlerSelect); $card.Controls.Add($c) }
    $bStart = New-FlatButton 'Iniciar' 60 30 '#238636'; $bStart.Location = New-Object Drawing.Point(226, 24); $bStart.Tag = $s.Key; $bStart.Add_Click($handlerStart)
    $bRestart = New-FlatButton 'Reiniciar' 66 30 '#1f6feb'; $bRestart.Location = New-Object Drawing.Point(290, 24); $bRestart.Tag = $s.Key; $bRestart.Add_Click($handlerRestart)
    $bStop = New-FlatButton 'Parar' 60 30 '#da3633'; $bStop.Location = New-Object Drawing.Point(360, 24); $bStop.Tag = $s.Key; $bStop.Add_Click($handlerStop)
    $bStart.Font = $fontSmall; $bRestart.Font = $fontSmall; $bStop.Font = $fontSmall
    foreach ($b in @($bStart, $bRestart, $bStop)) { $card.Controls.Add($b) }
    $s.Card = $card; $s.Dot = $dot; $s.NameLbl = $name; $s.StatusLbl = $status; $s.DetailLbl = $detail
    $s.BtnStart = $bStart; $s.BtnRestart = $bRestart; $s.BtnStop = $bStop
    return $card
}

$script:Form = New-Object Windows.Forms.Form
$form = $script:Form
$form.Text = 'Rede Orbit - Gerenciador de servidores'
$form.AutoScaleDimensions = New-Object Drawing.SizeF(96, 96)
$form.AutoScaleMode = 'Dpi'
$form.Size = New-Object Drawing.Size(1320, 800)
$form.MinimumSize = New-Object Drawing.Size(1100, 640)
$form.StartPosition = 'CenterScreen'
$form.BackColor = Col '#0f1115'
$form.Font = $fontUi

$main = New-Table 2 2
Add-Style $main 'col' 'Percent' 100; Add-Style $main 'col' 'Absolute' 460
Add-Style $main 'row' 'Absolute' 68; Add-Style $main 'row' 'Percent' 100
$main.Padding = New-Object Windows.Forms.Padding(10)

# cabeçalho
$header = New-Table 3 1
Add-Style $header 'col' 'Absolute' 440; Add-Style $header 'col' 'Percent' 100; Add-Style $header 'col' 'Absolute' 440
Add-Style $header 'row' 'Percent' 100
$header.BackColor = Col '#1b1e24'
$script:Title = New-Label 'Gerenciador de servidores' (New-Object Drawing.Font('Segoe UI Semibold', 18)) '#e6edf3'
$script:Title.Dock = 'Fill'; $script:Title.TextAlign = 'MiddleCenter'
$headerButtons = New-Object Windows.Forms.FlowLayoutPanel
$headerButtons.Dock = 'Fill'; $headerButtons.FlowDirection = 'RightToLeft'; $headerButtons.Padding = New-Object Windows.Forms.Padding(0, 14, 12, 0)
$btnStopAll = New-FlatButton 'Parar tudo' 120 36 '#da3633'
$btnStartAll = New-FlatButton 'Iniciar tudo' 120 36 '#238636'
$btnDeploy = New-FlatButton 'Compilar e enviar plugins' 200 36 '#8957e5'
$btnDeploy.Add_Click({
        $deploy = Join-Path $script:Root 'atualizar.ps1'
        $cmd = "& '$deploy'; Write-Host ''; Write-Host 'Reinicie os servidores alterados para aplicar.'; Read-Host 'Enter para fechar'"
        Start-Process powershell.exe -ArgumentList '-NoProfile', '-ExecutionPolicy', 'Bypass', '-Command', $cmd
    })
$btnStopAll.Add_Click({
        $n = @($script:Servers.Values | Where-Object { $_.Proc }).Count
        if ($n -eq 0) { return }
        $r = [Windows.Forms.MessageBox]::Show("Parar $n servidor(es) em execução?", 'Orbit', 'YesNo', 'Question')
        if ($r -eq 'Yes') { Stop-AllServers }
    })
$btnStartAll.Add_Click({ Start-AllServers })
$headerButtons.Controls.Add($btnStopAll); $headerButtons.Controls.Add($btnStartAll); $headerButtons.Controls.Add($btnDeploy)
$header.Controls.Add((New-Object Windows.Forms.Panel), 0, 0)
$header.Controls.Add($script:Title, 1, 0)
$header.Controls.Add($headerButtons, 2, 0)
$main.Controls.Add($header, 0, 0); $main.SetColumnSpan($header, 2)

# console
$left = New-Table 1 3
Add-Style $left 'col' 'Percent' 100
Add-Style $left 'row' 'Absolute' 36; Add-Style $left 'row' 'Percent' 100; Add-Style $left 'row' 'Absolute' 50
$left.Padding = New-Object Windows.Forms.Padding(0, 10, 10, 0)
$consoleHead = New-Table 2 1
Add-Style $consoleHead 'col' 'Percent' 100; Add-Style $consoleHead 'col' 'Absolute' 200; Add-Style $consoleHead 'row' 'Percent' 100
$script:ConsoleTitle = New-Label 'Console' $fontBold '#e6edf3'
$script:ConsoleTitle.Dock = 'Fill'; $script:ConsoleTitle.TextAlign = 'MiddleLeft'
$script:AutoScroll = New-Object Windows.Forms.CheckBox
$script:AutoScroll.Text = 'Rolar automaticamente'; $script:AutoScroll.Checked = $true; $script:AutoScroll.ForeColor = Col '#8b949e'
$script:AutoScroll.Dock = 'Fill'; $script:AutoScroll.CheckAlign = 'MiddleLeft'
$consoleHead.Controls.Add($script:ConsoleTitle, 0, 0); $consoleHead.Controls.Add($script:AutoScroll, 1, 0)
$host1 = New-Object Windows.Forms.Panel
$host1.Dock = 'Fill'; $host1.BackColor = Col '#0d1117'; $host1.Padding = New-Object Windows.Forms.Padding(1)
$inputRow = New-Table 2 1
Add-Style $inputRow 'col' 'Percent' 100; Add-Style $inputRow 'col' 'Absolute' 100; Add-Style $inputRow 'row' 'Percent' 100
$inputRow.Padding = New-Object Windows.Forms.Padding(0, 10, 0, 0)
$script:InputBox = New-Object Windows.Forms.TextBox
$script:InputBox.Dock = 'Fill'; $script:InputBox.Font = New-Object Drawing.Font('Consolas', 11)
$script:InputBox.BackColor = Col '#161b22'; $script:InputBox.ForeColor = Col '#e6edf3'; $script:InputBox.BorderStyle = 'FixedSingle'; $script:InputBox.Enabled = $false
$script:SendButton = New-FlatButton 'Enviar' 90 30 '#1f6feb'
$script:SendButton.Dock = 'Fill'; $script:SendButton.Margin = New-Object Windows.Forms.Padding(8, 0, 0, 0); $script:SendButton.Enabled = $false
$inputRow.Controls.Add($script:InputBox, 0, 0); $inputRow.Controls.Add($script:SendButton, 1, 0)
$left.Controls.Add($consoleHead, 0, 0); $left.Controls.Add($host1, 0, 1); $left.Controls.Add($inputRow, 0, 2)
$main.Controls.Add($left, 0, 1)

# lista de servidores
$flow = New-Object Windows.Forms.FlowLayoutPanel
$flow.Dock = 'Fill'; $flow.FlowDirection = 'TopDown'; $flow.WrapContents = $false; $flow.AutoScroll = $true
$flow.Padding = New-Object Windows.Forms.Padding(0, 10, 0, 0)
$main.Controls.Add($flow, 1, 1)

foreach ($s in $script:Servers.Values) {
    $rtb = New-Object Windows.Forms.RichTextBox
    $rtb.Dock = 'Fill'; $rtb.ReadOnly = $true; $rtb.BorderStyle = 'None'; $rtb.Font = $fontMono
    $rtb.BackColor = Col '#0d1117'; $rtb.ForeColor = Col '#c9d1d9'; $rtb.DetectUrls = $false; $rtb.HideSelection = $false; $rtb.WordWrap = $true
    $host1.Controls.Add($rtb)
    $s.Rtb = $rtb
    $flow.Controls.Add((New-ServerCard $s))
}
$form.Controls.Add($main)

# histórico do latest.log para cada servidor
foreach ($s in $script:Servers.Values) {
    $log = Join-Path $s.Dir 'logs\latest.log'
    if (Test-Path -LiteralPath $log) {
        try {
            $tail = Get-Content -LiteralPath $log -Tail 120 -Encoding UTF8
            $rtb = $s.Rtb; $rtb.Clear()
            Add-ConsoleLine $s '[Gerenciador] ---- último log (latest.log) ----' 'mgr'
            foreach ($t in $tail) { Add-ConsoleLine $s $t 'hist' }
            Add-ConsoleLine $s '[Gerenciador] ---- fim do último log ----' 'mgr'
        } catch { }
    }
}

# entrada de comandos
$script:SendNow = {
    $s = $script:Servers[$script:Selected]
    $text = $script:InputBox.Text
    $script:InputBox.Clear()
    Send-ServerCommand $s $text
}
$script:SendButton.Add_Click($script:SendNow)
$script:InputBox.Add_KeyDown({
        param($sender, $e)
        $s = $script:Servers[$script:Selected]
        if ($e.KeyCode -eq 'Return') { $e.SuppressKeyPress = $true; & $script:SendNow }
        elseif ($e.KeyCode -eq 'Up') {
            $e.SuppressKeyPress = $true
            if ($s.History.Count -gt 0 -and $s.HistPos -gt 0) { $s.HistPos--; $sender.Text = $s.History[$s.HistPos]; $sender.SelectionStart = $sender.TextLength }
        } elseif ($e.KeyCode -eq 'Down') {
            $e.SuppressKeyPress = $true
            if ($s.HistPos -lt $s.History.Count - 1) { $s.HistPos++; $sender.Text = $s.History[$s.HistPos]; $sender.SelectionStart = $sender.TextLength }
            else { $s.HistPos = $s.History.Count; $sender.Clear() }
        }
    })

# fechamento seguro
$form.Add_FormClosing({
        param($sender, $e)
        if ($script:ForceClose) { return }
        $running = @($script:Servers.Values | Where-Object { $_.Proc })
        if ($running.Count -eq 0) { return }
        $e.Cancel = $true
        if ($script:Closing) { return }
        $r = [Windows.Forms.MessageBox]::Show("Há $($running.Count) servidor(es) em execução.`nParar todos com segurança e fechar o gerenciador?`n`n(Os servidores dependem deste programa e não continuam rodando sem ele.)", 'Orbit', 'YesNo', 'Question')
        if ($r -eq 'Yes') {
            $script:Closing = $true
            $script:CloseDeadline = (Get-Date).AddSeconds(120)
            $script:Title.Text = 'Encerrando servidores...'
            foreach ($s in $script:Servers.Values) { $s.PendingStart = $null; if ($s.Proc) { Stop-ManagedServer $s $false } }
        }
    })

$script:Timer = New-Object Windows.Forms.Timer
$script:Timer.Interval = 200
$script:LastTickError = ''
$script:Timer.Add_Tick({
        try { Invoke-Tick }
        catch {
            $msg = $_.Exception.Message + ' | ' + $_.InvocationInfo.PositionMessage
            if ($msg -ne $script:LastTickError) { $script:LastTickError = $msg; Write-ManagerLog "Erro no ciclo: $msg" }
        }
    })

# ---------- execução ----------
if ($Test) { return }   # o teste carrega as funções e controla o ciclo manualmente

$createdNew = $false
$mutex = New-Object Threading.Mutex($true, 'Local\OrbitManagerRedeOrbit', [ref]$createdNew)
if (-not $createdNew) {
    [Windows.Forms.MessageBox]::Show('O gerenciador já está aberto.', 'Orbit', 'OK', 'Information') | Out-Null
    return
}
try {
    $form.Add_Shown({ Select-Server $script:Selected; Invoke-Tick; $script:Timer.Start() })
    [void]$form.ShowDialog()
} catch {
    Write-ManagerLog ("Erro fatal: " + $_.Exception.ToString())
    [Windows.Forms.MessageBox]::Show("Erro no gerenciador:`n$($_.Exception.Message)`n`nDetalhes em network\manager-logs\manager.log", 'Orbit', 'OK', 'Error') | Out-Null
} finally {
    $script:Timer.Stop()
    foreach ($s in $script:Servers.Values) { if ($s.Proc) { $s.Proc.Kill() } }
    $mutex.ReleaseMutex()
}
