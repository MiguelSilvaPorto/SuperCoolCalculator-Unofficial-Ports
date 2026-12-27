(Get-Process -Id $PID).PriorityClass='BelowNormal'
# Works through fila2.txt one after another; the next one starts only when at most 7 agents run and 6 GB are free.
$s=$PSScriptRoot; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"
foreach($l in Get-Content "$s\fila2.txt"){
  $n,$slug,$titulo=$l -split ' ',3; if(!$slug){ continue }
  if(Test-Path "$s\fila2-pare.txt"){ 'parado por fila2-pare.txt'; break }
  do { Start-Sleep 45
    $v=@(Get-CimInstance Win32_Process | Where-Object { $_.Name -match 'omp' -and $_.CommandLine -match 'task\d+\.md' } | ForEach-Object { [regex]::Match($_.CommandLine,'task\d+\.md').Value } | Sort-Object -Unique).Count
    $m=(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB } while($v -gt 7 -or $m -lt 6)
  Set-Location $r; $b=git -C "$r\.worktrees\recipe-bar" branch --show-current
  python -B scripts\agents.py start omp $slug -m $titulo --base $b; if(!(Test-Path "$r\.worktrees\$slug")){ "FALHOU criar $slug"; continue }
  "iniciando $slug $(Get-Date -Format HH:mm)"; & "$s\run-omp.ps1" -Nome "$slug$n" -Worktree "$r\.worktrees\$slug" -Tarefa "$s\task$n.md" -Max 180m
  "FIM $slug $(Get-Date -Format HH:mm)"
}
'FILA TERMINOU'
