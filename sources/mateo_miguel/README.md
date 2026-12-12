# Mateo Miguel - v1

Mod Java NeoForge 1.21.1 pour le projet Minecraft Coop Modding.

## Installation

1. Extraire ce dossier dans `sources/mateo_miguel/`.
2. Copier `gradlew`, `gradlew.bat` et `gradle/` depuis `sources/enerico_ko/`.
3. Ouvrir un terminal dans `sources/mateo_miguel`.
4. Lancer `./gradlew runClient`.

## Utilisation

- Item : `mateo_miguel:baton_miguel`, onglet Outils et utilitaires.
- Clic droit : cible le joueur le plus proche dans un rayon de 6 blocs.
- Scene : immobilisation, tremblement, particules marron, pets, musique et camera troisieme personne pendant 10 secondes.

## Musique

Le fichier `assets/mateo_miguel/sounds/miguel_music.ogg` est un exemple genere.
Remplace-le par ta musique en gardant exactement le meme nom.

## Compilation

`./gradlew build` puis recuperer le jar dans `build/libs/`.
Copier le jar dans `mods/`, lancer `packwiz refresh`, commit et Pull Request.
