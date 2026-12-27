param($Repo,$Commit)
$rv="$Repo\.worktrees\revisao"; if(Test-Path $rv){ git -C $Repo worktree remove --force $rv }
git -C $Repo worktree add --detach $rv $Commit 2>&1 | Out-Null
$p="$rv\versions\1.7.10"; Set-Location $p; $j="$p\src\main\java\io\github\miguelsilvaporto\sccport\storage"
function Testes { $t=0;$f=0;$k=0;$n=@(); Get-ChildItem "$p\build\test-results\test\*.xml" -ErrorAction SilentlyContinue | %{ [xml]$x=Get-Content $_ -Raw; $t+=[int]$x.testsuite.tests; $f+=[int]$x.testsuite.failures+[int]$x.testsuite.errors; $k+=[int]$x.testsuite.skipped; $x.testsuite.testcase | ?{ $_.failure -or $_.error } | %{ $n+=$_.name } }; "rodaram $t, falharam $f, pulados $k  $($n -join ', ')" }
"commit $(git rev-parse --short HEAD)"; $i=Get-Date
& .\gradlew.bat build --no-build-cache --console=plain *> "$p\..\..\revisao.log"; "BUILD codigo $LASTEXITCODE em $([int]((Get-Date)-$i).TotalSeconds)s: $(Testes)"
if($LASTEXITCODE -ne 0){ Get-Content "$p\..\..\revisao.log" -Tail 40; exit 1 }
Get-ChildItem build\libs\*.jar | %{ "$($_.Name) $($_.Length)" }
$m=@(
 @('bau duplo conta 2x','StorageNetworkFinder.java','if (adjacent != null) {','if (false) {'),
 @('sem limite de 256','StorageNetworkFinder.java','MAX_NETWORK_BLOCKS = 256','MAX_NETWORK_BLOCKS = 100000'),
 @('limite 255','StorageNetworkFinder.java','MAX_NETWORK_BLOCKS = 256','MAX_NETWORK_BLOCKS = 255'),
 @('junta bau normal com armadilha','StorageNetworkFinder.java','|| neighbourType.intValue() != chestType',''),
 @('le vizinho nao carregado','StorageNetworkFinder.java','if (!world.isLoaded(nx, ny, nz)) {','if (false) {'),
 @('le metade nao carregada','StorageNetworkFinder.java','if (!world.isLoaded(nx, y, nz)) {','if (false) {'),
 @('nao atravessa bau','StorageNetworkFinder.java',"inventories.add(chest);`n                    queue.add(next);","inventories.add(chest);"),
 @('inclui fornalha','StorageNetworkFinder.java',' && !(tileEntity instanceof ISidedInventory)','')
)
foreach($x in $m){ $f="$j\$($x[1])"; $o=[IO.File]::ReadAllText($f); $a=$o.Replace("`r`n","`n"); $b=$a.Replace($x[2],$x[3]); if($a -eq $b){ "[$($x[0])] NAO APLICOU"; continue }
 [IO.File]::WriteAllText($f,$b); Remove-Item build\test-results -Recurse -Force -ErrorAction SilentlyContinue
 & .\gradlew.bat test --no-build-cache --console=plain *> "$rv\mut.log"; $c=$LASTEXITCODE; $r=Testes
 $v= if($r -match 'falharam [1-9]'){'PEGO'}elseif($c -ne 0){'ERRO DE COMPILACAO'}else{'PASSOU DESPERCEBIDO'}
 "[$($x[0])] $v  ($r)"; if($v -like 'ERRO*'){ Select-String "$rv\mut.log" -Pattern 'error:' | select -First 3 | %{ $_.Line } }
 [IO.File]::WriteAllText($f,$o) }
"sobrou mudanca: $(git status --short | Out-String)"; 'REVISAO TERMINOU'