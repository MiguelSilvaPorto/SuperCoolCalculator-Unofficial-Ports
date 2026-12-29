# Goes on with a session that the usage limit cut off.
param([string]$Nome,[string]$Worktree,[string]$Max='240m',[string]$De='00:00',[string]$Modelo='opencode-go/deepseek-v4.1-flash',[string]$Pensa='max')
(Get-Process -Id $PID).PriorityClass='BelowNormal'
while((Get-Date) -lt [datetime]$De){ Start-Sleep 20 }
while((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB -lt 4){ Start-Sleep 30 }
$s="C:\Users\USER\AppData\Local\Temp\claude\s\983406654098\scratchpad\port"; [Console]::OutputEncoding=[Text.Encoding]::UTF8
# trava o envio ao GitHub para o agente
$env:GIT_CONFIG_COUNT='2'; $env:GIT_CONFIG_KEY_0='remote.origin.pushurl'; $env:GIT_CONFIG_VALUE_0='disabled://no-push'; $env:GIT_CONFIG_KEY_1='credential.helper'; $env:GIT_CONFIG_VALUE_1=''; $env:GIT_TERMINAL_PROMPT='0'
New-Item -ItemType Directory -Force "$s\gh-vazio","$s\eventos" | Out-Null; $env:GH_CONFIG_DIR="$s\gh-vazio"; $env:GH_TOKEN='disabled'
$id=((Get-Content "$s\eventos\$Nome.jsonl" -TotalCount 1) | ConvertFrom-Json).id; $Nome="$Nome-b"; "retomando $Nome $(Get-Date -Format HH:mm) $id"
$sw=[Diagnostics.Stopwatch]::StartNew(); $fs=[IO.File]::Open("$s\eventos\$Nome.jsonl",'Create','Write','ReadWrite'); $w=New-Object IO.StreamWriter($fs); $w.AutoFlush=$true
$null | omp -p --mode json --cwd $Worktree --model $Modelo --thinking $Pensa --tools read,edit,write,bash,grep,glob,todo --no-extensions --no-skills --no-title --session-dir "$s\sessoes" --auto-approve --wait-async --max-time $Max --max-cost 12 --resume $id "The interruption that cut you off is over. Look at git status and git log of your worktree, then go on where you stopped and bring the task to its end: everything the task file asks, tests, commit, final report. Commit often: work that is not committed can be lost. If you had already finished, only check that everything is committed and repeat the final report." 2>"$s\eventos\$Nome.err" | %{ $w.WriteLine("$_") }
$c=$LASTEXITCODE; $w.Close(); "codigo $c em $([int]$sw.Elapsed.TotalMinutes) min"
$ultimo=$null; foreach($l in [IO.File]::ReadLines("$s\eventos\$Nome.jsonl")){ if($l.StartsWith('{"type":"message_end"',[StringComparison]::Ordinal) -and $l.Contains('"role":"assistant"')){ $ultimo=$l } }; if($ultimo){ (($ultimo | ConvertFrom-Json).message.content | ?{ $_.type -eq 'text' }).text }
Get-Content "$s\eventos\$Nome.err" -Tail 5; git -C $Worktree log --oneline main..HEAD; git -C $Worktree status --short; git -C $Worktree diff --stat main..HEAD; Remove-Item Env:GIT_CONFIG_COUNT,Env:GIT_CONFIG_KEY_0,Env:GIT_CONFIG_VALUE_0,Env:GIT_CONFIG_KEY_1,Env:GIT_CONFIG_VALUE_1,Env:GH_CONFIG_DIR,Env:GH_TOKEN -ErrorAction SilentlyContinue # the agent has ended, only my backup runs now
try { & "$PSScriptRoot\copia.ps1" } catch { "COPIA FALHOU: $_" }
'OMP TERMINOU'
