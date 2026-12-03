"""Génère le modèle 3D (objet) et la texture du pigeon. Création originale.
Usage : python3 generer_pigeon.py <dossier resourcepack>"""
import json, random, sys, os
from PIL import Image

racine = sys.argv[1] if len(sys.argv) > 1 else "."
random.seed(11)
T = Image.new("RGBA", (32, 32), (0, 0, 0, 0))

def bruit(c, a=7):
    d = random.randint(-a, a)
    return tuple(max(0, min(255, v + d)) for v in c) + (255,)

def zone(x0, y0, x1, y1, c, a=7):
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            T.putpixel((x, y), bruit(c, a))

CORPS = (138, 146, 166); TETE = (96, 104, 126); POITRINE = (158, 150, 170)
VERT = (70, 142, 108); VIOLET = (126, 84, 150); AILE = (178, 184, 198)
BARRE = (46, 48, 60); BOUT = (82, 86, 100); NOIR = (44, 46, 56)
BEC = (60, 60, 68); CIRE = (230, 228, 220); OEIL = (236, 112, 30); PATTE = (214, 86, 96)

zone(0, 0, 7, 7, CORPS)                 # A corps
zone(8, 0, 15, 7, TETE)                 # B tête
for y in range(8):                      # C cou irisé : vert en haut, violet en bas
    for x in range(16, 24):
        T.putpixel((x, y), bruit(VERT if y < 4 else VIOLET, 8))
zone(24, 0, 31, 7, POITRINE)            # E poitrine / ventre
zone(0, 8, 15, 15, AILE)                # D aile
zone(5, 8, 6, 15, BARRE, 3); zone(9, 8, 10, 15, BARRE, 3); zone(13, 8, 15, 15, BOUT, 4)
zone(16, 8, 19, 11, BEC, 3)             # F bec
zone(20, 8, 23, 11, CIRE, 3)            # cire blanche
zone(24, 8, 27, 11, PATTE, 4)           # G pattes
zone(0, 16, 7, 23, TETE)                # H côté de la tête avec l'oeil
zone(1, 18, 2, 19, OEIL, 0); T.putpixel((1, 18), (20, 20, 24, 255))
zone(8, 16, 15, 23, CORPS)              # I queue, bande sombre au bout
zone(8, 21, 15, 23, NOIR, 3)

os.makedirs(f"{racine}/assets/berger/textures/item", exist_ok=True)
T.save(f"{racine}/assets/berger/textures/item/pigeon.png")

A = [0, 0, 4, 4]; B = [4, 0, 8, 4]; C = [8, 0, 12, 4]; E = [12, 0, 16, 4]
D = [0, 4, 8, 8]; Dm = [8, 4, 0, 8]; F = [8, 4, 10, 6]; CI = [10, 4, 12, 6]; G = [12, 4, 14, 6]
H = [0, 8, 4, 12]; Hm = [4, 8, 0, 12]; I = [4, 8, 8, 12]; Ibord = [4, 8, 8, 9]; Ibout = [4, 11, 8, 12]

def bloc(nom, de, a, n, s, o, e, haut, bas):
    f = {"north": n, "south": s, "west": o, "east": e, "up": haut, "down": bas}
    return {"name": nom, "from": de, "to": a,
            "faces": {k: {"uv": v, "texture": "#0"} for k, v in f.items()}}

# Le pigeon regarde vers le nord (-Z). Pieds en y = 0.
POINTE = [6.5, 4, 8, 8]   # bout sombre de l'aile
elements = [
    bloc("patte_g", [6.6, 0, 8], [7.4, 3, 8.8], G, G, G, G, G, G),
    bloc("patte_d", [8.6, 0, 8], [9.4, 3, 8.8], G, G, G, G, G, G),
    bloc("doigts_g", [6.5, 0, 6.8], [7.5, 0.4, 8.2], G, G, G, G, G, G),
    bloc("doigts_d", [8.5, 0, 6.8], [9.5, 0.4, 8.2], G, G, G, G, G, G),
    bloc("corps", [5.5, 2.5, 5], [10.5, 7, 12], E, A, A, A, A, E),
    bloc("ventre", [6, 2.8, 4.2], [10, 6.4, 5.2], E, E, E, E, E, E),
    bloc("dos", [6, 6.8, 6], [10, 7.4, 11.5], A, A, A, A, A, A),
    bloc("cou", [6, 5, 3.6], [10, 9.6, 7], C, C, C, C, C, E),
    bloc("tete", [6.5, 8.3, 2.4], [9.5, 11.4, 5.6], B, B, H, Hm, B, B),
    bloc("crane", [7, 11.3, 2.9], [9, 11.8, 5.1], B, B, B, B, B, B),
    bloc("bec", [7.5, 9.2, 1], [8.5, 9.9, 2.6], F, F, F, F, F, F),
    bloc("bout_bec", [7.6, 9.0, 0.6], [8.4, 9.6, 1.1], F, F, F, F, F, F),
    bloc("cire", [7.5, 9.9, 1.8], [8.5, 10.2, 2.6], CI, CI, CI, CI, CI, CI),
    bloc("aile_g", [5, 3.6, 5.5], [5.6, 6.9, 12.8], A, A, D, D, A, A),
    bloc("pointe_g", [5.1, 3.8, 12.8], [5.6, 5.2, 14.5], POINTE, POINTE, POINTE, POINTE, POINTE, POINTE),
    bloc("aile_d", [10.4, 3.6, 5.5], [11, 6.9, 12.8], A, A, Dm, Dm, A, A),
    bloc("pointe_d", [10.4, 3.8, 12.8], [10.9, 5.2, 14.5], POINTE, POINTE, POINTE, POINTE, POINTE, POINTE),
    bloc("queue", [6.5, 3.8, 11.5], [9.5, 4.8, 15.5], A, Ibout, Ibord, Ibord, I, I),
    bloc("eventail", [6.2, 3.9, 14.5], [9.8, 4.6, 16], Ibout, Ibout, Ibout, Ibout, Ibout, Ibout),
]
modele = {
    "textures": {"0": "berger:item/pigeon", "particle": "berger:item/pigeon"},
    "elements": elements,
    "display": {"gui": {"rotation": [20, 135, 0], "translation": [0, 1, 0], "scale": [1, 1, 1]},
                "ground": {"translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]}}
}
json.dump(modele, open(f"{racine}/assets/berger/models/item/pigeon.json", "w"), indent=1)
json.dump({"model": {"type": "minecraft:model", "model": "berger:item/pigeon"}},
          open(f"{racine}/assets/berger/items/pigeon.json", "w"), indent=1)

# Modèle en cinq morceaux pour l'animation : corps, tête, pattes et les deux ailes
TETE = {"tete", "crane", "bec", "bout_bec", "cire"}
PATTES = {"patte_g", "patte_d", "doigts_g", "doigts_d"}
AILE_G = {"aile_g", "pointe_g"}; AILE_D = {"aile_d", "pointe_d"}
for partie, garder in (("pigeon_corps", lambda n: n not in TETE | PATTES | AILE_G | AILE_D),
                       ("pigeon_tete", lambda n: n in TETE), ("pigeon_pattes", lambda n: n in PATTES),
                       ("pigeon_aile_g", lambda n: n in AILE_G), ("pigeon_aile_d", lambda n: n in AILE_D)):
    m = dict(modele); m["elements"] = [e for e in elements if garder(e["name"])]; m.pop("display")
    json.dump(m, open(f"{racine}/assets/berger/models/item/{partie}.json", "w"), indent=1)
    json.dump({"model": {"type": "minecraft:model", "model": f"berger:item/{partie}"}},
              open(f"{racine}/assets/berger/items/{partie}.json", "w"), indent=1)
print("ok")
