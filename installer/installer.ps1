# Installeur de la survie moddée « Coop Modding ».
# Lancé par Installer-Coop-Modding.bat. Relançable sans danger : sert aussi à réparer.
param(
    [switch]$Headless,          # sans fenêtre (pour les tests)
    [string]$PrismDataDir = ''  # force le dossier de données de Prism (pour les tests)
)

# ─────────────────────────────── À REMPLIR ───────────────────────────────
$ServerAddress = '92.5.60.236'   # adresse du serveur, ex. 'mc.exemple.fr' ou '12.34.56.78:25565'
# ─────────────────────────────────────────────────────────────────────────

$Config = @{
    ServerAddress    = $ServerAddress
    ServerName       = 'Cop-Mod'
    InstanceName     = 'Cop-Mod'
    IconFile         = Join-Path $PSScriptRoot 'icone.png'   # image de l'instance (facultative)
    MinecraftVersion = '1.21.1'
    NeoForgeVersion  = '21.1.268'
    PackUrl          = 'https://raw.githubusercontent.com/enerico123/minecraft_coop_modding/main/pack.toml'
    BootstrapUrl     = 'https://github.com/packwiz/packwiz-installer-bootstrap/releases/latest/download/packwiz-installer-bootstrap.jar'
    PrismReleaseApi  = 'https://api.github.com/repos/PrismLauncher/PrismLauncher/releases/latest'
    MinFreeGB        = 4
    PrismDataDir     = $PrismDataDir
    LogFile          = Join-Path $env:LOCALAPPDATA ('CoopModding\logs\installation-{0:yyyyMMdd-HHmmss}.log' -f (Get-Date))
}

$StepNames = @(
    'Vérifications (internet, espace disque)'
    'Prism Launcher'
    'Fermeture de Prism'
    'Instance « Cop-Mod »'
    'Mise à jour automatique des mods'
    'Serveur dans la liste multijoueur'
)

# ═════════════════════════════ Travail d'installation ═════════════════════════════
# Tourne dans un fil séparé pour que la fenêtre reste réactive ; communique par $Sync.Queue.
$Worker = {
    param($Sync, $Config)

    $ErrorActionPreference = 'Stop'
    $ProgressPreference = 'SilentlyContinue'   # sinon les téléchargements sont très lents
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $Utf8 = New-Object Text.UTF8Encoding($false)
    $UserAgent = @{ 'User-Agent' = 'coop-modding-installer' }

    function Write-Log([string]$Text) {
        $line = '{0:HH:mm:ss}  {1}' -f (Get-Date), $Text
        try { [IO.File]::AppendAllText($Config.LogFile, $line + "`r`n", $Utf8) } catch {}
        $Sync.Queue.Enqueue(@{ Type = 'log'; Text = $line })
    }

    function Set-Step([int]$Index, [string]$State, [string]$Detail = '') {
        $Sync.Queue.Enqueue(@{ Type = 'step'; Index = $Index; State = $State; Detail = $Detail })
    }

    # Écrit d'abord à côté puis remplace : jamais de fichier à moitié écrit.
    function Save-Bytes([string]$Path, [byte[]]$Bytes) {
        $tmp = "$Path.tmp"
        [IO.File]::WriteAllBytes($tmp, $Bytes)
        Move-Item -LiteralPath $tmp -Destination $Path -Force
    }

    function Save-Text([string]$Path, [string]$Text) {
        Save-Bytes $Path $Utf8.GetBytes($Text)
    }

    function Get-Download([string]$Url, [string]$Path, [string]$Sha256 = '') {
        $part = "$Path.part"
        for ($try = 1; $try -le 3; $try++) {
            try {
                Write-Log "Téléchargement : $Url"
                Invoke-WebRequest -Uri $Url -OutFile $part -UseBasicParsing -Headers $UserAgent -TimeoutSec 600
                if ($Sha256) {
                    $real = (Get-FileHash -LiteralPath $part -Algorithm SHA256).Hash
                    if ($real -ne $Sha256) { throw "Fichier corrompu (empreinte incorrecte)." }
                    Write-Log 'Empreinte vérifiée.'
                }
                Move-Item -LiteralPath $part -Destination $Path -Force
                return
            } catch {
                Write-Log "Essai $try/3 échoué : $($_.Exception.Message)"
                Remove-Item -LiteralPath $part -ErrorAction SilentlyContinue
                if ($try -eq 3) { throw "Impossible de télécharger $Url. Vérifie ta connexion (ou ton antivirus) puis relance." }
                Start-Sleep -Seconds 3
            }
        }
    }

    # ── Prism ──
    function Find-Prism {
        $folders = @()
        foreach ($key in 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\PrismLauncher',
                         'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\PrismLauncher') {
            $entry = Get-ItemProperty $key -ErrorAction SilentlyContinue
            if ($entry.InstallLocation) { $folders += $entry.InstallLocation.Trim('"') }
        }
        $folders += Join-Path $env:LOCALAPPDATA 'Programs\PrismLauncher'
        $folders += Join-Path $env:ProgramFiles 'PrismLauncher'
        $folders += Join-Path $env:USERPROFILE 'scoop\apps\prismlauncher\current'
        foreach ($folder in $folders) {
            $exe = Join-Path $folder 'prismlauncher.exe'
            if (Test-Path -LiteralPath $exe) { return $exe }
        }
        return $null
    }

    function Install-Prism {
        Write-Log 'Recherche de la dernière version de Prism Launcher...'
        $release = Invoke-RestMethod -Uri $Config.PrismReleaseApi -Headers $UserAgent -TimeoutSec 60
        # Version MinGW : elle n'a besoin d'aucun composant Microsoft en plus.
        $asset = $release.assets | Where-Object { $_.name -match '^PrismLauncher-Windows-MinGW-w64-Setup-.+\.exe$' } | Select-Object -First 1
        if (-not $asset) { throw "Installeur de Prism introuvable dans la version $($release.tag_name). Installe-le depuis prismlauncher.org puis relance." }
        $setup = Join-Path $env:TEMP $asset.name
        Get-Download $asset.browser_download_url $setup ($asset.digest -replace '^sha256:', '')
        Write-Log "Installation silencieuse de Prism $($release.tag_name)..."
        $process = Start-Process -FilePath $setup -ArgumentList '/S' -PassThru -Wait
        Remove-Item -LiteralPath $setup -ErrorAction SilentlyContinue
        if ($process.ExitCode -ne 0) { throw "L'installation de Prism a échoué (code $($process.ExitCode))." }
        $exe = Find-Prism
        if (-not $exe) { throw 'Prism a été installé mais reste introuvable.' }
        return $exe
    }

    function Get-PrismDataDir([string]$Exe) {
        if ($Config.PrismDataDir) { return $Config.PrismDataDir }
        $root = Split-Path $Exe
        if (Test-Path -LiteralPath (Join-Path $root 'UserData')) { return Join-Path $root 'UserData' }
        if (Test-Path -LiteralPath (Join-Path $root 'portable.txt')) { return $root }
        return Join-Path $env:APPDATA 'PrismLauncher'
    }

    function Get-InstancesDir([string]$DataDir) {
        $cfg = Join-Path $DataDir 'prismlauncher.cfg'
        $dir = 'instances'
        if (Test-Path -LiteralPath $cfg) {
            $line = Get-Content -LiteralPath $cfg -Encoding UTF8 | Where-Object { $_ -like 'InstanceDir=*' } | Select-Object -First 1
            if ($line) { $dir = $line.Substring('InstanceDir='.Length).Trim('"') }
        }
        if ([IO.Path]::IsPathRooted($dir)) { return $dir }
        return Join-Path $DataDir $dir
    }

    # Seulement sur une installation neuve : évite les questions techniques du premier lancement.
    function Initialize-PrismSettings([string]$DataDir) {
        $cfg = Join-Path $DataDir 'prismlauncher.cfg'
        if (Test-Path -LiteralPath $cfg) { Write-Log 'Réglages de Prism déjà présents : conservés.'; return }
        Save-Text $cfg (@(
            '[General]'
            'ConfigVersion=1.3'
            'Language=fr'
            'ApplicationTheme=dark'
            'IconTheme=flat_white'
            'AutomaticJavaDownload=true'
            'AutomaticJavaSwitch=true'
            "LastHostname=$([Net.Dns]::GetHostName())"
        ) -join "`n")
        Write-Log 'Réglages de départ de Prism écrits (français, Java automatique).'
    }

    # Modifie ou ajoute des clés dans la section [General] sans toucher au reste.
    function Set-IniValues([string]$Path, [Collections.IDictionary]$Values) {
        $lines = [Collections.Generic.List[string]]@()
        if (Test-Path -LiteralPath $Path) { $lines.AddRange([string[]](Get-Content -LiteralPath $Path -Encoding UTF8)) }
        $start = $lines.IndexOf('[General]')
        if ($start -lt 0) { $lines.Insert(0, '[General]'); $start = 0 }
        foreach ($key in $Values.Keys) {
            $end = $start + 1
            while ($end -lt $lines.Count -and $lines[$end] -notmatch '^\[') { $end++ }
            $found = -1
            for ($i = $start + 1; $i -lt $end; $i++) {
                if ($lines[$i].StartsWith("$key=")) { $found = $i; break }
            }
            if ($found -ge 0) { $lines[$found] = "$key=$($Values[$key])" }
            else { $lines.Insert($end, "$key=$($Values[$key])") }
        }
        Save-Text $Path (($lines -join "`n") + "`n")
    }

    function Get-MinecraftDir([string]$Instance) {
        $dot = Join-Path $Instance '.minecraft'
        $plain = Join-Path $Instance 'minecraft'
        if ((Test-Path -LiteralPath $dot) -and -not (Test-Path -LiteralPath $plain)) { return $dot }
        return $plain
    }

    function New-Instance([string]$Instance) {
        $existed = Test-Path -LiteralPath (Join-Path $Instance 'instance.cfg')
        New-Item -ItemType Directory -Force -Path (Get-MinecraftDir $Instance) | Out-Null

        $packFile = Join-Path $Instance 'mmc-pack.json'
        $ok = $false
        if (Test-Path -LiteralPath $packFile) {
            try {
                $pack = Get-Content -LiteralPath $packFile -Raw -Encoding UTF8 | ConvertFrom-Json
                $mc = $pack.components | Where-Object { $_.uid -eq 'net.minecraft' }
                $neo = $pack.components | Where-Object { $_.uid -eq 'net.neoforged' }
                $ok = $mc.version -eq $Config.MinecraftVersion -and $neo.version -eq $Config.NeoForgeVersion
            } catch { Write-Log 'mmc-pack.json illisible : il sera réécrit.' }
        }
        if (-not $ok) {
            $json = @{
                formatVersion = 1
                components    = @(
                    [ordered]@{ important = $true; uid = 'net.minecraft'; version = $Config.MinecraftVersion }
                    [ordered]@{ uid = 'net.neoforged'; version = $Config.NeoForgeVersion }
                )
            } | ConvertTo-Json -Depth 5
            Save-Text $packFile $json
            Write-Log "Versions écrites : Minecraft $($Config.MinecraftVersion), NeoForge $($Config.NeoForgeVersion)."
        }

        $values = [ordered]@{
            ConfigVersion    = '1.3'
            InstanceType     = 'OneSix'
            name             = $Config.InstanceName
            OverrideCommands = 'true'
            # Format Qt : les guillemets sont échappés par \
            PreLaunchCommand = '\"$INST_JAVA\" -jar packwiz-installer-bootstrap.jar ' + $Config.PackUrl
        }
        if (-not $existed) { $values['iconKey'] = 'default' }
        Set-IniValues (Join-Path $Instance 'instance.cfg') $values
        if ($existed) { return 'réparée' }
        return 'créée'
    }

    # Image de l'instance. Une image choisie à la main par le joueur n'est pas remplacée.
    function Set-InstanceIcon([string]$DataDir, [string]$Instance) {
        if (-not (Test-Path -LiteralPath $Config.IconFile)) { return }
        $icons = Join-Path $DataDir 'icons'
        New-Item -ItemType Directory -Force -Path $icons | Out-Null
        Copy-Item -LiteralPath $Config.IconFile -Destination (Join-Path $icons 'cop-mod.png') -Force
        $cfg = Join-Path $Instance 'instance.cfg'
        $current = Get-Content -LiteralPath $cfg -Encoding UTF8 | Where-Object { $_ -like 'iconKey=*' } | Select-Object -First 1
        if ($current -in $null, 'iconKey=', 'iconKey=default', 'iconKey=cop-mod') {
            Set-IniValues $cfg @{ iconKey = 'cop-mod' }
            Write-Log "Image de l'instance installée."
        }
    }

    function Install-Bootstrap([string]$MinecraftDir) {
        $jar = Join-Path $MinecraftDir 'packwiz-installer-bootstrap.jar'
        if ((Test-Path -LiteralPath $jar) -and (Get-Item -LiteralPath $jar).Length -gt 10000) {
            Write-Log 'packwiz-installer-bootstrap.jar déjà présent.'
            return
        }
        Get-Download $Config.BootstrapUrl $jar
    }

    # ── servers.dat (format NBT, non compressé, nombres en « big-endian ») ──
    function Read-UShort([byte[]]$B, [int]$At) { return ([int]$B[$At] -shl 8) -bor $B[$At + 1] }
    function Read-Int([byte[]]$B, [int]$At) { return ([int]$B[$At] -shl 24) -bor ([int]$B[$At + 1] -shl 16) -bor ([int]$B[$At + 2] -shl 8) -bor $B[$At + 3] }
    function Get-IntBytes([int]$V) { return [byte[]]@((($V -shr 24) -band 255), (($V -shr 16) -band 255), (($V -shr 8) -band 255), ($V -band 255)) }
    function Get-StringBytes([string]$Text) {
        $data = $Utf8.GetBytes($Text)
        return [byte[]](@(($data.Length -shr 8), ($data.Length -band 255)) + $data)
    }

    # Renvoie la position qui suit le contenu d'une balise.
    function Skip-Tag([byte[]]$B, [int]$At, [int]$Type) {
        if ($At -gt $B.Length) { throw 'NBT tronqué' }
        switch ($Type) {
            1 { return $At + 1 }
            2 { return $At + 2 }
            { $_ -in 3, 5 } { return $At + 4 }
            { $_ -in 4, 6 } { return $At + 8 }
            7 { return $At + 4 + (Read-Int $B $At) }
            8 { return $At + 2 + (Read-UShort $B $At) }
            9 {
                $inner = $B[$At]; $count = Read-Int $B ($At + 1); $At += 5
                for ($i = 0; $i -lt $count; $i++) { $At = Skip-Tag $B $At $inner }
                return $At
            }
            10 {
                while ($B[$At] -ne 0) {
                    $inner = $B[$At]
                    $At = Skip-Tag $B ($At + 3 + (Read-UShort $B ($At + 1))) $inner
                }
                return $At + 1
            }
            11 { return $At + 4 + 4 * (Read-Int $B $At) }
            12 { return $At + 4 + 8 * (Read-Int $B $At) }
            default { throw "Balise NBT inconnue ($Type)" }
        }
    }

    function New-ServerEntry {
        $bytes = [Collections.Generic.List[byte]]@()
        foreach ($pair in @(@('name', $Config.ServerName), @('ip', $Config.ServerAddress))) {
            $bytes.Add(8)
            $bytes.AddRange([byte[]](Get-StringBytes $pair[0]))
            $bytes.AddRange([byte[]](Get-StringBytes $pair[1]))
        }
        $bytes.Add(0)
        return $bytes.ToArray()
    }

    function New-ServersFile {
        $bytes = [Collections.Generic.List[byte]]@()
        $bytes.AddRange([byte[]]@(10, 0, 0, 9))
        $bytes.AddRange([byte[]](Get-StringBytes 'servers'))
        $bytes.Add(10)
        $bytes.AddRange([byte[]](Get-IntBytes 1))
        $bytes.AddRange([byte[]](New-ServerEntry))
        $bytes.Add(0)
        return $bytes.ToArray()
    }

    # Ajoute notre serveur à la liste existante, ou met à jour son adresse. Ne touche pas aux autres.
    function Update-ServersFile([byte[]]$B) {
        if ($B[0] -ne 10) { throw 'NBT inattendu' }
        $at = 3 + (Read-UShort $B 1)
        while ($B[$at] -ne 0) {
            $type = $B[$at]
            $length = Read-UShort $B ($at + 1)
            $name = $Utf8.GetString($B, $at + 3, $length)
            $at += 3 + $length
            if ($type -ne 9 -or $name -ne 'servers') { $at = Skip-Tag $B $at $type; continue }

            $listType = $B[$at]
            $countAt = $at + 1
            $count = Read-Int $B $countAt
            $at += 5
            for ($i = 0; $i -lt $count; $i++) {
                $entry = @{}
                while ($B[$at] -ne 0) {
                    $inner = $B[$at]
                    $keyLength = Read-UShort $B ($at + 1)
                    $key = $Utf8.GetString($B, $at + 3, $keyLength)
                    $at += 3 + $keyLength
                    $next = Skip-Tag $B $at $inner
                    if ($inner -eq 8) {
                        $entry[$key] = @{ Value = $Utf8.GetString($B, $at + 2, (Read-UShort $B $at)); Start = $at; End = $next }
                    }
                    $at = $next
                }
                $at++
                if ($entry.ip -and $entry.ip.Value -eq $Config.ServerAddress) { return $null }   # déjà là
                if ($entry.ip -and $entry.name -and $entry.name.Value -eq $Config.ServerName) {
                    $out = New-Object IO.MemoryStream
                    $out.Write($B, 0, $entry.ip.Start)
                    $new = [byte[]](Get-StringBytes $Config.ServerAddress)
                    $out.Write($new, 0, $new.Length)
                    $out.Write($B, $entry.ip.End, $B.Length - $entry.ip.End)
                    return $out.ToArray()
                }
            }
            if ($count -gt 0 -and $listType -ne 10) { throw 'Liste de serveurs inattendue' }
            $out = New-Object IO.MemoryStream
            $out.Write($B, 0, $countAt - 1)
            $out.WriteByte(10)
            $countBytes = [byte[]](Get-IntBytes ($count + 1))
            $out.Write($countBytes, 0, 4)
            $out.Write($B, $countAt + 4, $at - ($countAt + 4))
            $new = [byte[]](New-ServerEntry)
            $out.Write($new, 0, $new.Length)
            $out.Write($B, $at, $B.Length - $at)
            return $out.ToArray()
        }
        throw 'Aucune liste de serveurs dans le fichier'
    }

    function Set-ServerList([string]$MinecraftDir) {
        $file = Join-Path $MinecraftDir 'servers.dat'
        if (Test-Path -LiteralPath $file) {
            try {
                $updated = Update-ServersFile ([IO.File]::ReadAllBytes($file))
                if ($null -eq $updated) { Write-Log 'Le serveur est déjà dans la liste.'; return }
                Copy-Item -LiteralPath $file -Destination "$file.sauvegarde" -Force
                Save-Bytes $file $updated
                Write-Log 'Serveur ajouté à ta liste existante (ancienne liste : servers.dat.sauvegarde).'
                return
            } catch {
                Write-Log "servers.dat illisible ($($_.Exception.Message)) : mis de côté."
                Move-Item -LiteralPath $file -Destination "$file.illisible" -Force
            }
        }
        Save-Bytes $file ([byte[]](New-ServersFile))
        Write-Log 'Liste des serveurs créée.'
    }

    # ── Déroulement ──
    $current = 0
    try {
        New-Item -ItemType Directory -Force -Path (Split-Path $Config.LogFile) | Out-Null
        Write-Log "Windows $([Environment]::OSVersion.Version), PowerShell $($PSVersionTable.PSVersion)"

        $current = 0; Set-Step 0 'run'
        try { Invoke-WebRequest -Uri $Config.PackUrl -UseBasicParsing -Headers $UserAgent -TimeoutSec 30 | Out-Null }
        catch { throw "Pas de connexion à GitHub. Vérifie ta connexion internet puis relance. ($($_.Exception.Message))" }
        $drive = New-Object IO.DriveInfo([IO.Path]::GetPathRoot($env:APPDATA))
        $free = [math]::Round($drive.AvailableFreeSpace / 1GB, 1)
        if ($free -lt $Config.MinFreeGB) { throw "Pas assez de place sur $($drive.Name) : $free Go libres, il en faut $($Config.MinFreeGB)." }
        Set-Step 0 'ok' "$free Go libres"

        $current = 1; Set-Step 1 'run'
        $exe = Find-Prism
        if ($exe) { Set-Step 1 'ok' 'déjà installé' }
        else {
            Set-Step 1 'run' 'téléchargement et installation...'
            $exe = Install-Prism
            Set-Step 1 'ok' 'installé'
        }
        Write-Log "Prism : $exe"
        $Sync.PrismExe = $exe

        $current = 2; Set-Step 2 'run'
        if (Get-Process prismlauncher -ErrorAction SilentlyContinue) {
            Set-Step 2 'run' 'ferme Prism Launcher pour continuer !'
            Write-Log 'En attente de la fermeture de Prism Launcher...'
            while (Get-Process prismlauncher -ErrorAction SilentlyContinue) { Start-Sleep -Seconds 1 }
        }
        Set-Step 2 'ok' 'fermé'

        $current = 3; Set-Step 3 'run'
        $dataDir = Get-PrismDataDir $exe
        New-Item -ItemType Directory -Force -Path $dataDir | Out-Null
        Write-Log "Données de Prism : $dataDir"
        Initialize-PrismSettings $dataDir
        $instance = Join-Path (Get-InstancesDir $dataDir) $Config.InstanceName
        $result = New-Instance $instance
        Set-InstanceIcon $dataDir $instance
        Set-Step 3 'ok' $result

        $current = 4; Set-Step 4 'run'
        $minecraft = Get-MinecraftDir $instance
        Install-Bootstrap $minecraft
        Set-Step 4 'ok' 'les mods se mettront à jour à chaque lancement'

        $current = 5; Set-Step 5 'run'
        if ($Config.ServerAddress) {
            Set-ServerList $minecraft
            Set-Step 5 'ok' 'ajouté'
        } else {
            Write-Log 'Adresse du serveur non renseignée dans le script : étape ignorée.'
            Set-Step 5 'warn' 'adresse non renseignée'
        }

        Write-Log 'Installation terminée.'
        $Sync.Queue.Enqueue(@{ Type = 'done'; Success = $true })
    } catch {
        $message = $_.Exception.Message
        Write-Log "ERREUR : $message"
        Write-Log $_.ScriptStackTrace
        Set-Step $current 'error'
        $Sync.Queue.Enqueue(@{ Type = 'done'; Success = $false; Message = $message })
    }
}

$Sync = [hashtable]::Synchronized(@{ Queue = [Collections.Queue]::Synchronized((New-Object Collections.Queue)); PrismExe = '' })

if ($Headless) {
    & $Worker $Sync $Config
    $failed = $false
    while ($Sync.Queue.Count) {
        $m = $Sync.Queue.Dequeue()
        if ($m.Type -eq 'log') { Write-Host $m.Text }
        elseif ($m.Type -eq 'step' -and $m.State -ne 'run') { Write-Host "[$($m.State)] $($StepNames[$m.Index]) $($m.Detail)" }
        elseif ($m.Type -eq 'done') { $failed = -not $m.Success }
    }
    if ($failed) { exit 1 }
    exit 0
}

# ═════════════════════════════════ Fenêtre ═════════════════════════════════
Add-Type -AssemblyName PresentationFramework, PresentationCore, WindowsBase

[xml]$Xaml = @'
<Window xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation"
        xmlns:x="http://schemas.microsoft.com/winfx/2006/xaml"
        Title="Coop Modding — Installeur" Width="720" Height="600" ResizeMode="CanMinimize"
        WindowStartupLocation="CenterScreen" Background="#14161B" Foreground="#E8EAF0"
        FontFamily="Segoe UI" FontSize="14">
  <Window.Resources>
    <Style TargetType="Button">
      <Setter Property="Background" Value="#232732"/>
      <Setter Property="Foreground" Value="#E8EAF0"/>
      <Setter Property="BorderBrush" Value="#333949"/>
      <Setter Property="Padding" Value="20,10"/>
      <Setter Property="Cursor" Value="Hand"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="Button">
            <Border x:Name="Box" Background="{TemplateBinding Background}" BorderBrush="{TemplateBinding BorderBrush}"
                    BorderThickness="1" CornerRadius="12" Padding="{TemplateBinding Padding}">
              <ContentPresenter HorizontalAlignment="Center" VerticalAlignment="Center"/>
            </Border>
            <ControlTemplate.Triggers>
              <Trigger Property="IsMouseOver" Value="True">
                <Setter TargetName="Box" Property="BorderBrush" Value="#5B8CFF"/>
                <Setter TargetName="Box" Property="Opacity" Value="0.9"/>
              </Trigger>
              <Trigger Property="IsEnabled" Value="False">
                <Setter TargetName="Box" Property="Opacity" Value="0.4"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>
  </Window.Resources>
  <Grid Margin="32">
    <StackPanel x:Name="PageHome">
      <TextBlock Text="Coop Modding" FontSize="34" FontWeight="SemiBold" HorizontalAlignment="Center" Margin="0,28,0,4"/>
      <TextBlock Text="La survie moddée entre potes. Que veux-tu faire ?" Foreground="#9AA1B2" HorizontalAlignment="Center" Margin="0,0,0,40"/>
      <Button x:Name="ButtonPlay" Height="130" Margin="0,0,0,18" Background="#1F3A8A" BorderBrush="#3457C4">
        <StackPanel>
          <TextBlock Text="🎮  Jouer" FontSize="28" FontWeight="SemiBold" HorizontalAlignment="Center"/>
          <TextBlock Text="Installe tout pour rejoindre le serveur" Foreground="#C7D2FE" HorizontalAlignment="Center" Margin="0,6,0,0"/>
        </StackPanel>
      </Button>
      <Button x:Name="ButtonDev" Height="130" IsEnabled="False">
        <StackPanel>
          <TextBlock Text="🛠️  Jouer + Développer" FontSize="28" FontWeight="SemiBold" HorizontalAlignment="Center"/>
          <TextBlock Text="Pour créer des mods (bientôt disponible)" Foreground="#9AA1B2" HorizontalAlignment="Center" Margin="0,6,0,0"/>
        </StackPanel>
      </Button>
    </StackPanel>

    <Grid x:Name="PageProgress" Visibility="Collapsed">
      <Grid.RowDefinitions>
        <RowDefinition Height="Auto"/>
        <RowDefinition Height="Auto"/>
        <RowDefinition Height="Auto"/>
        <RowDefinition Height="*"/>
        <RowDefinition Height="Auto"/>
      </Grid.RowDefinitions>
      <TextBlock x:Name="ProgressTitle" Text="Installation en cours..." FontSize="22" FontWeight="SemiBold"/>
      <ProgressBar x:Name="Bar" Grid.Row="1" Height="8" Margin="0,14" Foreground="#5B8CFF" Background="#232732" BorderThickness="0"/>
      <StackPanel x:Name="StepList" Grid.Row="2" Margin="0,0,0,12"/>
      <TextBox x:Name="LogBox" Grid.Row="3" IsReadOnly="True" TextWrapping="Wrap" VerticalScrollBarVisibility="Auto"
               Background="#0D0F13" Foreground="#9AA1B2" BorderBrush="#232732" FontFamily="Consolas" FontSize="11.5" Padding="8"/>
      <StackPanel Grid.Row="4" Orientation="Horizontal" HorizontalAlignment="Right" Margin="0,14,0,0">
        <Button x:Name="ButtonLog" Content="Ouvrir le journal" Margin="0,0,10,0"/>
        <Button x:Name="ButtonRetry" Content="Réessayer" Visibility="Collapsed" Margin="0,0,10,0"/>
        <Button x:Name="ButtonNext" Content="Continuer" Visibility="Collapsed" Background="#1F3A8A"/>
      </StackPanel>
    </Grid>

    <Grid x:Name="PageEnd" Visibility="Collapsed">
      <StackPanel>
        <TextBlock Text="✅  Tout est prêt !" FontSize="30" FontWeight="SemiBold" Margin="0,20,0,8"/>
        <TextBlock Text="Il te reste ces étapes à faire à la main :" Foreground="#9AA1B2" Margin="0,0,0,18"/>
        <StackPanel x:Name="TodoList"/>
      </StackPanel>
      <StackPanel Orientation="Horizontal" HorizontalAlignment="Right" VerticalAlignment="Bottom">
        <Button x:Name="ButtonClose" Content="Fermer" Margin="0,0,10,0"/>
        <Button x:Name="ButtonPrism" Content="Ouvrir Prism Launcher" Background="#1F3A8A"/>
      </StackPanel>
    </Grid>
  </Grid>
</Window>
'@

$Window = [Windows.Markup.XamlReader]::Load((New-Object Xml.XmlNodeReader $Xaml))
$Ui = @{}
foreach ($name in 'PageHome', 'PageProgress', 'PageEnd', 'ButtonPlay', 'ProgressTitle', 'Bar', 'StepList', 'LogBox',
                  'ButtonLog', 'ButtonRetry', 'ButtonNext', 'TodoList', 'ButtonClose', 'ButtonPrism') {
    $Ui[$name] = $Window.FindName($name)
}
$Brush = New-Object Windows.Media.BrushConverter
$State = @{ Job = $null; Rows = @(); Done = 0 }

function Show-Page([string]$Name) {
    foreach ($page in 'PageHome', 'PageProgress', 'PageEnd') {
        $Ui[$page].Visibility = if ($page -eq $Name) { 'Visible' } else { 'Collapsed' }
    }
}

function New-Line([string]$Text, [string]$Color = '#E8EAF0') {
    $block = New-Object Windows.Controls.TextBlock
    $block.Text = $Text
    $block.Foreground = $Brush.ConvertFromString($Color)
    $block.TextWrapping = 'Wrap'
    $block.Margin = '0,3,0,3'
    return $block
}

function Start-Install {
    Show-Page 'PageProgress'
    $Ui.ButtonRetry.Visibility = 'Collapsed'
    $Ui.ButtonNext.Visibility = 'Collapsed'
    $Ui.ProgressTitle.Text = 'Installation en cours...'
    $Ui.LogBox.Clear()
    $Ui.StepList.Children.Clear()
    $State.Rows = @(foreach ($step in $StepNames) {
        $row = New-Line "⬜  $step" '#6B7285'
        [void]$Ui.StepList.Children.Add($row)
        $row
    })
    $State.Done = 0
    $Ui.Bar.Maximum = $StepNames.Count
    $Ui.Bar.Value = 0

    $job = [PowerShell]::Create()
    [void]$job.AddScript($Worker.ToString()).AddArgument($Sync).AddArgument($Config)
    $State.Job = @{ Shell = $job; Handle = $job.BeginInvoke() }
}

$Icons = @{ run = @('⏳', '#E8EAF0'); ok = @('✅', '#B9F6CA'); warn = @('⚠️', '#FFD180'); error = @('❌', '#FF8A80') }

$Timer = New-Object Windows.Threading.DispatcherTimer
$Timer.Interval = [TimeSpan]::FromMilliseconds(120)
$Timer.Add_Tick({
    while ($Sync.Queue.Count) {
        $message = $Sync.Queue.Dequeue()
        if ($message.Type -eq 'log') {
            $Ui.LogBox.AppendText($message.Text + "`r`n")
            $Ui.LogBox.ScrollToEnd()
        } elseif ($message.Type -eq 'step') {
            $row = $State.Rows[$message.Index]
            $icon = $Icons[$message.State]
            $text = "$($icon[0])  $($StepNames[$message.Index])"
            if ($message.Detail) { $text += "  —  $($message.Detail)" }
            $row.Text = $text
            $row.Foreground = $Brush.ConvertFromString($icon[1])
            if ($message.State -in 'ok', 'warn') { $State.Done++; $Ui.Bar.Value = $State.Done }
        } elseif ($message.Type -eq 'done') {
            $State.Job.Shell.Dispose()
            $State.Job = $null
            if ($message.Success) {
                $Ui.ProgressTitle.Text = 'Installation terminée'
                $Ui.ButtonNext.Visibility = 'Visible'
            } else {
                $Ui.ProgressTitle.Text = "L'installation s'est arrêtée"
                $Ui.ButtonRetry.Visibility = 'Visible'
                [void][Windows.MessageBox]::Show($Window,
                    "$($message.Message)`n`nRien n'est cassé : corrige le problème puis clique sur « Réessayer ».`nJournal : $($Config.LogFile)",
                    'Coop Modding', 'OK', 'Warning')
            }
        }
    }
})
$Timer.Start()

$Ui.ButtonPlay.Add_Click({ Start-Install })
$Ui.ButtonRetry.Add_Click({ Start-Install })
$Ui.ButtonLog.Add_Click({ if (Test-Path -LiteralPath $Config.LogFile) { Start-Process notepad.exe "`"$($Config.LogFile)`"" } })
$Ui.ButtonNext.Add_Click({
    $todo = @(
        'Dans Prism, en haut à droite : Comptes → Gérer les comptes → Ajouter un compte Microsoft (celui qui a Minecraft Java).'
        'Demande à Enric de t''ajouter à la whitelist : envoie-lui ton pseudo Minecraft exact.'
        'Lance l''instance « Cop-Mod » : les mods se téléchargent tout seuls, puis Multijoueur.'
    )
    if (-not $Config.ServerAddress) { $todo += 'Multijoueur → Ajouter un serveur : demande l''adresse à Enric.' }
    $Ui.TodoList.Children.Clear()
    $number = 1
    foreach ($item in $todo) {
        [void]$Ui.TodoList.Children.Add((New-Line "$number.  $item"))
        $number++
    }
    Show-Page 'PageEnd'
})
$Ui.ButtonClose.Add_Click({ $Window.Close() })
$Ui.ButtonPrism.Add_Click({ if ($Sync.PrismExe) { Start-Process -FilePath $Sync.PrismExe }; $Window.Close() })
$Window.Add_Closing({
    param($window, $closing)
    if ($State.Job) {
        $answer = [Windows.MessageBox]::Show($window, "L'installation n'est pas finie. Fermer quand même ?`nTu pourras la relancer sans risque.",
            'Coop Modding', 'YesNo', 'Question')
        if ($answer -ne 'Yes') { $closing.Cancel = $true }
        else { [void]$State.Job.Shell.BeginStop($null, $null) }
    }
})

[void]$Window.ShowDialog()
