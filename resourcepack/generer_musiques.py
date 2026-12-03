"""Synthétise la Cucaracha (mélodie traditionnelle, domaine public, arrangement original)
et le petit air chanté du pigeon (création originale). Usage : python3 generer_musiques.py <resourcepack>"""
import numpy as np, subprocess, sys, os, wave, json, tempfile
racine = sys.argv[1] if len(sys.argv) > 1 else "."
SR = 44100
rng = np.random.default_rng(3)

def hz(nom):
    notes = {"C": 0, "C#": 1, "Db": 1, "D": 2, "Eb": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "Ab": 8, "A": 9, "Bb": 10, "B": 11}
    n, o = nom[:-1], int(nom[-1])
    return 440.0 * 2 ** ((notes[n] + 12 * (o + 1) - 69) / 12)

def env(n, a=0.01, r=0.08, sustain=0.85):
    t = np.arange(n) / SR; d = n / SR
    e = np.minimum(1, t / a) * (sustain + (1 - sustain) * np.exp(-t * 6))
    return e * np.clip((d - t) / r, 0, 1)

def trompette(f, n):
    t = np.arange(n) / SR
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.5 * t) * np.minimum(1, t / 0.15)
    ph = 2 * np.pi * np.cumsum(f * vib) / SR
    x = sum((0.9 ** k) / k * np.sin(k * ph) for k in range(1, 9))
    return x * env(n, 0.02, 0.05)

def guitare(f, n):   # corde pincée (Karplus-Strong)
    p = int(SR / f); buf = rng.uniform(-1, 1, p); out = np.zeros(n)
    for i in range(n):
        out[i] = buf[i % p]; buf[i % p] = 0.996 * 0.5 * (buf[i % p] + buf[(i + 1) % p])
    return out

def basse(f, n):
    t = np.arange(n) / SR; ph = 2 * np.pi * f * t
    return (np.sin(ph) + 0.3 * np.sin(2 * ph)) * env(n, 0.005, 0.05, 0.4)

def maraca(n):
    t = np.arange(n) / SR; x = rng.normal(0, 1, n)
    x = x - np.convolve(x, np.ones(3) / 3, mode="same")   # garde les aigus
    return x * np.exp(-t * 45)

def mixer(piste, debut, son, gain):
    i = int(debut * SR); j = min(len(piste), i + len(son)); piste[i:j] += son[:j - i] * gain

def ecrire(chemin, x):
    x = x / (np.max(np.abs(x)) + 1e-9) * 0.9
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp: w = tmp.name
    with wave.open(w, "wb") as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes((x * 32767).astype(np.int16).tobytes())
    os.makedirs(os.path.dirname(chemin), exist_ok=True)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", w, "-ac", "1", "-c:a", "libvorbis", "-q:a", "5", chemin], check=True)
    os.remove(w)

# ---------------- La Cucaracha (fa majeur) : (note, durée en croches), None = silence
U = 0.19   # durée d'une croche en secondes
A = [("C4",1),("C4",1),("C4",1),("F4",3),("A4",4),(None,2)]
melodie = (A + A + [("F4",2),("F4",1),("E4",1),("E4",1),("D4",1),("D4",1),("C4",6),(None,2)]
           + [("C4",1),("C4",1),("C4",1),("E4",3),("G4",4),(None,2)] * 2
           + [("C5",2),("D5",1),("C5",1),("Bb4",1),("A4",1),("G4",1),("F4",6),(None,2)])
tierce = {"C4":"A3","F4":"C4","A4":"F4","E4":"C4","D4":"Bb3","G4":"E4","C5":"A4","D5":"Bb4","Bb4":"G4"}
total = sum(d for _, d in melodie)
piste = np.zeros(int((total * U + 2) * SR))
pos = 0
for nom, d in melodie:
    if nom:
        n = int(d * U * SR * 0.95)
        mixer(piste, pos * U, trompette(hz(nom), n), 0.55)
        mixer(piste, pos * U, trompette(hz(tierce[nom]), n), 0.35)   # 2e trompette, à la tierce (style mariachi)
    pos += d
# accords : F jusqu'à « caminar », puis C7, puis F à la fin
accords = []
for u in range(0, total, 2):
    accords.append(("F" if u < 24 or u >= 63 else "C7", u))
voix = {"F": (["F3", "A3", "C4"], "F2", "C2"), "C7": (["E3", "G3", "Bb3", "C4"], "C2", "G2")}
for k, (acc, u) in enumerate(accords):
    notes, b1, b2 = voix[acc]
    t0 = u * U
    mixer(piste, t0, basse(hz(b1 if k % 2 == 0 else b2), int(U * SR * 1.8)), 0.5)       # « oum »
    for nn in notes:
        mixer(piste, t0 + U, guitare(hz(nn), int(U * SR * 0.9)), 0.18)                  # « pa »
for u in range(total):
    mixer(piste, u * U, maraca(int(0.08 * SR)), 0.22 if u % 2 == 0 else 0.12)
ecrire(f"{racine}/assets/berger/sounds/musique/cucaracha.ogg", piste)
print("cucaracha :", round(len(piste) / SR, 2), "s")

# ---------------- Petit air sifflé du pigeon (original)
air = [("G5",1),("B5",1),("D6",2),("B5",1),("G5",1),("A5",2),(None,1),("A5",1),("C6",1),("E6",2),("D6",1),("B5",1),("G5",3)]
V = 0.14
p = np.zeros(int((sum(d for _, d in air) * V + 0.5) * SR)); pos = 0
for nom, d in air:
    if nom:
        n = int(d * V * SR * 0.9); t = np.arange(n) / SR
        f = hz(nom) * (1 + 0.012 * np.sin(2 * np.pi * 7 * t))
        ph = 2 * np.pi * np.cumsum(f) / SR
        mixer(p, pos * V, (np.sin(ph) + 0.15 * np.sin(2 * ph)) * env(n, 0.015, 0.04, 0.7), 0.6)
    pos += d
ecrire(f"{racine}/assets/berger/sounds/pigeon/chant.ogg", p)
print("chant :", round(len(p) / SR, 2), "s")

# ---------------- Maracas dans un jukebox : 4 petites fanfares « wah-wah » (une par réplique)
g = np.zeros(int(5.6 * SR))
for k, (n1, n2) in enumerate([("C5", "G5"), ("Bb4", "F5"), ("G4", "D5"), ("C5", "C6")]):
    t0 = k * 1.25
    mixer(g, t0, trompette(hz(n1), int(0.18 * SR)), 0.5)
    mixer(g, t0 + 0.2, trompette(hz(n2), int(0.45 * SR)), 0.6)
    mixer(g, t0, maraca(int(0.08 * SR)), 0.3); mixer(g, t0 + 0.2, maraca(int(0.08 * SR)), 0.3)
ecrire(f"{racine}/assets/berger/sounds/musique/ggez.ogg", g)

# sounds.json : on ajoute nos entrées sans toucher aux autres
fichier = f"{racine}/assets/berger/sounds.json"
d = json.load(open(fichier)) if os.path.exists(fichier) else {}
d["pigeon.chant"] = {"sounds": ["berger:pigeon/chant"]}
d["musique.ggez"] = {"sounds": ["berger:musique/ggez"]}
d["musique.cucaracha"] = {"sounds": [{"name": "berger:musique/cucaracha", "stream": True}]}
json.dump(d, open(fichier, "w"), indent=1)
