# Installeur de la survie moddée « Coop Modding ».
# Lancé par Installer-Coop-Modding.bat. Relançable sans danger : sert aussi à réparer.
param(
    [switch]$Headless,          # sans fenêtre (pour les tests)
    [string]$PrismDataDir = '', # force le dossier de données de Prism (pour les tests)
    [switch]$Dev,               # les quatre suivants : mode Développeur sans fenêtre (tests)
    [string]$RepoPath = 'C:\minecraft_coop_modding',
    [string]$GitHubUser = '',
    [string]$GitHubEmail = '',
    [string]$ModName = '',
    [string]$DesktopDir = '',   # tests : où créer le raccourci
    [switch]$NoSideEffects,     # tests : ni extensions ni ouverture de VS Code
    [string]$LauncherZip = '',  # tests : installe le launcher depuis ce zip local au lieu de la dernière Release
    [string]$LauncherDir = '',  # dossier d'installation du launcher (le .msi le renseigne)
    [switch]$SkipLauncher       # le .msi a déjà installé le launcher : ne pas le retélécharger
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
    LauncherReleasesApi = 'https://api.github.com/repos/enerico123/minecraft_coop_modding/releases?per_page=30'
    LauncherDir      = if ($LauncherDir) { [IO.Path]::GetFullPath($LauncherDir).TrimEnd('\') } else { Join-Path $env:LOCALAPPDATA 'Programs\Cop-Mod-Launcher' }
    LauncherZip      = $LauncherZip
    BootstrapUrl     = 'https://github.com/packwiz/packwiz-installer-bootstrap/releases/latest/download/packwiz-installer-bootstrap.jar'
    PrismReleaseApi  = 'https://api.github.com/repos/PrismLauncher/PrismLauncher/releases/latest'
    MinFreeGB        = 4
    MinFreeDevGB     = 8
    RepoUrl          = 'https://github.com/enerico123/minecraft_coop_modding.git'
    GitReleaseApi    = 'https://api.github.com/repos/git-for-windows/git/releases/latest'
    JdkApi           = 'https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows'
    GoApi            = 'https://go.dev/dl/?mode=json'
    ProbeJsUrl       = 'https://cdn.modrinth.com/data/JJNYRb4B/versions/xC9KUA7R/ProbeJS-8.0.3.jar'
    ProbeJsSha512    = '342be675356044e7328841eb13116e66e476a6176dea8c634d3ca096b98cf818b314d190e42f2be859c9c9d2c53087fd471b0052e50872c3fc3f5090c813f5f3'
    VSCodeUrl        = 'https://update.code.visualstudio.com/latest/win32-x64-user/stable'
    Dev              = $false
    RepoPath         = $RepoPath
    GitHubUser       = $GitHubUser
    GitHubEmail      = $GitHubEmail
    ModName          = $ModName
    DesktopDir       = $DesktopDir
    NoSideEffects    = [bool]$NoSideEffects
    PrismDataDir     = $PrismDataDir
    LogFile          = Join-Path $env:LOCALAPPDATA ('CoopModding\logs\installation-{0:yyyyMMdd-HHmmss}.log' -f (Get-Date))
}

$StepNames = @(
    'Vérifications (internet, espace disque)'
    'Prism Launcher'
    'Fermeture de Prism'
    'Instance « Cop-Mod »'
    'Mise à jour automatique des mods'
    'Serveur et Cop-Mod Launcher'
)
$DevStepNames = @('Git', 'Java 21 (JDK)', 'Go', 'packwiz', 'VS Code', 'Identité Git', 'Récupération du projet', 'Ta branche',
    'Instance de test « Cop-Mod - TEST »', 'Extensions VS Code', 'Première compilation (long)', 'Raccourci sur le Bureau',
    'Autocomplétion KubeJS (ProbeJS)')

# Renvoie un message d'erreur, ou rien si le formulaire du mode Développeur est correct.
function Test-DevForm([string]$Path, [string]$User, [string]$Email, [string]$Mod) {
    if ($Path -notmatch '^[A-Za-z]:\\.+') { return "Dossier : donne un chemin complet, par exemple C:\minecraft_coop_modding." }
    if ($Path -match 'OneDrive') { return 'Dossier : pas dans OneDrive. La synchronisation bloque des fichiers et abîme Git et Gradle.' }
    if ($Path -match '\\Program Files') { return "Dossier : pas dans Program Files. Windows y interdit l'écriture sans droits administrateur." }
    if ($Path -match '\s') { return 'Dossier : pas d''espaces dans le chemin. Certains outils de modding plantent dessus.' }
    if ($Path -match '[^\x20-\x7E]') { return 'Dossier : pas d''accents ni de caractères spéciaux. Certains outils de modding plantent dessus.' }
    if ($Path.Substring(2) -match '[<>:"|?*&^%!()]') { return 'Dossier : le chemin contient un caractère interdit.' }
    if ($User -notmatch '^[A-Za-z0-9][A-Za-z0-9-]{0,38}$') { return 'Pseudo GitHub : lettres, chiffres et tirets uniquement.' }
    if ($Email -notmatch '^[^@\s"]+@[^@\s"]+\.[^@\s"]+$') { return 'Email : adresse invalide.' }
    if ($Mod -cnotmatch '^[a-z0-9][a-z0-9_-]{0,39}$') { return 'Nom du mod : minuscules, chiffres, - ou _ uniquement, sans espace ni accent (ex. pluie-de-diamants).' }
}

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

    # ══ Mode Développeur ══
    # Lance un programme en ligne de commande et récupère sa sortie (sans fenêtre).
    function Invoke-Tool([string]$File, [string[]]$Arguments) {
        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $File
        $info.Arguments = ($Arguments | ForEach-Object { if ($_ -match '\s') { "`"$_`"" } else { $_ } }) -join ' '
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.RedirectStandardOutput = $true
        $info.RedirectStandardError = $true
        $process = [Diagnostics.Process]::Start($info)
        $out = $process.StandardOutput.ReadToEndAsync()
        $err = $process.StandardError.ReadToEndAsync()
        $process.WaitForExit()
        return @{ Code = $process.ExitCode; Out = $out.Result.Trim(); Err = $err.Result.Trim() }
    }

    # Relit le PATH de Windows : les programmes fraîchement installés deviennent visibles.
    function Update-SessionPath {
        $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
    }

    function Find-Program([string]$Command, [string[]]$Paths) {
        foreach ($path in $Paths) { if (Test-Path -LiteralPath $path) { return $path } }
        $found = Get-Command $Command -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($found) { return $found.Source }
        return $null
    }

    function Find-Git {
        Find-Program 'git.exe' @("$env:ProgramFiles\Git\cmd\git.exe", "$env:LOCALAPPDATA\Programs\Git\cmd\git.exe")
    }
    function Find-Go { Find-Program 'go.exe' @("$env:ProgramFiles\Go\bin\go.exe") }
    function Find-VSCode {
        Find-Program 'code.cmd' @("$env:LOCALAPPDATA\Programs\Microsoft VS Code\bin\code.cmd", "$env:ProgramFiles\Microsoft VS Code\bin\code.cmd")
    }

    # Il faut le JDK (avec javac), en version 21 : un simple « Java pour jouer » ne suffit pas.
    function Find-Jdk21 {
        $candidates = @()
        $home21 = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Machine')
        if ($home21) { $candidates += Join-Path $home21 'bin\javac.exe' }
        foreach ($vendor in 'Eclipse Adoptium', 'Amazon Corretto', 'Java', 'Microsoft', 'Zulu', 'BellSoft') {
            $candidates += Get-ChildItem "$env:ProgramFiles\$vendor\*\bin\javac.exe" -ErrorAction SilentlyContinue | ForEach-Object FullName
        }
        $candidates += Get-Command javac.exe -ErrorAction SilentlyContinue | ForEach-Object Source
        foreach ($javac in $candidates) {
            if (-not (Test-Path -LiteralPath $javac)) { continue }
            $result = Invoke-Tool $javac @('-version')
            if ("$($result.Out) $($result.Err)" -match 'javac 21[\.\s]|javac 21$') { return $javac }
        }
        return $null
    }

    function Start-Setup([string]$Path, [string]$Arguments, [bool]$Admin) {
        $options = @{ FilePath = $Path; ArgumentList = $Arguments; PassThru = $true; Wait = $true }
        if ($Path -like '*.msi') {
            $options.FilePath = 'msiexec.exe'
            $options.ArgumentList = "/i `"$Path`" /qn /norestart $Arguments"
        }
        if ($Admin) {
            $options.Verb = 'RunAs'
            Write-Log "Windows va demander l'autorisation administrateur : réponds « Oui »."
        }
        try { $process = Start-Process @options }
        catch { throw "Installation annulée (autorisation administrateur refusée ?). Relance et réponds « Oui ». ($($_.Exception.Message))" }
        if ($process.ExitCode -notin 0, 3010) { throw "L'installation a échoué (code $($process.ExitCode))." }
    }

    function Test-Signature([string]$Path) {
        if ((Get-AuthenticodeSignature -LiteralPath $Path).Status -ne 'Valid') {
            Remove-Item -LiteralPath $Path -ErrorAction SilentlyContinue
            throw 'Le fichier téléchargé n''a pas de signature valide : installation refusée.'
        }
    }

    # Installe un outil s'il manque : avec winget s'il existe, sinon depuis le site officiel.
    function Install-Tool([int]$Step, [string]$Name, [string]$WingetId, [scriptblock]$Find, [scriptblock]$Direct) {
        $script:current = $Step; Set-Step $Step 'run'
        $path = & $Find
        if ($path) { Write-Log "$Name : $path"; Set-Step $Step 'ok' 'déjà installé'; return $path }

        Set-Step $Step 'run' 'installation...'
        $winget = Get-Command winget.exe -ErrorAction SilentlyContinue
        if ($winget) {
            Write-Log "$Name : installation avec winget..."
            $result = Invoke-Tool $winget.Source @('install', '--id', $WingetId, '-e', '--silent', '--accept-package-agreements', '--accept-source-agreements')
            Update-SessionPath
            $path = & $Find
            if (-not $path) { Write-Log "winget n'a pas réussi (code $($result.Code)) : téléchargement direct." }
        }
        if (-not $path) {
            & $Direct | Out-Null
            Update-SessionPath
            $path = & $Find
        }
        if (-not $path) { throw "$Name a été installé mais reste introuvable. Redémarre le PC puis relance l'installeur." }
        Write-Log "$Name : $path"
        Set-Step $Step 'ok' 'installé'
        return $path
    }

    function Add-UserPath([string]$Folder) {
        $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment', $true)
        try {
            # Lecture sans développer les %VARIABLES%, pour ne pas abîmer le PATH existant.
            $value = [string]$key.GetValue('Path', '', 'DoNotExpandEnvironmentNames')
            $all = "$value;$([Environment]::GetEnvironmentVariable('Path', 'Machine'))" -split ';' |
                ForEach-Object { [Environment]::ExpandEnvironmentVariables($_).TrimEnd('\') }
            if ($all -contains $Folder.TrimEnd('\')) { return }
            $key.SetValue('Path', (($value.TrimEnd(';'), $Folder | Where-Object { $_ }) -join ';'), 'ExpandString')
            Write-Log "Ajouté au PATH : $Folder"
        } finally { $key.Close() }
        [Environment]::SetEnvironmentVariable('CoopModdingRefresh', $null, 'User')   # prévient Windows du changement
    }

    function Invoke-Git([string]$Git, [string[]]$Arguments, [switch]$AllowFailure) {
        $result = Invoke-Tool $Git $Arguments
        Write-Log "git $($Arguments -join ' ')  (code $($result.Code))"
        if ($result.Code -ne 0 -and -not $AllowFailure) { throw "Git a échoué : $($result.Err)" }
        return $result
    }

    function Install-DevTools {
        $git = Install-Tool 6 'Git' 'Git.Git' ${function:Find-Git} {
            $release = Invoke-RestMethod -Uri $Config.GitReleaseApi -Headers $UserAgent -TimeoutSec 60
            $asset = $release.assets | Where-Object { $_.name -match '^Git-.+-64-bit\.exe$' } | Select-Object -First 1
            if (-not $asset) { throw 'Installeur de Git introuvable. Installe-le depuis git-scm.com puis relance.' }
            $setup = Join-Path $env:TEMP $asset.name
            Get-Download $asset.browser_download_url $setup ($asset.digest -replace '^sha256:', '')
            Start-Setup $setup '/VERYSILENT /NORESTART /NOCANCEL /SP-' $true
        }

        $script:Javac = (Install-Tool 7 'JDK 21' 'EclipseAdoptium.Temurin.21.JDK' ${function:Find-Jdk21} {
            $assets = Invoke-RestMethod -Uri $Config.JdkApi -Headers $UserAgent -TimeoutSec 60
            $package = @($assets)[0].binary.installer
            $setup = Join-Path $env:TEMP $package.name
            Get-Download $package.link $setup $package.checksum
            Start-Setup $setup 'ADDLOCAL=FeatureMain,FeatureEnvironment,FeatureJarFileRunWith,FeatureJavaHome' $true
        })

        $go = Install-Tool 8 'Go' 'GoLang.Go' ${function:Find-Go} {
            $versions = Invoke-RestMethod -Uri $Config.GoApi -Headers $UserAgent -TimeoutSec 60
            $file = @($versions)[0].files | Where-Object { $_.os -eq 'windows' -and $_.arch -eq 'amd64' -and $_.kind -eq 'installer' } | Select-Object -First 1
            $setup = Join-Path $env:TEMP $file.filename
            Get-Download "https://go.dev/dl/$($file.filename)" $setup $file.sha256
            Start-Setup $setup '' $true
        }

        $script:current = 9; Set-Step 9 'run'
        $goBin = Join-Path $env:USERPROFILE 'go\bin'
        if (Test-Path -LiteralPath (Join-Path $goBin 'packwiz.exe')) {
            Set-Step 9 'ok' 'déjà installé'
        } else {
            Set-Step 9 'run' 'compilation, quelques minutes...'
            $result = Invoke-Tool $go @('install', 'github.com/packwiz/packwiz@latest')
            if ($result.Code -ne 0) { throw "L'installation de packwiz a échoué : $($result.Err)" }
            Set-Step 9 'ok' 'installé'
        }
        Add-UserPath $goBin

        [void](Install-Tool 10 'VS Code' 'Microsoft.VisualStudioCode' ${function:Find-VSCode} {
            $setup = Join-Path $env:TEMP 'VSCodeUserSetup.exe'
            Get-Download $Config.VSCodeUrl $setup
            Test-Signature $setup
            Start-Setup $setup '/VERYSILENT /NORESTART /MERGETASKS=!runcode,addtopath,addcontextmenufiles,addcontextmenufolders' $false
        })
        return $git
    }

    function Set-GitIdentity([string]$Git) {
        $script:current = 11; Set-Step 11 'run'
        $kept = $false
        foreach ($pair in @(@('user.name', $Config.GitHubUser), @('user.email', $Config.GitHubEmail))) {
            $existing = (Invoke-Git $Git @('config', '--global', '--get', $pair[0]) -AllowFailure).Out
            if ($existing) { $kept = $true; Write-Log "$($pair[0]) déjà réglé : conservé." }
            else { [void](Invoke-Git $Git @('config', '--global', $pair[0], $pair[1])) }
        }
        Set-Step 11 'ok' $(if ($kept) { 'réglages existants conservés' } else { 'enregistrée' })
    }

    function Get-Repository([string]$Git) {
        $script:current = 12; Set-Step 12 'run'
        $repo = $Config.RepoPath
        if (Test-Path -LiteralPath (Join-Path $repo '.git')) {
            $origin = (Invoke-Git $Git @('-C', $repo, 'remote', 'get-url', 'origin') -AllowFailure).Out
            if ($origin -notmatch 'enerico123/minecraft_coop_modding') { throw "Le dossier $repo contient un autre projet Git. Choisis un autre dossier." }
            if ((Invoke-Git $Git @('-C', $repo, 'rev-parse', '--verify', 'HEAD') -AllowFailure).Code -ne 0) {
                throw "La copie du projet dans $repo est incomplète. Supprime ce dossier puis relance."
            }
            if ((Invoke-Git $Git @('-C', $repo, 'fetch', 'origin') -AllowFailure).Code -ne 0) { Write-Log 'Mise à jour impossible pour le moment (on continue).' }
            Set-Step 12 'ok' 'déjà présent'
            return
        }
        if ((Test-Path -LiteralPath $repo) -and (Get-ChildItem -LiteralPath $repo -Force | Select-Object -First 1)) {
            throw "Le dossier $repo n'est pas vide. Choisis un dossier vide ou qui n'existe pas encore."
        }
        # Copie à côté puis renommage : une coupure ne laisse pas un projet à moitié téléchargé.
        $temp = "$repo.clonage"
        if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Recurse -Force }
        Set-Step 12 'run' 'téléchargement...'
        [void](Invoke-Git $Git @('clone', $Config.RepoUrl, $temp))
        if (Test-Path -LiteralPath $repo) { Remove-Item -LiteralPath $repo -Force }
        Move-Item -LiteralPath $temp -Destination $repo
        Set-Step 12 'ok' $repo
    }

    function New-ModBranch([string]$Git) {
        $script:current = 13; Set-Step 13 'run'
        $repo = $Config.RepoPath
        $branch = '{0}/{1}' -f $Config.GitHubUser.ToLower(), $Config.ModName
        function Test-Ref([string]$Ref) { (Invoke-Git $Git @('-C', $repo, 'show-ref', '--verify', '--quiet', $Ref) -AllowFailure).Code -eq 0 }

        if ((Invoke-Git $Git @('-C', $repo, 'rev-parse', '--abbrev-ref', 'HEAD')).Out -eq $branch) {
            Set-Step 13 'ok' "$branch (déjà dessus)"
            return
        }
        if ((Invoke-Git $Git @('-C', $repo, 'status', '--porcelain', '--untracked-files=no')).Out) {
            Write-Log "Tu as des modifications en cours : la branche $branch n'a pas été créée, rien n'a été touché."
            Set-Step 13 'warn' 'modifications en cours, branche inchangée'
            return
        }
        if (Test-Ref "refs/heads/$branch") { $arguments = @('checkout', $branch) }
        elseif (Test-Ref "refs/remotes/origin/$branch") { $arguments = @('checkout', '-b', $branch, '--track', "origin/$branch") }
        else { $arguments = @('checkout', '-b', $branch, '--no-track', 'origin/main') }
        [void](Invoke-Git $Git (@('-C', $repo) + $arguments))
        Set-Step 13 'ok' $branch
    }

    # Instance de test : copie de l'instance joueur, sans mise à jour automatique, avec kubejs relié au projet.
    function New-TestInstance([string]$InstancesDir, [string]$DataDir) {
        $script:current = 14; Set-Step 14 'run'
        if (Get-Process prismlauncher -ErrorAction SilentlyContinue) {
            Set-Step 14 'run' 'ferme Prism Launcher pour continuer !'
            while (Get-Process prismlauncher -ErrorAction SilentlyContinue) { Start-Sleep -Seconds 1 }
        }
        Set-Step 14 'run' 'téléchargement des mods...'
        $player = Join-Path $InstancesDir $Config.InstanceName
        $test = Join-Path $InstancesDir "$($Config.InstanceName) - TEST"
        $minecraft = Get-MinecraftDir $test
        New-Item -ItemType Directory -Force -Path $minecraft | Out-Null

        Copy-Item -LiteralPath (Join-Path $player 'mmc-pack.json') -Destination $test -Force
        $cfg = Join-Path $test 'instance.cfg'
        if (-not (Test-Path -LiteralPath $cfg)) { Copy-Item -LiteralPath (Join-Path $player 'instance.cfg') -Destination $cfg }
        Set-IniValues $cfg ([ordered]@{ name = "$($Config.InstanceName) - TEST"; OverrideCommands = 'false'; PreLaunchCommand = '' })
        Set-InstanceIcon $DataDir $test
        $servers = Join-Path (Get-MinecraftDir $player) 'servers.dat'
        if ((Test-Path -LiteralPath $servers) -and -not (Test-Path -LiteralPath (Join-Path $minecraft 'servers.dat'))) {
            Copy-Item -LiteralPath $servers -Destination $minecraft
        }

        # Les mods sont téléchargés dans un dossier à part puis copiés : packwiz n'écrit jamais
        # à travers le lien vers le projet, il ne peut donc pas écraser ton travail.
        $packDir = Join-Path $env:LOCALAPPDATA 'CoopModding\pack'
        New-Item -ItemType Directory -Force -Path $packDir | Out-Null
        Install-Bootstrap $packDir
        $java = Join-Path (Split-Path $script:Javac) 'java.exe'
        Push-Location -LiteralPath $packDir
        try {
            $ErrorActionPreference = 'Continue'
            & $java -jar packwiz-installer-bootstrap.jar -g -s client $Config.PackUrl 2>&1 | ForEach-Object { Write-Log "  $_" }
            $code = $LASTEXITCODE
        } finally { Pop-Location; $ErrorActionPreference = 'Stop' }
        if ($code -ne 0) { throw "Le téléchargement des mods de l'instance de test a échoué (voir le journal)." }

        $mods = Join-Path $minecraft 'mods'
        New-Item -ItemType Directory -Force -Path $mods | Out-Null
        $list = Join-Path $test 'mods-installeur.txt'
        $previous = @(if (Test-Path -LiteralPath $list) { Get-Content -LiteralPath $list -Encoding UTF8 })
        $wanted = @(Get-ChildItem -LiteralPath (Join-Path $packDir 'mods') -Filter *.jar)
        # On ne retire que les anciens mods posés par l'installeur : tes propres jars restent.
        foreach ($name in $previous) {
            if ($wanted.Name -notcontains $name) { Remove-Item -LiteralPath (Join-Path $mods $name) -ErrorAction SilentlyContinue }
        }
        foreach ($jar in $wanted) { Copy-Item -LiteralPath $jar.FullName -Destination $mods -Force }
        Save-Text $list ($wanted.Name -join "`r`n")

        $link = Join-Path $minecraft 'kubejs'
        $target = Join-Path $Config.RepoPath 'kubejs'
        New-Item -ItemType Directory -Force -Path $target | Out-Null
        $item = Get-Item -LiteralPath $link -Force -ErrorAction SilentlyContinue
        if ($item -and ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            if ("$($item.Target)".TrimEnd('\') -ne $target) {
                Write-Log "kubejs est déjà relié à $($item.Target) : lien conservé."
                Set-Step 14 'warn' 'kubejs relié à un autre dossier'
                return
            }
        } else {
            if ($item) { Rename-Item -LiteralPath $link -NewName ('kubejs.sauvegarde-{0:yyyyMMdd-HHmmss}' -f (Get-Date)) }
            New-Item -ItemType Junction -Path $link -Target $target | Out-Null
            Write-Log "Lien créé : $link -> $target"
        }
        Set-Step 14 'ok' "$($wanted.Count) mods, kubejs relié au projet"
    }

    # Autocomplétion KubeJS : seulement dans l'instance de test, jamais dans le pack.
    function Install-ProbeJs([string]$InstancesDir) {
        $script:current = 18; Set-Step 18 'run'
        $repo = $Config.RepoPath
        # ProbeJS écrit des fichiers dans kubejs/ : le projet doit les ignorer, sinon ils seraient distribués.
        $ignore = Join-Path $repo '.packwizignore'
        if (-not (Test-Path -LiteralPath $ignore) -or -not (Select-String -LiteralPath $ignore -SimpleMatch 'kubejs/package.json' -Quiet)) {
            Write-Log 'ProbeJS non installé : le projet ne sait pas encore ignorer ses fichiers. Relance l''installeur après la prochaine mise à jour du projet.'
            Set-Step 18 'warn' 'pas encore disponible dans ce projet'
            return
        }
        $minecraft = Get-MinecraftDir (Join-Path $InstancesDir "$($Config.InstanceName) - TEST")
        $mods = Join-Path $minecraft 'mods'
        if (-not (Get-ChildItem -LiteralPath $mods -Filter 'ProbeJS*.jar' -ErrorAction SilentlyContinue)) {
            $jar = Join-Path $mods 'ProbeJS-8.0.3.jar'
            Get-Download $Config.ProbeJsUrl $jar
            if ((Get-FileHash -LiteralPath $jar -Algorithm SHA512).Hash -ne $Config.ProbeJsSha512) {
                Remove-Item -LiteralPath $jar
                throw 'ProbeJS : fichier téléchargé corrompu. Relance l''installeur.'
            }
        }
        # VS Code cherche les définitions dans <projet>\.probe ; le jeu les génère dans l'instance TEST.
        $generated = Join-Path $minecraft '.probe'
        New-Item -ItemType Directory -Force -Path $generated | Out-Null
        $link = Join-Path $repo '.probe'
        if (-not (Test-Path -LiteralPath $link)) { New-Item -ItemType Junction -Path $link -Target $generated | Out-Null }
        Set-Step 18 'ok' 'actif après un premier monde dans l''instance TEST'
    }

    function Install-Extensions {
        $script:current = 15; Set-Step 15 'run'
        if ($Config.NoSideEffects) { Set-Step 15 'ok' 'ignoré (test)'; return }
        $code = Find-VSCode
        $failed = @()
        foreach ($extension in 'vscjava.vscode-java-pack', 'tamasfe.even-better-toml') {
            try {
                $ErrorActionPreference = 'Continue'
                & $code --install-extension $extension 2>&1 | ForEach-Object { Write-Log "  $_" }
                if ($LASTEXITCODE -ne 0) { $failed += $extension }
            } finally { $ErrorActionPreference = 'Stop' }
        }
        if ($failed) { Set-Step 15 'warn' "à installer à la main : $($failed -join ', ')" }
        else { Set-Step 15 'ok' 'Java et TOML' }
    }

    # Compile un mod existant pour télécharger les dépendances maintenant plutôt qu'au premier essai.
    function Invoke-GradleWarmup {
        $script:current = 16; Set-Step 16 'run'
        $sources = Join-Path $Config.RepoPath 'sources'
        $project = @('enerico_ko') + @(Get-ChildItem -LiteralPath $sources -Directory -ErrorAction SilentlyContinue | ForEach-Object Name) |
            ForEach-Object { Join-Path $sources $_ } |
            Where-Object { Test-Path -LiteralPath (Join-Path $_ 'gradlew.bat') } | Select-Object -First 1
        if (-not $project) { Set-Step 16 'warn' 'aucun mod Java à compiler'; return }

        Set-Step 16 'run' 'environ 1 Go à télécharger, 5 à 15 minutes. C''est normal.'
        $env:JAVA_HOME = Split-Path (Split-Path $script:Javac)
        Push-Location -LiteralPath $project
        try {
            $ErrorActionPreference = 'Continue'
            & .\gradlew.bat build --no-daemon --console=plain 2>&1 | ForEach-Object { Write-Log "  $_" }
            $code = $LASTEXITCODE
        } finally { Pop-Location; $ErrorActionPreference = 'Stop' }
        if ($code -eq 0) { Set-Step 16 'ok' 'dépendances téléchargées' }
        else { Set-Step 16 'warn' 'échec, sans gravité : elle se refera à ta première compilation' }
    }

    function Get-CodeExe {
        $cmd = Find-VSCode
        if (-not $cmd) { return $null }
        $exe = Join-Path (Split-Path (Split-Path $cmd)) 'Code.exe'
        if (Test-Path -LiteralPath $exe) { return $exe }
        return $null
    }

    function New-ProjectShortcut {
        $script:current = 17; Set-Step 17 'run'
        $exe = Get-CodeExe
        if (-not $exe) { Set-Step 17 'warn' 'VS Code introuvable'; return }
        $desktop = if ($Config.DesktopDir) { $Config.DesktopDir } else { [Environment]::GetFolderPath('Desktop') }
        $shortcut = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path $desktop "$($Config.InstanceName) - Projet.lnk"))
        $shortcut.TargetPath = $exe
        $shortcut.Arguments = "`"$($Config.RepoPath)`""
        $shortcut.WorkingDirectory = $Config.RepoPath
        $shortcut.Save()
        Set-Step 17 'ok' "« $($Config.InstanceName) - Projet »"
    }

    function Open-Project {
        $exe = Get-CodeExe
        if ($Config.NoSideEffects -or -not $exe) { return }
        Update-SessionPath   # le terminal de VS Code trouvera git, go et packwiz
        Start-Process -FilePath $exe -ArgumentList "`"$($Config.RepoPath)`"", "`"$(Join-Path $Config.RepoPath 'README.md')`""
        Write-Log 'VS Code ouvert sur le projet.'
    }

    # ── Cop-Mod Launcher : dernière Release publiée (zip portable), raccourci sur le Bureau ──
    function Install-Launcher {
        $dir = $Config.LauncherDir
        if ($SkipLauncher -and (Test-Path -LiteralPath (Join-Path $dir 'Cop-Mod-Launcher.exe'))) {
            Write-Log 'Launcher déjà installé par le .msi : rien à télécharger.'
            return @{ Exe = (Join-Path $dir 'Cop-Mod-Launcher.exe'); Tag = 'déjà'; Already = $true }
        }
        $zip = Join-Path $env:TEMP 'Cop-Mod-Launcher.zip'
        if ($Config.LauncherZip) {
            Write-Log "Launcher : installation depuis $($Config.LauncherZip) (test)."
            Copy-Item -LiteralPath $Config.LauncherZip -Destination $zip -Force
            $tag = 'local'
        } else {
            $releases = Invoke-RestMethod -Uri $Config.LauncherReleasesApi -Headers $UserAgent -TimeoutSec 60
            $release = @($releases) | Where-Object { -not $_.draft -and -not $_.prerelease -and $_.tag_name -match '^launcher-v\d+\.\d+\.\d+$' } | Select-Object -First 1
            if (-not $release) { throw 'aucune version du launcher publiée pour le moment' }
            $asset = $release.assets | Where-Object { $_.name -match '^Cop-Mod-Launcher-.+\.zip$' } | Select-Object -First 1
            if (-not $asset) { throw "la version $($release.tag_name) n'a pas de fichier zip" }
            $sha = ''
            if ($asset.digest) { $sha = $asset.digest -replace '^sha256:', '' }
            else {
                $shaAsset = $release.assets | Where-Object { $_.name -eq "$($asset.name).sha256" } | Select-Object -First 1
                if ($shaAsset) {
                    $text = (Invoke-WebRequest -Uri $shaAsset.browser_download_url -UseBasicParsing -Headers $UserAgent -TimeoutSec 60).Content
                    if ($text -is [byte[]]) { $text = [Text.Encoding]::UTF8.GetString($text) }
                    if ($text -match '[0-9a-fA-F]{64}') { $sha = $Matches[0] }
                }
            }
            if (-not $sha) { throw 'empreinte de sécurité absente : installation refusée' }
            Get-Download $asset.browser_download_url $zip $sha
            $tag = $release.tag_name -replace '^launcher-', ''
        }

        # Si le launcher est ouvert, il faut le fermer pour remplacer ses fichiers.
        $isRunning = { Get-Process 'Cop-Mod-Launcher' -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith($dir, [StringComparison]::OrdinalIgnoreCase) } }
        if (& $isRunning) {
            Set-Step 5 'run' 'ferme le Cop-Mod Launcher pour continuer !'
            Write-Log 'En attente de la fermeture du Cop-Mod Launcher...'
            while (& $isRunning) { Start-Sleep -Seconds 1 }
        }

        # Extraction à côté, puis copie par-dessus : ça marche même si un programme (Explorateur, .msi...)
        # a le dossier ouvert, ce qui empêcherait de le renommer.
        $new = "$dir.nouveau"
        if (Test-Path -LiteralPath $new) { Remove-Item -LiteralPath $new -Recurse -Force }
        # .NET plutôt que Expand-Archive : le module Archive de PowerShell manque sur certains Windows (ex. Windows Sandbox).
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory($zip, $new)
        if (-not (Test-Path -LiteralPath (Join-Path $new 'Cop-Mod-Launcher.exe'))) {
            Remove-Item -LiteralPath $new -Recurse -Force
            throw 'le zip ne contient pas Cop-Mod-Launcher.exe'
        }
        New-Item -ItemType Directory -Force -Path $dir | Out-Null
        & robocopy.exe $new $dir /E /R:5 /W:2 /NFL /NDL /NJH /NJS /NP | Out-Null
        $copyCode = $LASTEXITCODE
        Remove-Item -LiteralPath $new -Recurse -Force -ErrorAction SilentlyContinue
        if ($copyCode -ge 8) { throw "copie des fichiers du launcher impossible (code $copyCode) : ferme le launcher puis relance" }        Remove-Item -LiteralPath $zip -ErrorAction SilentlyContinue

        $exe = Join-Path $dir 'Cop-Mod-Launcher.exe'
        $desktop = if ($Config.DesktopDir) { $Config.DesktopDir } else { [Environment]::GetFolderPath('Desktop') }
        New-Item -ItemType Directory -Force -Path $desktop | Out-Null
        $shortcut = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path $desktop 'Cop-Mod Launcher.lnk'))
        $shortcut.TargetPath = $exe
        $shortcut.WorkingDirectory = $dir
        $shortcut.IconLocation = "$exe,0"
        $shortcut.Description = 'Cop-Mod Launcher'
        $shortcut.Save()
        Write-Log "Launcher $tag installé : $exe (raccourci « Cop-Mod Launcher » sur le Bureau)."
        return @{ Exe = $exe; Tag = $tag }
    }
    # ── Déroulement ──
    $script:current = 0
    try {
        New-Item -ItemType Directory -Force -Path (Split-Path $Config.LogFile) | Out-Null
        Write-Log "Windows $([Environment]::OSVersion.Version), PowerShell $($PSVersionTable.PSVersion)"

        $script:current = 0; Set-Step 0 'run'
        try { Invoke-WebRequest -Uri $Config.PackUrl -UseBasicParsing -Headers $UserAgent -TimeoutSec 30 | Out-Null }
        catch { throw "Pas de connexion à GitHub. Vérifie ta connexion internet puis relance. ($($_.Exception.Message))" }
        $drive = New-Object IO.DriveInfo([IO.Path]::GetPathRoot($env:APPDATA))
        $free = [math]::Round($drive.AvailableFreeSpace / 1GB, 1)
        $needed = if ($Config.Dev) { $Config.MinFreeDevGB } else { $Config.MinFreeGB }
        if ($free -lt $needed) { throw "Pas assez de place sur $($drive.Name) : $free Go libres, il en faut $needed." }
        Set-Step 0 'ok' "$free Go libres"

        $script:current = 1; Set-Step 1 'run'
        $exe = Find-Prism
        if ($exe) { Set-Step 1 'ok' 'déjà installé' }
        else {
            Set-Step 1 'run' 'téléchargement et installation...'
            $exe = Install-Prism
            Set-Step 1 'ok' 'installé'
        }
        Write-Log "Prism : $exe"
        $Sync.PrismExe = $exe

        $script:current = 2; Set-Step 2 'run'
        if (Get-Process prismlauncher -ErrorAction SilentlyContinue) {
            Set-Step 2 'run' 'ferme Prism Launcher pour continuer !'
            Write-Log 'En attente de la fermeture de Prism Launcher...'
            while (Get-Process prismlauncher -ErrorAction SilentlyContinue) { Start-Sleep -Seconds 1 }
        }
        Set-Step 2 'ok' 'fermé'

        $script:current = 3; Set-Step 3 'run'
        $dataDir = Get-PrismDataDir $exe
        New-Item -ItemType Directory -Force -Path $dataDir | Out-Null
        Write-Log "Données de Prism : $dataDir"
        Initialize-PrismSettings $dataDir
        $instance = Join-Path (Get-InstancesDir $dataDir) $Config.InstanceName
        $result = New-Instance $instance
        Set-InstanceIcon $dataDir $instance
        Set-Step 3 'ok' $result

        $script:current = 4; Set-Step 4 'run'
        $minecraft = Get-MinecraftDir $instance
        Install-Bootstrap $minecraft
        Set-Step 4 'ok' 'les mods se mettront à jour à chaque lancement'

        $script:current = 5; Set-Step 5 'run'
        $notes = @(); $problem = $false
        if ($Config.ServerAddress) {
            Set-ServerList $minecraft
            $notes += 'serveur ajouté'
        } else {
            Write-Log 'Adresse du serveur non renseignée dans le script : étape ignorée.'
            $notes += 'adresse du serveur non renseignée'; $problem = $true
        }
        # Le launcher est un plus : s'il n'est pas disponible, le reste de l'installation continue (Prism seul fonctionne).
        try {
            Set-Step 5 'run' 'installation du launcher...'
            $launcher = Install-Launcher
            $Sync.LauncherExe = $launcher.Exe
            $notes += if ($launcher.Already) { 'launcher déjà installé' } else { "launcher $($launcher.Tag) installé" }
        } catch {
            Write-Log "Launcher non installé : $($_.Exception.Message)"
            $Sync.LauncherError = $_.Exception.Message
            $notes += "launcher indisponible ($($_.Exception.Message))"; $problem = $true
        }
        Set-Step 5 $(if ($problem) { 'warn' } else { 'ok' }) ($notes -join ', ')

        if ($Config.Dev) {
            $git = Install-DevTools
            Set-GitIdentity $git
            Get-Repository $git
            New-ModBranch $git
            New-TestInstance (Get-InstancesDir $dataDir) $dataDir
            Install-Extensions
            Invoke-GradleWarmup
            New-ProjectShortcut
            Install-ProbeJs (Get-InstancesDir $dataDir)
            Open-Project
        }

        Write-Log 'Installation terminée.'
        $Sync.Queue.Enqueue(@{ Type = 'done'; Success = $true })
    } catch {
        $message = $_.Exception.Message
        Write-Log "ERREUR : $message"
        Write-Log $_.ScriptStackTrace
        Set-Step $script:current 'error'
        $Sync.Queue.Enqueue(@{ Type = 'done'; Success = $false; Message = $message })
    }
}

$Sync = [hashtable]::Synchronized(@{ Queue = [Collections.Queue]::Synchronized((New-Object Collections.Queue)); PrismExe = ''; LauncherExe = ''; LauncherError = '' })

if ($Headless) {
    if ($Dev) {
        $problem = Test-DevForm $RepoPath $GitHubUser $GitHubEmail $ModName
        if ($problem) { Write-Host $problem; exit 1 }
        $Config.Dev = $true
        $StepNames += $DevStepNames
    }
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
        Title="Cop-Mod — Installeur" Width="720" Height="660" ResizeMode="CanMinimize"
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
                <Setter TargetName="Box" Property="BorderBrush" Value="#F59E0B"/>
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
    <Style TargetType="TextBox">
      <Setter Property="Background" Value="#0D0F13"/>
      <Setter Property="Foreground" Value="#E8EAF0"/>
      <Setter Property="CaretBrush" Value="#E8EAF0"/>
      <Setter Property="BorderBrush" Value="#333949"/>
      <Setter Property="Padding" Value="8,7"/>
    </Style>
  </Window.Resources>
  <Grid Margin="32">
    <StackPanel x:Name="PageHome">
      <Ellipse x:Name="HomeImage" Width="88" Height="88" Stroke="#F59E0B" StrokeThickness="3" Margin="0,8,0,0"/>
      <TextBlock Text="Cop-Mod" FontSize="34" FontWeight="SemiBold" Foreground="#F59E0B" HorizontalAlignment="Center" Margin="0,10,0,2"/>
      <TextBlock Text="La survie moddée entre potes. Que veux-tu faire ?" Foreground="#9AA1B2" HorizontalAlignment="Center" Margin="0,0,0,24"/>
      <Button x:Name="ButtonPlay" Height="130" Margin="0,0,0,18" Background="#3A2A0C" BorderBrush="#F59E0B">
        <StackPanel>
          <TextBlock Text="🎮  Jouer" FontSize="28" FontWeight="SemiBold" HorizontalAlignment="Center"/>
          <TextBlock Text="Installe tout pour rejoindre le serveur" Foreground="#FCD9A0" HorizontalAlignment="Center" Margin="0,6,0,0"/>
        </StackPanel>
      </Button>
      <Button x:Name="ButtonDev" Height="130">
        <StackPanel>
          <TextBlock Text="🛠️  Jouer + Développer" FontSize="28" FontWeight="SemiBold" HorizontalAlignment="Center"/>
          <TextBlock Text="Tout pour jouer, plus les outils pour créer des mods" Foreground="#9AA1B2" HorizontalAlignment="Center" Margin="0,6,0,0"/>
        </StackPanel>
      </Button>
    </StackPanel>

    <Grid x:Name="PageDev" Visibility="Collapsed">
      <StackPanel>
        <TextBlock Text="🛠️  Jouer + Développer" FontSize="24" FontWeight="SemiBold" Margin="0,0,0,18"/>
        <TextBlock Text="Dossier du projet"/>
        <Grid Margin="0,6,0,14">
          <Grid.ColumnDefinitions>
            <ColumnDefinition Width="*"/>
            <ColumnDefinition Width="Auto"/>
          </Grid.ColumnDefinitions>
          <TextBox x:Name="FieldPath"/>
          <Button x:Name="ButtonBrowse" Grid.Column="1" Content="Parcourir..." Padding="14,6" Margin="10,0,0,0"/>
        </Grid>
        <TextBlock Text="Pseudo GitHub"/>
        <TextBox x:Name="FieldUser" Margin="0,6,0,14"/>
        <TextBlock Text="Email de ton compte GitHub"/>
        <TextBox x:Name="FieldEmail" Margin="0,6,0,14"/>
        <TextBlock Text="Nom de ton premier mod"/>
        <TextBox x:Name="FieldMod" Margin="0,6,0,4"/>
        <TextBlock Text="Ta branche s'appellera pseudo/nom-du-mod. Exemple de nom : pluie-de-diamants" Foreground="#9AA1B2" FontSize="12"/>
        <TextBlock x:Name="FormError" Foreground="#FF8A80" TextWrapping="Wrap" Margin="0,14,0,0"/>
      </StackPanel>
      <StackPanel Orientation="Horizontal" HorizontalAlignment="Right" VerticalAlignment="Bottom">
        <Button x:Name="ButtonBack" Content="Retour" Margin="0,0,10,0"/>
        <Button x:Name="ButtonStartDev" Content="Installer" Background="#B45309"/>
      </StackPanel>
    </Grid>

    <Grid x:Name="PageProgress" Visibility="Collapsed">
      <Grid.RowDefinitions>
        <RowDefinition Height="Auto"/>
        <RowDefinition Height="Auto"/>
        <RowDefinition Height="Auto"/>
        <RowDefinition Height="*"/>
        <RowDefinition Height="Auto"/>
      </Grid.RowDefinitions>
      <TextBlock x:Name="ProgressTitle" Text="Installation en cours..." FontSize="22" FontWeight="SemiBold"/>
      <StackPanel Grid.Row="1" Margin="0,14">
        <ProgressBar x:Name="Bar" Height="8" Foreground="#F59E0B" Background="#232732" BorderThickness="0"/>
        <TextBlock x:Name="Hint" Foreground="#9AA1B2" TextWrapping="Wrap" FontSize="12.5" Margin="0,8,0,0"/>
      </StackPanel>
      <ScrollViewer Grid.Row="2" MaxHeight="260" VerticalScrollBarVisibility="Auto" Margin="0,0,0,12">
        <StackPanel x:Name="StepList"/>
      </ScrollViewer>
      <TextBox x:Name="LogBox" Grid.Row="3" IsReadOnly="True" TextWrapping="Wrap" VerticalScrollBarVisibility="Auto"
               Background="#0D0F13" Foreground="#9AA1B2" BorderBrush="#232732" FontFamily="Consolas" FontSize="11.5" Padding="8"/>
      <StackPanel Grid.Row="4" Orientation="Horizontal" HorizontalAlignment="Right" Margin="0,14,0,0">
        <Button x:Name="ButtonLog" Content="Ouvrir le journal" Margin="0,0,10,0"/>
        <Button x:Name="ButtonRetry" Content="Réessayer" Visibility="Collapsed" Margin="0,0,10,0"/>
        <Button x:Name="ButtonNext" Content="Continuer" Visibility="Collapsed" Background="#B45309"/>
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
        <Button x:Name="ButtonPrism" Content="Ouvrir Prism Launcher" Background="#B45309"/>
      </StackPanel>
    </Grid>
  </Grid>
</Window>
'@

$Window = [Windows.Markup.XamlReader]::Load((New-Object Xml.XmlNodeReader $Xaml))
$Ui = @{}
foreach ($name in 'PageHome', 'PageProgress', 'PageEnd', 'ButtonPlay', 'ProgressTitle', 'Bar', 'StepList', 'LogBox',
                  'ButtonLog', 'ButtonRetry', 'ButtonNext', 'TodoList', 'ButtonClose', 'ButtonPrism', 'PageDev', 'ButtonDev', 'HomeImage', 'Hint',
                  'FieldPath', 'FieldUser', 'FieldEmail', 'FieldMod', 'FormError', 'ButtonBrowse', 'ButtonBack', 'ButtonStartDev') {
    $Ui[$name] = $Window.FindName($name)
}
$Brush = New-Object Windows.Media.BrushConverter
$State = @{ Job = $null; Rows = @(); Done = 0; Names = $StepNames }
$Ui.FieldPath.Text = $Config.RepoPath
if (Test-Path -LiteralPath $Config.IconFile) {
    $picture = New-Object Windows.Media.Imaging.BitmapImage (New-Object Uri $Config.IconFile)
    $Window.Icon = $picture
    $Ui.HomeImage.Fill = New-Object Windows.Media.ImageBrush $picture
} else { $Ui.HomeImage.Visibility = 'Collapsed' }

function Show-Page([string]$Name) {
    foreach ($page in 'PageHome', 'PageDev', 'PageProgress', 'PageEnd') {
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

# symbole, couleur de la pastille, couleur du texte
$Looks = @{
    wait  = @('', '#2A2F3B', '#6B7285')
    run   = @('●', '#F59E0B', '#FFFFFF')
    ok    = @('✓', '#22A06B', '#D7DBE6')
    warn  = @('!', '#D97706', '#FFD180')
    error = @('✕', '#DC4C4C', '#FF8A80')
}

function New-StepRow([string]$Name) {
    $panel = New-Object Windows.Controls.DockPanel
    $panel.Margin = '0,3,8,3'
    $badge = New-Object Windows.Controls.Border
    $badge.Width = 20; $badge.Height = 20; $badge.CornerRadius = 10; $badge.Margin = '0,0,10,0'; $badge.VerticalAlignment = 'Top'
    $symbol = New-Line '' '#FFFFFF'
    $symbol.FontSize = 11; $symbol.FontWeight = 'Bold'; $symbol.Margin = '0'
    $symbol.HorizontalAlignment = 'Center'; $symbol.VerticalAlignment = 'Center'
    $badge.Child = $symbol
    [void]$panel.Children.Add($badge)
    $label = New-Line $Name
    $label.Margin = '0'
    [void]$panel.Children.Add($label)
    $row = @{ Panel = $panel; Badge = $badge; Symbol = $symbol; Label = $label }
    Set-RowLook $row 'wait' $Name
    return $row
}

function Set-RowLook($Row, [string]$Name, [string]$Text) {
    $look = $Looks[$Name]
    $Row.Symbol.Text = $look[0]
    $Row.Badge.Background = $Brush.ConvertFromString($look[1])
    $Row.Label.Foreground = $Brush.ConvertFromString($look[2])
    $Row.Label.Text = $Text
}

function Add-Section([string]$Title) {
    $line = New-Line $Title '#F59E0B'
    $line.FontSize = 12; $line.FontWeight = 'SemiBold'; $line.Margin = '0,8,0,4'
    [void]$Ui.StepList.Children.Add($line)
}

function Start-Install {
    Show-Page 'PageProgress'
    $Ui.ButtonRetry.Visibility = 'Collapsed'
    $Ui.ButtonNext.Visibility = 'Collapsed'
    $Ui.ProgressTitle.Text = 'Installation en cours...'
    $Ui.LogBox.Clear()
    $Ui.StepList.Children.Clear()
    $State.Names = if ($Config.Dev) { $StepNames + $DevStepNames } else { $StepNames }
    $Ui.Hint.Text = 'Tu peux laisser faire. Relancer l''installeur est toujours sans danger.'
    Add-Section 'POUR JOUER'
    $State.Rows = @(for ($i = 0; $i -lt $State.Names.Count; $i++) {
        if ($i -eq $StepNames.Count) { Add-Section 'POUR DÉVELOPPER' }
        $row = New-StepRow $State.Names[$i]
        [void]$Ui.StepList.Children.Add($row.Panel)
        $row
    })
    $State.Done = 0
    $Ui.Bar.Maximum = $State.Names.Count
    $Ui.Bar.Value = 0

    $job = [PowerShell]::Create()
    [void]$job.AddScript($Worker.ToString()).AddArgument($Sync).AddArgument($Config)
    $State.Job = @{ Shell = $job; Handle = $job.BeginInvoke() }
}

# Explications affichées pendant les étapes qui demandent de la patience ou une action.
$Hints = @{
    2  = 'Si Prism est ouvert, ferme-le : l''installation continuera toute seule.'
    7  = 'Si Windows demande une autorisation, réponds « Oui ».'
    9  = 'packwiz est compilé sur ton PC : quelques minutes sans rien à l''écran, c''est normal.'
    14 = 'Téléchargement des mods pour l''instance de test.'
    16 = 'C''est l''étape la plus longue (5 à 15 minutes, environ 1 Go). La fenêtre n''est pas bloquée.'
}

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
            $text = $State.Names[$message.Index]
            if ($message.Detail) { $text += "  —  $($message.Detail)" }
            Set-RowLook $row $message.State $text
            $row.Panel.BringIntoView()
            if ($message.State -eq 'run') {
                $Ui.ProgressTitle.Text = "Installation — étape $($message.Index + 1) sur $($State.Names.Count)"
                if ($Hints.ContainsKey($message.Index)) { $Ui.Hint.Text = $Hints[$message.Index] }
                else { $Ui.Hint.Text = 'Tu peux laisser faire. Relancer l''installeur est toujours sans danger.' }
            }
            if ($message.State -in 'ok', 'warn') { $State.Done++; $Ui.Bar.Value = $State.Done }
        } elseif ($message.Type -eq 'done') {
            $State.Job.Shell.Dispose()
            $State.Job = $null
            if ($message.Success) {
                $Ui.ProgressTitle.Text = 'Installation terminée'
                $Ui.Hint.Text = 'Clique sur « Continuer » pour voir ce qu''il te reste à faire.'
                $Ui.ButtonNext.Visibility = 'Visible'
            } else {
                $Ui.ProgressTitle.Text = "L'installation s'est arrêtée"
                $Ui.Hint.Text = 'Le détail est dans le journal ci-dessous.'
                $Ui.ButtonRetry.Visibility = 'Visible'
                [void][Windows.MessageBox]::Show($Window,
                    "$($message.Message)`n`nRien n'est cassé : corrige le problème puis clique sur « Réessayer ».`nJournal : $($Config.LogFile)",
                    'Cop-Mod', 'OK', 'Warning')
            }
        }
    }
})
$Timer.Start()

$Ui.ButtonPlay.Add_Click({ $Config.Dev = $false; Start-Install })
$Ui.ButtonDev.Add_Click({ Show-Page 'PageDev' })
$Ui.ButtonBack.Add_Click({ Show-Page 'PageHome' })
$Ui.ButtonBrowse.Add_Click({
    Add-Type -AssemblyName System.Windows.Forms
    $dialog = New-Object Windows.Forms.FolderBrowserDialog
    $dialog.Description = 'Choisis où mettre le projet'
    if ($dialog.ShowDialog() -ne 'OK') { return }
    $chosen = $dialog.SelectedPath
    # Un dossier déjà rempli qui n'est pas le projet : on crée le projet à l'intérieur.
    if (-not (Test-Path -LiteralPath (Join-Path $chosen '.git')) -and (Get-ChildItem -LiteralPath $chosen -Force -ErrorAction SilentlyContinue | Select-Object -First 1)) {
        $chosen = Join-Path $chosen 'minecraft_coop_modding'
    }
    $Ui.FieldPath.Text = $chosen
})
$Ui.ButtonStartDev.Add_Click({
    $path = $Ui.FieldPath.Text.Trim()
    if ($path.Length -gt 3) { $path = $path.TrimEnd('\') }
    $user = $Ui.FieldUser.Text.Trim()
    $email = $Ui.FieldEmail.Text.Trim()
    $mod = $Ui.FieldMod.Text.Trim().ToLower()
    $problem = Test-DevForm $path $user $email $mod
    $Ui.FormError.Text = $problem
    if ($problem) { return }
    $Config.Dev = $true
    $Config.RepoPath = $path
    $Config.GitHubUser = $user
    $Config.GitHubEmail = $email
    $Config.ModName = $mod
    Start-Install
})
$Ui.ButtonRetry.Add_Click({ Start-Install })
$Ui.ButtonLog.Add_Click({ if (Test-Path -LiteralPath $Config.LogFile) { Start-Process notepad.exe "`"$($Config.LogFile)`"" } })
$Ui.ButtonNext.Add_Click({
    if ($Sync.LauncherExe) {
        $todo = @(
            'Ouvre « Cop-Mod Launcher » (raccourci sur le Bureau). En haut à droite, clique sur « Se connecter » : Prism s''ouvre, puis Comptes → Gérer les comptes → Ajouter un compte Microsoft (celui qui a Minecraft Java).'
            'Demande à Enric de t''ajouter à la whitelist : envoie-lui ton pseudo Minecraft exact.'
            'Dans le launcher, clique sur JOUER : les mods se téléchargent tout seuls et tu arrives directement sur le serveur.'
        )
    } else {
        $todo = @(
            'Dans Prism, en haut à droite : Comptes → Gérer les comptes → Ajouter un compte Microsoft (celui qui a Minecraft Java).'
            'Demande à Enric de t''ajouter à la whitelist : envoie-lui ton pseudo Minecraft exact.'
            'Lance l''instance « Cop-Mod » : les mods se téléchargent tout seuls, puis Multijoueur.'
        )
    }
    if (-not $Sync.LauncherExe -and $Sync.LauncherError) {
        $todo = @("Le Cop-Mod Launcher n'a pas pu s'installer ($($Sync.LauncherError)). Relance l'installeur pour réessayer : en attendant, tu peux jouer avec Prism.") + $todo
    }
    $Ui.ButtonPrism.Content = if ($Sync.LauncherExe) { 'Ouvrir Cop-Mod Launcher' } else { 'Ouvrir Prism Launcher' }
    if (-not $Config.ServerAddress) { $todo += 'Multijoueur → Ajouter un serveur : demande l''adresse à Enric.' }
    if ($Config.Dev) {
        $todo += "Donne ton pseudo GitHub ($($Config.GitHubUser)) à Enric, puis accepte son invitation (mail ou github.com/notifications)."
        $todo += 'Au premier « git push », une fenêtre s''ouvre : connecte-toi à GitHub.'
        $todo += "Ton projet est dans $($Config.RepoPath) (raccourci sur le Bureau). Dans VS Code, réponds « Oui, je fais confiance aux auteurs »."
        $todo += 'Avant d''ouvrir une Pull Request, teste dans l''instance « Cop-Mod - TEST » (connecte-toi à un monde solo : l''autocomplétion KubeJS se génère à ce moment-là).'
        $todo += 'Avant de supprimer l''instance TEST : supprime d''abord le dossier « kubejs » qu''elle contient. C''est un lien vers ton projet.'
    }
    $Ui.TodoList.Children.Clear()
    $number = 1
    foreach ($item in $todo) {
        [void]$Ui.TodoList.Children.Add((New-Line "$number.  $item"))
        $number++
    }
    Show-Page 'PageEnd'
})
$Ui.ButtonClose.Add_Click({ $Window.Close() })
$Ui.ButtonPrism.Add_Click({
    if ($Sync.LauncherExe) { Start-Process -FilePath $Sync.LauncherExe }
    elseif ($Sync.PrismExe) { Start-Process -FilePath $Sync.PrismExe }
    $Window.Close()
})
$Window.Add_Closing({
    param($window, $closing)
    if ($State.Job) {
        $answer = [Windows.MessageBox]::Show($window, "L'installation n'est pas finie. Fermer quand même ?`nTu pourras la relancer sans risque.",
            'Cop-Mod', 'YesNo', 'Question')
        if ($answer -ne 'Yes') { $closing.Cancel = $true }
        else { [void]$State.Job.Shell.BeginStop($null, $null) }
    }
})

[void]$Window.ShowDialog()
