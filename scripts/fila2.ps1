(Get-Process -Id $PID).PriorityClass='BelowNormal'
# Works through fila2.txt one after another; the next one starts only when at most 7 agents run and 6 GB are free.
$s=$PSScriptRoot; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"
foreach($l in Get-Content "$s\fila2.txt"){
  $n,$slug,$titulo=$l -split ' ',3; if(!$slug){ continue }
  if(Test-Path "$s\fila2-pare.txt"){ 'parado por fila2-pare.txt'; break }
  do { Start-Sleep 45
    $v=@(Get-CimInstance Win32_Process | Where-Object { $_.Name -match 'omp' -and $_.CommandLine -match 'task\d+\.md' } | ForEach-Object { [regex]::Match($_.CommandLine,'task\d+\.md').Value } | Sort-Object -Unique).Count
    $m=(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB } while($v -gt 2 -or $m -lt 4)
  Set-Location $r; $b='main'; if(Test-Path "$r\.worktrees\next-version"){ $b='agent/claude/next-version' }
  python -B scripts\agents.py start omp $slug -m $titulo --base $b; if(!(Test-Path "$r\.worktrees\$slug")){ "FALHOU criar $slug"; continue }
  "iniciando $slug $(Get-Date -Format HH:mm)"; & "$s\run-omp.ps1" -Nome "$slug$n" -Worktree "$r\.worktrees\$slug" -Tarefa "$s\task$n.md" -Max 240m
  # the usage limit ends an agent in the middle: wait for the reset and go on in the same conversation
  $nome="$slug$n"; for($i=0;$i -lt 8;$i++){
    # looking through the whole file first held the queue for hours: only the end tells whether the limit was the reason
    $fim=(Get-Content "$s\eventos\$nome.jsonl" -Tail 6) -join ' '; if($fim -notmatch 'usage limit reached'){ break }
    $q=[regex]::Matches($fim,'usage limit reached \([^,]*, resets in (?:(\d+)d ?)?(?:(\d+)h ?)?(?:(\d+)m)?') | Select-Object -Last 1; if(!$q){ break }
    $g=$q.Groups; $min=1440*[int]("0"+$g[1].Value)+60*[int]("0"+$g[2].Value)+[int]("0"+$g[3].Value)+3; "LIMITE em $slug, volta em $min min"
    "segue com beam-contributor"; & "$s\retoma.ps1" -Nome $nome -Worktree "$r\.worktrees\$slug" -Modelo 'opencode-go/beam-contributor' -Pensa xhigh; $nome="$nome-b" }
  "FIM $slug $(Get-Date -Format HH:mm)"
}
'FILA TERMINOU'
