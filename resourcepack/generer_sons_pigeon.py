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

def roucoule(duree, hauteurs, roulement=24, prof=0.55):
    n = int(SR * duree); t = np.arange(n) / SR
    f = courbe(hauteurs, n); phase = 2 * np.pi * np.cumsum(f) / SR
    voix = np.sin(phase) + 0.45 * np.sin(2 * phase) + 0.18 * np.sin(3 * phase)
    am = 1 - prof * (0.5 + 0.5 * np.sin(2 * np.pi * roulement * t))           # le « rrr » de gorge
    env = np.minimum(1, t / 0.06) * np.minimum(1, (duree - t) / 0.25)
    souffle = passe_bas(rng.normal(0, 0.05, n), 20)
    return passe_bas((voix * am + souffle) * env, 4)

def silence(d): return np.zeros(int(SR * d))

def battements(nb, ecart=0.09):
    morceaux = []
    for _ in range(nb):
        n = int(SR * 0.06); t = np.arange(n) / SR
        morceaux += [passe_bas(rng.normal(0, 1, n), 9) * np.exp(-t * 60), silence(ecart - 0.06)]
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

def sons(*noms): return {"sounds": [f"berger:pigeon/{n}" for n in noms]}
json.dump({"pigeon.roucoule": sons("roucoule1", "roucoule2", "roucoule3"),
           "pigeon.aie": sons("aie"), "pigeon.mort": sons("mort"), "pigeon.envol": sons("envol")},
          open(f"{racine}/assets/berger/sounds.json", "w"), indent=1)
print("ok")
