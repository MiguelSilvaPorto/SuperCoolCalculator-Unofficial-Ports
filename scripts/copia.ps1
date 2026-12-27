$trava=New-Object Threading.Mutex($false,'scc-copia'); try{ [void]$trava.WaitOne(300000) }catch [Threading.AbandonedMutexException]{} # one backup at a time
try {
# Backup of all local branches except main to the user's private repository. Never forces, never touches main.
$r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"
$p=gh repo view MiguelSilvaPorto/SuperCoolCalculator-Unofficial-Ports --json isPrivate --jq .isPrivate; if($p -ne 'true'){ "COPIA PAROU: repositorio nao esta privado ($p)"; return }
try { & "$PSScriptRoot\guarda-testes.ps1" } catch { "TESTES FALHOU: $_" }
$b=@(git -C $r for-each-ref refs/heads --format='%(refname:short)' | ?{ $_ -ne 'main' }); $env:GIT_TERMINAL_PROMPT='0'; $ok=0; $igual=0; $la=@{}; git -C $r ls-remote origin 'refs/backup/*' 'refs/heads/*' | %{ $q=$_ -split "`t"; $la[$q[1]]=$q[0] } # copies lie outside the branch list; only tools/game-tests is a visible branch
foreach($x in $b){
  $para= if($x -eq 'tools/game-tests'){ "refs/heads/$x" }else{ "refs/backup/$x" }; $l=git -C $r rev-parse "refs/heads/$x"; $o=$la[$para]; if($l -eq $o){ $igual++; continue }; if($o -and -not (git -C $r cat-file -t $o 2>$null)){ git -C $r fetch -q origin $para }
  $base= if($o){ $o }else{ 'main' }; $dif=git -C $r log -p --no-color "$base..$x"
  $mau=@($dif | ?{ $_ -cmatch '^\+' -and $_ -match '(sk-[A-Za-z0-9_-]{20,}|gh[pousr]_[A-Za-z0-9]{20,}|BEGIN [A-Z ]*PRIVATE KEY|api[_-]?key\s*[:=]\s*["''][^"'']{12,})' }); $arq=@(git -C $r log --name-only --format= "$base..$x" | ?{ $_ -match '(?i)(^|/)\.env|id_rsa|\.pem$|\.key$|credentials' })
  if($mau.Count -or $arq.Count){ "COPIA PAROU em ${x}: possivel segredo, $($mau.Count) linhas, $($arq.Count) arquivos"; continue }
  git -C $r push --quiet origin "refs/heads/${x}:${para}" 2>&1 | Select-Object -Last 2; if($LASTEXITCODE){ "FALHOU $x" }else{ $ok++; "copiado $x $(git -C $r rev-parse --short $x)" } }
"COPIA: $ok enviados, $igual ja iguais, de $($b.Count) ramos"
} finally { $trava.ReleaseMutex() }
