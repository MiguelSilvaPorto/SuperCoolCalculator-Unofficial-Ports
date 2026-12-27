param($W,[switch]$Salva,$Msg)
$s=$PSScriptRoot; $log="$s\junta-$PID.log"; $cod=99; Set-Location "$W\versions\1.7.10"; $i=Get-Date; & .\gradlew.bat spotlessApply build --console=plain *> $log; $cod=$LASTEXITCODE
Select-String $log -Pattern 'error:' -Context 0,2 | Select-Object -First 8 | %{ $_.Line.Substring([Math]::Max(0,$_.Line.Length-170)); $_.Context.PostContext }
if($cod -eq 99 -or $null -eq $cod){ "OS TESTES NAO COMECARAM"; exit 99 }; $n=0;$f=0;$k=0; Get-ChildItem build\test-results\test\*.xml | %{ [xml]$x=Get-Content $_ -Raw; $n+=[int]$x.testsuite.tests; $k+=[int]$x.testsuite.skipped; $f+=[int]$x.testsuite.failures+[int]$x.testsuite.errors; $x.testsuite.testcase | ?{ $_.failure -or $_.error } | %{ "FALHOU $($_.classname.Split('.')[-1]).$($_.name): $(("$($_.failure.message)$($_.error.message)").Split("`n")[0])" } }
"codigo $cod em $([int]((Get-Date)-$i).TotalSeconds)s, testes $n, falhas $f, pulados $k"
if($cod -eq 0 -and $f -eq 0 -and $n -gt 0 -and $Salva){ git -C $W add -A; git -C $W commit -qm "$Msg`n`nCo-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>"; git -C $W log --oneline -1; & "$s\copia.ps1" | Select-Object -Last 1 }
exit $cod
