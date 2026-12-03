"""Synthétise les sons du pigeon (création originale) en .ogg mono.
Usage : python3 generer_sons_pigeon.py <dossier resourcepack>  (nécessite numpy et ffmpeg)"""
import numpy as np, subprocess, sys, os, wave, json, tempfile
racine = sys.argv[1] if len(sys.argv) > 1 else "."
SR = 44100
rng = np.random.default_rng(5)
dossier = f"{racine}/assets/berger/sounds/pigeon"
os.makedirs(dossier, exist_ok=True)

def courbe(points, n):
    xs = np.linspace(0, 1, len(points)); return np.interp(np.linspace(0, 1, n), xs, points)

def passe_bas(x, k=6):
    return np.convolve(x, np.ones(k) / k, mode="same")

from scipy.signal import butter, lfilter

def bande(x, bas, haut, ordre=2):
    b, a = butter(ordre, [bas / (SR / 2), haut / (SR / 2)], btype="band")
    return lfilter(b, a, x)

def roucoule(duree, hauteurs, roulement=24, prof=0.55):
    """Roucoulement : son de gorge grave, voilé, avec le « rrr » et des formants de pigeon."""
    n = int(SR * duree); t = np.arange(n) / SR
    f = courbe(hauteurs, n) * 0.55            # plus grave qu'avant
    phase = 2 * np.pi * np.cumsum(f) / SR
    voix = sum((0.75 ** k) * np.sin(k * phase) for k in range(1, 12))   # son riche en harmoniques
    voix = 0.6 * bande(voix, 180, 520) + 0.35 * bande(voix, 600, 1100) + 0.1 * voix   # formants « ou »
    am = 1 - prof * (0.5 + 0.5 * np.sin(2 * np.pi * roulement * t + 2 * np.sin(2 * np.pi * 3 * t)))
    env = np.minimum(1, t / 0.08) * np.minimum(1, (duree - t) / 0.3) * (0.8 + 0.2 * np.sin(np.pi * t / duree))
    souffle = bande(rng.normal(0, 0.12, n), 300, 1500)
    return (voix * am + souffle) * env

def silence(d): return np.zeros(int(SR * d))

def battements(nb, ecart=0.09):
    morceaux = []
    for _ in range(nb):
        n = int(SR * 0.07); t = np.arange(n) / SR
        coup = bande(rng.normal(0, 1, n), 250, 3500) * np.exp(-t * 45) + 0.5 * bande(rng.normal(0, 1, n), 80, 300) * np.exp(-t * 70)
        morceaux += [coup, silence(ecart - 0.07)]
    return np.concatenate(morceaux)

def cri():
    n = int(SR * 0.22); t = np.arange(n) / SR
    f = courbe([900, 1300, 700], n); ph = 2 * np.pi * np.cumsum(f) / SR
    return (np.sin(ph) + 0.3 * np.sin(2 * ph)) * np.exp(-t * 14) * np.minimum(1, t / 0.01)

def ecrire(nom, x):
    x = x / (np.max(np.abs(x)) + 1e-9) * 0.85
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        chemin = tmp.name
    with wave.open(chemin, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype(np.int16).tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", chemin, "-ac", "1", "-c:a", "libvorbis",
                    "-q:a", "4", f"{dossier}/{nom}.ogg"], check=True)
    os.remove(chemin)

ecrire("roucoule1", np.concatenate([roucoule(0.35, [280, 340]), silence(0.05), roucoule(0.8, [300, 430, 360, 290])]))
ecrire("roucoule2", roucoule(1.0, [260, 380, 410, 300], roulement=28))
ecrire("roucoule3", np.concatenate([roucoule(0.3, [320, 360], prof=0.3), silence(0.08),
                                    roucoule(0.3, [330, 380], prof=0.3), silence(0.08), roucoule(0.7, [300, 420, 280])]))
ecrire("aie", np.concatenate([cri(), battements(3, 0.07) * 0.5]))
ecrire("mort", np.concatenate([cri() * 0.8, silence(0.05), roucoule(0.7, [360, 250, 170], roulement=18)]))
ecrire("envol", battements(6, 0.085))

def froissement(duree=0.35):   # bruit de plumes quand les ailes bougent
    n = int(SR * duree); t = np.arange(n) / SR
    x = bande(rng.normal(0, 1, n), 700, 5000) * np.sin(np.pi * t / duree) ** 2
    return x * (0.7 + 0.3 * np.sin(2 * np.pi * 18 * t))
ecrire("aile1", froissement(0.3)); ecrire("aile2", froissement(0.4))

def sons(*noms): return {"sounds": [f"berger:pigeon/{n}" for n in noms]}
json.dump({"pigeon.roucoule": sons("roucoule1", "roucoule2", "roucoule3"),
           "pigeon.aie": sons("aie"), "pigeon.mort": sons("mort"), "pigeon.envol": sons("envol"), "pigeon.aile": sons("aile1", "aile2")},
          open(f"{racine}/assets/berger/sounds.json", "w"), indent=1)
print("ok")
