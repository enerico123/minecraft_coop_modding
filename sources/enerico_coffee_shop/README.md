# enerico_coffee_shop

Coffee Shop : **cigarette, puff, cigare, cigarette électronique (CE) et joint**, à acheter avec l'argent du mod
**couscous_skills** (le mod de Malik) puis à fumer, avec animation, fumée et sons.

## En jeu
- **Acheter** : touche **K** (arbre de compétences) → approche la souris du **coin bas-droit** de l'écran : le bouton
  « COFFEE SHOP » (logo feuille) sort. Clique dessus : la boutique s'ouvre (modèles 3D, prix, bouton Acheter).
  Chaque produit coûte **1 $**.
- **Fumer** : **clic droit maintenu** = inspirer (la main monte à la bouche, la braise rougit), **relâcher** = souffler la
  fumée. Plus on inspire longtemps, plus il y a de fumée. Chaque souffle use l'objet d'une bouffée.
- La quantité, la taille, la couleur et la durée de la fumée dépendent du produit (CE et puff = gros nuages blancs,
  cigarette = fine fumée grise, cigare = fumée dense, joint = fumée verdâtre).

## Dépendance
Mod **requis** : `couscous_skills` (argent). Il n'est jamais modifié : le bouton est ajouté à son écran par événement
(`ScreenEvent`), et le paiement utilise `SkillManager.data(player).money` côté **serveur**.
Le mod doit être présent côté serveur ET côté joueurs.

## Régler / équilibrer
Tout est dans `src/main/java/com/enerico/coffeeshop/Produit.java` : prix, nombre de bouffées, durée d'inspiration,
quantité / taille / couleur de la fumée, hauteur des sons.
La position de la main à la bouche est dans `client/MainTenue.java` (constantes `REPOS` et `BOUCHE`).

## Assets
Aucun fichier recopié : textures, modèles 3D, particules et sons sont **dessinés / synthétisés** par
`tools/generer_assets.py` (numpy, pillow, soundfile). Pour les régénérer :

    pip install numpy pillow soundfile
    python tools/generer_assets.py

## Build
`.\gradlew build` → `build/libs/enerico_coffee_shop-0.1.0.jar` (à copier dans `mods/` du repo).
Le jar de `couscous_skills` est lu dans `../../mods/` (compilation et `runClient`).
