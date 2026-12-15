# enerico_concert

Un concert électro dans Minecraft : lasers, lyres, stroboscopes, écran géant et fumée,
synchronisés sur la musique. Le serveur ne fait que synchroniser (début, position de la scène, fin) ;
tous les visuels et le son sont côté client. Rien n'est posé dans le monde.

## Commandes (op)
- `/concert start` : scène à 28 blocs devant toi, face à toi. `/concert start <x> <y> <z>` : scène à cet endroit.
- `/concert seek <secondes>` : saute dans le concert (le lance s'il n'est pas en cours).
- `/concert stop` : arrête tout.
- `/concertfx strobes false` (chaque joueur) : coupe les stroboscopes et éclairs plein écran.

## Régler le spectacle
Le programme (scènes, couleurs, motifs, effets) est dans `data/enerico_concert/concert_timeline.json`.
Copie-le dans `config/enerico_concert/concert.json` pour le modifier sans recompiler : seules les clés
présentes sont remplacées, et il est relu à chaque `/concert start` ou `seek`.
`decalage_audio` (secondes) recale la musique par rapport aux lumières si besoin.
L'analyse de la musique (140 BPM, premier temps à 0,18 s) est dans `concert_enveloppe.bin`
(8 bandes de fréquences + attaques, 30 images/s).

## Comment c'est calé sur la musique
La musique a été analysée à l'avance (voir `concert_enveloppe.bin` et `concert_evenements.json`) :
- **accents** du morceau : les formations de lasers du haut *sautent* à chaque accent ;
- **claquements aigus** : les lyres changent de cible et les stroboscopes partent ;
- **mélodie** : la hauteur de la note jouée règle l'inclinaison (et la couleur) des faisceaux du centre ;
- **basse** : sa hauteur incline les lasers du sol, son volume les allonge et fait gonfler les enceintes ;
- **aigus et fréquences** : écran géant (spectre) et éclat des lyres.
Chaque partie du concert (`scenes`) choisit quelles couches sont actives : c'est son « identité ».

## Musique
`assets/enerico_concert/sounds/concert.ogg` : morceau libre de droits fourni par Enric (voir CREDITS.md).
