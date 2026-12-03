package fr.pote.berger;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Jukebox;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityEnterLoveModeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Pigeons : un mob à part, avec son propre modèle 3D (pack de ressources).
 * Le « corps » est une poule invisible et silencieuse (marche, dégâts, attirance par les graines) ;
 * le pigeon visible est fait de deux objets affichés qui la chevauchent : le corps et la tête.
 * - Une graine = apprivoisé, et il danse ; apprivoisé, il suit son maître
 * - Danse quand un jukebox joue à côté
 * - Se perche sur les barrières (posé sur le haut du poteau)
 * - Marche en avançant la tête comme un vrai pigeon, roucoule, chante de temps en temps
 * - Emotes au hasard : se lever sur ses pattes, s'allonger, le griddy
 */
public class Pigeons implements Listener {

    private static final Set<Material> GRAINES = Set.of(Material.WHEAT_SEEDS, Material.MELON_SEEDS,
            Material.PUMPKIN_SEEDS, Material.BEETROOT_SEEDS, Material.TORCHFLOWER_SEEDS, Material.PITCHER_POD);
    private static final NamespacedKey MODELE_CORPS = new NamespacedKey("berger", "pigeon_corps");
    private static final NamespacedKey MODELE_TETE = new NamespacedKey("berger", "pigeon_tete");
    private static final NamespacedKey MODELE_PATTES = new NamespacedKey("berger", "pigeon_pattes");
    private static final byte PARTIE_CORPS = 2;
    private static final byte PARTIE_TETE = 3;
    private static final byte PARTIE_PATTES = 4;
    private static final byte PARTIE_AILE_G = 5;
    private static final byte PARTIE_AILE_D = 6;
    private static final NamespacedKey[] MODELES = {MODELE_CORPS, MODELE_TETE, MODELE_PATTES,
            new NamespacedKey("berger", "pigeon_aile_g"), new NamespacedKey("berger", "pigeon_aile_d")};
    // épaules : les ailes battent autour de ces points
    private static final Vector3f EPAULE_G = new Vector3f(-(5.3f / 16f - 0.5f), 6.6f / 16f - 0.5f, -(6f / 16f - 0.5f));
    private static final Vector3f EPAULE_D = new Vector3f(-(10.7f / 16f - 0.5f), 6.6f / 16f - 0.5f, -(6f / 16f - 0.5f));
    private static final float HAUTEUR_PATTES = 3f / 16f;
    // la hanche (haut des pattes) : le corps pivote autour d'elle quand il se lève sur ses pattes
    private static final Vector3f HANCHE = new Vector3f(0, 2.5f / 16f - 0.5f, -(8.5f / 16f - 0.5f));

    // Boîtes du modèle (en 16es de bloc), pour poser le pigeon pile sur le sol quelle que soit sa pose
    private static final float[][] BOITES = {
            {6.5f, 0, 6.8f, 9.5f, 3, 8.8f}, {5.5f, 2.5f, 4.2f, 10.5f, 7.4f, 12}, {6, 5, 3.6f, 10, 9.6f, 7},
            {6.5f, 8.3f, 2.4f, 9.5f, 11.8f, 5.6f}, {7.5f, 9, 0.6f, 8.5f, 10.2f, 2.6f},
            {5, 3.6f, 5.5f, 11, 6.9f, 14.5f}, {6.2f, 3.8f, 11.5f, 9.8f, 4.8f, 16}};
    private static final List<Vector3f> COINS = new ArrayList<>();
    static {
        for (float[] b : BOITES) {
            for (int i = 0; i < 8; i++) {
                float x = (i & 1) == 0 ? b[0] : b[3], y = (i & 2) == 0 ? b[1] : b[4], z = (i & 4) == 0 ? b[2] : b[5];
                // l'objet affiché est tourné d'un demi-tour : le bec (nord du modèle) regarde devant
                COINS.add(new Vector3f(-(x / 16f - 0.5f), y / 16f - 0.5f, -(z / 16f - 0.5f)));
            }
        }
    }

    /**
     * Une pose du pigeon : tangage (+ = bec en l'air), lacet, roulis en degrés ; décalages en blocs.
     * articule = les pattes restent droites au sol et le corps pivote sur la hanche ;
     * sinon tout le pigeon tourne d'un bloc (pour s'allonger).
     * jambes = longueur des pattes (1 = normal) ; ailes = ouverture des ailes en degrés.
     */
    private record Pose(float tangage, float lacet, float roulis, float dy, float teteAvant, float teteHaut,
                        boolean articule, float jambes, float ailes, float ailesAvant, float ailesHaut) {
        Pose(float tangage, float lacet, float roulis, float dy, float teteAvant, float teteHaut) {
            this(tangage, lacet, roulis, dy, teteAvant, teteHaut, true, 1, 0, 0, 0);
        }
        Pose(float tangage, float lacet, float roulis, float dy, float teteAvant, float teteHaut, boolean articule) {
            this(tangage, lacet, roulis, dy, teteAvant, teteHaut, articule, 1, 0, 0, 0);
        }
        Pose(float tangage, float lacet, float roulis, float dy, float teteAvant, float teteHaut,
             boolean articule, float jambes, float ailes) {
            this(tangage, lacet, roulis, dy, teteAvant, teteHaut, articule, jambes, ailes, 0, 0);
        }
    }
    private record Image(Pose pose, int ticks, int fondu) {}
    private record Vol(Location depart, Location arrivee, int duree, int[] avance) {}
    private record Emote(List<Image> images, int[] index, long[] finImage) {}

    private static final Pose REPOS = new Pose(0, 0, 0, 0, 0, 0);

    private final JavaPlugin plugin;
    private final NamespacedKey clePigeon;
    private final NamespacedKey cleModele;
    private final NamespacedKey cleProprio;

    private final Map<UUID, Chicken> corps = new HashMap<>();
    // les 5 morceaux du modèle : corps, tête, pattes, aile gauche, aile droite (index = partie - 2)
    private final Map<UUID, ItemDisplay[]> parties = new HashMap<>();
    private final Map<UUID, Long> danseJusqua = new HashMap<>();   // il danse le logobi
    private final Map<UUID, Long> geantJusqua = new HashMap<>();   // pattes allongées (après une graine)
    private final Map<UUID, Long> danseDebut = new HashMap<>();
    private final Map<UUID, TextDisplay> bullesDanse = new HashMap<>();
    private final Map<UUID, Long> percheJusqua = new HashMap<>();
    private final Map<UUID, Vol> vols = new HashMap<>();
    private final Map<UUID, Emote> emotes = new HashMap<>();
    private final Map<UUID, Location> dernierePosition = new HashMap<>();
    private final Map<UUID, Pose> poseActuelle = new HashMap<>();
    private long tick = 0;

    public Pigeons(JavaPlugin plugin) {
        this.plugin = plugin;
        this.clePigeon = new NamespacedKey(plugin, "pigeon");
        this.cleModele = new NamespacedKey(plugin, "pigeon_modele");
        this.cleProprio = new NamespacedKey(plugin, "pigeon_proprio");
    }

    public void demarrer() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (World monde : plugin.getServer().getWorlds()) {
            for (Entity entite : monde.getEntities()) prendreEnCharge(entite);
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::chaqueTick, 1L, 1L);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::chaqueSeconde, 20L, 20L);
        long ticksApparition = 20L * Math.max(10, cfgInt("pigeons-intervalle-secondes", 60));
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::apparitions, ticksApparition, ticksApparition);
    }

    // ------------------------------------------------------------------ outils

    private int cfgInt(String cle, int def) { return plugin.getConfig().getInt(cle, def); }
    private double cfgDouble(String cle, double def) { return plugin.getConfig().getDouble(cle, def); }
    private boolean cfgBool(String cle, boolean def) { return plugin.getConfig().getBoolean(cle, def); }

    private Component texte(String brut) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(brut == null ? "" : brut);
    }

    public boolean estPigeon(Entity e) {
        return e instanceof Chicken && e.getPersistentDataContainer().has(clePigeon, PersistentDataType.BYTE);
    }

    private boolean estModele(Entity e) {
        return e instanceof ItemDisplay && e.getPersistentDataContainer().has(cleModele, PersistentDataType.BYTE);
    }

    private byte partie(Entity e) {
        Byte b = e.getPersistentDataContainer().get(cleModele, PersistentDataType.BYTE);
        return b == null ? 0 : b;
    }

    private boolean estApprivoise(Chicken c) {
        return c.getPersistentDataContainer().has(cleProprio, PersistentDataType.STRING);
    }

    private Player proprio(Chicken c) {
        String id = c.getPersistentDataContainer().get(cleProprio, PersistentDataType.STRING);
        if (id == null) return null;
        try {
            return plugin.getServer().getPlayer(UUID.fromString(id));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void son(Chicken poule, String nom, float volume) {
        float hauteur = 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f;
        jouer(poule, "berger:pigeon." + nom, SoundCategory.NEUTRAL, volume, hauteur);
    }

    // La poule est silencieuse (setSilent), et le jeu coupe les sons attachés à une entité silencieuse :
    // on attache donc le son au modèle affiché, qui suit le pigeon.
    private void jouer(Chicken poule, String son, SoundCategory categorie, float volume, float hauteur) {
        ItemDisplay[] liste = parties.get(poule.getUniqueId());
        Entity source = liste != null && liste[0] != null && liste[0].isValid() ? liste[0] : null;
        if (source != null) poule.getWorld().playSound(source, son, categorie, volume, hauteur);
        else poule.getWorld().playSound(poule.getLocation(), son, categorie, volume, hauteur);
    }

    // ------------------------------------------------------------------ création du pigeon et de son modèle

    public Chicken creerPigeon(Location lieu) {
        Chicken poule = lieu.getWorld().spawn(lieu, Chicken.class, c -> {
            c.setInvisible(true);
            c.setSilent(true);
            c.setAdult();
            c.setAgeLock(true);
            c.customName(texte(plugin.getConfig().getString("pigeons-nom", "Pigeon")));
            c.setCustomNameVisible(false);
            c.getPersistentDataContainer().set(clePigeon, PersistentDataType.BYTE, (byte) 1);
        });
        corps.put(poule.getUniqueId(), poule);
        refaireModele(poule);
        return poule;
    }

    private ItemDisplay creerPartie(Chicken poule, NamespacedKey modele, byte partie) {
        ItemStack objet = new ItemStack(Material.FEATHER);
        ItemMeta meta = objet.getItemMeta();
        meta.setItemModel(modele);
        objet.setItemMeta(meta);
        ItemDisplay d = poule.getWorld().spawn(poule.getLocation(), ItemDisplay.class, x -> {
            x.setItemStack(objet);
            x.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            x.setTransformation(transformation(REPOS, partie, echelleCorps(poule)));
            x.setTeleportDuration(2);
            x.setRotation(poule.getBodyYaw(), 0);
            if (partie == PARTIE_CORPS) {
                x.setShadowRadius(0.25f);
                x.setShadowStrength(0.6f);
            }
            x.getPersistentDataContainer().set(cleModele, PersistentDataType.BYTE, partie);
        });
        poule.addPassenger(d);
        return d;
    }

    // (Re)crée les morceaux du modèle (remplace aussi les anciens modèles)
    private void refaireModele(Chicken poule) {
        for (Entity passager : poule.getPassengers()) if (estModele(passager)) passager.remove();
        UUID id = poule.getUniqueId();
        ItemDisplay[] liste = new ItemDisplay[MODELES.length];
        for (int i = 0; i < MODELES.length; i++) liste[i] = creerPartie(poule, MODELES[i], (byte) (i + 2));
        parties.put(id, liste);
        poseActuelle.remove(id);
    }

    private boolean modeleComplet(Chicken poule) {
        ItemDisplay[] liste = parties.get(poule.getUniqueId());
        if (liste == null) return false;
        for (ItemDisplay d : liste) if (d == null || !d.isValid()) return false;
        return true;
    }

    private void prendreEnCharge(Entity entite) {
        if (estPigeon(entite)) {
            Chicken poule = (Chicken) entite;
            UUID id = poule.getUniqueId();
            corps.put(id, poule);
            ItemDisplay[] liste = new ItemDisplay[MODELES.length];
            for (Entity passager : poule.getPassengers()) {
                if (!estModele(passager)) continue;
                int i = partie(passager) - 2;
                if (i >= 0 && i < liste.length) liste[i] = (ItemDisplay) passager;
            }
            parties.put(id, liste);
            if (!modeleComplet(poule)) refaireModele(poule);
            if (!poule.hasAI()) liberer(poule);   // perché/emote interrompu par un déchargement
        } else if (entite instanceof Parrot p && p.getPersistentDataContainer().has(clePigeon, PersistentDataType.BYTE)) {
            p.remove(); // anciens pigeons-perroquets : remplacés par le nouveau mob
        }
    }

    private void retirer(Chicken poule) {
        for (Entity passager : poule.getPassengers()) if (estModele(passager) || passager instanceof TextDisplay) passager.remove();
        UUID id = poule.getUniqueId();
        poule.remove();
        oublier(id);
    }

    private void oublier(UUID id) {
        corps.remove(id);
        parties.remove(id);
        danseJusqua.remove(id);
        geantJusqua.remove(id);
        danseDebut.remove(id);
        TextDisplay bulle = bullesDanse.remove(id);
        if (bulle != null) bulle.remove();
        percheJusqua.remove(id);
        vols.remove(id);
        emotes.remove(id);
        dernierePosition.remove(id);
        poseActuelle.remove(id);
    }

    // Rend l'IA au pigeon ; s'il était posé sur un poteau, on le remet au-dessus de la barrière
    private void liberer(Chicken poule) {
        Block dessous = poule.getLocation().subtract(0, 0.5, 0).getBlock();
        if (Tag.FENCES.isTagged(dessous.getType()) || Tag.WALLS.isTagged(dessous.getType())) {
            Location l = poule.getLocation();
            l.setY(dessous.getY() + 1.5);
            poule.teleport(l);
        }
        poule.setAI(true);
    }

    // ------------------------------------------------------------------ poses et animation

    // taille de la poule (son hitbox) : petite normalement, grande quand il a les pattes allongées
    private float echelleCorps(Chicken poule) {
        var attr = poule.getAttribute(Attribute.SCALE);
        return attr == null ? 1f : (float) attr.getBaseValue();
    }

    private void majHitbox(Chicken poule) {
        var attr = poule.getAttribute(Attribute.SCALE);
        if (attr == null) return;
        boolean geant = geantJusqua.containsKey(poule.getUniqueId());
        double voulu = geant ? cfgDouble("pigeons-hitbox-geant", 1.6) : cfgDouble("pigeons-hitbox", 0.6);
        if (Math.abs(attr.getBaseValue() - voulu) > 0.001) {
            attr.setBaseValue(voulu);
            poseActuelle.remove(poule.getUniqueId());   // on recale le modèle sur la nouvelle taille
        }
    }

    private Transformation transformation(Pose p, byte partie, float echelleEntite) {
        float taille = (float) cfgDouble("pigeons-modele-taille", 1.0);
        // le modèle est posé sur la poule à 0,7 bloc x sa taille : on compense pour garder les pieds au sol
        float hauteur = (float) cfgDouble("pigeons-modele-hauteur", -0.2) + 0.7f * (1f - echelleEntite);
        float correction = (float) Math.toRadians(cfgDouble("pigeons-modele-rotation", 0));
        Quaternionf lacet = new Quaternionf().rotateY((float) Math.toRadians(p.lacet()));
        Quaternionf q = new Quaternionf(lacet)
                .rotateX((float) Math.toRadians(-p.tangage()))
                .rotateZ((float) Math.toRadians(p.roulis()))
                .rotateY(correction);
        Vector3f echelle = new Vector3f(taille, taille, taille);
        Vector3f tCorps;
        if (!p.articule()) {
            // tout d'un bloc, posé pile sur le sol
            float minY = Float.MAX_VALUE;
            for (Vector3f coin : COINS) minY = Math.min(minY, q.transform(new Vector3f(coin).mul(taille)).y);
            tCorps = new Vector3f(0, (hauteur - 0.5f) - minY + p.dy(), 0.1f);
            if (partie == PARTIE_PATTES) return new Transformation(tCorps, q, echelle, new Quaternionf());
        } else {
            // pattes droites au sol (et plus ou moins longues), le corps pivote sur la hanche
            Quaternionf qPattes = new Quaternionf(lacet).rotateY(correction);
            float jambes = Math.max(0.2f, p.jambes());
            Vector3f base = new Vector3f(0, hauteur - 0.5f + 0.5f * taille + p.dy(), 0.1f);
            if (partie == PARTIE_PATTES) {
                Vector3f tP = new Vector3f(base).add(0, 0.5f * taille * (jambes - 1), 0);
                return new Transformation(tP, qPattes, new Vector3f(taille, taille * jambes, taille), new Quaternionf());
            }
            Vector3f hanche = new Vector3f(HANCHE).mul(taille);
            tCorps = new Vector3f(base).add(0, (jambes - 1) * HAUTEUR_PATTES * taille, 0)
                    .add(qPattes.transform(new Vector3f(hanche))).sub(q.transform(new Vector3f(hanche)));
        }
        if (partie == PARTIE_TETE) {
            Vector3f t = new Vector3f(tCorps).add(q.transform(new Vector3f(0, p.teteHaut(), p.teteAvant()).mul(taille)));
            return new Transformation(t, q, echelle, new Quaternionf());
        }
        if (partie == PARTIE_AILE_G || partie == PARTIE_AILE_D) {
            boolean gauche = partie == PARTIE_AILE_G;
            float signe = gauche ? 1f : -1f;
            // ailesAvant : l'aile part vers l'avant (et se croise avec l'autre) ; ailesHaut : elle monte ; ailes : elle s'ouvre
            Quaternionf qAile = new Quaternionf(q)
                    .rotateY((float) Math.toRadians(signe * p.ailesAvant()))
                    .rotateX((float) Math.toRadians(p.ailesHaut()))
                    .rotateZ((float) Math.toRadians(signe * p.ailes()));
            Vector3f epaule = new Vector3f(gauche ? EPAULE_G : EPAULE_D).mul(taille);
            Vector3f t = new Vector3f(tCorps).add(q.transform(new Vector3f(epaule))).sub(qAile.transform(new Vector3f(epaule)));
            return new Transformation(t, qAile, echelle, new Quaternionf());
        }
        return new Transformation(tCorps, q, echelle, new Quaternionf());
    }

    private void appliquerPose(Chicken poule, Pose pose, int fondu) {
        UUID id = poule.getUniqueId();
        if (pose.equals(poseActuelle.get(id))) return;
        poseActuelle.put(id, pose);
        ItemDisplay[] liste = parties.get(id);
        if (liste == null) return;
        float echelle = echelleCorps(poule);
        for (int i = 0; i < liste.length; i++) {
            ItemDisplay d = liste[i];
            if (d == null || !d.isValid()) continue;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(fondu);
            d.setTransformation(transformation(pose, (byte) (i + 2), echelle));
        }
    }

    private List<Image> emotePicorer() {
        List<Image> l = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            l.add(new Image(new Pose(-32, 0, 0, 0, 0.04f, -0.03f), 3, 3));
            l.add(new Image(new Pose(-5, 0, 0, 0, 0, 0), 3, 3));
        }
        l.add(new Image(REPOS, 3, 3));
        return l;
    }

    private List<Image> emoteDebout() {
        List<Image> l = new ArrayList<>();
        l.add(new Image(new Pose(38, 0, 0, 0.03f, 0, 0), 8, 8));             // il se lève sur ses pattes
        for (int i = 0; i < 2; i++) {
            l.add(new Image(new Pose(38, 18, 0, 0.03f, 0, 0), 14, 6));
            l.add(new Image(new Pose(38, -18, 0, 0.03f, 0, 0), 14, 6));
        }
        l.add(new Image(new Pose(38, 0, 0, 0.03f, 0, 0), 8, 6));
        l.add(new Image(REPOS, 8, 8));
        return l;
    }

    private List<Image> emoteAllonge() {
        List<Image> l = new ArrayList<>();
        l.add(new Image(new Pose(0, 0, 80, 0, 0, 0, false), 12, 12));        // il s'allonge sur le côté
        l.add(new Image(new Pose(0, 0, 80, 0, 0, 0, false), 60, 1));
        l.add(new Image(REPOS, 10, 10));
        return l;
    }

    private List<Image> emoteGriddy() {
        List<Image> l = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            l.add(new Image(new Pose(8, 22, 0, 0.1f, 0.04f, 0), 3, 3));
            l.add(new Image(new Pose(-4, 0, 0, 0, -0.01f, 0), 3, 3));
            l.add(new Image(new Pose(8, -22, 0, 0.1f, 0.04f, 0), 3, 3));
            l.add(new Image(new Pose(-4, 0, 0, 0, -0.01f, 0), 3, 3));
        }
        l.add(new Image(REPOS, 5, 5));
        return l;
    }

    private List<Image> emoteChant() {
        List<Image> l = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            l.add(new Image(new Pose(12, 0, 0, 0, 0.02f, 0.03f), 4, 3));
            l.add(new Image(new Pose(6, 0, 0, 0, 0, 0), 4, 3));
        }
        l.add(new Image(REPOS, 4, 4));
        return l;
    }

    private void lancerEmote(Chicken poule, List<Image> images) {
        poule.getPathfinder().stopPathfinding();
        poule.setAI(false);   // il ne glisse pas pendant l'emote
        emotes.put(poule.getUniqueId(), new Emote(images, new int[]{-1}, new long[]{0}));
    }

    private void finirEmote(Chicken poule) {
        if (emotes.remove(poule.getUniqueId()) != null && !percheJusqua.containsKey(poule.getUniqueId())) {
            poule.setAI(true);
        }
    }

    private void chanter(Chicken poule) {
        lancerEmote(poule, emoteChant());
        jouer(poule, "berger:pigeon.chant", SoundCategory.NEUTRAL, 1f, 1f);
        List<String> paroles = plugin.getConfig().getStringList("pigeons-paroles");
        if (paroles.isEmpty()) return;
        String ligne = paroles.get(ThreadLocalRandom.current().nextInt(paroles.size()));
        TextDisplay bulle = poule.getWorld().spawn(poule.getLocation(), TextDisplay.class, b -> {
            b.text(texte(ligne));
            b.setBillboard(Display.Billboard.CENTER);
            b.setPersistent(false);
            b.setTransformation(new Transformation(new Vector3f(0, 0.55f, 0), new Quaternionf(),
                    new Vector3f(0.6f, 0.6f, 0.6f), new Quaternionf()));
        });
        poule.addPassenger(bulle);
        plugin.getServer().getScheduler().runTaskLater(plugin, bulle::remove, 70L);
    }

    // ------------------------------------------------------------------ chargement / déchargement

    @EventHandler
    public void onChargement(EntitiesLoadEvent e) {
        List<Entity> liste = new ArrayList<>(e.getEntities());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (Entity entite : liste) {
                if (!entite.isValid()) continue;
                prendreEnCharge(entite);
                if (estModele(entite) && entite.getVehicle() == null) entite.remove();   // modèle orphelin
            }
        });
    }

    @EventHandler
    public void onDechargement(EntitiesUnloadEvent e) {
        for (Entity entite : e.getEntities()) {
            if (estPigeon(entite)) oublier(entite.getUniqueId());
        }
    }

    // Pour un op : /summon chicken ~ ~ ~ {Tags:["pigeon"]} -> la poule devient un pigeon
    @EventHandler
    public void onApparitionCommande(CreatureSpawnEvent e) {
        if (!(e.getEntity() instanceof Chicken poule) || estPigeon(poule)) return;
        if (!poule.getScoreboardTags().contains("pigeon")) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!poule.isValid()) return;
            Location lieu = poule.getLocation();
            poule.remove();
            creerPigeon(lieu);
        });
    }

    // ------------------------------------------------------------------ boucles

    private void chaqueTick() {
        tick++;
        Iterator<Map.Entry<UUID, Chicken>> it = corps.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Chicken> entree = it.next();
            UUID id = entree.getKey();
            Chicken poule = entree.getValue();
            if (!poule.isValid()) {
                it.remove();
                continue;
            }
            Vol vol = vols.get(id);
            if (vol != null) avancerVol(poule, vol);

            float lacet = poule.getBodyYaw();
            ItemDisplay[] liste = parties.get(id);
            if (liste != null) {
                for (ItemDisplay d : liste) {
                    if (d != null && d.isValid() && Math.abs(d.getYaw() - lacet) > 0.5f) d.setRotation(lacet, 0);
                }
            }
            animer(poule);
        }
    }

    private void animer(Chicken poule) {
        UUID id = poule.getUniqueId();
        Location maintenant = poule.getLocation();
        Location avant = dernierePosition.put(id, maintenant);

        Emote emote = emotes.get(id);
        if (emote != null) {
            if (tick >= emote.finImage()[0]) {
                int i = ++emote.index()[0];
                if (i >= emote.images().size()) {
                    finirEmote(poule);
                } else {
                    Image image = emote.images().get(i);
                    emote.finImage()[0] = tick + image.ticks();
                    appliquerPose(poule, image.pose(), image.fondu());
                }
            }
            return;
        }
        Long finGeant = geantJusqua.get(id);
        if (finGeant != null && tick >= finGeant) {
            geantJusqua.remove(id);
            majHitbox(poule);
        }
        float jambes = geantJusqua.containsKey(id) ? (float) cfgDouble("pigeons-jambes-geant", 4.0) : 1f;

        // vol (vers un perchoir) ou chute : il bat des ailes, penché vers l'avant
        if (vols.containsKey(id) || (!poule.isOnGround() && poule.hasAI() && poule.getVelocity().getY() < -0.08)) {
            boolean ailesHautes = (tick / 2) % 2 == 0;
            appliquerPose(poule, new Pose(-15, 0, 0, 0, 0.02f, 0, true, jambes, ailesHautes ? 75 : 8), 2);
            return;
        }

        // le logobi : les épaules (les ailes) qui bougent en rythme, la tête qui pique
        Long finDanse = danseJusqua.get(id);
        if (finDanse != null && tick < finDanse) {
            // le logobi : toutes les 9 ticks (un temps de la musique), les ailes se croisent sous le bec,
            // reviennent, montent jusqu'aux yeux, reviennent... ; le corps balance en rythme
            long debut = danseDebut.getOrDefault(id, tick);
            long temps = (tick - debut) / 9;
            boolean nouveauTemps = (tick - debut) % 9 == 0;
            int phase = (int) (temps % 4);
            float balance = (temps % 2 == 0) ? 6f : -6f;
            // les ailes tournent vers l'avant EN PASSANT PAR LE BAS (comme des bras qui balancent),
            // avec une étape « ailes en bas » au milieu pour que le mouvement ne coupe pas par le côté
            int dansTemps = (int) ((tick - debut) % 9);
            boolean milieu = dansTemps < 3;
            Pose p;
            switch (phase) {
                case 0 -> p = milieu                                               // vers le dessous du bec
                        ? new Pose(2, 0, balance, 0.02f, 0.01f, 0, true, jambes, 0, 0, -95)
                        : new Pose(4, 0, balance, 0.04f, 0.03f, 0, true, jambes, 0, -20, -170);
                case 2 -> p = milieu                                               // vers les yeux
                        ? new Pose(2, 0, balance, 0.02f, 0.01f, 0, true, jambes, 0, 0, -95)
                        : new Pose(8, 0, balance, 0.04f, 0.02f, 0.02f, true, jambes, 0, -20, -210);
                default -> p = dansTemps < 4                                       // retour au départ, par le bas
                        ? new Pose(1, 0, balance, 0.01f, 0, 0, true, jambes, 0, 0, -100)
                        : new Pose(0, 0, balance, 0, -0.01f, 0, true, jambes, 0, 0, 0);
            }
            appliquerPose(poule, p, milieu || (phase % 2 == 1 && dansTemps < 4) ? 3 : 5);
            if (nouveauTemps && (phase == 0 || phase == 2)) son(poule, "aile", 0.7f);
            if (nouveauTemps && geantJusqua.containsKey(id)) majParoles(poule, temps);
            return;
        }
        if (finDanse != null) {
            danseJusqua.remove(id);
            danseDebut.remove(id);
            TextDisplay bulle = bullesDanse.remove(id);
            if (bulle != null) bulle.remove();
        }

        boolean marche = avant != null && avant.getWorld() == maintenant.getWorld()
                && Math.hypot(maintenant.getX() - avant.getX(), maintenant.getZ() - avant.getZ()) > 0.015;
        if (marche) {
            // comme un vrai pigeon : la tête avance puis le corps la rattrape, avec un petit balancement
            int phase = (int) ((tick / 3) % 4);
            float tete = phase < 2 ? 0.09f : -0.02f;
            float dy = phase % 2 == 1 ? 0.012f : 0f;
            float roulis = phase == 0 ? 2.5f : phase == 2 ? -2.5f : 0f;
            appliquerPose(poule, new Pose(-3, 0, roulis, dy, tete, 0, true, jambes, 0), 3);
        } else {
            appliquerPose(poule, new Pose(0, 0, 0, 0, 0, 0, true, jambes, 0), 4);
        }
    }

    private void chaqueSeconde() {
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        for (Chicken poule : new ArrayList<>(corps.values())) {
            if (!poule.isValid()) continue;
            UUID id = poule.getUniqueId();

            if (!modeleComplet(poule)) refaireModele(poule);   // modèle perdu (ex. /kill) : on le remet
            majHitbox(poule);
            if (jukeboxProche(poule.getLocation())) {
                danseJusqua.put(id, Math.max(danseJusqua.getOrDefault(id, 0L), tick + 30));
                danseDebut.putIfAbsent(id, tick);
            }
            if (cfgBool("pigeons-roucoulement", true) && hasard.nextInt(14) == 0) son(poule, "roucoule", 0.8f);
            if (emotes.containsKey(id) || vols.containsKey(id)) continue;

            // perché : il reste jusqu'à la fin (ou si son maître s'éloigne)
            Long finPerche = percheJusqua.get(id);
            Player maitre = proprio(poule);
            if (finPerche != null) {
                boolean maitreLoin = maitre != null && (maitre.getWorld() != poule.getWorld()
                        || maitre.getLocation().distanceSquared(poule.getLocation()) > 16 * 16);
                if (tick >= finPerche || maitreLoin) {
                    percheJusqua.remove(id);
                    liberer(poule);
                    son(poule, "envol", 0.6f);
                }
                continue;
            }

            // apprivoisé : il suit son maître
            if (maitre != null && maitre.getWorld() == poule.getWorld() && maitre.getGameMode() != GameMode.SPECTATOR) {
                double d2 = maitre.getLocation().distanceSquared(poule.getLocation());
                if (d2 > 24 * 24 && maitre.isOnGround()) {
                    poule.teleport(maitre.getLocation());
                    continue;
                }
                if (d2 > 6 * 6) {
                    poule.getPathfinder().moveTo(maitre, 1.3);
                    continue;
                }
            }
            if (!poule.isOnGround()) continue;
            boolean danse = danseJusqua.containsKey(id);
            // il picore le sol de temps en temps
            if (!danse && hasard.nextInt(10) == 0) {
                lancerEmote(poule, emotePicorer());
                continue;
            }

            // chante de temps en temps
            if (!danse && cfgBool("pigeons-chant", true) && hasard.nextDouble() < cfgDouble("pigeons-chant-chance", 0.008)) {
                chanter(poule);
                continue;
            }
            // emotes au hasard
            if (!danse && cfgBool("pigeons-emotes", true) && hasard.nextDouble() < cfgDouble("pigeons-emotes-chance", 0.02)) {
                List<Image> images = switch (hasard.nextInt(7)) {
                    case 0, 1 -> emoteDebout();
                    case 2, 3 -> emoteAllonge();
                    case 4, 5 -> emoteGriddy();
                    default -> { // le combo : il se lève, s'allonge, puis fait le griddy
                        List<Image> combo = new ArrayList<>(emoteDebout());
                        combo.addAll(emoteAllonge());
                        combo.addAll(emoteGriddy());
                        yield combo;
                    }
                };
                lancerEmote(poule, images);
                continue;
            }
            // se perche sur une barrière
            if (cfgBool("pigeons-perchage", true) && hasard.nextInt(12) == 0) {
                Location perchoir = chercherBarriere(poule.getLocation(), 6);
                if (perchoir != null) demarrerVol(poule, perchoir);
            }
        }
    }

    private boolean jukeboxProche(Location lieu) {
        World monde = lieu.getWorld();
        int bx = lieu.getBlockX(), by = lieu.getBlockY(), bz = lieu.getBlockZ();
        for (int x = -3; x <= 3; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -3; z <= 3; z++) {
                    Block b = monde.getBlockAt(bx + x, by + y, bz + z);
                    if (b.getType() == Material.JUKEBOX && b.getState() instanceof Jukebox j && j.isPlaying()) return true;
                }
            }
        }
        return false;
    }

    private Location chercherBarriere(Location lieu, int rayon) {
        World monde = lieu.getWorld();
        List<Block> trouvees = new ArrayList<>();
        int bx = lieu.getBlockX(), by = lieu.getBlockY(), bz = lieu.getBlockZ();
        for (int x = -rayon; x <= rayon; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -rayon; z <= rayon; z++) {
                    Block b = monde.getBlockAt(bx + x, by + y, bz + z);
                    if (!Tag.FENCES.isTagged(b.getType())) continue;
                    if (!b.getRelative(0, 1, 0).isEmpty() || !b.getRelative(0, 2, 0).isEmpty()) continue;
                    trouvees.add(b);
                }
            }
        }
        if (trouvees.isEmpty()) return null;
        Block b = trouvees.get(ThreadLocalRandom.current().nextInt(trouvees.size()));
        // le haut VISIBLE du poteau est à +1 (la barrière « invisible » monte à +1,5)
        return b.getLocation().add(0.5, 1.0, 0.5);
    }

    // ------------------------------------------------------------------ vol vers un perchoir

    private void demarrerVol(Chicken poule, Location arrivee) {
        Location depart = poule.getLocation();
        int duree = (int) Math.max(10, Math.min(40, depart.distance(arrivee) * 5));
        poule.getPathfinder().stopPathfinding();
        poule.setAI(false);
        vols.put(poule.getUniqueId(), new Vol(depart, arrivee, duree, new int[]{0}));
        son(poule, "envol", 0.6f);
    }

    private void avancerVol(Chicken poule, Vol vol) {
        int etape = ++vol.avance()[0];
        double lin = Math.min(1.0, (double) etape / vol.duree());
        double f = lin * lin * (3 - 2 * lin);   // démarre et se pose en douceur
        Location a = vol.depart(), b = vol.arrivee();
        double x = a.getX() + (b.getX() - a.getX()) * f;
        double z = a.getZ() + (b.getZ() - a.getZ()) * f;
        double y = a.getY() + (b.getY() - a.getY()) * f + Math.sin(Math.PI * lin) * 1.0;
        float lacet = (float) Math.toDegrees(Math.atan2(-(b.getX() - a.getX()), b.getZ() - a.getZ()));
        poule.teleport(new Location(a.getWorld(), x, y, z, lacet, 0));
        poule.setBodyYaw(lacet);
        if (etape >= vol.duree()) {
            vols.remove(poule.getUniqueId());
            percheJusqua.put(poule.getUniqueId(), tick + 20L * ThreadLocalRandom.current().nextInt(15, 41));
        }
    }

    // ------------------------------------------------------------------ interactions

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClic(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !estPigeon(e.getRightClicked())) return;
        Chicken poule = (Chicken) e.getRightClicked();
        Player joueur = e.getPlayer();
        ItemStack main = joueur.getInventory().getItemInMainHand();
        if (!GRAINES.contains(main.getType())) return;
        e.setCancelled(true); // pas d'élevage de poules
        if (joueur.getGameMode() != GameMode.CREATIVE) main.setAmount(main.getAmount() - 1);
        Location lieu = poule.getLocation().add(0, 0.6, 0);
        UUID id = poule.getUniqueId();
        finirEmote(poule);
        long finDanse = tick + 20L * Math.max(1, cfgInt("pigeons-danse-secondes", 30));

        if (estApprivoise(poule)) {
            double max = poule.getAttribute(Attribute.MAX_HEALTH).getValue();
            poule.setHealth(Math.min(poule.getHealth() + 2, max));
            devenirGeant(poule, finDanse);
            lieu.getWorld().spawnParticle(Particle.NOTE, lieu.clone().add(0, 0.4, 0), 3, 0.3, 0.2, 0.3, 1);
            son(poule, "roucoule", 1f);
            return;
        }
        // comme dans le mod : une graine suffit (réglable)
        if (ThreadLocalRandom.current().nextDouble() < cfgDouble("pigeons-chance-apprivoisement", 1.0)) {
            poule.getPersistentDataContainer().set(cleProprio, PersistentDataType.STRING, joueur.getUniqueId().toString());
            devenirGeant(poule, finDanse);
            lieu.getWorld().spawnParticle(Particle.HEART, lieu, 7, 0.3, 0.3, 0.3, 0);
            lieu.getWorld().spawnParticle(Particle.NOTE, lieu.clone().add(0, 0.4, 0), 5, 0.3, 0.2, 0.3, 1);
            son(poule, "roucoule", 1f);
        } else {
            lieu.getWorld().spawnParticle(Particle.SMOKE, lieu, 7, 0.3, 0.3, 0.3, 0.01);
        }
    }

    // Pendant le logobi, les paroles de pigeons-paroles défilent au-dessus de sa tête (une ligne tous les 8 temps)
    private void majParoles(Chicken poule, long temps) {
        if (temps % 8 != 0) return;
        List<String> paroles = plugin.getConfig().getStringList("pigeons-paroles");
        if (paroles.isEmpty()) return;
        UUID id = poule.getUniqueId();
        String ligne = paroles.get((int) ((temps / 8) % paroles.size()));
        TextDisplay bulle = bullesDanse.get(id);
        if (bulle == null || !bulle.isValid()) {
            bulle = poule.getWorld().spawn(poule.getLocation(), TextDisplay.class, b -> {
                b.setBillboard(Display.Billboard.CENTER);
                b.setPersistent(false);
                b.setTransformation(new Transformation(new Vector3f(0, 1.1f, 0), new Quaternionf(),
                        new Vector3f(0.6f, 0.6f, 0.6f), new Quaternionf()));
            });
            poule.addPassenger(bulle);
            bullesDanse.put(id, bulle);
        }
        bulle.text(texte(ligne));
    }

    // Après une graine : ses pattes s'allongent, son hitbox grandit, et il danse le logobi
    private void devenirGeant(Chicken poule, long fin) {
        UUID id = poule.getUniqueId();
        danseJusqua.put(id, fin);
        danseDebut.put(id, tick);
        geantJusqua.put(id, fin);
        majHitbox(poule);
        // sa musique (morceau original façon logobi, ~25 s) : elle le suit
        jouer(poule, "berger:musique.logobi", SoundCategory.RECORDS, 1.5f, 1f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onAmour(EntityEnterLoveModeEvent e) {
        if (estPigeon(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBebe(EntityBreedEvent e) {
        if (estPigeon(e.getMother()) || estPigeon(e.getFather())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOeuf(EntityDropItemEvent e) {
        if (estPigeon(e.getEntity()) && e.getItemDrop().getItemStack().getType() == Material.EGG) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDegats(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Chicken poule) || !estPigeon(poule)) return;
        son(poule, "aie", 1f);
        UUID id = poule.getUniqueId();
        boolean etaitBloque = percheJusqua.remove(id) != null | vols.remove(id) != null | emotes.remove(id) != null;
        if (etaitBloque) liberer(poule);   // il tombe de son perchoir / arrête son emote
    }

    @EventHandler
    public void onMort(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Chicken poule) || !estPigeon(poule)) return;
        son(poule, "mort", 1f);
        e.getDrops().clear();
        int plumes = ThreadLocalRandom.current().nextInt(0, 3);
        if (plumes > 0) e.getDrops().add(new ItemStack(Material.FEATHER, plumes));
        // le CD « MONTAGEM GGEZ » tombe quand on tue un pigeon
        if (plugin instanceof BergerMagique bm && ThreadLocalRandom.current().nextDouble() < cfgDouble("pigeons-cd-chance", 1.0)) {
            e.getDrops().add(bm.creerCd());
        }
        for (Entity passager : poule.getPassengers()) if (estModele(passager) || passager instanceof TextDisplay) passager.remove();
        oublier(poule.getUniqueId());
    }

    // ------------------------------------------------------------------ apparitions naturelles

    private boolean bonBiome(Block sol) {
        List<String> biomes = plugin.getConfig().getStringList("pigeons-biomes");
        if (biomes.isEmpty()) return true;
        String nom = sol.getBiome().getKey().getKey();
        for (String b : biomes) if (b.trim().equalsIgnoreCase(nom) || b.trim().equalsIgnoreCase("minecraft:" + nom)) return true;
        return false;
    }

    private void apparitions() {
        int rayonNettoyage = Math.max(48, cfgInt("pigeons-rayon-disparition", 96));
        for (Chicken poule : new ArrayList<>(corps.values())) {
            if (!poule.isValid() || estApprivoise(poule)) continue;
            boolean procheJoueur = false;
            for (Player joueur : poule.getWorld().getPlayers()) {
                if (joueur.getLocation().distanceSquared(poule.getLocation()) < (double) rayonNettoyage * rayonNettoyage) {
                    procheJoueur = true;
                    break;
                }
            }
            if (!procheJoueur) retirer(poule);
        }
        double chance = cfgDouble("pigeons-chance", 1.0 / 137500);
        int max = Math.max(1, cfgInt("pigeons-max-autour", 4));
        int groupe = Math.max(1, cfgInt("pigeons-groupe", 2));
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        for (Player joueur : plugin.getServer().getOnlinePlayers()) {
            World monde = joueur.getWorld();
            if (monde.getEnvironment() != World.Environment.NORMAL) continue;
            if (hasard.nextDouble() >= chance) continue;
            long autour = joueur.getNearbyEntities(64, 64, 64).stream().filter(this::estPigeon).count();
            if (autour >= max) continue;
            double angle = hasard.nextDouble() * Math.PI * 2;
            double distance = 20 + hasard.nextDouble() * 20;
            int x = joueur.getLocation().getBlockX() + (int) (Math.cos(angle) * distance);
            int z = joueur.getLocation().getBlockZ() + (int) (Math.sin(angle) * distance);
            if (!monde.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block sol = monde.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (!sol.getType().isSolid() || !bonBiome(sol)) continue;
            if (!sol.getRelative(0, 1, 0).isEmpty() || !sol.getRelative(0, 2, 0).isEmpty()) continue;
            Location lieu = sol.getLocation().add(0.5, 1, 0.5);
            int nombre = (int) Math.min(groupe, max - autour);
            for (int i = 0; i < nombre; i++) {
                creerPigeon(lieu.clone().add(hasard.nextDouble() - 0.5, 0, hasard.nextDouble() - 0.5));
            }
        }
    }
}
