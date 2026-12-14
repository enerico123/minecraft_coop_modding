# Clonage (couscous_clone)

Mod NeoForge 1.21.1 (21.1.268), Java 21. Auteur : couscous_taijine.

## Contenu
- Seringue vide (craft) : clic droit sur un être vivant (même le dragon, un joueur, un clone) ou Maj + clic droit dans le vide (soi-même) -> seringue d'ADN.
- Chambre de clonage + modules de chambre : le contrôleur doit être relié à N modules selon la taille du mob (1, 2, 4, 8, 16 ; dragon 32).
- Menu : seringue d'ADN + matériaux (oeuf, redstone, objet rare selon le mob), bouton Lancer.
- Filet : filet vide sur la chambre terminée -> filet occupé ; clic droit sur un bloc -> le clone apparait.
- Clone de joueur : skin du donneur, inventaire (clic droit), ordres : miner devant (N blocs, filons vidés en entier), suivre, rester, stop.

## Équilibrage
Tout est dans `src/main/java/com/couscous/clone/Balance.java`.
Avant la PR : `DEBUG = false` et `MODE_TEST = false`.

## Test
```
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.12"
.\gradlew runClient
.\gradlew build      # jar dans build\libs
```
