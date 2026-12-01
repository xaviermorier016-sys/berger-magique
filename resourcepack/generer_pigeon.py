import random, sys
from PIL import Image
random.seed(7)
im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
def bruit(c, a=7):
    d = random.randint(-a, a)
    return tuple(max(0, min(255, v + d)) for v in c) + (255,)
def rect(x0, y0, x1, y1, c, a=7):
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            im.putpixel((x, y), bruit(c, a))
TETE=(98,106,128); CORPS=(140,148,168); POITRINE=(152,146,166); VENTRE=(165,170,186)
VERT=(72,142,108); VIOLET=(124,86,148); AILE=(178,184,198); BARRE=(48,50,62); BOUT=(78,82,96)
QUEUE=(122,130,150); NOIR=(42,44,54); BEC=(66,66,74); CIRE=(232,230,222); OEIL=(232,112,32); PATTE=(212,86,96)
# tete + dessus de la tete
rect(2,2,9,6,TETE); rect(10,0,21,4,TETE)
for x in (3,6): im.putpixel((x,4),OEIL+(255,))
# bec
rect(11,7,14,9,BEC,3); rect(11,8,14,8,CIRE,3); im.putpixel((12,7),CIRE+(255,))
rect(16,7,19,9,BEC,3)
# corps : dessus/dessous puis les 4 cotes (haut = cou irise)
rect(5,8,7,10,VERT,5); rect(8,8,10,10,VENTRE)
rect(2,13,13,16,CORPS); rect(5,13,7,16,POITRINE)
rect(2,11,13,11,VERT,6); rect(2,12,13,12,VIOLET,6)
# ailes : gris clair, deux barres noires, bout fonce
rect(19,8,26,15,AILE); rect(22,8,24,10,AILE)
for y,c in ((12,BARRE),(14,BARRE),(15,BOUT)):
    rect(19,y,26,y,c,4)
# queue : bande sombre au bout
rect(22,1,29,4,QUEUE); rect(22,5,29,5,NOIR,3)
# pattes
rect(14,18,17,20,PATTE,4)
# plumet de perroquet (x2-9,y22-26) laisse transparent : un pigeon n'a pas de crete
im.save(sys.argv[1])
im.resize((512,512),Image.NEAREST).save("pigeon_apercu.png")
