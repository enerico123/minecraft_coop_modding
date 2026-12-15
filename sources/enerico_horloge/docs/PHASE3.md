# 🌌 Mod `enerico_horloge` : PHASE 3 « Le Rêve »

> **Pour Claude Code** : ce document décrit la phase 3 du mod `enerico_horloge`, qui se joue juste après la phase 2 (le rembobinage du temps).
> Lis-le **en entier** avant de commencer, puis lis `sources/CONTEXT_IA.md` (ou le README, section « Guide IA ») et le code actuel du mod (phases 1 et 2).
> Branche : `enerico/horloge`. **Pas de commit ni de push sans mon accord.** Sois concis dans tes réponses.

---

## 0. L'intention

Après le chaos de la phase 2, la phase 3 est son **opposé total** : du **silence**, de la **douceur**, de la **contemplation**.
L'horloge, c'est-à-dire tout le temps rembobiné, **s'effondre sur elle-même et devient une étoile condensée**. Le joueur se retrouve **seul dans le vide**, face à cette étoile. Elle **éclot** en milliers de petites étoiles, et il **nage** au milieu, sur une musique cristalline. Puis, petit à petit, il **se réveille** : il tombe, panique, le monde réel revient, et il **retombe** les pieds sur terre.

Le ressenti visé : **un rêve**, avec une vraie sensation de « retour à la réalité » à la fin.
Durée totale : **environ 1 min 15**.

Les actes décrits plus bas ne sont **pas des options** : c'est la **séquence complète**, qui s'enchaîne dans l'ordre.

---

## 1. Qui vit la phase 3

- **Les joueurs proches** de l'horloge (même rayon qu'en phase 2) **qui n'ont PAS passé la cinématique** de la phase 2.
- **Chacun est seul dans son propre vide.** S'il y a plusieurs joueurs, chacun vit la scène de son côté, en même temps. Ils ne se voient pas dans le vide.
- **Les autres** (ceux qui ont passé la cinématique, ou qui sont loin) restent dans le monde normal. Ils voient les « rêveurs » **flotter endormis** à leur place, légèrement au-dessus du sol, avec quelques **particules d'étoiles** autour d'eux.
- Un joueur qui passe la cinématique pendant la phase 3 se réveille directement (on saute au réveil, acte 5).

---

## 2. ⚙️ Architecture (IMPORTANT)

Le vide est une **scène virtuelle rendue côté client**. Le vrai corps du joueur **ne bouge pas** sur le serveur.

**Côté serveur**
- Au début de la phase 3, chaque rêveur est marqué « en rêve » : **intouchable** (aucun dégât, les mobs l'ignorent), **immobile**, **non poussable**, sans perte de faim. On mémorise sa position d'origine.
- À la fin : on le place **environ 5 blocs au-dessus de sa position d'origine** (vérifie qu'il y a de l'air, sinon cherche l'espace libre le plus proche, **jamais dans un bloc**). Il tombe et prend des **dégâts de chute contrôlés : 1 à 2 cœurs, jamais mortels, et ne déclenchant JAMAIS le K.O.** du mod `enerico_ko` (en dessous d'un certain seuil de vie, on réduit les dégâts).
- **Robustesse** : si le joueur se déconnecte, si le serveur redémarre (`deploy.sh` fait `kick @a` puis `stop`) ou s'il plante pendant le rêve, l'état est **sauvegardé** dans les données persistantes du joueur. À la reconnexion, on le **restaure proprement** : il retrouve sa position, n'est plus intouchable, et ne prend pas de dégâts. Personne ne doit rester bloqué « en rêve ».
- Une seule horloge à la fois (verrou existant). Le verrou est libéré à la fin de la phase 3.

**Côté client**
- Le monde n'est plus rendu : **noir total**, pas de ciel, pas de sol. Le **HUD est masqué** (barre d'objets, vie, faim) pendant le rêve.
- Le joueur est représenté par une **marionnette** de son propre modèle et de son skin, animée par la **bibliothèque d'animation du joueur déjà présente dans le pack** (celle du Kamehameha). Vérifie-la avant de l'utiliser.
- **Caméra en vue épaule** (3e personne décalée, comme dans Fortnite), PAS la 3e personne de base de Minecraft.
- Contrôles du rêve : ZQSD/WASD pour avancer, espace pour monter, Maj pour descendre, la souris pour orienter. La nage est **lente avec de l'inertie**, et une **limite douce** (sphère invisible) ramène gentiment le joueur vers l'étoile s'il s'éloigne trop.

---

## 3. 🎬 La séquence (timeline, à mettre dans le fichier JSON de timeline existant)

> Les temps sont **indicatifs** et doivent tous être **réglables sans recompiler** (fichier JSON de timeline + commande de rechargement, comme en phase 2).

### Acte 1 : L'implosion (remplace la fin provisoire de la phase 2)
| Temps | Ce qui se passe |
|---|---|
| T+0,0 s | Au paroxysme de la phase 2, les aiguilles **s'arrêtent net sur midi**. **TOUS les sons sont coupés d'un coup.** |
| 0,0 → 0,5 s | **SILENCE TOTAL.** Rien ne bouge. C'est très important, ce silence doit claquer. |
| 0,5 → 2,5 s | **Implosion** : l'horloge géante se **contracte à toute vitesse** vers son centre et aspire la lumière, la pluie et les particules. Son : `implosion`. |
| 2,5 s | **« TK- »** : l'horloge n'est plus qu'un point, et **tout disparaît** (monde, ciel, sol). **Noir total.** Son : `tk`. |
| 2,5 → 4,5 s | **Noir et silence**, pour laisser respirer. |

L'horloge **n'existe plus** après l'implosion : elle **est** devenue l'étoile. L'ancienne fin, où l'horloge remonte, est supprimée.

### Acte 2 : L'étoile condensée
| Temps | Ce qui se passe |
|---|---|
| 4,5 s | Une **minuscule étoile** s'allume au loin, très blanche et très condensée. Son : `star_hum` en boucle, qui monte doucement. |
| 4,5 → 9 s | L'étoile se rapproche et grossit un peu. La caméra **glisse doucement en vue épaule** et révèle le joueur qui **flotte dans le vide**, face à l'étoile. |
| ~9 / 10,5 / 12 s | L'étoile **pulse 3 fois**, comme un cœur (son : `star_pulse`), avec à chaque pulsation un halo qui s'étend puis se rétracte. |

### Acte 3 : L'éclosion
| Temps | Ce qui se passe |
|---|---|
| ~13,5 s | 4e pulsation : l'étoile **éclot au ralenti**. Ce n'est PAS une explosion violente : c'est une **fleur de lumière**. Son : `star_burst`. |
| 13,5 → 20 s | **Des milliers de petites étoiles** (moins lumineuses que l'étoile centrale) se répandent **lentement** dans toutes les directions, ralentissent et **se posent**, puis **scintillent**. Fondu de légères **nébuleuses** bleu et violet, très douces, au loin. La **musique** (`music_dream`) commence. |

### Acte 4 : La contemplation (≈ 45 s)
| Temps | Ce qui se passe |
|---|---|
| 20 → 65 s | Le joueur **nage librement** dans le vide étoilé, en vue épaule, avec une **animation de nage lente et gracieuse**. |
| | Les étoiles proches du joueur **brillent un peu plus** et **tintent** quand il passe à côté (sons `twinkle_*`, positionnés et variés, pas trop souvent). |
| | La musique douce et cristalline porte tout. **Aucun texte à l'écran.** |

### Acte 5 : Le réveil (≈ 11 s)
| Temps | Ce qui se passe |
|---|---|
| 65 → 68 s | **La musique se dérègle** : elle ralentit, devient plus grave et s'assourdit, comme une boîte à musique qui s'épuise. Un **battement de cœur** lointain apparaît et **accélère** (`heartbeat`). |
| 67 → 72 s | **Les étoiles s'étirent vers le haut** en traînées : la sensation de **commencer à tomber**. Son : `fall_whoosh`. |
| 67 → 74 s | **L'animation évolue progressivement** : nage calme, puis nage agitée, puis **nage du chien**, puis **moulinets de panique avec les bras**, comme dans les dessins animés quand un personnage se rend compte qu'il est dans le vide. |
| 70 → 75 s | **Le monde revient par le bas** : une ligne de lumière apparaît sous le joueur (comme un lever de soleil), et la **couleur du vrai ciel** (selon l'heure et la météo réelles) **remonte vers le haut**. Les étoiles **s'éteignent une à une** (s'il fait nuit en vrai, quelques-unes restent dans le vrai ciel). Le monde réel **réapparaît en sortant du brouillard** (la distance du brouillard passe de 0 à la normale). |
| ~75 s | **Grande inspiration** (`gasp`), puis **COUPURE NETTE**. |

### Acte 6 : La chute
| Temps | Ce qui se passe |
|---|---|
| 75 → 77 s | Le joueur est dans son **vrai corps**, environ **5 blocs au-dessus de sa position d'origine**, en **vue normale** (celle qu'il avait avant l'événement). Il tombe. |
| Atterrissage | **BOUM** (`land_thud`, ou le son vanilla), dégâts de chute contrôlés (1 à 2 cœurs, jamais mortels, jamais de K.O.), **tremblement de caméra**, puis **flou et vignette** qui s'estompent en ~1,5 s. |
| Fin | HUD réaffiché, intouchabilité retirée, verrou de l'horloge libéré. **Retour à la réalité.** |

---

## 4. ✨ Visuels

- **Étoile centrale** : très blanche, très condensée, avec un halo doux, un rendu additif lumineux et une légère respiration (pulsation de taille et de luminosité).
- **Champ d'étoiles** : plusieurs milliers de points lumineux rendus efficacement (un seul lot de rendu, pas des milliers d'entités ni de particules vanilla). Tailles et luminosités variées, scintillement aléatoire, très légères couleurs (blanc, bleu pâle, quelques dorées).
- **Nébuleuses** : quelques nappes de couleur très transparentes (bleu nuit, violet) au loin, pour donner de la profondeur.
- **Implosion** : contraction de l'horloge accélérée en fin de course, particules et lumière aspirées vers le centre, puis le point final.
- **Réveil** : traînées verticales sur les étoiles, ligne d'horizon lumineuse qui monte, retour du brouillard.
- Personne n'utilise de shaders chez nous : les core shaders sont permis si ça améliore vraiment le rendu.
- **Performances** : ça doit rester fluide sur un PC portable correct. Fixe le nombre d'étoiles dans une constante.

---

## 5. 🔊 Sons et musique

Les fichiers sont dans **`phase3_temp/bank_son/`**. **J'en ai mis plus que nécessaire** : c'est à toi de **trier et choisir** les meilleurs pour chaque moment.

**⚠️ Tu ne peux pas écouter les fichiers.** Pour choisir :
1. Fie-toi aux **noms des fichiers** et au fichier **`phase3_temp/bank_son/sons.txt`**, si je l'ai écrit (une ligne par son : ce que c'est, l'ambiance, la licence et l'auteur).
2. Analyse avec **ffprobe/ffmpeg** : durée, volume moyen et crête, mono ou stéréo, silences au début et à la fin.
3. **Propose-moi ta sélection** (quel fichier pour quel moment, et pourquoi) **AVANT** de l'intégrer. Je validerai en écoutant.

**Les rôles à remplir :**
| Rôle | Utilisé à | Notes |
|---|---|---|
| `implosion` | Acte 1 | aspiration à l'envers, 2 à 3 s |
| `tk` | Acte 1 | bruit sourd et grave, beaucoup de basses |
| `star_hum` | Actes 2 et 3 | bourdonnement doux, **en boucle**, positionné sur l'étoile |
| `star_pulse` | Acte 2 | une pulsation douce, jouée 4 fois |
| `star_burst` | Acte 3 | éclosion cristalline et magique |
| `music_dream` | Actes 3 à 5 | **la musique**, stéréo, non positionnée. Si elle est plus courte que la scène, boucle propre ou fondu |
| `twinkle_*` | Acte 4 | petits tintements variés, positionnés |
| `heartbeat` | Acte 5 | battement qui accélère |
| `fall_whoosh` | Acte 5 | souffle de chute |
| `gasp` | Acte 5 | grande inspiration de réveil |
| `land_thud` | Acte 6 | facultatif, sinon le son vanilla de chute |

- Conversion en **OGG Vorbis**. **MONO** pour les sons positionnés (`star_hum`, `star_pulse`, `star_burst`, `twinkle_*`). **STÉRÉO** autorisé pour les sons non positionnés (`music_dream`, `heartbeat`, `gasp`…).
- Normalise les volumes pour un mixage cohérent. Coupe les silences inutiles au début.
- **Volume et hauteur pilotés dans le temps** (fondus, montées, et pour le réveil, la musique qui ralentit et devient plus grave).
- **Licences** : crée `sources/enerico_horloge/CREDITS.md` avec les sons sous licence CC-BY (auteur + lien), à partir de `sons.txt`.

---

## 6. 🧪 Outils de test

Dans le même esprit que la phase 2 :
- `/horloge phase3` : lance directement la phase 3 (à partir de l'implosion).
- `/horloge seek <secondes>` : saute à un instant précis de la phase 3.
- `/horloge reveil` : saute directement au réveil (acte 5).
- Timeline dans le **JSON rechargeable**, pour régler les temps sans recompiler.

---

## 7. 🪜 Méthode (étape par étape, je teste entre chacune)

1. **Le serveur** : état « en rêve » (intouchable, immobile, position mémorisée), sauvegarde et restauration en cas de déconnexion ou de redémarrage, chute finale contrôlée sans K.O. Ce que voient les autres : rêveurs flottants et endormis, avec des particules. Commandes de test.
2. **L'implosion** : arrêt des aiguilles, coupure du son, silence, contraction, TK, noir.
3. **Le vide** : rendu noir, HUD masqué, marionnette, caméra épaule, nage avec inertie et limite douce.
4. **L'étoile** : apparition, pulsations, éclosion, champ d'étoiles, nébuleuses, scintillement.
5. **Les sons** : ta sélection proposée, puis validée par moi, intégrée et mixée sur la timeline.
6. **Le réveil** : musique qui se dérègle, traînées, animation de nage puis de panique, retour du monde par le bas et par le brouillard, inspiration, coupure, chute, flou.
7. **Test à deux joueurs** (runServer + runClient + runClient2) : chacun dans son vide, l'autre (qui a passé la cinématique) voit le rêveur flotter, et tout le monde revient proprement à la réalité.
8. **Test d'intégration** dans mon instance Prism de test, avec tout le pack (KubeJS, `enerico_ko`, `enerico_divinite`, Kamehameha…).

---

## 8. 🧹 Ménage (à la fin, OBLIGATOIRE)

- Déplace les sons retenus dans les assets du mod (`sources/enerico_horloge/src/main/resources/assets/enerico_horloge/sounds/`).
- **Copie ce document** dans `sources/enerico_horloge/docs/PHASE3.md`, pour garder une trace.
- **Supprime tout le dossier `phase3_temp/`** à la racine du repo. **AVANT tout `packwiz refresh`** : packwiz indexe le disque, il distribuerait sinon les sons bruts aux joueurs et la CI échouerait.
- Prépare la livraison selon la section « Livrer » du README (jar dans `mods/`, `packwiz refresh`, `git status` et `git diff` à me montrer). **Pas de commit ni de push sans mon accord.**
