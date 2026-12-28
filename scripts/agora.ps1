# Starts one agent in its own worktree at once, with low priority so that the player's game goes first.
param($N,$Slug,$Titulo,$Base,$Ate=99)
(Get-Process -Id $PID).PriorityClass='BelowNormal'
$s=$PSScriptRoot; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"; Set-Location $r
while($true){ $v=@(Get-CimInstance Win32_Process | Where-Object { $_.Name -match 'omp' -and $_.CommandLine -match 'task\d+\.md' } | ForEach-Object { [regex]::Match($_.CommandLine,'task\d+\.md').Value } | Sort-Object -Unique).Count; if($v -le $Ate){ break }; Start-Sleep 20 }
$b='main'; if(Test-Path "$r\.worktrees\recipe-bar"){ $b='agent/claude/recipe-bar' }; if($Base){ $b=$Base }; python -B scripts\agents.py start omp $Slug -m $Titulo --base $b
if(!(Test-Path "$r\.worktrees\$Slug")){ "FALHOU criar $Slug"; exit 1 }
"iniciando $Slug $(Get-Date -Format HH:mm)"; & "$s\run-omp.ps1" -Nome "$Slug$N" -Worktree "$r\.worktrees\$Slug" -Tarefa "$s\task$N.md" -Max 240m