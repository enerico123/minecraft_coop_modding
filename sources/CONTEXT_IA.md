# Contexte IA — Minecraft Coop Modding

- **Cible** : Minecraft 1.21.1, NeoForge 21.1.268, Java 21. Repo public : aucun secret ni fichier protégé.
- **Branches** : jamais de travail sur `main`. Une branche `pseudo/nom-du-mod` par mod depuis `main` à jour.
- **Identifiant** : `pseudo_nommod` (minuscules `a-z0-9_` uniquement), jamais le namespace `kubejs:`.
- **Structure mod Java** : code dans `sources/<id>/` (copie/modèle MDK, package `com.<pseudo>.<nom>`).
  - Exclure `build/`, `.gradle/`, `run/` (`.gitignore` du modèle). `sources/` et `.vscode/` sont dans `.packwizignore`.
  - Runs de dev dans `build.gradle` : `client` (`Dev1`), `client2` (`Dev2`, `run/client2`), `server` (`run/server`, `online-mode=false`). EULA acceptée par le joueur.
- **Sons** : OGG Vorbis mono (`ffmpeg -ac 1 -c:a libvorbis -q:a 5`), déclarés dans `assets/<id>/sounds.json`.
- **Tests & étapes** : avancer par petites étapes, faire tester en jeu entre chaque. Éviter les paquets réseau si possible.
- **Livraison** : seul `mods/<id>-<version>.jar` est distribué aux joueurs et au serveur.
  1. `.\gradlew build` → copier `build/libs/<id>-<version>.jar` dans `mods/` (supprimer l'ancien jar s'il existe).
  2. Vérifier `git status`, lancer `packwiz refresh` (ne jamais éditer `index.toml` / `pack.toml` à la main).
  3. Ne pas toucher à `.github/`, `.gitattributes`, `.packwizignore`, ni aux mods des autres.
- **Git** : **jamais** de `commit`, `push` ou `merge` sans l'accord du participant. Seul Enric merge dans `main`.
- **PR** : ouvrir sur GitHub vers `main` et préciser **« redémarrage nécessaire »** si `mods/` a changé.
