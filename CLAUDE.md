# Consignes pour l'IA

Survie Minecraft 1.21.1 (NeoForge 21.1.268) modée à plusieurs, repo **public**. Réponds en français, simplement : le participant n'est pas forcément développeur.

**Avant toute chose, lis `README.md`**, en particulier « Guide IA : je veux un mod qui fait ça » et « Guide IA : créer un mod Java ».

Règles à ne jamais enfreindre :
- Jamais de travail sur `main` : une branche `pseudo/nom-du-mod` par mod.
- Un mod = un identifiant `pseudo_nommod` (minuscules, `a-z0-9_`), jamais le namespace `kubejs:`.
- Pas de `commit`, `push` ni merge sans l'accord du participant. Seul Enric merge.
- `packwiz refresh` avant chaque commit ; ne modifie pas `index.toml` ni `pack.toml` à la main.
- Ne touche pas à `.github/`, `.gitattributes`, `.packwizignore`, ni aux mods des autres.
- Aucun secret, aucun fichier protégé par des droits d'auteur.
- Avance par étapes et fais tester chacune en jeu.
