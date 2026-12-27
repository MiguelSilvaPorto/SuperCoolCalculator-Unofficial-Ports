param($Raiz)
$p="$Raiz\versions\1.7.10"; $b="$p\src\main\java\io\github\miguelsilvaporto\sccport"; Set-Location $p
$m=@(
 @('metade arredonda para baixo','terminal\TerminalClicks.java','(int) ((upToStack + 1L) / 2L)','(int) (upToStack / 2L)'),
 @('shift tira sem olhar se cabe','terminal\TerminalClicks.java','StorageLogic.extract(storage, prototype, fits, false)','StorageLogic.extract(storage, prototype, want, false)'),
 @('sobra some no shift do inventario','terminal\TerminalClicks.java','playerMain.setInventorySlotContents(slot, remainder);','playerMain.setInventorySlotContents(slot, null);'),
 @('botao direito guarda sem gastar','terminal\TerminalClicks.java','rest.stackSize = cursor.stackSize - 1;','rest.stackSize = cursor.stackSize;'),
 @('botao absurdo aceito','terminal\TerminalClicks.java','if (slot < 0 || slot >= playerMain.getSizeInventory()) {','if (slot < 0) {'),
 @('busca aceita uma palavra so','terminal\TerminalSearch.java','} else if (!lowerName.contains(lowerWord)) {','} else if (!lowerName.contains(lowerWord) && words.length == 1) {'),
 @('texto 1000 errado','terminal\ItemCountText.java','if (count < THOUSAND) {','if (count <= THOUSAND) {'),
 @('pedaco repetido aceito','terminal\TerminalListAssembler.java','if (chunks[chunkIndex] != null) {','if (false) {'),
 @('contagem cortada em int','terminal\TerminalItemCodec.java','long stackCount = in.readLong();','long stackCount = (int) in.readLong();'),
 @('aviso de limite nunca aparece','storage\StorageNetworkFinder.java','return new Result(inventories, visited.size() >= MAX_NETWORK_BLOCKS);','return new Result(inventories, false);')
)
foreach($e in $m){ $f="$b\$($e[1])"; $o=[IO.File]::ReadAllText($f); $i=$o.IndexOf($e[2]); if($i -lt 0){ "NAO ACHEI  $($e[0])"; continue }
 try{ [IO.File]::WriteAllText($f,$o.Replace($e[2],$e[3])); $r=& .\gradlew.bat test --console=plain 2>&1 | Out-String
  $q=[regex]::Matches($r,'(?m)^(\S+) > (\S+)\(\) FAILED') | %{ $_.Groups[2].Value }
  if($r -match 'compileJava FAILED'){ "NAO COMPILA $($e[0])" } elseif($r -match 'BUILD SUCCESSFUL'){ "ESCAPOU    $($e[0])" } else { "PEGO       $($e[0])  <- $(($q | Select-Object -First 3) -join ', ')" } } finally { [IO.File]::WriteAllText($f,$o) } }
"mudancas que sobraram: $(@(git -C $Raiz status --short -- versions/1.7.10/src/main).Count)"; 'ESTRAGOS TERMINOU'