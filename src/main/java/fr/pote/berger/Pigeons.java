package fr.pote.berger;

import io.papermc.paper.entity.TeleportFlag;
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
import org.bukkit.block.Block;
import org.bukkit.block.Jukebox;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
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
 * Le « corps » est une poule invisible et silencieuse (pour la marche, les dégâts, l'attirance
 * par les graines) ; le modèle du pigeon est un objet affiché qui la chevauche.
 * - S'apprivoise avec des graines (et danse quand il est apprivoisé)
 * - Danse quand un jukebox joue à côté
 * - Se perche sur les barrières
 * - Roucoule, et reste calme
 */
public class Pigeons implements Listener {

    private static final Set<Material> GRAINES = Set.of(Material.WHEAT_SEEDS, Material.MELON_SEEDS,
            Material.PUMPKIN_SEEDS, Material.BEETROOT_SEEDS, Material.TORCHFLOWER_SEEDS, Material.PITCHER_POD);
    private static final NamespacedKey MODELE_OBJET = new NamespacedKey("berger", "pigeon");

    private final JavaPlugin plugin;
    private final NamespacedKey clePigeon;
    private final NamespacedKey cleModele;
    private final NamespacedKey cleProprio;

    // pigeons chargés (corps) et leur modèle affiché
    private final Map<UUID, Chicken> corps = new HashMap<>();
    private final Map<UUID, ItemDisplay> modeles = new HashMap<>();
    private final Map<UUID, Long> danseJusqua = new HashMap<>();
    private final Map<UUID, Long> percheJusqua = new HashMap<>();
    private final Map<UUID, Vol> vols = new HashMap<>();
    private final Map<UUID, Location> dernierePosition = new HashMap<>();
    private final Map<UUID, Integer> etatAnimation = new HashMap<>();
    private long tick = 0;

    private record Vol(Location depart, Location arrivee, int duree, int[] avance) {}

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

    private void son(Location lieu, String nom, float volume) {
        float hauteur = 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f;
        lieu.getWorld().playSound(lieu, "berger:pigeon." + nom, SoundCategory.NEUTRAL, volume, hauteur);
    }

    private void teleporter(Chicken c, Location lieu) {
        c.teleport(lieu, TeleportFlag.EntityState.RETAIN_PASSENGERS);
    }

    // ------------------------------------------------------------------ création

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
        ajouterModele(poule);
        corps.put(poule.getUniqueId(), poule);
        return poule;
    }

    private Transformation pose(float decalageY, float lacet, float roulis) {
        float taille = (float) cfgDouble("pigeons-modele-taille", 1.0);
        float hauteur = (float) cfgDouble("pigeons-modele-hauteur", -0.2);
        Quaternionf rotation = new Quaternionf()
                .rotateY((float) Math.toRadians(lacet + cfgDouble("pigeons-modele-rotation", 0)))
                .rotateZ((float) Math.toRadians(roulis));
        return new Transformation(new Vector3f(0, hauteur + decalageY, 0.1f), rotation,
                new Vector3f(taille, taille, taille), new Quaternionf());
    }

    private void ajouterModele(Chicken poule) {
        ItemStack objet = new ItemStack(Material.FEATHER);
        ItemMeta meta = objet.getItemMeta();
        meta.setItemModel(MODELE_OBJET);
        objet.setItemMeta(meta);
        ItemDisplay modele = poule.getWorld().spawn(poule.getLocation(), ItemDisplay.class, d -> {
            d.setItemStack(objet);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(pose(0, 0, 0));
            d.setTeleportDuration(2);
            d.setInterpolationDuration(4);
            d.setShadowRadius(0.25f);
            d.setShadowStrength(0.6f);
            d.setRotation(poule.getBodyYaw(), 0);
            d.getPersistentDataContainer().set(cleModele, PersistentDataType.BYTE, (byte) 1);
        });
        poule.addPassenger(modele);
        modeles.put(poule.getUniqueId(), modele);
    }

    private ItemDisplay trouverModele(Chicken poule) {
        for (Entity passager : poule.getPassengers()) {
            if (estModele(passager)) return (ItemDisplay) passager;
        }
        return null;
    }

    private void prendreEnCharge(Entity entite) {
        if (estPigeon(entite)) {
            Chicken poule = (Chicken) entite;
            corps.put(poule.getUniqueId(), poule);
            ItemDisplay modele = trouverModele(poule);
            if (modele != null) modeles.put(poule.getUniqueId(), modele);
            if (!poule.hasAI() && !percheJusqua.containsKey(poule.getUniqueId())) poule.setAI(true);
        } else if (entite instanceof Parrot p && p.getPersistentDataContainer().has(clePigeon, PersistentDataType.BYTE)) {
            p.remove(); // anciens pigeons-perroquets : remplacés par le nouveau mob
        }
    }

    private void retirer(Chicken poule) {
        UUID id = poule.getUniqueId();
        ItemDisplay modele = modeles.remove(id);
        if (modele != null) modele.remove();
        for (Entity passager : poule.getPassengers()) if (estModele(passager)) passager.remove();
        poule.remove();
        oublier(id);
    }

    private void oublier(UUID id) {
        corps.remove(id);
        modeles.remove(id);
        danseJusqua.remove(id);
        percheJusqua.remove(id);
        vols.remove(id);
        dernierePosition.remove(id);
        etatAnimation.remove(id);
    }

    // ------------------------------------------------------------------ chargement / déchargement

    @EventHandler
    public void onChargement(EntitiesLoadEvent e) {
        List<Entity> liste = new ArrayList<>(e.getEntities());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (Entity entite : liste) {
                if (!entite.isValid()) continue;
                prendreEnCharge(entite);
                // modèle orphelin (sans pigeon dessous) : on le supprime
                if (estModele(entite) && entite.getVehicle() == null) entite.remove();
            }
        });
    }

    @EventHandler
    public void onDechargement(EntitiesUnloadEvent e) {
        for (Entity entite : e.getEntities()) {
            if (estPigeon(entite)) {
                UUID id = entite.getUniqueId();
                // un pigeon perché ou en vol doit retrouver son IA au rechargement
                if (percheJusqua.containsKey(id) || vols.containsKey(id)) ((Chicken) entite).setAI(true);
                oublier(id);
            }
        }
    }

    // /summon chicken ~ ~ ~ {Tags:["pigeon"]} : transforme la poule en pigeon (pour les ops)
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

            ItemDisplay modele = modeles.get(id);
            if (modele == null || !modele.isValid()) continue;
            float lacet = poule.getBodyYaw();
            if (Math.abs(modele.getYaw() - lacet) > 0.5f) modele.setRotation(lacet, 0);
            animer(poule, modele);
        }
    }

    // 0 = repos, 1/2 = dandinement, 10+ = danse
    private void animer(Chicken poule, ItemDisplay modele) {
        UUID id = poule.getUniqueId();
        int etat;
        Long finDanse = danseJusqua.get(id);
        if (finDanse != null && tick < finDanse) {
            etat = 10 + (int) ((tick / 5) % 4);
        } else {
            if (finDanse != null) danseJusqua.remove(id);
            Location avant = dernierePosition.get(id);
            Location maintenant = poule.getLocation();
            dernierePosition.put(id, maintenant);
            boolean marche = avant != null && avant.getWorld() == maintenant.getWorld()
                    && vols.get(id) == null
                    && Math.hypot(maintenant.getX() - avant.getX(), maintenant.getZ() - avant.getZ()) > 0.02;
            etat = marche ? 1 + (int) ((tick / 4) % 2) : 0;
        }
        Integer precedent = etatAnimation.get(id);
        if (precedent != null && precedent == etat) return;
        etatAnimation.put(id, etat);
        Transformation t = switch (etat) {
            case 1 -> pose(0, 0, 7);
            case 2 -> pose(0, 0, -7);
            case 10 -> pose(0.12f, 25, 10);
            case 11 -> pose(0, 0, 0);
            case 12 -> pose(0.12f, -25, -10);
            case 13 -> pose(0, 0, 0);
            default -> pose(0, 0, 0);
        };
        modele.setInterpolationDelay(0);
        modele.setInterpolationDuration(etat >= 10 ? 5 : 4);
        modele.setTransformation(t);
    }

    private void chaqueSeconde() {
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        for (Chicken poule : new ArrayList<>(corps.values())) {
            if (!poule.isValid()) continue;
            UUID id = poule.getUniqueId();

            // modèle perdu (ex. /kill) : on le remet
            ItemDisplay modele = modeles.get(id);
            if (modele == null || !modele.isValid()) {
                ItemDisplay trouve = trouverModele(poule);
                if (trouve != null) modeles.put(id, trouve);
                else ajouterModele(poule);
            }

            // danse quand un jukebox joue à côté
            if (jukeboxProche(poule.getLocation())) danseJusqua.put(id, tick + 30);

            // roucoulement
            if (cfgBool("pigeons-roucoulement", true) && hasard.nextInt(14) == 0) son(poule.getLocation(), "roucoule", 0.8f);

            // fin du perchage
            Long finPerche = percheJusqua.get(id);
            if (finPerche != null) {
                Player maitre = proprio(poule);
                boolean maitreLoin = maitre != null && (maitre.getWorld() != poule.getWorld()
                        || maitre.getLocation().distanceSquared(poule.getLocation()) > 16 * 16);
                if (tick >= finPerche || maitreLoin) {
                    percheJusqua.remove(id);
                    poule.setAI(true);
                    son(poule.getLocation(), "envol", 0.6f);
                }
                continue;
            }
            if (vols.containsKey(id)) continue;

            // pigeon apprivoisé : suit son maître
            Player maitre = proprio(poule);
            if (maitre != null && maitre.getWorld() == poule.getWorld() && maitre.getGameMode() != GameMode.SPECTATOR) {
                double d2 = maitre.getLocation().distanceSquared(poule.getLocation());
                if (d2 > 24 * 24 && maitre.isOnGround()) {
                    teleporter(poule, maitre.getLocation());
                    continue;
                }
                if (d2 > 6 * 6) {
                    poule.getPathfinder().moveTo(maitre, 1.3);
                    continue;
                }
            }

            // se perche sur une barrière de temps en temps
            if (cfgBool("pigeons-perchage", true) && poule.isOnGround() && hasard.nextInt(12) == 0) {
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
        return b.getLocation().add(0.5, 1.5, 0.5);
    }

    // ------------------------------------------------------------------ vol vers un perchoir

    private void demarrerVol(Chicken poule, Location arrivee) {
        Location depart = poule.getLocation();
        int duree = (int) Math.max(10, Math.min(40, depart.distance(arrivee) * 5));
        arrivee.setYaw(depart.getYaw());
        poule.setAI(false);
        vols.put(poule.getUniqueId(), new Vol(depart, arrivee, duree, new int[]{0}));
        son(depart, "envol", 0.6f);
    }

    private void avancerVol(Chicken poule, Vol vol) {
        int etape = ++vol.avance()[0];
        double f = Math.min(1.0, (double) etape / vol.duree());
        Location a = vol.depart(), b = vol.arrivee();
        double x = a.getX() + (b.getX() - a.getX()) * f;
        double z = a.getZ() + (b.getZ() - a.getZ()) * f;
        double y = a.getY() + (b.getY() - a.getY()) * f + Math.sin(Math.PI * f) * 1.2;   // petite courbe
        float lacet = (float) Math.toDegrees(Math.atan2(-(b.getX() - a.getX()), b.getZ() - a.getZ()));
        Location lieu = new Location(a.getWorld(), x, y, z, lacet, 0);
        teleporter(poule, lieu);
        poule.setBodyYaw(lacet);
        if (etape >= vol.duree()) {
            vols.remove(poule.getUniqueId());
            int min = 15, max = 40;
            percheJusqua.put(poule.getUniqueId(), tick + 20L * ThreadLocalRandom.current().nextInt(min, max + 1));
            // reste perché : l'IA reste coupée (donc pas de gravité) jusqu'à la fin du perchage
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

        if (estApprivoise(poule)) {
            poule.setHealth(Math.min(poule.getHealth() + 2, poule.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
            danseJusqua.put(id, tick + 20L * Math.max(1, cfgInt("pigeons-danse-secondes", 5)));
            lieu.getWorld().spawnParticle(Particle.NOTE, lieu.clone().add(0, 0.4, 0), 3, 0.3, 0.2, 0.3, 1);
            son(lieu, "roucoule", 1f);
            return;
        }
        if (ThreadLocalRandom.current().nextDouble() < cfgDouble("pigeons-chance-apprivoiser", 0.33)) {
            poule.getPersistentDataContainer().set(cleProprio, PersistentDataType.STRING, joueur.getUniqueId().toString());
            danseJusqua.put(id, tick + 20L * Math.max(1, cfgInt("pigeons-danse-secondes", 5)));
            lieu.getWorld().spawnParticle(Particle.HEART, lieu, 7, 0.3, 0.3, 0.3, 0);
            lieu.getWorld().spawnParticle(Particle.NOTE, lieu.clone().add(0, 0.4, 0), 5, 0.3, 0.2, 0.3, 1);
            son(lieu, "roucoule", 1f);
        } else {
            lieu.getWorld().spawnParticle(Particle.SMOKE, lieu, 7, 0.3, 0.3, 0.3, 0.01);
        }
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
        son(poule.getLocation(), "aie", 1f);
        UUID id = poule.getUniqueId();
        if (percheJusqua.remove(id) != null) poule.setAI(true);   // il tombe de son perchoir
        if (vols.remove(id) != null) poule.setAI(true);
    }

    @EventHandler
    public void onMort(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Chicken poule) || !estPigeon(poule)) return;
        son(poule.getLocation(), "mort", 1f);
        e.getDrops().clear();
        int plumes = ThreadLocalRandom.current().nextInt(0, 3);
        if (plumes > 0) e.getDrops().add(new ItemStack(Material.FEATHER, plumes));
        for (Entity passager : poule.getPassengers()) if (estModele(passager)) passager.remove();
        oublier(poule.getUniqueId());
    }

    // ------------------------------------------------------------------ apparitions naturelles

    private void apparitions() {
        int rayonNettoyage = Math.max(48, cfgInt("pigeons-rayon-disparition", 96));
        // 1) pigeons sauvages trop loin de tous les joueurs : retirés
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
        // 2) nouveaux pigeons autour des joueurs
        double chance = cfgDouble("pigeons-chance", 0.3);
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
            if (!Tag.DIRT.isTagged(sol.getType())) continue;
            if (!sol.getRelative(0, 1, 0).isEmpty() || !sol.getRelative(0, 2, 0).isEmpty()) continue;
            Location lieu = sol.getLocation().add(0.5, 1, 0.5);
            int nombre = (int) Math.min(groupe, max - autour);
            for (int i = 0; i < nombre; i++) {
                creerPigeon(lieu.clone().add(hasard.nextDouble() - 0.5, 0, hasard.nextDouble() - 0.5));
            }
        }
    }
}
