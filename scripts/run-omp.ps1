param([string]$Nome,[string]$Worktree,[string]$Tarefa,[string]$Max='75m')
$s="C:\Users\USER\AppData\Local\Temp\claude\s\983406654098\scratchpad\port"; [Console]::OutputEncoding=[Text.Encoding]::UTF8
# trava o envio ao GitHub para o agente
$env:GIT_CONFIG_COUNT='2'; $env:GIT_CONFIG_KEY_0='remote.origin.pushurl'; $env:GIT_CONFIG_VALUE_0='disabled://no-push'; $env:GIT_CONFIG_KEY_1='credential.helper'; $env:GIT_CONFIG_VALUE_1=''; $env:GIT_TERMINAL_PROMPT='0'
New-Item -ItemType Directory -Force "$s\gh-vazio","$s\eventos" | Out-Null; $env:GH_CONFIG_DIR="$s\gh-vazio"; $env:GH_TOKEN='disabled'
$sw=[Diagnostics.Stopwatch]::StartNew(); $fs=[IO.File]::Open("$s\eventos\$Nome.jsonl",'Create','Write','ReadWrite'); $w=New-Object IO.StreamWriter($fs); $w.AutoFlush=$true
$null | omp -p --mode json --cwd $Worktree --model opencode-go/deepseek-v4.1-flash --thinking max --tools read,edit,write,bash,grep,glob,todo --no-extensions --no-skills --no-title --session-dir "$s\sessoes" --auto-approve --wait-async --max-time $Max --max-cost 5 "@$Tarefa" "Do the task described in the attached file, completely, from start to finish." 2>"$s\eventos\$Nome.err" | %{ $w.WriteLine("$_") }
$c=$LASTEXITCODE; $w.Close(); "codigo $c em $([int]$sw.Elapsed.TotalMinutes) min"
$ultimo=$null; foreach($l in [IO.File]::ReadLines("$s\eventos\$Nome.jsonl")){ if($l.StartsWith('{"type":"message_end"',[StringComparison]::Ordinal) -and $l.Contains('"role":"assistant"')){ $ultimo=$l } }; if($ultimo){ (($ultimo | ConvertFrom-Json).message.content | ?{ $_.type -eq 'text' }).text }
Get-Content "$s\eventos\$Nome.err" -Tail 5; git -C $Worktree log --oneline main..HEAD; git -C $Worktree status --short; git -C $Worktree diff --stat main..HEAD; Remove-Item Env:GIT_CONFIG_COUNT,Env:GIT_CONFIG_KEY_0,Env:GIT_CONFIG_VALUE_0,Env:GIT_CONFIG_KEY_1,Env:GIT_CONFIG_VALUE_1,Env:GH_CONFIG_DIR,Env:GH_TOKEN -ErrorAction SilentlyContinue # the agent has ended, only my backup runs now
try { & "$PSScriptRoot\copia.ps1" } catch { "COPIA FALHOU: $_" }
'OMP TERMINOU'
