package fr.pote.berger;

import io.papermc.paper.event.player.PlayerTradeEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BergerMagique extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private NamespacedKey cleBerger;
    private NamespacedKey cleEchanges;
    private NamespacedKey cleCanon;
    private NamespacedKey cleTnt;

    private final Map<UUID, Long> dernierRtp = new HashMap<>();
    private final Map<UUID, Long> enCombatJusqua = new HashMap<>();
    private final Map<String, BossBar> barres = new HashMap<>();

    private File fichierDonnees;
    private YamlConfiguration donnees;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cleBerger = new NamespacedKey(this, "berger_magique");
        cleEchanges = new NamespacedKey(this, "echanges");
        cleCanon = new NamespacedKey(this, "canon_orbital");
        cleTnt = new NamespacedKey(this, "tnt_orbital");

        fichierDonnees = new File(getDataFolder(), "donnees.yml");
        donnees = YamlConfiguration.loadConfiguration(fichierDonnees);

        getServer().getPluginManager().registerEvents(this, this);
        getCommand("rtp").setExecutor(this);
        getCommand("cooldown").setExecutor(this);
        getCommand("cooldown").setTabCompleter(this);
        ajouterRecetteCanon();

        // Met à jour les chronos (barres de boss) toutes les secondes
        getServer().getScheduler().runTaskTimer(this, this::majChronos, 20L, 20L);
    }

    // ------------------------------------------------------------------
    // Outils
    // ------------------------------------------------------------------

    private Component rouge(String texte) {
        return Component.text(texte, NamedTextColor.RED);
    }

    private String nomDim(String dim) {
        return dim.equals("end") ? "L'End" : "Le Nether";
    }

    private void sauvegarderDonnees() {
        try {
            donnees.save(fichierDonnees);
        } catch (IOException ex) {
            getLogger().warning("Impossible d'écrire donnees.yml : " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Commandes : /rtp et /cooldown
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (cmd.getName().equalsIgnoreCase("rtp")) return commandeRtp(sender);
        if (cmd.getName().equalsIgnoreCase("cooldown")) return commandeCooldown(sender, args);
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (cmd.getName().equalsIgnoreCase("cooldown") && sender.hasPermission("berger.admin")) {
            if (args.length == 1) return List.of("nether", "end");
            if (args.length == 2) return List.of("off", "1d", "2d", "3d", "12h");
        }
        return List.of();
    }

    // /rtp : téléportation aléatoire dans la dimension où tu te trouves
    private boolean commandeRtp(CommandSender sender) {
        if (!(sender instanceof Player joueur)) {
            sender.sendMessage("Commande réservée aux joueurs.");
            return true;
        }
        if (!joueur.hasPermission("berger.rtp")) {
            joueur.sendMessage(rouge("Tu n'as pas la permission."));
            return true;
        }
        long maintenant = System.currentTimeMillis();
        long delai = getConfig().getLong("rtp-delai-secondes", 3) * 1000L;
        Long dernier = dernierRtp.get(joueur.getUniqueId());
        if (dernier != null && maintenant - dernier < delai) {
            long reste = (delai - (maintenant - dernier) + 999) / 1000;
            joueur.sendMessage(rouge("Attends encore " + reste + " s avant de refaire /rtp."));
            return true;
        }

        Location destination = trouverEmplacement(joueur.getWorld());
        if (destination == null) {
            joueur.sendMessage(rouge("Aucun endroit sûr trouvé, réessaie."));
            return true;
        }
        dernierRtp.put(joueur.getUniqueId(), maintenant);
        joueur.teleport(destination);
        joueur.sendMessage(Component.text("Téléporté en X " + destination.getBlockX()
                + ", Y " + destination.getBlockY() + ", Z " + destination.getBlockZ() + "."));
        return true;
    }

    // Cherche un endroit sûr au hasard dans le même monde que le joueur
    private Location trouverEmplacement(World monde) {
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        int rayon = getConfig().getInt("rtp-rayon", 5000);
        WorldBorder bordure = monde.getWorldBorder();
        double demiBordure = bordure.getSize() / 2.0 - 16;
        int max = (int) Math.min(rayon, Math.max(demiBordure, 0));
        Location centre = bordure.getCenter();

        for (int essai = 0; essai < 25; essai++) {
            int x = centre.getBlockX() + hasard.nextInt(-max, max + 1);
            int z = centre.getBlockZ() + hasard.nextInt(-max, max + 1);
            Location l = emplacementSur(monde, x, z);
            if (l != null) return l;
        }
        return null;
    }

    private Location emplacementSur(World monde, int x, int z) {
        if (monde.getEnvironment() == World.Environment.NETHER) {
            // Nether : on cherche une plateforme entre y=33 et y=120
            for (int y = 120; y > 32; y--) {
                if (solide(monde.getBlockAt(x, y, z))
                        && libre(monde.getBlockAt(x, y + 1, z))
                        && libre(monde.getBlockAt(x, y + 2, z))) {
                    return new Location(monde, x + 0.5, y + 1, z + 0.5);
                }
            }
            return null;
        }
        int y = monde.getHighestBlockYAt(x, z);
        if (y <= monde.getMinHeight() + 1 || y >= monde.getMaxHeight() - 3) return null;
        if (solide(monde.getBlockAt(x, y, z))
                && libre(monde.getBlockAt(x, y + 1, z))
                && libre(monde.getBlockAt(x, y + 2, z))) {
            return new Location(monde, x + 0.5, y + 1, z + 0.5);
        }
        return null;
    }

    private boolean solide(Block b) {
        Material t = b.getType();
        if (!t.isSolid()) return false;
        if (Tag.LEAVES.isTagged(t)) return false;
        return t != Material.MAGMA_BLOCK && t != Material.CACTUS
                && t != Material.CAMPFIRE && t != Material.SOUL_CAMPFIRE;
    }

    private boolean libre(Block b) {
        Material t = b.getType();
        return b.isPassable() && !b.isLiquid() && t != Material.FIRE && t != Material.SOUL_FIRE;
    }

    // /cooldown : affiche l'état ; /cooldown <nether|end> <durée|off> : verrouille (admin)
    private boolean commandeCooldown(CommandSender sender, String[] args) {
        if (args.length == 0) {
            for (String dim : new String[]{"nether", "end"}) {
                long reste = resteVerrou(dim);
                if (reste > 0) {
                    sender.sendMessage(Component.text(nomDim(dim) + " : ouvre dans " + formaterDuree(reste), NamedTextColor.YELLOW));
                } else {
                    sender.sendMessage(Component.text(nomDim(dim) + " : ouvert", NamedTextColor.GREEN));
                }
            }
            return true;
        }
        if (!sender.hasPermission("berger.admin")) {
            sender.sendMessage(rouge("Tu n'as pas la permission."));
            return true;
        }
        String dim = args[0].toLowerCase();
        if ((!dim.equals("nether") && !dim.equals("end")) || args.length < 2) {
            sender.sendMessage(rouge("Usage : /cooldown <nether|end> <durée|off>   (ex : 1d, 12h30m, 90s)"));
            return true;
        }
        if (args[1].equalsIgnoreCase("off")) {
            donnees.set(dim + ".fin", null);
            donnees.set(dim + ".duree", null);
            sauvegarderDonnees();
            retirerBarre(dim);
            sender.sendMessage(Component.text(nomDim(dim) + " est maintenant ouvert.", NamedTextColor.GREEN));
            return true;
        }
        long duree = lireDuree(args[1]);
        if (duree <= 0) {
            sender.sendMessage(rouge("Durée invalide. Exemples : 1d, 2d, 12h, 30m, 1d12h."));
            return true;
        }
        donnees.set(dim + ".fin", System.currentTimeMillis() + duree);
        donnees.set(dim + ".duree", duree);
        sauvegarderDonnees();
        sender.sendMessage(Component.text(nomDim(dim) + " est fermé pendant " + formaterDuree(duree) + ".", NamedTextColor.YELLOW));
        return true;
    }

    // Lit une durée comme "1d", "12h30m", "90s" (j ou d = jours)
    private long lireDuree(String texte) {
        Matcher m = Pattern.compile("(\\d+)([jdhms])").matcher(texte.toLowerCase());
        long total = 0;
        int position = 0;
        try {
            while (m.find()) {
                if (m.start() != position) return -1;
                position = m.end();
                long v = Long.parseLong(m.group(1));
                switch (m.group(2)) {
                    case "j", "d" -> total += v * 86_400_000L;
                    case "h" -> total += v * 3_600_000L;
                    case "m" -> total += v * 60_000L;
                    case "s" -> total += v * 1_000L;
                    default -> { return -1; }
                }
            }
        } catch (NumberFormatException ex) {
            return -1;
        }
        return position == texte.length() ? total : -1;
    }

    private String formaterDuree(long ms) {
        long s = Math.max(0, ms / 1000);
        long j = s / 86400;
        s %= 86400;
        long h = s / 3600;
        s %= 3600;
        long m = s / 60;
        s %= 60;
        StringBuilder sb = new StringBuilder();
        if (j > 0) sb.append(j).append(" j ");
        if (j > 0 || h > 0) sb.append(h).append(" h ");
        if (j > 0 || h > 0 || m > 0) sb.append(m).append(" min ");
        sb.append(s).append(" s");
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------
    // Verrou du Nether et de l'End (avec chrono)
    // ------------------------------------------------------------------

    private long resteVerrou(String dim) {
        long fin = donnees.getLong(dim + ".fin", 0L);
        if (fin <= 0) return 0;
        return fin - System.currentTimeMillis();
    }

    @EventHandler
    public void onPortail(PlayerPortalEvent e) {
        Location arrivee = e.getTo();
        if (arrivee == null || arrivee.getWorld() == null) return;
        World.Environment env = arrivee.getWorld().getEnvironment();
        // On ne bloque pas les déplacements à l'intérieur d'une même dimension (ex : portails de l'End)
        if (e.getFrom().getWorld() != null && e.getFrom().getWorld().getEnvironment() == env) return;

        String dim;
        if (env == World.Environment.NETHER) dim = "nether";
        else if (env == World.Environment.THE_END) dim = "end";
        else return;

        long reste = resteVerrou(dim);
        if (reste > 0 && !e.getPlayer().hasPermission("berger.admin")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(rouge(nomDim(dim) + " est fermé encore " + formaterDuree(reste) + "."));
        }
    }

    // Met à jour les barres de boss et ouvre la dimension quand le chrono est fini
    private void majChronos() {
        for (String dim : new String[]{"nether", "end"}) {
            long fin = donnees.getLong(dim + ".fin", 0L);
            if (fin <= 0) {
                retirerBarre(dim);
                continue;
            }
            long reste = fin - System.currentTimeMillis();
            if (reste <= 0) {
                donnees.set(dim + ".fin", null);
                donnees.set(dim + ".duree", null);
                sauvegarderDonnees();
                retirerBarre(dim);
                Bukkit.broadcast(Component.text(nomDim(dim) + " est maintenant ouvert !", NamedTextColor.GREEN));
                continue;
            }
            long duree = Math.max(donnees.getLong(dim + ".duree", reste), 1L);
            BossBar barre = barres.computeIfAbsent(dim,
                    k -> BossBar.bossBar(Component.empty(), 1.0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS));
            barre.name(Component.text(nomDim(dim) + " ouvre dans " + formaterDuree(reste)));
            barre.progress((float) Math.min(1.0, Math.max(0.0, (double) reste / duree)));
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.showBossBar(barre);
            }
        }
    }

    private void retirerBarre(String dim) {
        BossBar barre = barres.remove(dim);
        if (barre != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(barre);
            }
        }
    }

    // ------------------------------------------------------------------
    // Combat : plus de commandes pendant X secondes après avoir frappé un joueur
    // ------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onCoup(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victime)) return;
        Entity source = e.getDamager();
        if (source instanceof Projectile p && p.getShooter() instanceof Entity tireur) {
            source = tireur;
        }
        if (!(source instanceof Player attaquant) || attaquant.equals(victime)) return;

        long fin = System.currentTimeMillis() + getConfig().getLong("combat-secondes", 30) * 1000L;
        enCombatJusqua.put(attaquant.getUniqueId(), fin);
        enCombatJusqua.put(victime.getUniqueId(), fin);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommandeEnCombat(PlayerCommandPreprocessEvent e) {
        Player joueur = e.getPlayer();
        Long fin = enCombatJusqua.get(joueur.getUniqueId());
        if (fin == null) return;
        long reste = fin - System.currentTimeMillis();
        if (reste <= 0) {
            enCombatJusqua.remove(joueur.getUniqueId());
            return;
        }
        if (joueur.hasPermission("berger.admin")) return;
        e.setCancelled(true);
        joueur.sendMessage(rouge("Tu es en combat : commandes bloquées encore " + ((reste + 999) / 1000) + " s."));
    }

    @EventHandler
    public void onMort(PlayerDeathEvent e) {
        enCombatJusqua.remove(e.getEntity().getUniqueId());
    }

    // ------------------------------------------------------------------
    // Wardens désactivés
    // ------------------------------------------------------------------

    @EventHandler
    public void onApparition(CreatureSpawnEvent e) {
        if (e.getEntityType() == EntityType.WARDEN && getConfig().getBoolean("desactiver-wardens", true)) {
            e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------
    // Berger magique
    // ------------------------------------------------------------------

    // Transforme un villageois en berger magique
    private void transformer(Villager villageois) {
        villageois.setProfession(Villager.Profession.SHEPHERD);
        villageois.setVillagerLevel(1);
        villageois.setVillagerExperience(0);
        villageois.customName(Component.text(getConfig().getString("nom", "Berger magique")));
        villageois.setCustomNameVisible(true);
        villageois.setAI(false);          // il ne bouge plus
        villageois.setInvulnerable(true); // on ne peut pas le tuer
        villageois.setPersistent(true);   // il ne despawn jamais
        PersistentDataContainer pdc = villageois.getPersistentDataContainer();
        pdc.set(cleBerger, PersistentDataType.BYTE, (byte) 1);
        pdc.set(cleEchanges, PersistentDataType.INTEGER, 0);
        villageois.setRecipes(recettesDebut());

        // Si echanges-pour-maitre vaut 0 dans la config, il est maître tout de suite
        if (getConfig().getInt("echanges-pour-maitre", 5) <= 0) {
            villageois.setVillagerLevel(5);
            villageois.setRecipes(recettesMaitre());
        }
    }

    // Pose d'un bloc de sculk à côté d'un villageois : il devient berger magique
    @EventHandler
    public void onPose(BlockPlaceEvent e) {
        Material bloc = Material.matchMaterial(getConfig().getString("bloc-metier", "SCULK"));
        if (bloc == null || e.getBlockPlaced().getType() != bloc) return;
        if (!e.getPlayer().hasPermission("berger.creer")) return;

        BoundingBox zone = e.getBlockPlaced().getBoundingBox().expand(1.0);
        int n = 0;
        for (Entity ent : e.getBlockPlaced().getWorld().getNearbyEntities(zone, x -> x instanceof Villager)) {
            Villager v = (Villager) ent;
            if (!v.isAdult()) continue;
            if (v.getPersistentDataContainer().has(cleBerger, PersistentDataType.BYTE)) continue;
            transformer(v);
            n++;
        }
        if (n > 0) {
            e.getPlayer().sendMessage(Component.text("Le villageois est devenu berger magique."));
        }
    }

    // Échanges de départ : 10 laines blanches contre 1 émeraude
    private List<MerchantRecipe> recettesDebut() {
        MerchantRecipe laine = new MerchantRecipe(new ItemStack(Material.EMERALD, 1), 0, Integer.MAX_VALUE, false);
        laine.addIngredient(new ItemStack(Material.WHITE_WOOL, 10));
        List<MerchantRecipe> liste = new ArrayList<>();
        liste.add(laine);
        return liste;
    }

    // Une fois maître : 1 bloc de terre -> un stack complet de chaque objet de la config
    private List<MerchantRecipe> recettesMaitre() {
        List<MerchantRecipe> liste = recettesDebut();
        for (String nom : getConfig().getStringList("blocs")) {
            Material m = Material.matchMaterial(nom);
            if (m == null || !m.isItem()) {
                getLogger().warning("Objet inconnu dans la config : " + nom);
                continue;
            }
            MerchantRecipe r = new MerchantRecipe(new ItemStack(m, m.getMaxStackSize()), 0, Integer.MAX_VALUE, false);
            r.addIngredient(new ItemStack(Material.DIRT, 1));
            liste.add(r);
        }
        return liste;
    }

    // Compte les échanges ; au bout de N, le berger passe maître
    @EventHandler
    public void onTrade(PlayerTradeEvent e) {
        if (!(e.getVillager() instanceof Villager v)) return;
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        if (!pdc.has(cleBerger, PersistentDataType.BYTE)) return;
        if (v.getVillagerLevel() >= 5) return;

        int n = pdc.getOrDefault(cleEchanges, PersistentDataType.INTEGER, 0) + 1;
        pdc.set(cleEchanges, PersistentDataType.INTEGER, n);

        if (n >= getConfig().getInt("echanges-pour-maitre", 5)) {
            Player joueur = e.getPlayer();
            // On attend le tick suivant pour ne pas casser le menu d'échange en cours
            getServer().getScheduler().runTask(this, () -> {
                v.setVillagerLevel(5);
                v.setRecipes(recettesMaitre());
                joueur.closeInventory();
                joueur.sendMessage(Component.text("Le berger est devenu maître ! Rouvre-le pour voir ses nouveaux échanges."));
            });
        }
    }

    // ------------------------------------------------------------------
    // Orbital Strike Cannon
    // ------------------------------------------------------------------

    // Recette : canne à pêche au centre, 8 TNT autour
    private void ajouterRecetteCanon() {
        ItemStack canon = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = canon.getItemMeta();
        meta.displayName(Component.text("Orbital Strike Cannon").decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(cleCanon, PersistentDataType.BYTE, (byte) 1);
        canon.setItemMeta(meta);

        ShapedRecipe recette = new ShapedRecipe(new NamespacedKey(this, "orbital_strike_cannon"), canon);
        recette.shape("TTT", "TRT", "TTT");
        recette.setIngredient('T', Material.TNT);
        recette.setIngredient('R', Material.FISHING_ROD);
        getServer().addRecipe(recette);
    }

    // Clic droit avec le canon : il se casse et des TNT tombent du ciel sur le bloc visé
    @EventHandler
    public void onClic(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack objet = e.getItem();
        if (objet == null || objet.getType() != Material.FISHING_ROD || !objet.hasItemMeta()) return;
        if (!objet.getItemMeta().getPersistentDataContainer().has(cleCanon, PersistentDataType.BYTE)) return;

        e.setCancelled(true); // pas de lancer de ligne de pêche
        Player joueur = e.getPlayer();
        if (!joueur.hasPermission("berger.canon")) return;

        Block cible = joueur.getTargetBlockExact(150);
        if (cible == null) {
            joueur.sendMessage(Component.text("Vise un bloc (150 blocs maximum)."));
            return;
        }

        // La canne se casse
        objet.setAmount(objet.getAmount() - 1);
        joueur.getWorld().playSound(joueur.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);

        lancerFrappe(joueur, cible.getLocation().add(0.5, 1.0, 0.5));
    }

    // Fait tomber des TNT amorcées au-dessus de la cible
    private void lancerFrappe(Player joueur, Location centre) {
        World monde = centre.getWorld();
        int nombre = Math.max(1, Math.min(getConfig().getInt("canon-nombre-tnt", 40), 200));
        double rayon = getConfig().getDouble("canon-rayon", 12);
        double hauteur = getConfig().getDouble("canon-hauteur", 40);
        ThreadLocalRandom hasard = ThreadLocalRandom.current();

        for (int i = 0; i < nombre; i++) {
            double x = centre.getX() + hasard.nextDouble(-rayon, rayon);
            double z = centre.getZ() + hasard.nextDouble(-rayon, rayon);
            double y = Math.min(centre.getY() + hauteur + hasard.nextDouble(0, 15), monde.getMaxHeight() - 1);
            int delai = hasard.nextInt(40, 100);
            monde.spawn(new Location(monde, x, y, z), TNTPrimed.class, tnt -> {
                tnt.setFuseTicks(delai);
                tnt.setSource(joueur);
                tnt.getPersistentDataContainer().set(cleTnt, PersistentDataType.BYTE, (byte) 1);
            });
        }
    }

    // Les explosions du canon cassent les blocs seulement si canon-casse-les-blocs vaut true
    @EventHandler
    public void onExplosion(EntityExplodeEvent e) {
        if (!e.getEntity().getPersistentDataContainer().has(cleTnt, PersistentDataType.BYTE)) return;
        if (!getConfig().getBoolean("canon-casse-les-blocs", false)) {
            e.blockList().clear();
        }
    }

    // Les TNT du canon blessent les joueurs seulement si canon-degats-joueurs vaut true
    @EventHandler
    public void onDegats(EntityDamageByEntityEvent e) {
        if (!e.getDamager().getPersistentDataContainer().has(cleTnt, PersistentDataType.BYTE)) return;
        if (e.getEntity() instanceof Player && !getConfig().getBoolean("canon-degats-joueurs", false)) {
            e.setCancelled(true);
        }
    }
}
