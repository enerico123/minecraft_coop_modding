# 🧱 Minecraft Coop Modding

Une survie Minecraft entre potes où **chacun peut créer ses propres mods** et les ajouter au monde commun.
Tout est synchronisé automatiquement depuis ce repo GitHub : pas de fichiers à copier à la main, pas de mods à installer soi-même.

> **Version du jeu : Minecraft 1.21.1 — NeoForge 21.1.268**
> Tout le monde doit utiliser exactement ces versions.

---

## 📑 Sommaire

1. [Comment ça marche](#-comment-ça-marche)
2. [Jouer : installer Prism Launcher](#-jouer--installer-prism-launcher)
3. [Créer des mods : installer les outils](#-créer-des-mods--installer-les-outils)
4. [Créer des mods : le workflow](#-créer-des-mods--le-workflow)
5. [Tester ses mods en local](#-tester-ses-mods-en-local)
6. [Exemples KubeJS](#-exemples-kubejs)
7. [Créer un mod Java](#-créer-un-mod-java)
8. [Ajouter un mod public (Modrinth)](#-ajouter-un-mod-public-modrinth)
9. [Reload ou restart ? Ce qui se passe après un merge](#-reload-ou-restart--ce-qui-se-passe-après-un-merge)
10. [Règles du projet](#-règles-du-projet)
11. [Dépannage](#-dépannage)
12. [Contexte technique (pour les IA et les curieux)](#-contexte-technique-pour-les-ia-et-les-curieux)

---

## 🔄 Comment ça marche

```
Tu modifies le repo sur TA branche
        │
        ▼
Tu ouvres une Pull Request vers main
        │
        ▼
Vérification automatique (✅ / ❌ affiché sur la PR)
        │
        ▼
Enric relit et merge  ← seul Enric peut merger dans main
        │
        ▼
GitHub Action : se connecte au serveur et déploie
        ├─ scripts serveur / datapacks → reload à chaud (personne n'est déconnecté)
        └─ nouveaux mods / blocs / items  → annonce en jeu, ~5 min, déconnexion, redémarrage du serveur
        │
        ▼
Au prochain lancement de Minecraft, Prism met à jour tes mods tout seul
```

**Qui fait quoi :**

| Élément | Rôle |
|---|---|
| **Ce repo GitHub** | Contient la liste des mods publics + nos propres scripts/mods |
| **Modrinth** | Site public qui héberge les mods publics (KubeJS, etc.) — le repo ne contient que des « fiches » qui pointent vers eux |
| **packwiz** | Outil qui gère la liste des mods (`pack.toml`, `index.toml`, `mods/*.pw.toml`) |
| **packwiz-installer** | Au lancement du jeu, compare la liste avec tes fichiers et télécharge ce qui a changé |
| **Prism Launcher** | Launcher Minecraft qui lance packwiz-installer avant le jeu |
| **KubeJS** | Mod qui permet de créer du contenu en **JavaScript** (le cœur du projet) |
| **Serveur** | Héberge le monde, se synchronise avec ce repo à chaque déploiement |

---

## 🎮 Jouer : installer Prism Launcher

> À faire **une seule fois**. Ensuite, tu cliques juste sur « Lancer ».

### ⚡ Le plus simple : l'installeur en un clic (Windows 10 et 11)

1. Télécharge **[Cop-Mod-Installeur.zip](https://github.com/enerico123/minecraft_coop_modding/releases/latest/download/Cop-Mod-Installeur.zip)**.
2. Clic droit sur le zip → **Extraire tout**.
3. Double-clique sur **`Installer-Coop-Modding.bat`** (si Windows affiche un avertissement : **Informations complémentaires → Exécuter quand même**).
4. Choisis **🎮 Jouer**, ou **🛠️ Jouer + Développer** pour installer aussi les outils de modding.
5. Fais ce que l'écran final demande : compte Microsoft dans Prism et **whitelist** (demande à Enric).

L'installeur peut être relancé sans danger : il sert aussi à réparer. Son code est dans `installer/` ; une nouvelle version se publie avec une étiquette `installer-vX.Y`.

#### 🚀 Le Cop-Mod Launcher

**Autre façon d'installer, avec un assistant classique (Suivant, Suivant, Terminer) :** télécharge **[Cop-Mod-Launcher.msi](https://github.com/enerico123/minecraft_coop_modding/releases/download/launcher-dernier/Cop-Mod-Launcher.msi)** et double-clique dessus (aucun droit administrateur nécessaire). Il installe le launcher (Bureau + menu Démarrer), puis propose de configurer Prism et les mods. Il se désinstalle depuis « Applications » dans les paramètres Windows.

L'installeur installe aussi le **Cop-Mod Launcher** (raccourci « Cop-Mod Launcher » sur le Bureau) : un bouton **JOUER** qui met les mods à jour et te met directement sur le serveur, l'état du serveur, les dernières nouveautés et un outil de réparation. Prism Launcher reste installé en arrière-plan (connexion Microsoft, lancement du jeu). Le launcher se met à jour tout seul.

- **Avertissement Windows (SmartScreen)** : le launcher n'est pas encore signé numériquement. Si Windows affiche « Windows a protégé votre ordinateur », clique sur **Informations complémentaires → Exécuter quand même**. Une signature de code (certificat payant, ou service de signature type Azure Trusted Signing / SignPath pour l'open source) pourra être ajoutée plus tard pour supprimer cet avertissement.
- **Ne demande jamais ton mot de passe** et ne lit aucun jeton : la connexion Microsoft se fait uniquement dans Prism.
- **Code** : dossier `launcher/` (C#/.NET 8, WPF). Une nouvelle version se publie avec une étiquette `launcher-vX.Y.Z` posée sur `main` : l'Action `launcher-release.yml` compile et publie le zip.
- **Tester sur un Windows propre** : active « Bac à sable Windows » (Windows Sandbox), ouvre-le, copie-y `Installer-Coop-Modding.bat` et `installer.ps1`, lance l'installeur et vérifie le raccourci du Bureau.
- **Crédits** : police Rajdhani (Indian Type Foundry), licence SIL OFL 1.1, texte dans `launcher/Assets/Fonts/OFL-Rajdhani.txt`. Images et sons du launcher créés pour le projet.

Tu préfères tout faire à la main ? Suis les étapes ci-dessous.

### 1. Prérequis

- Un compte **Minecraft Java Edition** (compte Microsoft).
- Demander à **Enric** de t'ajouter à la **whitelist** (donne-lui ton pseudo Minecraft exact).
- Demander à **Enric** l'**adresse du serveur** (seulement pour une installation à la main : l'installeur l'ajoute tout seul).

### 2. Installer Prism Launcher

1. Télécharge Prism Launcher : **https://prismlauncher.org/download/**
2. Installe-le et lance-le.
3. En haut à droite : **Accounts → Manage Accounts → Add Microsoft** et connecte-toi.

### 3. Créer l'instance

1. **Add Instance** (en haut à gauche).
2. Choisis **Custom**, version **1.21.1**.
3. En bas, **Mod loader** : coche **NeoForge** et choisis **21.1.268**.
4. Nomme l'instance (ex. `Coop Modding`) → **OK**.
5. Si Prism te propose de télécharger **Java 21**, accepte.

### 4. Brancher l'instance sur ce repo

1. Télécharge **`packwiz-installer-bootstrap.jar`** :
   https://github.com/packwiz/packwiz-installer-bootstrap/releases (le `.jar` de la dernière release).
2. Dans Prism : **clic droit sur l'instance → Folder**.
3. Ouvre le dossier **`minecraft`** (lance l'instance une fois puis ferme-la s'il n'existe pas encore).
4. Mets le `.jar` **directement dans `minecraft/`** — ⚠️ **PAS** dans `mods/` (ce n'est pas un mod).

   ```
   minecraft/
   ├── packwiz-installer-bootstrap.jar   ← ici
   ├── mods/                             ← rempli automatiquement
   └── ...
   ```

5. **Clic droit sur l'instance → Edit → Settings → Custom commands**.
6. Coche la case pour activer les commandes personnalisées et colle dans **Pre-launch command** :

   ```
   "$INST_JAVA" -jar packwiz-installer-bootstrap.jar https://raw.githubusercontent.com/enerico123/minecraft_coop_modding/main/pack.toml
   ```

### 5. Lancer et rejoindre

1. Lance l'instance : une petite fenêtre packwiz télécharge les mods, puis Minecraft démarre.
2. **Multijoueur → Ajouter un serveur** → l'adresse donnée par Enric.
3. Bon jeu ! 🎉

> 💡 À chaque lancement, Prism vérifie le repo et ne télécharge que ce qui a changé. Si un mod vient d'être ajouté et que la mise à jour ne vient pas, attends ~5 minutes (cache GitHub) et relance.

---

## 🛠️ Créer des mods : installer les outils

> Uniquement si tu veux **créer** du contenu. Pour juste jouer, la section précédente suffit.

| Outil | Pourquoi | Installation |
|---|---|---|
| **Git** | Versionner et envoyer ton travail | https://git-scm.com/download/win |
| **VS Code** | Éditer les scripts | https://code.visualstudio.com/ |
| **Go** | Nécessaire pour installer packwiz | https://go.dev/dl/ (fichier `windows-amd64.msi`) |
| **packwiz** | Gérer la liste des mods | Voir ci-dessous |
| **Compte GitHub** | Accéder au repo et ouvrir des Pull Requests | https://github.com/signup |

Après avoir installé Go, **ferme et rouvre PowerShell**, puis :

```
go install github.com/packwiz/packwiz@latest
packwiz --help
```

Si `packwiz` n'est pas reconnu, ajoute `%USERPROFILE%\go\bin` à ton PATH et rouvre PowerShell.

---

## 🌿 Créer des mods : le workflow

> **Seul Enric peut modifier `main`** (branche protégée). Tout le monde travaille sur **sa propre branche** et propose ses changements via une **Pull Request**.

### Première fois : accès et clone

1. Donne ton pseudo GitHub à **Enric** : il t'ajoute comme **collaborateur**. Accepte l'invitation reçue par mail (ou sur https://github.com/notifications).
2. Clone le repo :

   ```
   cd C:\
   git clone https://github.com/enerico123/minecraft_coop_modding.git
   cd minecraft_coop_modding
   ```

### À chaque nouveau mod

**1. Récupérer la dernière version de `main`**

```
git checkout main
git pull
```

**2. Créer ta branche** (nom explicite, avec ton pseudo)

```
git checkout -b tonpseudo/nom-du-mod
```

Exemple : `git checkout -b enerico/pluie-de-diamants`

**3. Faire tes modifications** (scripts KubeJS, ajout de mods…) — voir [Exemples KubeJS](#-exemples-kubejs).

**4. Tester en local** — voir [Tester ses mods en local](#-tester-ses-mods-en-local).

**5. ⚠️ Mettre à jour l'index packwiz (OBLIGATOIRE)**

```
packwiz refresh
```

Cette commande met à jour `index.toml`, la liste de tous les fichiers avec leur empreinte (hash).
**Sans elle, ton fichier n'est distribué à personne.** Lance-la après **chaque** modification, juste avant le commit.

**6. Commit et push de ta branche**

En terminal :

```
git add .
git commit -m "Ajout : pluie de diamants quand on casse un bloc de terre"
git push -u origin tonpseudo/nom-du-mod
```

Ou dans VS Code : onglet **Source Control** (Ctrl+Maj+G) → message → **Commit** → **Publish Branch / Sync**.
Vérifie que `index.toml` fait bien partie des fichiers modifiés (sinon : tu as oublié `packwiz refresh`).

**7. Ouvrir une Pull Request**

Sur la page du repo, un bandeau **Compare & pull request** apparaît. Sinon : onglet **Pull requests → New pull request**.

- **base** : `main` ← **compare** : ta branche
- Décris ce que fait ton mod, et précise s'il nécessite un **redémarrage** (voir plus bas).

**8. Attendre la vérification automatique**

Quelques secondes après l'ouverture de la PR, GitHub affiche le résultat de la vérification en bas de la page :

- ✅ **Tout est bon** → Enric peut merger.
- ❌ **Échec** (souvent : `packwiz refresh` oublié) → lance `packwiz refresh` sur ta branche, commit, push. La PR se met à jour toute seule et la vérification se relance.

**9. Enric relit et merge** → déploiement automatique sur le serveur. 🚀

### En cas de conflit sur `index.toml` / `pack.toml`

Ça arrive quand quelqu'un d'autre a été mergé pendant que ta PR était ouverte (ces deux fichiers changent à chaque `packwiz refresh`). Comme ils sont **générés automatiquement**, la solution est toujours la même, sur ta branche :

```
git merge main
git checkout --theirs index.toml pack.toml
packwiz refresh
git add .
git commit -m "Merge main"
git push
```

Si le conflit touche **un autre fichier** (un script, une texture…), c'est que deux personnes ont modifié le même fichier : parles-en avec l'autre personne avant de résoudre.

---

## 🧪 Tester ses mods en local

Avant d'ouvrir une PR, teste dans un **monde solo** pour ne pas casser le serveur de tout le monde.

### Si tu as installé avec « Jouer + Développer » (le plus simple)

L'installeur a déjà créé l'instance **Cop-Mod - TEST**. Son dossier `kubejs` **est relié à celui de ton projet** : ce que tu modifies dans VS Code est directement en jeu. Rien à copier, pas de `packwiz serve`.

1. Lance **Cop-Mod - TEST** dans Prism et ouvre un **monde solo**.
2. Script serveur modifié → `/reload` en jeu. Nouvel item, texture ou script de démarrage → ferme et relance le jeu.
3. Mod Java → copie ton `.jar` dans le dossier `mods/` de l'instance TEST (clic droit sur l'instance → **Dossier**), en supprimant l'ancienne version.
4. Un mod a été ajouté au pack par quelqu'un d'autre ? Relance l'installeur : il met l'instance TEST à jour sans toucher à ton travail.

L'autocomplétion KubeJS dans VS Code (ProbeJS) apparaît après être entré une fois dans un monde avec cette instance.

⚠️ Avant de supprimer cette instance, supprime d'abord le dossier `minecraft/kubejs` qu'elle contient : c'est un lien vers ton projet.

Les étapes ci-dessous concernent seulement une installation **à la main**.

### Mettre en place une instance de test (une seule fois)

1. Dans Prism : **clic droit sur ton instance → Copy** → nomme-la `Coop Modding - TEST`.
2. Dans l'instance TEST : **Edit → Settings → Custom commands**, remplace la Pre-launch command par :

   ```
   "$INST_JAVA" -jar packwiz-installer-bootstrap.jar http://localhost:8080/pack.toml
   ```

### À chaque test

1. Dans le dossier de ton repo, lance le serveur de dev packwiz :

   ```
   packwiz serve
   ```

   Il sert **tes fichiers locaux** (y compris ceux pas encore commités) sur `http://localhost:8080`. Laisse ce terminal ouvert.
2. Lance l'instance **TEST** dans Prism → elle récupère tes modifications locales.
3. Crée un **monde solo** et teste.
4. Pour les scripts serveur : modifie le fichier **directement dans le dossier de l'instance TEST** (`minecraft/kubejs/server_scripts/`) puis tape `/reload` en jeu pour itérer vite. **Recopie ensuite la version finale dans le repo.**
5. En cas d'erreur, regarde les logs de l'instance TEST : `minecraft/logs/kubejs/server.log` (scripts serveur) et `startup.log` (scripts de démarrage).

---

## 📜 Exemples KubeJS

Documentation officielle : **https://kubejs.com/** — exemples et wiki complets.

### Un mod = un identifiant = un sous-dossier

Chaque mod a un **identifiant unique** au format **`pseudo_nommod`** (ex. `enerico_pierre`, `couscous_magie`).
On retrouve cet identifiant **comme sous-dossier dans chaque catégorie** dont le mod a besoin, et **comme namespace** de ses blocs/items (`enerico_pierre:pierre_test`).

```
kubejs/
├── startup_scripts/                 → création de NOUVEAUX blocs / items     (redémarrage ⚠️)
│   └── enerico_pierre/
│       └── items.js
├── server_scripts/                  → événements, recettes, loot, commandes  (reload à chaud ✅)
│   ├── enerico_bienvenue/
│   │   └── bienvenue.js
│   └── enerico_pierre/
│       └── recettes.js
├── client_scripts/                  → infobulles, interface                  (relance du jeu)
│   └── <identifiant>/...
└── assets/                          → textures, traductions                  (redémarrage ⚠️)
    └── enerico_pierre/              ← = le namespace du mod
        ├── lang/
        │   ├── fr_fr.json
        │   └── en_us.json
        └── textures/
            ├── item/pierre_test.png
            └── block/...
```

Pourquoi c'est important :
- **Chacun travaille dans ses propres dossiers** → presque plus de conflits de merge.
- **Chaque mod a son propre fichier de traduction** → personne ne modifie le même `fr_fr.json`.
- **Les namespaces empêchent deux mods de créer le même identifiant d'item.**

### Règles de nommage (imposées en partie par Minecraft)

- Identifiant de mod : **`pseudo_nommod`**, en **minuscules**, uniquement `a-z`, `0-9` et `_`.
- Noms d'items, de blocs, de dossiers et de fichiers de textures : **mêmes règles** — pas de majuscules, pas d'accents, pas d'espaces, pas de tirets.
- **Une majuscule dans un identifiant ou un nom de texture fait crasher le jeu au démarrage.**
- Utilise **exactement le même identifiant** dans tous les dossiers de ton mod.

### Message quand un joueur se connecte — `server_scripts/enerico_bienvenue/bienvenue.js` (reload)

```js
PlayerEvents.loggedIn(event => {
  event.player.tell(Text.gold(`Bienvenue ${event.player.username} !`))
})
```

### Nouvelle recette — `server_scripts/<identifiant>/recettes.js` (reload)

```js
ServerEvents.recipes(event => {
  // 9 blocs de terre → 1 diamant
  event.shaped('minecraft:diamond', [
    'TTT',
    'TTT',
    'TTT'
  ], {
    T: 'minecraft:dirt'
  })
})
```

### Réagir quand on casse un bloc — `server_scripts/<identifiant>/...js` (reload)

```js
BlockEvents.broken(event => {
  if (event.block.id === 'minecraft:diamond_ore') {
    event.player.tell(Text.aqua('💎 Bien joué !'))
  }
})
```

### Nouvel item — exemple complet du mod `enerico_pierre` (redémarrage)

**`kubejs/startup_scripts/enerico_pierre/items.js`** — crée l'item :

```js
StartupEvents.registry('item', event => {
  event.create('enerico_pierre:pierre_test')
})
```

**`kubejs/server_scripts/enerico_pierre/recettes.js`** — comment l'obtenir (2 blocs de terre) :

```js
ServerEvents.recipes(event => {
  event.shapeless('enerico_pierre:pierre_test', ['minecraft:dirt', 'minecraft:dirt'])
})
```

**`kubejs/assets/enerico_pierre/lang/fr_fr.json`** — nom affiché (même chose dans `en_us.json` en anglais) :

```json
{
  "item.enerico_pierre.pierre_test": "Pierre de test"
}
```

**`kubejs/assets/enerico_pierre/textures/item/pierre_test.png`** — texture **16×16 px**, PNG, même nom que l'item.

> Format de la clé de traduction : `item.<identifiant_du_mod>.<nom_de_l_item>` (et `block.…` pour un bloc).

---

## ☕ Créer un mod Java

> KubeJS suffit pour la plupart des idées. Passe au **Java** quand KubeJS ne peut pas faire ce que tu veux (changer la pose du joueur, l'affichage, le comportement des monstres…). C'est plus long à mettre en place, mais tout est possible. Exemple réel dans ce repo : `sources/enerico_ko/` (le mode K.O.).

### Ce qui change par rapport à KubeJS

| | KubeJS | Mod Java |
|---|---|---|
| **Où est ton code** | `kubejs/…` | `sources/<identifiant>/` (projet Gradle) |
| **Tester en solo** | Instance de test + `/reload` | `.\gradlew runClient` (Minecraft de dev, sans Prism) |
| **Ce qui est distribué aux joueurs** | Tes fichiers `kubejs/` | **Le `.jar` compilé dans `mods/`**, rien d'autre |
| **Après un merge** | Reload (scripts serveur) | **Redémarrage** du serveur + chacun relance Minecraft |

Le dossier `sources/` est là pour que tout le monde puisse lire ton code : il n'est **jamais** envoyé aux joueurs (il est dans `.packwizignore`). Seul le `.jar` compte pour le jeu.

### Outils en plus
- **JDK 21** (le kit de développement Java, pas seulement Java pour jouer).
- Un éditeur : **IntelliJ IDEA Community** (conseillé pour Java) ou VS Code.
- Le premier `gradlew` télécharge ~1 Go et prend ~4 minutes. Les suivants sont rapides.

### Pas à pas

1. **Crée ta branche** depuis `main` à jour, comme d'habitude (`pseudo/nom-du-mod`).
2. **Crée le projet** dans `sources/<identifiant>/` à partir du modèle officiel NeoForge 1.21.1 : https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle. Dans `gradle.properties`, mets `mod_id=<identifiant>` (même règles de nommage que KubeJS), `mod_group_id=com.<pseudo>.<nom>` et `mod_version=0.1.0`. Supprime les classes d'exemple, le dossier `.github/` du modèle et `TEMPLATE_LICENSE.txt`.
3. **Écris ton mod**, étape par étape, en testant à chaque fois :
   ```
   cd sources\<identifiant>
   .\gradlew runClient
   ```
   Pour tester à deux joueurs sur ton PC, ajoute dans `build.gradle` (bloc `runs`) un second client (`--username Dev2`, dossier `run/client2`) et un serveur (dossier `run/server`, `online-mode=false`), puis lance `runServer`, `runClient` et `runClient2` et connecte-toi à `localhost`. L'EULA de Minecraft (`run/server/eula.txt`) est à accepter **toi-même**.
4. **Compile** : `.\gradlew build` → le jar est dans `sources/<identifiant>/build/libs/`.
5. **Teste avec tout le pack** : copie le jar dans le dossier `mods/` de ton instance Prism de test et lance le jeu (KubeJS et les autres mods sont là, pas dans `runClient`).
6. **Livre le jar** : copie-le dans `mods/` **de ce repo**. Nouvelle version d'un mod existant ? **Supprime l'ancien jar** de `mods/`, sinon le jeu plante (deux jars du même mod).
7. `packwiz refresh`, puis `git status` : seuls ton jar, `sources/<identifiant>/`, `index.toml` et `pack.toml` doivent apparaître. Commit, push, Pull Request comme d'habitude, en précisant **« redémarrage nécessaire »**.

⚠️ `packwiz refresh` lit **ton disque**, pas git : si tu as d'autres changements en cours sans rapport avec ce mod, mets-les de côté avant (`git stash -u`) puis remets-les après (`git stash pop`), sinon la vérification de la PR échoue.

> 💡 Besoin d'aide ? Donne à ton IA ce README : la section **« Guide IA : créer un mod Java »** (tout en bas) décrit la marche à suivre complète.

---

## 📦 Ajouter un mod public (Modrinth)

1. Cherche le mod sur **https://modrinth.com** et vérifie qu'il existe pour **NeoForge 1.21.1**.
2. Dans le repo :

   ```
   packwiz modrinth add nom-du-mod
   ```

   (le nom est celui de l'URL Modrinth, ex. `modrinth.com/mod/modernfix` → `modernfix`). Accepte les dépendances proposées.
3. `packwiz refresh`, commit, PR — comme d'habitude.

Pour retirer un mod : `packwiz remove nom-du-mod` — ⚠️ **demande d'abord à Enric** (voir les règles).

---

## 🔁 Reload ou restart ? Ce qui se passe après un merge

| Ce que tu as modifié | Serveur | Joueurs |
|---|---|---|
| `kubejs/server_scripts/`, datapacks | `reload` automatique — personne n'est déconnecté | rien à faire |
| `mods/`, `kubejs/startup_scripts/`, `kubejs/assets/`, `config/` | annonce en jeu → ~5 min de jeu → titre « Redémarrage dans 30 s » → déconnexion → sauvegarde → redémarrage | **fermer Minecraft, le relancer depuis Prism**, se reconnecter |
| `kubejs/client_scripts/`, mod uniquement client | (reload) | **relancer Minecraft** |

### 🔄 La relance automatique

Le mod `enerico_relance` (dans le pack) fait ce travail à ta place. Quand le serveur redémarre, un compte à rebours apparaît, ton jeu se ferme, Prism le relance (les nouveaux mods se téléchargent), puis tu es reconnecté. Si le serveur n'est pas encore prêt, le jeu réessaie toutes les 10 s pendant 3 minutes. **Tu n'as rien à faire.**

- Il faut lancer le jeu **depuis Prism**, sous Windows.
- Si Prism est installé à un endroit inhabituel : indique son chemin dans `config/enerico_relance-client.toml`.
- Côté serveur, `deploy.sh` met le marqueur `[COOP-RESTART]` dans le message du `kick`. Sans ce marqueur, pas de relance automatique.

**Pourquoi relancer pour les nouveaux blocs/items ?** À la connexion, client et serveur comparent leur liste de blocs/items. Si elle diffère, la connexion est refusée. Cette liste n'est construite qu'au démarrage du jeu.

**Pourquoi attendre ~5 min avant le redémarrage ?** GitHub garde l'ancienne liste des mods en cache jusqu'à 5 minutes. En attendant, on est sûr que quand tu relances Minecraft, Prism récupère bien la nouvelle version.

**Conseil :** fais un maximum de choses en `server_scripts/` (zéro interruption). Regroupe les nouveaux blocs/items/mods pour limiter les redémarrages.

---

## 📏 Règles du projet

1. **Jamais de travail direct sur `main`** : toujours une branche + une Pull Request (de toute façon, `main` est protégée).
2. **Teste en solo** avant d'ouvrir une PR.
3. **`packwiz refresh` avant chaque commit.**
4. **Un mod = un identifiant `pseudo_nommod` = un sous-dossier** dans chaque catégorie (voir [Exemples KubeJS](#-exemples-kubejs)). Minuscules, chiffres et `_` uniquement.
5. **Ne modifie pas les scripts des autres** sans leur accord.
6. **Ne supprime jamais un mod sans en parler** : tous ses blocs/items disparaissent du monde.
7. **Pas de mods lourds** sans en discuter : le serveur a des ressources limitées.
8. **Ne touche pas** à `.gitattributes`, `.packwizignore`, ni au dossier `.github/`.
9. **Ne commite jamais** de mot de passe, clé ou token.

---

## 🧯 Dépannage

| Problème | Cause probable | Solution |
|---|---|---|
| `Hash invalid!` au lancement | Fins de ligne modifiées, ou `packwiz refresh` oublié | Vérifie que `.gitattributes` existe, relance `packwiz refresh`, recommite |
| Mon fichier n'arrive pas en jeu | `packwiz refresh` oublié | `packwiz refresh` puis recommit |
| Les mises à jour n'arrivent pas | Cache GitHub (~5 min) | Attends quelques minutes et relance le jeu |
| Connexion refusée : mods / registres différents | Ton jeu n'est pas à jour après un restart | Bouton **Relancer le jeu**, ou relance Minecraft depuis Prism |
| Installation ratée ou incomplète | Coupure, antivirus, autorisation refusée | Relance l'installeur (il répare) ; bouton **Ouvrir le journal** pour l'erreur |
| Pas de relance automatique après un restart | Jeu lancé hors Prism, ou relance ratée | Envoie à Enric `config/enerico_relance/relance.log` |
| « You are not white-listed » | Pas dans la whitelist | Demande à Enric |
| ❌ sur ma Pull Request | `packwiz refresh` oublié | `packwiz refresh` sur ta branche, commit, push |
| L'Action GitHub est rouge | `packwiz refresh` oublié, ou souci de déploiement | Ouvre l'onglet **Actions**, lis l'étape en rouge |
| `push` refusé sur `main` | `main` est protégée | Normal : travaille sur une branche et ouvre une PR |
| Conflit sur `index.toml` / `pack.toml` | Une autre PR a été mergée avant la tienne | Voir [En cas de conflit](#en-cas-de-conflit-sur-indextoml--packtoml) |
| Crash au démarrage du jeu après ton mod | Majuscule / accent / espace dans un identifiant ou un nom de fichier | Respecte les [règles de nommage](#règles-de-nommage-imposées-en-partie-par-minecraft) |
| Item avec une texture violette et noire | Texture introuvable | Vérifie le chemin `assets/<identifiant>/textures/item/<nom_item>.png` |
| Item affiché `item.xxx.yyy` au lieu de son nom | Traduction manquante | Ajoute la clé dans `assets/<identifiant>/lang/fr_fr.json` |
| Erreur KubeJS | Erreur dans un script | Logs : `minecraft/logs/kubejs/server.log` ou `startup.log` |
| `packwiz` non reconnu | PATH | Ajoute `%USERPROFILE%\go\bin` au PATH, rouvre le terminal |

---

## 🤖 Contexte technique (pour les IA et les curieux)

> Si tu es une IA qui aide un participant : voici tout ce qu'il faut savoir sur ce projet.

**Versions**
- Minecraft Java **1.21.1**, mod loader **NeoForge 21.1.268**, Java **21**.
- **KubeJS 2101.x** (KubeJS 7, NeoForge) + **Rhino** (moteur JS). Utiliser la syntaxe **KubeJS 7 / 1.21**, pas celle de KubeJS 6 (1.20) ni plus ancienne.

**Structure du repo (pack packwiz)**
- `pack.toml` : métadonnées du pack (versions, hash de l'index).
- `index.toml` : liste de tous les fichiers distribués + hash SHA-256. Généré par `packwiz refresh`.
- `mods/*.pw.toml` : fiches des mods publics (URL Modrinth + hash), créées par `packwiz modrinth add`.
- `kubejs/` : nos scripts et assets, distribués tels quels. **Organisation par mod** : chaque mod a un identifiant `pseudo_nommod` (minuscules, `a-z0-9_`) utilisé comme sous-dossier dans `startup_scripts/`, `server_scripts/`, `client_scripts/`, et comme **namespace** dans `assets/<identifiant>/` et dans les IDs (`<identifiant>:<nom>`). KubeJS charge les scripts des sous-dossiers récursivement. Ne jamais utiliser le namespace `kubejs:` pour un nouveau contenu.
- `installer/` : l'installeur en un clic (non distribué), publié par `.github/workflows/installer-release.yml` sur une étiquette `installer-vX.Y`.
- `.gitattributes` : `* -text` → **git ne convertit pas les fins de ligne**. Indispensable, sinon le hash calculé sous Windows (CRLF) ne correspond plus au fichier servi par GitHub (LF) → `Hash invalid`.
- `.packwizignore` : fichiers non distribués aux joueurs (`.github/`, `README.md`, `CLAUDE.md`, `sources/`, `installer/`, fichiers générés par KubeJS et ProbeJS).
- `.github/workflows/deploy.yml` : vérification (PR + push) et déploiement automatique (push sur `main`).

**Git / GitHub**
- `main` est protégée par un ruleset : seul le propriétaire du repo (Enric) peut la modifier. Les participants sont collaborateurs, travaillent sur des branches `pseudo/nom-du-mod` et ouvrent des Pull Requests vers `main`.

**Distribution**
- Les clients (Prism) exécutent `packwiz-installer-bootstrap.jar` en pre-launch, avec l'URL `raw.githubusercontent.com/.../main/pack.toml`. Mise à jour différentielle via `packwiz.json` dans le dossier de l'instance.
- `raw.githubusercontent.com` a un cache d'environ 5 min sur l'URL `main`.

**Vérification (GitHub Action, job `verifier`, sur chaque Pull Request ET sur chaque push vers `main`)**
- Lance `packwiz refresh` et échoue si `index.toml` / `pack.toml` changent → signifie que le participant a oublié `packwiz refresh`.

**Déploiement (GitHub Action, job `deployer`, uniquement sur push vers `main`, après une vérification réussie)**
1. Calcule les fichiers modifiés : si `mods/`, `kubejs/startup_scripts/`, `kubejs/assets/` ou `config/` → mode `restart`, sinon `reload`.
2. SSH vers le serveur et exécute `deploy.sh <sha> <mode>`. L'URL utilisée contient le **SHA du commit** (pas `main`) pour contourner le cache.
   - `reload` : packwiz-installer (côté serveur) puis commande `reload` envoyée dans la console.
   - `restart` : annonce `say`, ~4 min 30 d'attente (expiration du cache GitHub), titre + 30 s, `kick @a` avec message explicite, `stop`, sauvegarde du monde, packwiz-installer, relance du serveur.

**Serveur**
- Linux (Ubuntu 24.04 ARM). Le serveur tourne dans une session `screen` nommée `minecraft`.
- `start.sh` : sync packwiz depuis `main` puis `./run.sh`. Lancé automatiquement au boot (cron `@reboot`).
- Whitelist activée.

- Sauvegardes du monde : hebdomadaire (nuit de dimanche à lundi) + automatiquement avant chaque restart.

**Pour aider à écrire un script KubeJS :** vérifier dans quel dossier il doit aller (`server_scripts` / `startup_scripts` / `client_scripts`, dans le sous-dossier `<identifiant>` du mod), utiliser le namespace `<identifiant>:` pour tout nouveau bloc/item, respecter les règles de nommage (minuscules, `a-z0-9_`), rappeler `packwiz refresh` avant le commit, et préciser si le changement déclenchera un `reload` ou un `restart`.

### Guide IA : « je veux un mod qui fait ça »

> Point de départ pour toute IA à qui un participant décrit une idée. Le participant n'est pas forcément développeur : explique simplement, dis **dans quelle fenêtre** taper chaque commande et ce qui doit s'afficher.

1. **Lis ce README** (au moins « Règles du projet » et ce guide).
2. **Comprends l'idée** : pose 2 ou 3 questions concrètes (qu'est-ce qui la déclenche ? que voit le joueur ? en solo ou à plusieurs ?). Propose une version simple d'abord.
3. **Choisis la technique** : KubeJS si possible (recettes, items simples, événements, commandes). Mod Java seulement si KubeJS ne suffit pas (affichage, animations, caméra, comportement nouveau). Dis lequel tu prends et pourquoi.
4. **Fixe l'identifiant** `pseudo_nommod` et vérifie qu'il n'existe pas déjà dans `kubejs/` ou `sources/`. Avertis si l'idée recoupe un mod existant.
5. **Prépare la branche** : `pseudo/nom-du-mod` depuis `main` à jour. Ne jamais travailler sur `main`.
6. **Avance par petites étapes** et fais tester chacune. Tu ne vois pas le jeu : demande ce qui s'affiche, ou lis les logs (`logs/latest.log`, `logs/kubejs/*.log`). Vérifie les API au lieu de les deviner.
7. **Teste avec tout le pack** dans l'instance TEST, et à deux joueurs si le mod touche à plusieurs joueurs.
8. **Livre** : `packwiz refresh`, montre `git status`, et **demande l'accord** avant `commit` et `push`. Donne le lien de la Pull Request et dis s'il y aura un redémarrage.
9. **Ne merge jamais** : seul Enric merge.

Interdits : modifier les mods des autres sans leur accord, `.github/`, `.gitattributes`, `.packwizignore` ; mettre des mots de passe ou des fichiers protégés (musiques, textures de jeux ou d'animes) dans ce repo **public**.

### Guide IA : créer un mod Java (NeoForge)

> Pour une IA qui aide un participant à créer un **mod Java**. Pour du contenu faisable en KubeJS, reste sur KubeJS (voir plus haut).

**0. Règles du projet (à respecter et à rappeler)**
- Un mod = un identifiant `pseudo_nommod` (a-z, 0-9, `_`). Jamais de majuscule, d'accent ou de tiret.
- Une branche par mod : `pseudo/nom-du-mod`, créée depuis `main` à jour. Jamais de travail sur `main`.
- Ne touche pas à `.github/`, `.gitattributes`, `pack.toml`, `index.toml` à la main (`index.toml` = `packwiz refresh`). `.gitignore` et `.packwizignore` : seulement avec l'accord du participant.
- Ne fais ni commit, ni push, ni merge sans l'accord du participant. `gh` n'est pas forcément installé : la PR s'ouvre à la main via `https://github.com/enerico123/minecraft_coop_modding/pull/new/<branche>`.
- Seul Enric merge dans `main`.

**1. Outils nécessaires (une fois)** : JDK 21 (pas seulement le JRE), Git, packwiz (Go). IDE conseillé : IntelliJ IDEA Community. Le premier build télécharge ~1 Go et prend ~4 min.

**2. Créer le projet**
- Code dans `sources/<identifiant>/` (dans CE repo), à partir du modèle https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle (déjà en NeoForge 21.1.268).
- `gradle.properties` : `mod_id=<identifiant>`, `mod_name`, `mod_group_id=com.<pseudo>.<nom>`, `mod_version=0.1.0`.
- Supprimer les classes d'exemple, le `.github/` du modèle et `TEMPLATE_LICENSE.txt`.
- `sources/` **doit** être dans `.packwizignore` (sinon le code est distribué aux joueurs). Vérifier après `packwiz refresh` : `Select-String sources index.toml` ne doit rien afficher.
- `.vscode/` doit aussi être dans `.gitignore` **et** `.packwizignore` (sinon packwiz l'indexe depuis le disque et la CI échoue).
- Le `.gitignore` du modèle exclut `build/`, `.gradle/`, `run/` : ne jamais les commiter.

**3. Développer et tester (sans Prism)** — dans `sources/<identifiant>/` :
- Dans `build.gradle` (bloc `runs`), pour tester à deux joueurs : `client` avec `programArguments.addAll '--username', 'Dev1'` ; `client2` avec `client()`, `gameDirectory = file('run/client2')` et `'--username', 'Dev2'` ; `server` avec `server()` et `gameDirectory = file('run/server')`.
- Serveur local : `run/server/server.properties` avec `online-mode=false` et `enforce-secure-profile=false`. L'EULA (`run/server/eula.txt`, `eula=true`) doit être acceptée **par le participant**, jamais par l'IA.
- Commandes : `.\gradlew build`, `.\gradlew runClient`, `.\gradlew runClient2`, `.\gradlew runServer`. Connexion multijoueur à `localhost`.
- Travailler **par étapes** et tester chacune. L'IA ne voit pas le jeu : le participant décrit ce qu'il voit ou colle les logs. Ne pas deviner une API : vérifier (`javap`, sources, erreurs de compilation).
- Éviter les paquets réseau si possible (réutiliser ce que Minecraft synchronise déjà, par ex. les attributs). Données par joueur : `player.getPersistentData()` (sauvegardées avec le joueur).
- Mod **uniquement client** : `@Mod(value = ..., dist = Dist.CLIENT)` et `@EventBusSubscriber(value = Dist.CLIENT)`, pour ne rien charger sur le serveur. Exemple : `sources/enerico_relance/`.
- Sons : OGG Vorbis **mono** (`ffmpeg -ac 1 -c:a libvorbis -q:a 5`), déclarés dans `assets/<id>/sounds.json`. Jamais de sons ripés (YouTube, jeux) : le repo est public.
- `runClient` ne contient **ni KubeJS ni les autres mods**.

**4. Livrer** — le livrable est le `.jar` : seul `mods/<identifiant>-<version>.jar` est distribué aux joueurs et au serveur.
1. `.\gradlew build` → `sources/<id>/build/libs/<id>-<version>.jar`.
2. Copier le jar dans `mods/` du repo. **Nouvelle version : supprimer l'ANCIEN jar de `mods/`** (deux jars du même mod = crash au démarrage).
3. **Test d'intégration** : copier le jar dans `mods/` de l'instance Prism de test et lancer le jeu avec tout le pack.
4. Avant `packwiz refresh` : `git status`. packwiz indexe le **disque**, pas git. Tout changement sans rapport doit être mis de côté (`git stash -u -- <chemins>`) ou travaillé dans un `git worktree` séparé, sinon l'index ne correspond pas au commit et la CI échoue.
5. `packwiz refresh`, puis vérifier `git diff index.toml` : seule la ligne du jar doit apparaître.
6. `git add` des fichiers voulus (pas `git add .`) : `mods/<jar>`, `sources/<id>/`, `index.toml`, `pack.toml`.
7. Commit, `git push -u origin <branche>`, puis ouvrir la PR à la main.
8. Dans la PR, préciser que c'est un **redémarrage** serveur (`mods/` modifié) et que chaque joueur doit relancer Minecraft. Le mod doit exister côté serveur **et** côté joueurs.
9. `git stash pop` si un stash a été fait à l'étape 4.

**5. Conflit de merge sur `index.toml` / `pack.toml`** (fréquent) : fichiers générés, toujours la même solution, sur la branche du mod :
```
git fetch
git merge origin/main
git checkout --theirs index.toml pack.toml
packwiz refresh
git add index.toml pack.toml
git commit
git push
```
Si un autre fichier est en conflit, deux personnes ont modifié le même fichier : en parler avant.

**6. Pièges connus**
- Le serveur fait `kick @a` avant `stop` lors d'un redéploiement : ne pas faire mourir un joueur sur déconnexion ; sauvegarder son état et le restaurer à la reconnexion.
- Ne pas livrer un jar qui ne correspond plus à `sources/` : recompiler à chaque modification.
- Ne jamais merger deux mods qui gèrent le même événement de la même façon (ex. deux mods de « K.O. »).
- Gradle « Address already in use » : souvent un jeu ou un serveur de dev encore ouvert ; fermer puis relancer.
