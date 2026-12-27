#!/usr/bin/env python3
"""
Génère TOUS les assets de enerico_coffee_shop (textures, modèles 3D, particules, sons).
Rien n'est copié ni ripé : tout est dessiné / synthétisé ici.

Utilisation (depuis sources/enerico_coffee_shop) :
    python tools/generer_assets.py

Dépendances : numpy, pillow, soundfile (pour écrire l'OGG Vorbis).
    pip install numpy pillow soundfile
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

RACINE = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
ASSETS = os.path.join(RACINE, "src", "main", "resources", "assets", "enerico_coffee_shop")
MOD = "enerico_coffee_shop"
RNG = np.random.default_rng(420)


def dossier(*p):
    d = os.path.join(ASSETS, *p)
    os.makedirs(d, exist_ok=True)
    return d


# ---------------------------------------------------------------------------------------------
#  Outils de dessin
# ---------------------------------------------------------------------------------------------
def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def shade(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c)


def noise_px(img, x0, y0, x1, y1, base, amp, rng=RNG):
    """Remplit un rectangle de pixels avec une couleur de base + bruit léger."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            f = 1.0 + rng.uniform(-amp, amp)
            img.putpixel((x, y), shade(base, f) + (255,))


# ---------------------------------------------------------------------------------------------
#  Modèles : un objet = une pile de "parties" le long de l'axe X, le tout tourné de 45° autour de Z
#  (comme un bâton vanilla : le bout tenu en bas à gauche, l'autre bout en haut à droite).
#  Une partie ronde = 2 pavés en croix (octogone), une partie plate = 3 pavés (coins arrondis).
#  Chaque partie a sa "bande" de texture (12 px de haut) ; les 4 premiers pixels = couleur du bout.
# ---------------------------------------------------------------------------------------------
TEX = 64          # taille de la texture (px)
PX = TEX // 16    # pixels par unité de modèle (4)
BANDE = 3         # hauteur d'une bande en unités de modèle


class Partie:
    _v = 0.0

    def __init__(self, nom, x0, x1, hy, hz, bande, bout_gauche=False, bout_droit=False, forme="rond"):
        self.nom, self.x0, self.x1, self.hy, self.hz = nom, x0, x1, hy, hz
        self.bande, self.bout_gauche, self.bout_droit, self.forme = bande, bout_gauche, bout_droit, forme
        # hauteur de la bande de texture (unités) : assez haute pour la face la plus large
        self.h = max(1.5, math.ceil((2 * max(hy, hz) + 0.2) * 2) / 2.0)
        if bande == 0:
            Partie._v = 0.0
        self.v0 = Partie._v
        Partie._v += self.h


def elements_partie(p):
    """Liste d'éléments (pavés) du format JSON de modèle Minecraft pour une partie."""
    boites = []
    if p.forme == "rond":
        r = p.hy
        boites.append((r, r * 0.72))
        boites.append((r * 0.72, r))
    else:  # plat : 3 pavés qui arrondissent les coins
        boites.append((p.hy, p.hz * 0.62))
        boites.append((p.hy * 0.86, p.hz * 0.86))
        boites.append((p.hy * 0.62, p.hz))
    v0 = p.v0
    res = []
    for (hy, hz) in boites:
        longueur = p.x1 - p.x0
        largeur_y = 2 * hy   # visible sur les faces haut/bas
        largeur_z = 2 * hz   # visible sur les faces nord/sud

        def band(larg):
            c = v0 + p.h / 2.0
            return c - larg / 2.0, c + larg / 2.0

        ua, ub = 1.0, 1.0 + longueur
        (nz0, nz1) = band(largeur_z)
        (uy0, uy1) = band(largeur_y)
        cap = [0.25, v0 + p.h / 2.0 - 0.25, 0.75, v0 + p.h / 2.0 + 0.25]
        faces = {
            # nord : u0 est du côté +X -> on inverse pour que u grandisse avec X
            "north": {"uv": [ub, nz0, ua, nz1], "texture": "#0"},
            "south": {"uv": [ua, nz0, ub, nz1], "texture": "#0"},
            "up":    {"uv": [ua, uy0, ub, uy1], "texture": "#0"},
            "down":  {"uv": [ua, uy0, ub, uy1], "texture": "#0"},
        }
        if p.bout_gauche:
            faces["west"] = {"uv": cap, "texture": "#0"}
        if p.bout_droit:
            faces["east"] = {"uv": cap, "texture": "#0"}
        res.append({
            "name": p.nom,
            "from": [8 + p.x0 - 8, 8 - hy, 8 - hz],
            "to": [8 + p.x1 - 8, 8 + hy, 8 + hz],
            "rotation": {"angle": 45, "axis": "z", "origin": [8, 8, 8]},
            "faces": faces,
        })
    return res


def display_standard():
    """Transformations d'affichage (main, inventaire, sol...) adaptées à un petit objet fin."""
    return {
        "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.35, 1.35, 1.35]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.3, 1.3, 1.3]},
        "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
        "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 3, 1], "scale": [0.45, 0.45, 0.45]},
        "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 3, 1], "scale": [0.45, 0.45, 0.45]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.42, 0.42, 0.42]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.42, 0.42, 0.42]},
    }


def ecrire_modele(nom, parties, texture):
    elements = []
    for p in parties:
        elements += elements_partie(p)
    modele = {
        "credit": "enerico_coffee_shop (genere par tools/generer_assets.py)",
        "textures": {"0": f"{MOD}:item/{texture}", "particle": f"{MOD}:item/{texture}"},
        "elements": elements,
        "display": display_standard(),
        "gui_light": "side",
    }
    if not nom.endswith("_lit"):
        modele["overrides"] = [
            {"predicate": {f"{MOD}:fumee": 1}, "model": f"{MOD}:item/{nom}_lit"}
        ]
    with open(os.path.join(dossier("models", "item"), nom + ".json"), "w", encoding="utf-8") as f:
        json.dump(modele, f, indent=2)
    return modele


def nouvelle_texture():
    return Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))


def bande_px(p):
    """(x0, y0, x1, y1) en pixels de la zone de côté d'une partie (hors bout)."""
    v0 = int(round(p.v0 * PX))
    return PX * 1, v0, int(round(PX * (1 + (p.x1 - p.x0)))), v0 + int(round(p.h * PX))


def peindre_bout(img, p, couleur):
    v0 = int(round(p.v0 * PX))
    for y in range(v0, v0 + int(round(p.h * PX))):
        for x in range(0, PX):
            img.putpixel((x, y), couleur + (255,))


# ----------------------------------------- CIGARETTE -------------------------------------------
def cigarette(lit):
    parties = [
        Partie("filtre", -1.0, 5.0, 0.80, 0.80, 0, bout_gauche=True),
        Partie("liseré", 5.0, 5.6, 0.84, 0.84, 1),
        Partie("papier", 5.6, 16.2, 0.78, 0.78, 2),
        Partie("cendre", 16.2, 17.0, 0.74, 0.74, 3, bout_droit=True),
    ]
    img = nouvelle_texture()
    # filtre : liège orangé moucheté
    p = parties[0]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (226, 160, 82), 0.07)
    for _ in range(26):
        img.putpixel((int(RNG.integers(x0, x1)), int(RNG.integers(y0 + 2, y1 - 2))), (170, 108, 50, 255))
    peindre_bout(img, p, (200, 138, 70))
    # liseré doré
    p = parties[1]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (214, 176, 84), 0.04)
    peindre_bout(img, p, (200, 160, 70))
    # papier blanc avec couture et petites lettres
    p = parties[2]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (246, 246, 242), 0.015)
    for x in range(x0, x1):
        img.putpixel((x, (y0 + y1) // 2), (218, 214, 206, 255))
    for x in range(x0 + 5, x1 - 5, 5):
        for y in (y0 + 4, y0 + 7):
            img.putpixel((x, y), (200, 196, 190, 255))
            img.putpixel((x + 1, y), (200, 196, 190, 255))
    peindre_bout(img, p, (240, 240, 236))
    # cendre / braise
    p = parties[3]; x0, y0, x1, y1 = bande_px(p)
    if lit:
        noise_px(img, x0, y0, x1, y1, (255, 128, 28), 0.10)
        for y in range(y0 + 3, y1 - 3):
            for x in range(x0, x1):
                img.putpixel((x, y), (255, 214, 96, 255))
        peindre_bout(img, p, (255, 150, 40))
        # le papier près de la braise chauffe : on assombrit le dernier tiers
        px0, py0, px1, py1 = bande_px(parties[2])
        for x in range(px1 - 7, px1):
            t = (x - (px1 - 7)) / 7.0
            for y in range(py0, py1):
                r, g, b, a = img.getpixel((x, y))
                c = mix((r, g, b), (150, 120, 96), t * 0.7)
                img.putpixel((x, y), c + (255,))
    else:
        noise_px(img, x0, y0, x1, y1, (118, 116, 114), 0.18)
        peindre_bout(img, p, (88, 86, 84))
    return parties, img


# ------------------------------------------ CIGARE ---------------------------------------------
def cigare(lit):
    parties = [
        Partie("bout", -1.0, 0.7, 1.15, 1.15, 0, bout_gauche=True),
        Partie("corps1", 0.7, 8.0, 1.35, 1.35, 1),
        Partie("corps2", 8.0, 15.8, 1.50, 1.50, 2),
        Partie("bague", 3.2, 4.8, 1.58, 1.58, 3),
        Partie("cendre", 15.8, 16.9, 1.40, 1.40, 4, bout_droit=True),
    ]
    # le corps1 se termine par un petit décrochage de rayon : on referme la face à droite
    parties[1].bout_droit = False
    parties[2].bout_gauche = True
    img = nouvelle_texture()

    def feuille(p, base, dark, light):
        x0, y0, x1, y1 = bande_px(p)
        noise_px(img, x0, y0, x1, y1, base, 0.09)
        # nervures en diagonale + zones plus sombres
        for _ in range(7):
            sx = int(RNG.integers(x0, x1)); sy = int(RNG.integers(y0, y1))
            for k in range(int(RNG.integers(6, 16))):
                xx, yy = sx + k, sy + (k // 3) * (1 if RNG.random() < .5 else -1)
                if x0 <= xx < x1 and y0 <= yy < y1:
                    img.putpixel((xx, yy), dark + (255,))
        for y in range(y0, y0 + 3):
            for x in range(x0, x1):
                img.putpixel((x, y), mix(light, base, 0.2) + (255,))
        for y in range(y1 - 3, y1):
            for x in range(x0, x1):
                img.putpixel((x, y), shade(base, 0.72) + (255,))

    feuille(parties[0], (84, 48, 22), (60, 32, 14), (110, 70, 36)); peindre_bout(img, parties[0], (70, 38, 16))
    feuille(parties[1], (122, 74, 38), (86, 50, 22), (156, 100, 56)); peindre_bout(img, parties[1], (100, 60, 30))
    feuille(parties[2], (134, 82, 42), (92, 54, 24), (170, 112, 62)); peindre_bout(img, parties[2], (108, 64, 32))
    # bague rouge et or avec un petit motif
    p = parties[3]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (162, 26, 30), 0.04)
    for x in range(x0, x1):
        for y in (y0, y0 + 1, y1 - 2, y1 - 1):
            img.putpixel((x, y), (226, 186, 66, 255))
    cx = (x0 + x1) // 2
    for dx in range(-3, 4):
        for dy in range(-2, 3):
            if abs(dx) + abs(dy) <= 3:
                img.putpixel((cx + dx, (y0 + y1) // 2 + dy), (226, 186, 66, 255))
    peindre_bout(img, p, (200, 160, 60))
    p = parties[4]; x0, y0, x1, y1 = bande_px(p)
    if lit:
        noise_px(img, x0, y0, x1, y1, (255, 116, 24), 0.10)
        for y in range(y0 + 3, y1 - 3):
            for x in range(x0, x1):
                img.putpixel((x, y), (255, 206, 90, 255))
        peindre_bout(img, p, (255, 146, 36))
    else:
        noise_px(img, x0, y0, x1, y1, (126, 122, 118), 0.2)
        peindre_bout(img, p, (92, 90, 88))
    return parties, img


# ------------------------------------------- JOINT ---------------------------------------------
def joint(lit):
    parties = [
        Partie("filtre", -1.0, 2.5, 0.55, 0.55, 0, bout_gauche=True),
        Partie("papier1", 2.5, 6.5, 0.70, 0.70, 1, bout_gauche=True),
        Partie("papier2", 6.5, 11.0, 0.90, 0.90, 2, bout_gauche=True),
        Partie("papier3", 11.0, 15.2, 1.10, 1.10, 3, bout_gauche=True),
        Partie("torsade", 15.2, 17.0, 0.55, 0.55, 4, bout_droit=True),
    ]
    img = nouvelle_texture()
    # filtre carton roulé
    p = parties[0]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (196, 164, 112), 0.05)
    for x in range(x0, x1, 3):
        for y in range(y0, y1):
            img.putpixel((x, y), (172, 140, 92, 255))
    peindre_bout(img, p, (180, 150, 100))

    def papier(p, base):
        x0, y0, x1, y1 = bande_px(p)
        noise_px(img, x0, y0, x1, y1, base, 0.018)
        for x in range(x0, x1):
            img.putpixel((x, y0 + 4), shade(base, 0.9) + (255,))
        # brins d'herbe visibles à travers le papier fin
        for _ in range(int((x1 - x0) * (y1 - y0) / 14)):
            xx = int(RNG.integers(x0, x1)); yy = int(RNG.integers(y0, y1))
            c = (98, 138, 56) if RNG.random() < 0.6 else (138, 98, 52)
            img.putpixel((xx, yy), mix(base, c, 0.65) + (255,))
        peindre_bout(img, p, shade(base, 0.92))

    papier(parties[1], (240, 232, 206))
    papier(parties[2], (240, 232, 204))
    papier(parties[3], (238, 228, 198))
    # torsade : spirales
    p = parties[4]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (232, 222, 192), 0.03)
    for x in range(x0, x1):
        for y in range(y0, y1):
            if (x + y) % 4 == 0:
                img.putpixel((x, y), (200, 188, 156, 255))
    if lit:
        for x in range(x0, x1):
            for y in range(y0, y1):
                t = min(1.0, (x - x0) / max(1, (x1 - x0)))
                img.putpixel((x, y), mix((232, 222, 192), (255, 130, 30), 0.35 + 0.65 * t) + (255,))
        peindre_bout(img, p, (255, 140, 36))
        # papier légèrement noirci avant la torsade
        px0, py0, px1, py1 = bande_px(parties[3])
        for x in range(px1 - 8, px1):
            t = (x - (px1 - 8)) / 8.0
            for y in range(py0, py1):
                r, g, b, a = img.getpixel((x, y))
                img.putpixel((x, y), mix((r, g, b), (170, 140, 100), t * 0.6) + (255,))
    else:
        peindre_bout(img, p, (210, 198, 166))
    return parties, img


# -------------------------------------------- PUFF ---------------------------------------------
def puff(lit):
    parties = [
        Partie("embout", -1.0, 0.6, 1.25, 0.75, 0, bout_gauche=True, forme="plat"),
        Partie("corps", 0.6, 14.4, 2.15, 1.35, 1, bout_droit=False, forme="plat"),
        Partie("culot", 14.4, 15.6, 1.95, 1.2, 2, bout_droit=True, forme="plat"),
    ]
    parties[1].bout_gauche = True
    parties[2].bout_gauche = True
    img = nouvelle_texture()
    p = parties[0]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (238, 238, 244), 0.03)
    peindre_bout(img, p, (226, 226, 234))
    # corps : dégradé rose -> violet, bande blanche et petit éclair, diode lumineuse
    p = parties[1]; x0, y0, x1, y1 = bande_px(p)
    for x in range(x0, x1):
        t = (x - x0) / float(x1 - x0)
        c = mix((255, 74, 156), (118, 84, 255), t)
        for y in range(y0, y1):
            f = 1.0 + 0.06 * math.sin((y - y0) / 12.0 * math.pi)
            img.putpixel((x, y), shade(c, f) + (255,))
    for x in range(x0, x1):
        for y in (y0 + 2, y0 + 3):
            img.putpixel((x, y), (255, 255, 255, 255))
        for y in (y1 - 3, y1 - 4):
            img.putpixel((x, y), shade((255, 255, 255), 0.88) + (255,))
    # éclair
    cx, cy = (x0 + x1) // 2 + 4, (y0 + y1) // 2
    for (dx, dy) in [(0, -3), (-1, -2), (-2, -1), (-1, 0), (0, 0), (1, 0), (0, 1), (-1, 2), (-2, 3)]:
        img.putpixel((cx + dx, cy + dy), (255, 240, 110, 255))
    # diode (près du culot)
    led = (255, 255, 235) if lit else (110, 70, 110)
    for x in range(x1 - 8, x1 - 3):
        for y in range(y0 + 5, y0 + 7):
            img.putpixel((x, y), led + (255,))
    peindre_bout(img, p, (200, 70, 150))
    p = parties[2]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (44, 38, 56), 0.05)
    peindre_bout(img, p, (36, 32, 46))
    return parties, img


# --------------------------------------------- CE ----------------------------------------------
def ce(lit):
    parties = [
        Partie("embout", -1.0, 1.5, 0.85, 0.85, 0, bout_gauche=True),
        Partie("reservoir", 1.5, 6.0, 1.05, 1.05, 1),
        Partie("batterie", 6.0, 14.6, 1.18, 1.18, 2),
        Partie("culot", 14.6, 17.0, 1.18, 1.18, 3, bout_droit=True),
    ]
    parties[1].bout_gauche = True
    parties[2].bout_gauche = True
    parties[3].bout_gauche = True
    img = nouvelle_texture()
    # embout noir avec anneau blanc
    p = parties[0]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (34, 34, 40), 0.06)
    for x in range(x1 - 5, x1 - 2):
        for y in range(y0, y1):
            img.putpixel((x, y), (236, 236, 242, 255))
    peindre_bout(img, p, (28, 28, 34))
    # réservoir : verre bleuté + liquide ambré en bas
    p = parties[1]; x0, y0, x1, y1 = bande_px(p)
    for y in range(y0, y1):
        for x in range(x0, x1):
            t = (y - y0) / float(y1 - y0)
            verre = mix((176, 232, 240), (116, 196, 216), t)
            img.putpixel((x, y), verre + (255,))
    for x in range(x0, x1):
        for y in range(y0 + 5, y1 - 1):
            img.putpixel((x, y), (244, 168, 52, 255))
        img.putpixel((x, y0 + 1), (255, 255, 255, 255))
    for x in range(x0, x1):
        img.putpixel((x, y0 + 4), (210, 120, 20, 255))
    peindre_bout(img, p, (150, 210, 224))
    # batterie : métal brossé
    p = parties[2]; x0, y0, x1, y1 = bande_px(p)
    for y in range(y0, y1):
        for x in range(x0, x1):
            f = 0.88 + 0.22 * math.sin((y - y0) / 12.0 * math.pi) + RNG.uniform(-0.025, 0.025)
            img.putpixel((x, y), shade((196, 200, 210), f) + (255,))
    for x in range(x0, x1):
        img.putpixel((x, y0 + 5), (92, 96, 108, 255))
    for x in range(x0 + 6, x0 + 10):
        for y in range(y0 + 7, y0 + 11):
            img.putpixel((x, y), (60, 64, 74, 255))   # petit bouton
    peindre_bout(img, p, (160, 164, 176))
    # culot sombre + diode
    p = parties[3]; x0, y0, x1, y1 = bande_px(p)
    noise_px(img, x0, y0, x1, y1, (58, 62, 72), 0.06)
    led = (96, 212, 255) if lit else (66, 72, 86)
    for x in range(x0 + 3, x0 + 7):
        for y in range(y0, y1):
            img.putpixel((x, y), led + (255,))
    peindre_bout(img, p, (255, 255, 255) if lit else (52, 56, 66))
    if lit:
        # le bout éclaire un peu le culot
        for x in range(x0, x1):
            for y in range(y0, y1):
                r, g, b, a = img.getpixel((x, y))
                if (x, y) != (-1, -1) and not (x0 + 3 <= x < x0 + 7):
                    img.putpixel((x, y), mix((r, g, b), (86, 168, 220), 0.3) + (255,))
    return parties, img


OBJETS = {
    "cigarette": cigarette,
    "puff": puff,
    "cigare": cigare,
    "cigarette_electronique": ce,
    "joint": joint,
}


def generer_objets():
    d_tex = dossier("textures", "item")
    for nom, fabrique in OBJETS.items():
        for lit in (False, True):
            parties, img = fabrique(lit)
            suffixe = "_lit" if lit else ""
            img.save(os.path.join(d_tex, nom + suffixe + ".png"))
            ecrire_modele(nom + suffixe, parties, nom + suffixe)


# ---------------------------------------------------------------------------------------------
#  Particule de fumée : 8 images, de dense à très diffuse
# ---------------------------------------------------------------------------------------------
def bruit_fbm(n, octaves=4, rng=RNG):
    total = np.zeros((n, n))
    amp, norm = 1.0, 0.0
    for o in range(octaves):
        g = 2 ** (o + 1) + 1
        grille = rng.random((g, g))
        img = Image.fromarray((grille * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)
        total += amp * (np.asarray(img, dtype=float) / 255.0)
        norm += amp
        amp *= 0.55
    return total / norm


def generer_fumee():
    """8 images de dense à diffuse. Nuage rond (somme de blobs gaussiens), bruit fin, bord très doux :
    pas de grandes diagonales (elles se voient en escalier quand le nuage est gros)."""
    d = dossier("textures", "particle")
    n = 64
    rng = np.random.default_rng(7)
    yy, xx = np.mgrid[0:n, 0:n]
    x = (xx - (n - 1) / 2.0) / (n / 2.0)
    y = (yy - (n - 1) / 2.0) / (n / 2.0)
    r = np.sqrt(x * x + y * y)

    dens = 1.4 * np.exp(-((x * x + y * y) / (2 * 0.40 * 0.40)))   # noyau central, pour un nuage bien centré
    for _ in range(8):                           # + plusieurs boules qui se chevauchent
        cx, cy = rng.uniform(-0.30, 0.30, 2)
        sig = rng.uniform(0.22, 0.34)
        dens += rng.uniform(0.55, 1.0) * np.exp(-(((x - cx) ** 2 + (y - cy) ** 2) / (2 * sig * sig)))
    dens /= dens.max()

    def bruit(grille):
        g = rng.random((grille, grille))
        return np.asarray(Image.fromarray((g * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC), dtype=float) / 255.0

    fin = 0.50 * bruit(8) + 0.32 * bruit(16) + 0.18 * bruit(32)      # grains, jamais de grandes diagonales
    champ = dens * (0.50 + 0.70 * fin)
    champ /= champ.max()
    bord = np.clip((0.98 - r) / 0.30, 0, 1)
    bord = bord * bord * (3 - 2 * bord)                              # tombe à 0 avant le bord de l'image

    frames = 8
    for i in range(frames):
        t = i / (frames - 1)
        bas = 0.03 + 0.50 * t ** 1.2
        haut = bas + 0.52
        u = np.clip((champ - bas) / (haut - bas), 0, 1)
        alpha = u * u * (3 - 2 * u) * bord * (1.0 - 0.30 * t)
        lum = 0.84 + 0.16 * fin                                       # léger relief clair/foncé
        img = np.zeros((n, n, 4), dtype=np.uint8)
        img[..., 0] = img[..., 1] = img[..., 2] = np.clip(lum * 255, 0, 255)
        img[..., 3] = np.clip(alpha * 255, 0, 255)
        Image.fromarray(img, "RGBA").save(os.path.join(d, f"smoke_{i}.png"))
    with open(os.path.join(dossier("particles"), "smoke.json"), "w", encoding="utf-8") as f:
        json.dump({"textures": [f"{MOD}:smoke_{i}" for i in range(frames)]}, f, indent=2)


# ---------------------------------------------------------------------------------------------
#  Logo feuille de cannabis (bouton + boutique)
# ---------------------------------------------------------------------------------------------
def generer_feuille():
    S = 512
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    cx, cy = S / 2, S * 0.60                      # base de la feuille (point d'attache)
    # 7 folioles : angle (depuis la verticale), longueur, largeur
    folioles = [(0, 0.50, 0.060), (-30, 0.44, 0.052), (30, 0.44, 0.052),
                (-62, 0.34, 0.044), (62, 0.34, 0.044), (-95, 0.21, 0.034), (95, 0.21, 0.034)]
    vert_fonce, vert, vert_clair = (22, 112, 46), (46, 168, 70), (110, 214, 112)

    def foliole(angle, longueur, largeur, couleur):
        a = math.radians(angle)
        dx, dy = math.sin(a), -math.cos(a)        # direction
        nx, ny = -dy, dx                           # normale
        L = longueur * S
        pts = []
        n = 40
        for i in range(n + 1):                     # côté gauche, de la base vers la pointe
            t = i / n
            w = largeur * S * math.sin(math.pi * (t ** 0.8)) * (1 - 0.25 * t)
            # bord denté
            w *= 1 + 0.11 * (1 if (i % 4 < 2) else -1) * (t > 0.12)
            pts.append((cx + dx * L * t + nx * w, cy + dy * L * t + ny * w))
        for i in range(n, -1, -1):
            t = i / n
            w = largeur * S * math.sin(math.pi * (t ** 0.8)) * (1 - 0.25 * t)
            w *= 1 + 0.11 * (1 if ((i + 2) % 4 < 2) else -1) * (t > 0.12)
            pts.append((cx + dx * L * t - nx * w, cy + dy * L * t - ny * w))
        dr.polygon(pts, fill=couleur)
        # nervure centrale
        dr.line([(cx, cy), (cx + dx * L * 0.96, cy + dy * L * 0.96)], fill=vert_fonce, width=max(3, S // 120))

    for a, l, w in sorted(folioles, key=lambda f: -abs(f[0])):
        foliole(a, l, w, vert if abs(a) > 20 else vert_clair)
    # nervures
    for a, l, w in folioles:
        foliole(a, l * 0.98, w * 0.55, vert)
    for a, l, w in folioles:
        ar = math.radians(a)
        dr.line([(cx, cy), (cx + math.sin(ar) * l * S * 0.96, cy - math.cos(ar) * l * S * 0.96)],
                fill=vert_fonce, width=max(3, S // 110))
    # tige
    dr.line([(cx, cy), (cx, cy + S * 0.30)], fill=vert_fonce, width=max(8, S // 40))
    dr.line([(cx, cy), (cx, cy + S * 0.30)], fill=(30, 140, 56), width=max(4, S // 90))
    petit = img.resize((64, 64), Image.LANCZOS)
    petit.save(os.path.join(dossier("textures", "gui"), "feuille.png"))


# ---------------------------------------------------------------------------------------------
#  Sons (synthèse) : inspiration, souffle, crépitement
# ---------------------------------------------------------------------------------------------
SR = 44100


def stft_filtre(signal, gain_fn, bloc=1024, pas=256):
    """Applique un gain spectral qui varie dans le temps : gain_fn(t_sec, freqs_hz) -> gains."""
    fenetre = np.hanning(bloc)
    n = len(signal)
    sortie = np.zeros(n + bloc)
    norme = np.zeros(n + bloc)
    freqs = np.fft.rfftfreq(bloc, 1.0 / SR)
    for debut in range(0, n - bloc, pas):
        seg = signal[debut:debut + bloc] * fenetre
        spec = np.fft.rfft(seg) * gain_fn(debut / SR, freqs)
        sortie[debut:debut + bloc] += np.fft.irfft(spec) * fenetre
        norme[debut:debut + bloc] += fenetre ** 2
    norme[norme < 1e-6] = 1
    return (sortie / norme)[:n]


def gaussienne(f, centre, large):
    return np.exp(-0.5 * ((f - centre) / large) ** 2)


def enveloppe(t, attaque, sustain_fin, fin, courbe=1.0):
    e = np.minimum(1.0, t / attaque)
    decl = np.clip((fin - t) / (fin - sustain_fin), 0, 1)
    return e * (decl ** courbe)


def normaliser(x, pic=0.7):
    return x / (np.max(np.abs(x)) + 1e-9) * pic


def son_inspiration():
    dur = 1.4
    t = np.arange(int(SR * dur)) / SR
    bruit = RNG.normal(0, 1, len(t))
    # l'air est aspiré : le souffle monte en fréquence et en intensité, puis retombe vite
    def gain(ts, f):
        c = 900 + 1700 * min(1.0, ts / 1.1)
        return 0.15 * gaussienne(f, c, 700 + 600 * ts) + 0.9 * gaussienne(f, c * 1.4, 1100) + 0.03
    s = stft_filtre(bruit, gain)
    env = enveloppe(t, 0.06, 1.05, dur, 1.4) * (0.35 + 0.65 * np.clip(t / 1.0, 0, 1) ** 1.3)
    s = s * env
    # petit "tsss" de l'air qui passe dans le papier au début
    s[: int(SR * 0.08)] *= np.linspace(0.6, 1.0, int(SR * 0.08))
    return normaliser(s, 0.62)


def son_souffle():
    dur = 2.0
    t = np.arange(int(SR * dur)) / SR
    bruit = RNG.normal(0, 1, len(t))
    # expiration : bruit doux "pfffuuu", plutôt grave, qui s'éteint lentement
    def gain(ts, f):
        c = 1500 - 600 * min(1.0, ts / 1.6)
        return gaussienne(f, c, 900) + 0.35 * gaussienne(f, 350, 250) + 0.02
    s = stft_filtre(bruit, gain)
    env = enveloppe(t, 0.10, 0.2, dur, 1.7)
    env *= 1.0 + 0.10 * np.sin(2 * np.pi * 5.5 * t) * np.clip(t / 0.5, 0, 1)
    s = s * env
    return normaliser(s, 0.66)


def son_crepitement():
    dur = 1.0
    n = int(SR * dur)
    t = np.arange(n) / SR
    s = np.zeros(n)
    # braise : petits claquements irréguliers + léger grésillement
    nb = int(34 * dur)
    for _ in range(nb):
        pos = int(RNG.uniform(0.0, 0.95) * n)
        L = int(RNG.uniform(0.0006, 0.0035) * SR)
        click = RNG.normal(0, 1, L) * np.exp(-np.arange(L) / (L / 4.0))
        s[pos:pos + L] += click * RNG.uniform(0.15, 1.0)
    bruit = RNG.normal(0, 1, n)
    s += 0.05 * stft_filtre(bruit, lambda ts, f: gaussienne(f, 4500, 2500))
    s = stft_filtre(s, lambda ts, f: np.clip(f / 1500.0, 0, 1))
    s *= enveloppe(t, 0.02, 0.7, dur, 1.0)
    return normaliser(s, 0.5)


def ecrire_ogg(nom, signal):
    try:
        import soundfile as sf
    except ImportError:
        print("soundfile manquant : sons non régénérés (pip install soundfile)")
        return False
    d = dossier("sounds")
    sf.write(os.path.join(d, nom + ".ogg"), signal.astype(np.float32), SR, format="OGG", subtype="VORBIS")
    return True


def generer_sons():
    ok = ecrire_ogg("inhale", son_inspiration())
    ok = ecrire_ogg("exhale", son_souffle()) and ok
    ok = ecrire_ogg("crackle", son_crepitement()) and ok
    sons = {
        "inhale": {"sounds": [f"{MOD}:inhale"], "subtitle": f"subtitles.{MOD}.inhale"},
        "exhale": {"sounds": [f"{MOD}:exhale"], "subtitle": f"subtitles.{MOD}.exhale"},
        "crackle": {"sounds": [f"{MOD}:crackle"], "subtitle": f"subtitles.{MOD}.crackle"},
    }
    with open(os.path.join(ASSETS, "sounds.json"), "w", encoding="utf-8") as f:
        json.dump(sons, f, indent=2)
    return ok


if __name__ == "__main__":
    generer_objets()
    generer_fumee()
    generer_feuille()
    generer_sons()
    print("Assets générés dans", ASSETS)
