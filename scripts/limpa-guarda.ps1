param($Repo,$Commit)
$rv="$Repo\.worktrees\rev-$(git -C $Repo rev-parse --short $Commit)"; if(Test-Path $rv){ throw "pasta ja existe" }
git -C $Repo worktree add --detach $rv $Commit 2>&1 | Out-Null
$p="$rv\versions\1.7.10"; Set-Location $p; $j="$p\src\main\java\io\github\miguelsilvaporto\sccport\storage"
function Testes { $t=0;$f=0;$k=0;$n=@(); Get-ChildItem "$p\build\test-results\test\*.xml" -ErrorAction SilentlyContinue | %{ [xml]$x=Get-Content $_ -Raw; $t+=[int]$x.testsuite.tests; $f+=[int]$x.testsuite.failures+[int]$x.testsuite.errors; $k+=[int]$x.testsuite.skipped; $x.testsuite.testcase | ?{ $_.failure -or $_.error } | %{ $n+=$_.name } }; "rodaram $t, falharam $f, pulados $k  $($n -join ', ')" }
"commit $(git rev-parse --short HEAD)"; $i=Get-Date
& .\gradlew.bat build --no-daemon --no-build-cache --console=plain *> "$p\..\..\revisao.log"; "BUILD codigo $LASTEXITCODE em $([int]((Get-Date)-$i).TotalSeconds)s: $(Testes)"
if($LASTEXITCODE -ne 0){ Get-Content "$p\..\..\revisao.log" -Tail 40; exit 1 }
Get-ChildItem build\libs\*.jar | %{ "$($_.Name) $($_.Length)" }

[void][IO.Directory]::CreateDirectory('C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\port\pronto'); Get-ChildItem build\libs\*.jar | ?{ $_.Name -notmatch 'dev|sources|api' } | %{ [IO.File]::Copy($_.FullName,'C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\port\pronto\'+$_.Name,$true); 'guardado '+$_.Name+' '+(Get-FileHash $_.FullName).Hash.Substring(0,16) }
# apaga a propria copia quando tudo passou; o commit fica no git
Set-Location $Repo; if(-not (git -C $rv status --porcelain)){ try{ [IO.Directory]::Delete("\\?\$rv",$true); git -C $Repo worktree prune; 'copia apagada' }catch{ "copia ficou: $($_.Exception.Message)" } }
'LIMPA TERMINOU'

