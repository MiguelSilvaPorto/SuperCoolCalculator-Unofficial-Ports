param($Teste='RecipePreparerIncrementalTest',$W='recipe-bar')
$log="$PSScriptRoot\lento.log"
Set-Location "$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports\.worktrees\$W\versions\1.7.10"
foreach($k in 1..3){
  $cpu=(Get-CimInstance Win32_Processor).LoadPercentage
  & .\gradlew.bat cleanTest test --tests "*$Teste*" --console=plain *> $log; $cod=$LASTEXITCODE
  $m=Select-String $log -Pattern "p95 piece was [0-9.]+ ms" | Select-Object -First 1
  "vez $k CPU $cpu codigo $cod $(if($m){ $m.Matches[0].Value })"
  if($cod -eq 0){ break }
  Start-Sleep 60
}
