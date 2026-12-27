param($Espera,$Nome,$Pasta,$Tarefa)
# Starts a follow-up agent in the same folder as soon as the first agent has ended and memory is free.
$s=$PSScriptRoot; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"
$n=0; do { Start-Sleep 20; $n+=20; $vivo=@(Get-CimInstance Win32_Process | ?{ $_.CommandLine -match "$Espera\.md" -and $_.Name -notmatch 'pwsh|powershell' }).Count } while($vivo -and $n -lt 14400)
Start-Sleep 60
"anterior terminou $(Get-Date -Format HH:mm), abertos: $(@(git -C "$r\.worktrees\$Pasta" status --porcelain).Count)"; git -C "$r\.worktrees\$Pasta" log --oneline main..HEAD | Select-Object -First 6
$n=0; while((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB -lt 6 -and $n -lt 7200){ Start-Sleep 30; $n+=30 }
"iniciando $Nome $(Get-Date -Format HH:mm)"; & "$s\run-omp.ps1" -Nome $Nome -Worktree "$r\.worktrees\$Pasta" -Tarefa "$s\$Tarefa.md" -Max 180m
