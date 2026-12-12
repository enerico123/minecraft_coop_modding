# Attend la fermeture de Minecraft puis demande à Prism de relancer l'instance.
param([switch]$Detach, [int]$GamePid, [string]$Prism, [string]$Instance, [string]$Server, [string]$DataDir)

$log = Join-Path $PSScriptRoot 'relance.log'
function Write-Line($text) { Add-Content -LiteralPath $log -Value ('{0:HH:mm:ss}  {1}' -f (Get-Date), $text) -Encoding UTF8 }

try {
    if ($Detach) {
        # Deuxième processus, totalement indépendant du jeu : Prism voit bien Minecraft se terminer.
        $line = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$PSCommandPath`" -GamePid $GamePid -Prism `"$Prism`" -Instance `"$Instance`""
        if ($Server) { $line += " -Server `"$Server`"" }
        if ($DataDir) { $line += " -DataDir `"$DataDir`"" }
        Start-Process powershell.exe -ArgumentList $line -WindowStyle Hidden
        return
    }

    Set-Content -LiteralPath $log -Value '' -Encoding UTF8
    Write-Line "Attente de la fermeture de Minecraft (processus $GamePid)..."
    # On regarde chaque seconde si le jeu tourne encore (Wait-Process échoue sur certains PC).
    $deadline = (Get-Date).AddMinutes(3)
    while ((Get-Process -Id $GamePid -ErrorAction SilentlyContinue) -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 1 }
    if (Get-Process -Id $GamePid -ErrorAction SilentlyContinue) { Write-Line 'Minecraft ne se ferme pas : abandon.'; return }
    Write-Line 'Minecraft est fermé.'
    Start-Sleep -Seconds 3   # le temps que Prism enregistre la fin du jeu

    $arguments = "--launch `"$Instance`""
    if ($Server) { $arguments += " --server `"$Server`"" }
    if ($DataDir) { $arguments = "--dir `"$DataDir`" " + $arguments }
    Write-Line "Lancement : $Prism $arguments"
    Start-Process -FilePath $Prism -ArgumentList $arguments
} catch {
    Write-Line "ERREUR : $($_.Exception.Message)"
}
