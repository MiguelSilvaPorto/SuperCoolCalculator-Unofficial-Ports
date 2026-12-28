# Windows PowerShell 5.1: turns the AVI files into MP4 with Windows' own encoder.
param($Pasta,$Filtro="*.avi")
Add-Type -AssemblyName System.Runtime.WindowsRuntime
[void][Windows.Storage.StorageFile,Windows.Storage,ContentType=WindowsRuntime]; [void][Windows.Media.Transcoding.MediaTranscoder,Windows.Media.Transcoding,ContentType=WindowsRuntime]; [void][Windows.Media.MediaProperties.MediaEncodingProfile,Windows.Media.MediaProperties,ContentType=WindowsRuntime]
$ext=[System.WindowsRuntimeSystemExtensions].GetMethods()
$op=($ext | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
$ap=($ext | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncActionWithProgress`1' })[0]
function Wait-Op($o,$t){ $k=$op.MakeGenericMethod($t).Invoke($null,@($o)); $k.Wait(); $k.Result }
foreach($a in Get-ChildItem $Pasta -Filter $Filtro){
  $de=Wait-Op ([Windows.Storage.StorageFile]::GetFileFromPathAsync($a.FullName)) ([Windows.Storage.StorageFile])
  $dir=Wait-Op ([Windows.Storage.StorageFolder]::GetFolderFromPathAsync($a.DirectoryName)) ([Windows.Storage.StorageFolder])
  $para=Wait-Op ($dir.CreateFileAsync($a.BaseName+'.mp4',[Windows.Storage.CreationCollisionOption]::ReplaceExisting)) ([Windows.Storage.StorageFile])
  $pf=[Windows.Media.MediaProperties.MediaEncodingProfile]::CreateMp4([Windows.Media.MediaProperties.VideoEncodingQuality]::HD720p); $pf.Video.Width=854; $pf.Video.Height=520; $pf.Video.FrameRate.Numerator=20; $pf.Video.FrameRate.Denominator=1; $pf.Video.Bitrate=1200000; $pf.Audio=$null
  $tr=New-Object Windows.Media.Transcoding.MediaTranscoder; $p=Wait-Op ($tr.PrepareFileTranscodeAsync($de,$para,$pf)) ([Windows.Media.Transcoding.PrepareTranscodeResult])
  if(-not $p.CanTranscode){ "$($a.Name): nao deu, $($p.FailureReason)"; continue }
  $k=$ap.MakeGenericMethod([double]).Invoke($null,@($p.TranscodeAsync())); $k.Wait(); "$($a.BaseName).mp4 $([math]::Round((Get-Item ($a.FullName -replace 'avi$','mp4')).Length/1MB,1)) MB"
}
