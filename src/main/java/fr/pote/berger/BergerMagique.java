package fr.pote.berger;

import io.papermc.paper.event.player.PlayerTradeEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.Dropper;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRecipeDiscoverEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.security.MessageDigest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BergerMagique extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private NamespacedKey cleBerger;
    private NamespacedKey cleEchanges;
    private NamespacedKey cleCanon;
    private NamespacedKey cleTnt;
    private NamespacedKey cleRecetteCanon;
    private NamespacedKey cleMaracas;
    private NamespacedKey cleDuplicateur;
    private NamespacedKey cleCreatifTemp;
    private NamespacedKey cleRecetteCreatifTemp;
    private NamespacedKey cleRecetteDuplicateur;
    private NamespacedKey cleRecetteMaracas;
    private NamespacedKey cleCoke;
    private final Map<UUID, Item> presseursPlaque = new HashMap<>();
    private NamespacedKey clePigeon;
    private byte[] packOctets;          // pack de ressources intégré au jar
    private byte[] packSha1;
    private HttpServer serveurPack;     // petit serveur web qui envoie le pack aux joueurs
    private NamespacedKey cleRecetteCoke;

    private NamespacedKey cleBonusLance;
    private final Set<UUID> jabArme = new HashSet<>();
    private final Map<UUID, BukkitTask> expirationsJab = new HashMap<>();
    private final Map<UUID, BukkitTask> expirationsCreatifTemp = new HashMap<>();
    private final Map<UUID, Long> dernierChant = new HashMap<>();
    private final Map<UUID, Long> dernierMaracas = new HashMap<>();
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
        cleRecetteCanon = new NamespacedKey(this, "orbital_strike_cannon");
        cleMaracas = new NamespacedKey(this, "maracas");
        cleDuplicateur = new NamespacedKey(this, "duplicateur_tnt");
        cleCreatifTemp = new NamespacedKey(this, "creatif_temporaire");
        cleRecetteCreatifTemp = new NamespacedKey(this, "creatif_temporaire_recette");
        cleRecetteDuplicateur = new NamespacedKey(this, "duplicateur_tnt_recette");
        cleRecetteMaracas = new NamespacedKey(this, "maracas_recette");
        cleCoke = new NamespacedKey(this, "coke");
        clePigeon = new NamespacedKey(this, "pigeon");
        cleRecetteCoke = new NamespacedKey(this, "coke_recette");
        cleBonusLance = new NamespacedKey(this, "bonus_lance");

        fichierDonnees = new File(getDataFolder(), "donnees.yml");
        donnees = YamlConfiguration.loadConfiguration(fichierDonnees);

        demarrerServeurPack();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("cooldown").setExecutor(this);
        getCommand("cooldown").setTabCompleter(this);
        ajouterRecetteCanon();
        ajouterRecetteMaracas();
        ajouterRecetteDuplicateur();
        ajouterRecetteCreatifTemp();
        ajouterRecetteCoke();
        getServer().getScheduler().runTaskTimer(this, this::majCombat, 20L, 20L);
        if (getConfig().getBoolean("canne-plaque-actif", true)) {
            getServer().getScheduler().runTaskTimer(this, this::majCannePlaque, 2L, 2L);
        }
        if (getConfig().getBoolean("pigeons-actif", true)) {
            long ticksPigeons = 20L * Math.max(10, getConfig().getInt("pigeons-intervalle-secondes", 60));
            getServer().getScheduler().runTaskTimer(this, this::majPigeons, ticksPigeons, ticksPigeons);
        }
        if (getConfig().getBoolean("troll-actif", true)) {
            long ticks = 1200L * Math.max(1, getConfig().getInt("troll-intervalle-minutes", 10));
            getServer().getScheduler().runTaskTimer(this, this::messageTroll, ticks, ticks);
        }
        for (Player p : getServer().getOnlinePlayers()) {
            majVisibiliteRecettes(p);
        }

        // Met à jour les chronos (barres de boss) toutes les secondes
        getServer().getScheduler().runTaskTimer(this, this::majChronos, 20L, 20L);

        // Économie de RAM : supprime les objets restés trop longtemps au sol
        int secondesObjets = getConfig().getInt("optimisation-objets-au-sol-secondes", 240);
        if (secondesObjets > 0) {
            getServer().getScheduler().runTaskTimer(this, () -> nettoyerObjets(secondesObjets), 20L * 30, 20L * 30);
        }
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
    
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCoup(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victime)) return;
        Entity source = e.getDamager();
        if (source instanceof Projectile p && p.getShooter() instanceof Entity tireur) {
            source = tireur;
        }
        if (!(source instanceof Player attaquant) || attaquant.equals(victime)) return;

        long secondes = getConfig().getLong("combat-secondes", 30);
        boolean attaquantNouveau = !estEnCombat(attaquant);
        boolean victimeNouvelle = !estEnCombat(victime);
        long fin = System.currentTimeMillis() + secondes * 1000L;
        enCombatJusqua.put(attaquant.getUniqueId(), fin);
        enCombatJusqua.put(victime.getUniqueId(), fin);

        String avertissement = "Tu es en combat ! Ne te déconnecte pas pendant " + secondes + " s.";
        if (attaquantNouveau) attaquant.sendMessage(rouge(avertissement));
        if (victimeNouvelle) victime.sendMessage(rouge(avertissement));
    }

    private boolean estEnCombat(Player joueur) {
        Long fin = enCombatJusqua.get(joueur.getUniqueId());
        return fin != null && fin > System.currentTimeMillis();
    }

    // Chaque seconde : affiche le temps restant et termine les combats
    private void majCombat() {
        long maintenant = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = enCombatJusqua.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entree = it.next();
            long reste = entree.getValue() - maintenant;
            Player p = Bukkit.getPlayer(entree.getKey());
            if (reste <= 0) {
                it.remove();
                if (p != null) p.sendActionBar(Component.text("Tu n'es plus en combat.", NamedTextColor.GREEN));
            } else if (p != null) {
                p.sendActionBar(Component.text("En combat : " + ((reste + 999) / 1000) + " s - ne te déconnecte pas",
                        NamedTextColor.RED));
            }
        }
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
        if (getConfig().getBoolean("combat-admins-exemptes", false) && joueur.hasPermission("berger.admin")) return;
        e.setCancelled(true);
        joueur.sendMessage(rouge("Tu es en combat : commandes bloquées encore " + ((reste + 999) / 1000) + " s."));
    }

    @EventHandler
    public void onMort(PlayerDeathEvent e) {
        enCombatJusqua.remove(e.getEntity().getUniqueId());
    }

    // Anti-déco en combat : si un joueur quitte pendant un combat, il meurt et lâche son inventaire
    @EventHandler
    public void onDepart(PlayerQuitEvent e) {
        Player joueur = e.getPlayer();
        UUID id = joueur.getUniqueId();
        retirerPresseur(id);
        Long fin = enCombatJusqua.remove(id);
        retirerBonusLance(joueur);
        BukkitTask tacheCreatif = expirationsCreatifTemp.remove(id);
        if (tacheCreatif != null) tacheCreatif.cancel();

        boolean enCombat = fin != null && fin > System.currentTimeMillis();
        if (enCombat && getConfig().getBoolean("anti-deco-combat", true) && !getServer().isStopping()) {
            // Tout tombe par terre (armure et main gauche comprises), même avec keepInventory, puis il meurt
            Location lieu = joueur.getLocation();
            PlayerInventory inv = joueur.getInventory();
            for (ItemStack objet : inv.getContents()) {
                if (objet != null && objet.getType() != Material.AIR) {
                    lieu.getWorld().dropItemNaturally(lieu, objet);
                }
            }
            inv.clear();
            joueur.setHealth(0.0);
            Bukkit.broadcast(Component.text(joueur.getName() + " s'est déconnecté en plein combat !", NamedTextColor.RED));
        }
    }

    // ------------------------------------------------------------------
    // Wardens désactivés
    // ------------------------------------------------------------------

    @EventHandler
    public void onApparition(CreatureSpawnEvent e) {
        if (e.getEntityType() == EntityType.WARDEN && getConfig().getBoolean("desactiver-wardens", true)) {
            e.setCancelled(true);
            return;
        }

        // Économie de RAM : on limite le nombre d'êtres vivants par chunk
        // pour les apparitions naturelles et les élevages (pas les spawners, villageois ni golems)
        int max = getConfig().getInt("optimisation-max-entites-par-chunk", 40);
        if (max <= 0) return;
        CreatureSpawnEvent.SpawnReason raison = e.getSpawnReason();
        if (raison != CreatureSpawnEvent.SpawnReason.NATURAL && raison != CreatureSpawnEvent.SpawnReason.BREEDING) return;
        if (e.getEntityType() == EntityType.VILLAGER || e.getEntityType() == EntityType.IRON_GOLEM) return;

        int nombre = 0;
        for (Entity ent : e.getLocation().getChunk().getEntities()) {
            if (ent instanceof LivingEntity && !(ent instanceof Player)) nombre++;
        }
        if (nombre >= max) e.setCancelled(true);
    }

    // Supprime les objets au sol plus vieux que le nombre de secondes donné
    private void nettoyerObjets(int secondes) {
        for (World monde : getServer().getWorlds()) {
            for (Item objet : monde.getEntitiesByClass(Item.class)) {
                if (objet.getTicksLived() > secondes * 20) objet.remove();
            }
        }
    }

    // ------------------------------------------------------------------
    // Attribute swap avec la lance (Lunge)
    // En passant la barre rapide sur une lance, le premier coup (jab) est sans
    // cooldown : le Lunge part tout de suite. La masse n'est pas modifiée.
    // ------------------------------------------------------------------

    private boolean estLance(ItemStack objet) {
        return objet != null && objet.getType().name().endsWith("_SPEAR");
    }

    private boolean aLunge(ItemStack objet) {
        Enchantment lunge = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("lunge"));
        return lunge != null && objet.containsEnchantment(lunge);
    }

    // Bonus temporaire de vitesse d'attaque : le jab est disponible immédiatement
    private void armerJabLance(Player joueur) {
        AttributeInstance vitesse = joueur.getAttribute(Attribute.ATTACK_SPEED);
        if (vitesse == null) return;
        retirerBonusLance(joueur);
        double bonus = getConfig().getDouble("spear-swap-bonus-vitesse", 1000.0);
        vitesse.addTransientModifier(new AttributeModifier(cleBonusLance, bonus,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        jabArme.add(joueur.getUniqueId());

        int ticks = getConfig().getInt("spear-swap-duree-ticks", 40);
        if (ticks > 0) {
            BukkitTask tache = getServer().getScheduler().runTaskLater(this, () -> retirerBonusLance(joueur), ticks);
            expirationsJab.put(joueur.getUniqueId(), tache);
        }
    }

    private void retirerBonusLance(Player joueur) {
        jabArme.remove(joueur.getUniqueId());
        BukkitTask tache = expirationsJab.remove(joueur.getUniqueId());
        if (tache != null) tache.cancel();
        AttributeInstance vitesse = joueur.getAttribute(Attribute.ATTACK_SPEED);
        if (vitesse != null) vitesse.removeModifier(cleBonusLance);
    }

    // Changement d'objet dans la barre rapide : lance -> coup gratuit, autre objet -> bonus retiré
    @EventHandler
    public void onChangementObjet(PlayerItemHeldEvent e) {
        if (!getConfig().getBoolean("spear-swap-actif", true)) return;
        Player joueur = e.getPlayer();
        ItemStack nouveau = joueur.getInventory().getItem(e.getNewSlot());
        boolean lungeOk = !getConfig().getBoolean("spear-swap-lunge-seulement", false)
                || (nouveau != null && aLunge(nouveau));
        if (estLance(nouveau) && lungeOk) {
            armerJabLance(joueur);
        } else {
            retirerBonusLance(joueur);
        }
    }

    // Dès le premier coup, on retire le bonus un instant plus tard (le Lunge a eu le temps de partir)
    @EventHandler
    public void onSwingLance(PlayerAnimationEvent e) {
        Player joueur = e.getPlayer();
        if (!jabArme.contains(joueur.getUniqueId())) return;
        if (!estLance(joueur.getInventory().getItemInMainHand())) return;
        getServer().getScheduler().runTaskLater(this, () -> retirerBonusLance(joueur), 2L);
    }

    @Override
    public void onDisable() {
        if (serveurPack != null) {
            serveurPack.stop(0);
            serveurPack = null;
        }
        for (Item presseur : presseursPlaque.values()) presseur.remove();
        presseursPlaque.clear();
        for (Player joueur : getServer().getOnlinePlayers()) {
            retirerBonusLance(joueur);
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
        villageois.customName(texte(getConfig().getString("nom", "&6Berger magique")));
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

    // Pose du bloc-métier (capteur sculk calibré par défaut) à côté d'un villageois : il devient berger magique
    @EventHandler
    public void onPose(BlockPlaceEvent e) {
        Material bloc = Material.matchMaterial(getConfig().getString("bloc-metier", "CALIBRATED_SCULK_SENSOR"));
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
        MerchantRecipe emeraude = new MerchantRecipe(new ItemStack(Material.EMERALD, 10), 0, Integer.MAX_VALUE, false);
        emeraude.addIngredient(new ItemStack(Material.EMERALD, 1));
        List<MerchantRecipe> liste = new ArrayList<>();
        liste.add(emeraude);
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

        // Échanges spéciaux (config : echanges-speciaux), par exemple une canne à pêche contre un stack de TNT.
        // "donne" peut aussi valoir ORBITAL_STRIKE_CANNON, ORBITAL_STRIKE_CANNON_V2 ou MARACAS.
        for (Map<?, ?> m : getConfig().getMapList("echanges-speciaux")) {
            Material contre = Material.matchMaterial(String.valueOf(m.get("contre")));
            ItemStack donne = objetSpecial(String.valueOf(m.get("donne")), entier(m.get("nombre-donne"), -1),
                    m.get("enchante") instanceof Boolean b && b);
            if (donne == null || contre == null || !contre.isItem()) {
                getLogger().warning("Échange spécial invalide dans la config : " + m);
                continue;
            }
            int nbContre = Math.max(1, Math.min(entier(m.get("nombre-contre"), 1), contre.getMaxStackSize()));
            MerchantRecipe r = new MerchantRecipe(donne, 0, Integer.MAX_VALUE, false);
            r.addIngredient(new ItemStack(contre, nbContre));
            liste.add(r);
        }
        return liste;
    }

    // Objet reçu dans un échange spécial : un de nos objets, ou n'importe quel objet Minecraft
    // (nombre <= 0 : un stack complet pour les objets normaux)
    private ItemStack objetSpecial(String nom, int nombre, boolean enchante) {
        String cle = nom.trim().toUpperCase();
        if (cle.equals("ORBITAL_STRIKE_CANNON")) return creerCanon(1);
        if (cle.equals("ORBITAL_STRIKE_CANNON_V2")) return creerCanon(2);
        if (cle.equals("ORBITAL_STRIKE_CANNON_V3")) return creerCanon(3);
        if (cle.equals("MARACAS")) return creerMaracas();
        Material m = Material.matchMaterial(cle);
        if (m == null || !m.isItem()) return null;
        int max = m.getMaxStackSize();
        ItemStack objet = new ItemStack(m, nombre <= 0 ? max : Math.min(nombre, max));
        if (enchante) enchanterTout(objet);
        return objet;
    }

    // Ajoute tous les enchantements du jeu possibles sur l'objet, au niveau maximum,
    // sauf ceux de la liste enchantements-exclus du config.yml (les conflits sont ignorés)
    private void enchanterTout(ItemStack objet) {
        Set<String> exclus = new HashSet<>();
        for (String nom : getConfig().getStringList("enchantements-exclus")) {
            exclus.add(nom.trim().toLowerCase());
        }
        ItemMeta meta = objet.getItemMeta();
        for (Enchantment ench : Registry.ENCHANTMENT) {
            if (exclus.contains(ench.getKey().getKey())) continue;
            if (!ench.canEnchantItem(objet)) continue;
            meta.addEnchant(ench, ench.getMaxLevel(), true);
        }
        objet.setItemMeta(meta);
    }

    private int entier(Object valeur, int parDefaut) {
        return valeur instanceof Number n ? n.intValue() : parDefaut;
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

    // Crée un canon : niveau 1 = Orbital Strike Cannon, 2 = V2, 3 = V3
    private ItemStack creerCanon(int niveau) {
        ItemStack canon = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = canon.getItemMeta();
        String nomConfig = niveau >= 3
                ? getConfig().getString("canon-v3-nom", "&5Orbital Strike Cannon V3")
                : niveau == 2
                ? getConfig().getString("canon-v2-nom", "&6Orbital Strike Cannon V2")
                : getConfig().getString("canon-nom", "&cOrbital Strike Cannon");
        meta.displayName(texte(nomConfig).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(cleCanon, PersistentDataType.BYTE, (byte) niveau);
        canon.setItemMeta(meta);
        return canon;
    }

    // 0 = pas un canon, 1 = canon, 2 = canon V2, 3 = canon V3
    private int niveauCanon(ItemStack objet) {
        if (objet == null || objet.getType() != Material.FISHING_ROD || !objet.hasItemMeta()) return 0;
        Byte niveau = objet.getItemMeta().getPersistentDataContainer().get(cleCanon, PersistentDataType.BYTE);
        return niveau == null ? 0 : niveau;
    }

    // Recette : canne à pêche au centre, 8 TNT autour.
    // Si l'objet du centre est déjà un canon, le résultat passe au niveau suivant : canon -> V2 -> V3 (voir onPreparationCraft).
    private void ajouterRecetteCanon() {
        if (!getConfig().getBoolean("crafts-actifs", false)) return;
        ShapedRecipe recette = new ShapedRecipe(cleRecetteCanon, creerCanon(1));
        recette.shape("TTT", "TRT", "TTT");
        recette.setIngredient('T', Material.TNT);
        recette.setIngredient('R', Material.FISHING_ROD);
        getServer().addRecipe(recette);
    }

    @EventHandler
    public void onPreparationCraft(PrepareItemCraftEvent e) {
        if (!(e.getRecipe() instanceof ShapedRecipe recette) || !recette.getKey().equals(cleRecetteCanon)) return;
        ItemStack[] grille = e.getInventory().getMatrix();
        if (grille.length < 9) return;
        int niveau = niveauCanon(grille[4]);
        if (niveau == 1) {
            e.getInventory().setResult(creerCanon(2));   // canon + 8 TNT = canon V2
        } else if (niveau == 2) {
            e.getInventory().setResult(creerCanon(3));   // canon V2 + 8 TNT = canon V3
        } else if (niveau >= 3) {
            e.getInventory().setResult(null);            // la V3 ne s'améliore plus
        }
    }

    // Clic droit avec le canon : il se casse et des TNT tombent du ciel sur le bloc visé
    @EventHandler
    public void onClic(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack objet = e.getItem();
        int niveau = niveauCanon(objet);
        if (niveau == 0) return;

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

        lancerFrappe(joueur, cible.getLocation().add(0.5, 1.0, 0.5), niveau);
    }

    // Fait tomber des TNT amorcées au-dessus de la cible (niveau 1 = canon, 2 = V2, 3 = V3).
    // Elles apparaissent par paquets sur quelques ticks, pour ne pas figer le serveur.
    private void lancerFrappe(Player joueur, Location centre, int niveau) {
        World monde = centre.getWorld();
        String prefixe = niveau >= 3 ? "canon-v3-" : niveau == 2 ? "canon-v2-" : "canon-";
        int nombre = Math.max(1, Math.min(
                getConfig().getInt(prefixe + "nombre-tnt", niveau >= 3 ? 1000 : niveau == 2 ? 400 : 200),
                niveau >= 3 ? 1000 : niveau == 2 ? 500 : 200));
        double rayon = getConfig().getDouble(prefixe + "rayon", niveau >= 3 ? 30 : niveau == 2 ? 20 : 12);
        double hauteur = getConfig().getDouble(prefixe + "hauteur", niveau >= 3 ? 5 : niveau == 2 ? 50 : 40);
        double alea = Math.max(0, getConfig().getDouble(prefixe + "hauteur-aleatoire", niveau >= 3 ? 0 : 15));
        float puissance = (float) Math.max(1.0, Math.min(
                getConfig().getDouble(prefixe + "puissance", niveau == 2 ? 8 : 4), 15.0));
        int parTick = Math.max(10, Math.min(getConfig().getInt("canon-tnt-par-tick", 100), 500));
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        int[] fait = {0};

        getServer().getScheduler().runTaskTimer(this, tache -> {
            int limite = Math.min(nombre, fait[0] + parTick);
            for (; fait[0] < limite; fait[0]++) {
                double x = centre.getX() + hasard.nextDouble(-rayon, rayon);
                double z = centre.getZ() + hasard.nextDouble(-rayon, rayon);
                // On ne charge pas de nouvelle zone pour une TNT : on saute les chunks non chargés
                if (!monde.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)) continue;
                double y = Math.min(centre.getY() + hauteur + (alea > 0 ? hasard.nextDouble(0, alea) : 0),
                        monde.getMaxHeight() - 1);
                int delai = hasard.nextInt(40, 100);
                monde.spawn(new Location(monde, x, y, z), TNTPrimed.class, tnt -> {
                    tnt.setFuseTicks(delai);
                    tnt.setYield(puissance);
                    tnt.setSource(joueur);
                    tnt.getPersistentDataContainer().set(cleTnt, PersistentDataType.BYTE, (byte) 1);
                });
            }
            if (fait[0] >= nombre) tache.cancel();
        }, 0L, 1L);
    }

    // ------------------------------------------------------------------
    // Créatif temporaire : 9 blocs de netherite à la table de craft.
    // Clic droit : passe en créatif pendant 1 minute, puis repasse en survie tout seul.
    // L'objet se casse (se consomme) à l'utilisation.
    // ------------------------------------------------------------------

    private ItemStack creerCreatifTemp() {
        ItemStack objet = new ItemStack(Material.NETHERITE_INGOT);
        ItemMeta meta = objet.getItemMeta();
        meta.displayName(texte(getConfig().getString("creatif-temp-nom", "&bCréatif temporaire"))
                .decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(cleCreatifTemp, PersistentDataType.BYTE, (byte) 1);
        objet.setItemMeta(meta);
        return objet;
    }

    private boolean estCreatifTemp(ItemStack objet) {
        return objet != null && objet.hasItemMeta()
                && objet.getItemMeta().getPersistentDataContainer().has(cleCreatifTemp, PersistentDataType.BYTE);
    }

    // Recette : 9 blocs de netherite (remplit toute la table de craft)
    private void ajouterRecetteCreatifTemp() {
        if (!getConfig().getBoolean("crafts-actifs", false)) return;
        if (!getConfig().getBoolean("creatif-temp-actif", true)) return;
        ShapedRecipe recette = new ShapedRecipe(cleRecetteCreatifTemp, creerCreatifTemp());
        recette.shape("NNN", "NNN", "NNN");
        recette.setIngredient('N', Material.NETHERITE_BLOCK);
        getServer().addRecipe(recette);
    }

    @EventHandler
    public void onClicCreatifTemp(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        ItemStack objet = e.getItem();
        if (!estCreatifTemp(objet)) return;

        e.setCancelled(true);
        Player joueur = e.getPlayer();
        if (!joueur.hasPermission("berger.creatiftemp")) return;
        if (!getConfig().getBoolean("creatif-temp-actif", true)) return;

        UUID id = joueur.getUniqueId();
        if (expirationsCreatifTemp.containsKey(id)) {
            joueur.sendMessage(rouge("Tu es déjà en créatif temporaire."));
            return;
        }

        // L'objet se casse (se consomme)
        objet.setAmount(objet.getAmount() - 1);

        GameMode avant = joueur.getGameMode();
        joueur.setGameMode(GameMode.CREATIVE);
        joueur.sendMessage(Component.text("Créatif activé pour 1 minute.", NamedTextColor.AQUA));
        joueur.playSound(joueur.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.6f);

        int secondes = Math.max(1, getConfig().getInt("creatif-temp-duree-secondes", 60));
        BukkitTask tache = getServer().getScheduler().runTaskLater(this, () -> {
            expirationsCreatifTemp.remove(id);
            if (!joueur.isOnline()) return;
            // On ne force le retour en survie que si le joueur n'a pas changé de mode lui-même
            // (un admin resté en créatif par ses propres moyens n'est pas remis en survie de force)
            if (joueur.getGameMode() == GameMode.CREATIVE) {
                joueur.setGameMode(avant == GameMode.CREATIVE ? GameMode.SURVIVAL : avant);
                joueur.sendMessage(Component.text("Retour en survie.", NamedTextColor.GRAY));
            }
        }, 20L * secondes);
        expirationsCreatifTemp.put(id, tache);
    }

    // ------------------------------------------------------------------
    // Maracas (sculk sensor + bâton) : chantent « La Cucaracha » et font danser l'adversaire
    // ------------------------------------------------------------------

    // Mélodie traditionnelle jouée avec des notes de guitare.
    // {demi-ton, durée en ticks} : 0 = fa# grave, 12 = fa# médium, -1 = silence
    private static final int[][] CUCARACHA = {
            {6, 2}, {6, 2}, {6, 2}, {11, 5}, {15, 8}, {-1, 4},
            {6, 2}, {6, 2}, {6, 2}, {11, 5}, {15, 8}, {-1, 4},
            {11, 3}, {11, 3}, {10, 3}, {10, 3}, {8, 3}, {8, 3}, {6, 10}
    };
    private static final long DUREE_CHANT_MS = 4000L;

    // ------------------------------------------------------------------
    // Coke (objet de farce) : sucre + poudre de glowstone + redstone en ligne.
    // Clic droit : on la « mange », ce qui donne poison et nausée.
    // La recette apparaît dans le livre de recettes (coke-visible-livre).
    // ------------------------------------------------------------------

    private ItemStack creerCoke() {
        ItemStack objet = new ItemStack(Material.SUGAR);
        ItemMeta meta = objet.getItemMeta();
        meta.displayName(texte(getConfig().getString("coke-nom", "&fCoke")).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(cleCoke, PersistentDataType.BYTE, (byte) 1);
        objet.setItemMeta(meta);
        return objet;
    }

    private boolean estCoke(ItemStack objet) {
        return objet != null && objet.hasItemMeta()
                && objet.getItemMeta().getPersistentDataContainer().has(cleCoke, PersistentDataType.BYTE);
    }

    private void ajouterRecetteCoke() {
        if (!getConfig().getBoolean("coke-actif", true)) return;
        ShapedRecipe recette = new ShapedRecipe(cleRecetteCoke, creerCoke());
        recette.shape("SGR");
        recette.setIngredient('S', Material.SUGAR);
        recette.setIngredient('G', Material.GLOWSTONE_DUST);
        recette.setIngredient('R', Material.REDSTONE);
        getServer().addRecipe(recette);
    }

    @EventHandler
    public void onClicCoke(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        ItemStack objet = e.getItem();
        if (!estCoke(objet)) return;
        e.setCancelled(true);
        if (!getConfig().getBoolean("coke-actif", true)) return;
        Player joueur = e.getPlayer();
        objet.setAmount(objet.getAmount() - 1);
        int poison = Math.max(1, getConfig().getInt("coke-poison-secondes", 20));
        int nausee = Math.max(1, getConfig().getInt("coke-nausee-secondes", 3600));
        joueur.addPotionEffect(new PotionEffect(PotionEffectType.POISON, poison * 20, 0));
        joueur.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, nausee * 20, 0));
        joueur.playSound(joueur.getLocation(), Sound.ENTITY_GENERIC_EAT, 1f, 1f);
    }

    // Message troll : de temps en temps, un joueur au hasard reçoit un message dans le chat
    // (lui seul le voit). Si troll-lien est rempli, le message est cliquable (clic volontaire).
    private void messageTroll() {
        List<String> messages = getConfig().getStringList("troll-messages");
        if (messages.isEmpty()) return;
        List<Player> joueurs = new ArrayList<>(getServer().getOnlinePlayers());
        if (joueurs.isEmpty()) return;
        Player cible = joueurs.get(ThreadLocalRandom.current().nextInt(joueurs.size()));
        String brut = messages.get(ThreadLocalRandom.current().nextInt(messages.size()));
        Component message = texte(brut);
        String lien = getConfig().getString("troll-lien", "").trim();
        if (lien.startsWith("http://") || lien.startsWith("https://")) {
            message = message.clickEvent(ClickEvent.openUrl(lien));
        }
        cible.sendMessage(message);
    }

    // ------------------------------------------------------------------
    // Canne à pêche sur une plaque de pression (pour les chambres de stase)
    // Quand ton hameçon est posé sur une plaque de pression, un objet invisible la garde
    // enfoncée, même si tu changes de dimension (le jeu retire normalement l'hameçon).
    // Clic droit avec une canne à pêche : la plaque se relâche.
    // ------------------------------------------------------------------

    private boolean surPlaque(Location lieu) {
        return Tag.PRESSURE_PLATES.isTagged(lieu.getBlock().getType())
                || Tag.PRESSURE_PLATES.isTagged(lieu.clone().subtract(0, 0.2, 0).getBlock().getType());
    }

    private void majCannePlaque() {
        for (Player joueur : getServer().getOnlinePlayers()) {
            org.bukkit.entity.FishHook hamecon = joueur.getFishHook();
            if (hamecon == null || !hamecon.isValid()) continue;
            if (presseursPlaque.containsKey(joueur.getUniqueId())) continue;
            Location lieu = hamecon.getLocation();
            if (!surPlaque(lieu)) continue;
            Location centre = lieu.getBlock().getLocation().add(0.5, 0.1, 0.5);
            if (!Tag.PRESSURE_PLATES.isTagged(lieu.getBlock().getType())) {
                centre = lieu.clone().subtract(0, 0.2, 0).getBlock().getLocation().add(0.5, 0.1, 0.5);
            }
            Item presseur = centre.getWorld().dropItem(centre, new ItemStack(Material.STICK), objet -> {
                objet.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                objet.setGravity(false);
                objet.setPickupDelay(32767);   // ne peut jamais être ramassé
                objet.setUnlimitedLifetime(true);
                objet.setInvulnerable(true);
                objet.setVisibleByDefault(false);
            });
            presseursPlaque.put(joueur.getUniqueId(), presseur);
        }
    }

    private void retirerPresseur(UUID id) {
        Item presseur = presseursPlaque.remove(id);
        if (presseur != null) presseur.remove();
    }

    @EventHandler
    public void onClicCannePlaque(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getItem() == null || e.getItem().getType() != Material.FISHING_ROD) return;
        retirerPresseur(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------
    // Pigeons : des perroquets gris nommés « Pigeon » qui apparaissent dans la nature
    // (prairies, forêts...). Ils s'apprivoisent avec des graines et dansent quand un
    // jukebox joue à côté, comme tous les perroquets. Le pack de ressources leur donne
    // l'apparence d'un pigeon. Les pigeons sauvages loin de tout joueur sont retirés
    // pour ne pas surcharger le serveur ; les pigeons apprivoisés restent.
    // ------------------------------------------------------------------

    private boolean estPigeon(Entity entite) {
        return entite instanceof org.bukkit.entity.Parrot
                && entite.getPersistentDataContainer().has(clePigeon, PersistentDataType.BYTE);
    }

    private void majPigeons() {
        int rayonNettoyage = Math.max(48, getConfig().getInt("pigeons-rayon-disparition", 96));
        // 1) on retire les pigeons sauvages trop loin de tous les joueurs
        for (World monde : getServer().getWorlds()) {
            if (monde.getEnvironment() != World.Environment.NORMAL) continue;
            for (org.bukkit.entity.Parrot p : monde.getEntitiesByClass(org.bukkit.entity.Parrot.class)) {
                if (!estPigeon(p) || p.isTamed()) continue;
                boolean procheJoueur = false;
                for (Player joueur : monde.getPlayers()) {
                    if (joueur.getLocation().distanceSquared(p.getLocation()) < (double) rayonNettoyage * rayonNettoyage) {
                        procheJoueur = true;
                        break;
                    }
                }
                if (!procheJoueur) p.remove();
            }
        }
        // 2) on en fait apparaître autour des joueurs
        double chance = getConfig().getDouble("pigeons-chance", 0.3);
        int max = Math.max(1, getConfig().getInt("pigeons-max-autour", 4));
        int groupe = Math.max(1, getConfig().getInt("pigeons-groupe", 2));
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        for (Player joueur : getServer().getOnlinePlayers()) {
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
            if (!Tag.DIRT.isTagged(sol.getType())) continue;   // herbe, terre, podzol...
            if (!sol.getRelative(0, 1, 0).isEmpty() || !sol.getRelative(0, 2, 0).isEmpty()) continue;
            Location lieu = sol.getLocation().add(0.5, 1, 0.5);
            int nombre = (int) Math.min(groupe, max - autour);
            for (int i = 0; i < nombre; i++) {
                monde.spawn(lieu.clone().add(hasard.nextDouble() - 0.5, 0, hasard.nextDouble() - 0.5),
                        org.bukkit.entity.Parrot.class, p -> {
                    p.setVariant(org.bukkit.entity.Parrot.Variant.GRAY);
                    p.customName(texte(getConfig().getString("pigeons-nom", "Pigeon")));
                    p.setCustomNameVisible(false);
                    p.getPersistentDataContainer().set(clePigeon, PersistentDataType.BYTE, (byte) 1);
                });
            }
        }
    }

    // Texte avec codes couleur « & » (ex : &6 pour l'or, &c pour le rouge)
    private Component texte(String brut) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(brut);
    }

    // Les recettes du canon et des maracas n'apparaissent pas dans le livre de recettes
    // (recettes-visibles-livre: false), mais restent fabricables en posant les objets à la main
    private void majVisibiliteRecettes(Player joueur) {
        boolean visibles = getConfig().getBoolean("recettes-visibles-livre", false);
        for (NamespacedKey cle : new NamespacedKey[]{cleRecetteCanon, cleRecetteMaracas, cleRecetteDuplicateur, cleRecetteCreatifTemp}) {
            if (visibles) {
                joueur.discoverRecipe(cle);
            } else {
                joueur.undiscoverRecipe(cle);
            }
        }
    }

    // Même si le joueur possède les ingrédients, ces recettes ne se débloquent jamais dans le livre
    @EventHandler
    public void onDecouverteRecette(PlayerRecipeDiscoverEvent e) {
        NamespacedKey cle = e.getRecipe();
        if ((cle.equals(cleRecetteCanon) || cle.equals(cleRecetteMaracas) || cle.equals(cleRecetteDuplicateur) || cle.equals(cleRecetteCreatifTemp))
                && !getConfig().getBoolean("recettes-visibles-livre", false)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onConnexion(PlayerJoinEvent e) {
        majVisibiliteRecettes(e.getPlayer());
        if (getConfig().getBoolean("coke-actif", true) && getConfig().getBoolean("coke-visible-livre", true)) {
            e.getPlayer().discoverRecipe(cleRecetteCoke);
        }

        envoyerPack(e.getPlayer());
    }

    // ------------------------------------------------------------------
    // Pack de ressources intégré : le zip est dans le jar du plugin. Au démarrage, le plugin
    // lance un petit serveur web (port pack-port) qui le distribue. À la connexion, le joueur
    // reçoit la demande ; si resourcepack-obligatoire est true, refuser = être déconnecté.
    // ------------------------------------------------------------------

    private static final String LIEN_PACK_GITHUB = "https://raw.githubusercontent.com/xaviermorier016-sys/berger-magique/main/resourcepack/pack-ressources.zip";

    private String lienPack() {
        return getConfig().getString("pack-lien", LIEN_PACK_GITHUB).trim();
    }

    private void demarrerServeurPack() {
        if (!lienPack().isEmpty()) return;   // le pack est téléchargé depuis GitHub : pas besoin de port
        if (!getConfig().getBoolean("pack-integre", true)) return;
        try (InputStream entree = getResource("pack-ressources.zip")) {
            if (entree == null) {
                getLogger().warning("pack-ressources.zip introuvable dans le jar : pas de pack intégré.");
                return;
            }
            packOctets = entree.readAllBytes();
            packSha1 = MessageDigest.getInstance("SHA-1").digest(packOctets);
        } catch (Exception ex) {
            getLogger().warning("Lecture du pack impossible : " + ex.getMessage());
            packOctets = null;
            return;
        }
        int port = getConfig().getInt("pack-port", 25566);
        try {
            serveurPack = HttpServer.create(new InetSocketAddress(port), 0);
            serveurPack.createContext("/pack-ressources.zip", echange -> {
                try {
                    echange.getResponseHeaders().set("Content-Type", "application/zip");
                    echange.sendResponseHeaders(200, packOctets.length);
                    try (OutputStream sortie = echange.getResponseBody()) {
                        sortie.write(packOctets);
                    }
                } finally {
                    echange.close();
                }
            });
            serveurPack.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(2));
            serveurPack.start();
            getLogger().info("Pack de ressources distribué sur le port " + port + ".");
        } catch (IOException ex) {
            getLogger().warning("Impossible d'ouvrir le port " + port + " pour le pack de ressources : "
                    + ex.getMessage() + ". Change pack-port dans la config ou remplis pack-lien.");
            serveurPack = null;
        }
    }

    // Vrai si les joueurs recevront un pack (lien manuel ou pack intégré)
    private boolean packDisponible() {
        return !lienPack().isEmpty() || serveurPack != null;
    }

    private void envoyerPack(Player joueur) {
        String url = lienPack();
        byte[] sha1;
        if (!url.isEmpty()) {
            sha1 = null;   // pas de vérification : le pack sur GitHub peut changer sans casser le téléchargement
        } else if (serveurPack != null) {
            String adresse = getConfig().getString("pack-adresse", "").trim();
            if (adresse.isEmpty()) {
                // l'adresse que le joueur a tapée pour rejoindre le serveur
                InetSocketAddress hote = joueur.getVirtualHost();
                if (hote == null) {
                    getLogger().warning("Adresse du serveur inconnue : remplis pack-adresse dans la config.");
                    return;
                }
                adresse = hote.getHostString();
            }
            url = "http://" + adresse + ":" + getConfig().getInt("pack-port", 25566) + "/pack-ressources.zip";
            sha1 = packSha1;
        } else {
            return;
        }
        joueur.setResourcePack(UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)), url, sha1,
                texte(getConfig().getString("pack-message", "&eAccepte le pack pour jouer : maracas et pigeons !")),
                getConfig().getBoolean("resourcepack-obligatoire", true));
    }

    // Pack obligatoire : refuser = déconnecté. Si le téléchargement échoue (port fermé...),
    // le joueur peut quand même jouer, pour ne bloquer personne.
    @EventHandler
    public void onStatutPack(org.bukkit.event.player.PlayerResourcePackStatusEvent e) {
        if (!getConfig().getBoolean("resourcepack-obligatoire", true)) return;
        switch (e.getStatus()) {
            case DECLINED -> e.getPlayer().kick(texte("&cIl faut accepter le pack de ressources pour jouer sur ce serveur."));
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> getLogger().warning(
                    "Le pack n'a pas pu être téléchargé par " + e.getPlayer().getName()
                    + " (" + e.getStatus() + "). Vérifie que le port pack-port est ouvert.");
            default -> { }
        }
    }

    private byte[] hexVersOctets(String hex) {
        String h = hex == null ? "" : hex.trim();
        if (h.length() != 40) return null;
        byte[] octets = new byte[20];
        try {
            for (int i = 0; i < 20; i++) {
                octets[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return octets;
    }

    private ItemStack creerMaracas() {
        Material base = Material.matchMaterial(getConfig().getString("maracas-objet", "SCULK_SENSOR"));
        if (base == null || !base.isItem()) {
            getLogger().warning("maracas-objet inconnu dans la config, SCULK_SENSOR utilisé.");
            base = Material.SCULK_SENSOR;
        }
        ItemStack maracas = new ItemStack(base);
        ItemMeta meta = maracas.getItemMeta();
        String modele = getConfig().getString("maracas-modele", "");
        if ((modele == null || modele.isBlank()) && packDisponible()) {
            modele = "berger:maracas"; // le plugin envoie lui-même le pack : on utilise la texture
        }
        if (modele != null && !modele.isBlank()) {
            NamespacedKey cleModele = NamespacedKey.fromString(modele.trim());
            if (cleModele != null) {
                meta.setItemModel(cleModele);
            } else {
                getLogger().warning("maracas-modele invalide dans la config : " + modele);
            }
        }
        meta.displayName(texte(getConfig().getString("maracas-nom", "&eMaracas")).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(cleMaracas, PersistentDataType.BYTE, (byte) 1);
        maracas.setItemMeta(meta);
        return maracas;
    }

    private boolean estMaracas(ItemStack objet) {
        return objet != null && objet.hasItemMeta()
                && objet.getItemMeta().getPersistentDataContainer().has(cleMaracas, PersistentDataType.BYTE);
    }

    // Recette : un capteur sculk au-dessus d'un bâton
    private void ajouterRecetteMaracas() {
        if (!getConfig().getBoolean("crafts-actifs", false)) return;
        Material capteur = Material.matchMaterial(getConfig().getString("maracas-capteur", "SCULK_SENSOR"));
        if (capteur == null) {
            getLogger().warning("maracas-capteur inconnu dans la config, SCULK_SENSOR utilisé.");
            capteur = Material.SCULK_SENSOR;
        }
        ShapedRecipe recette = new ShapedRecipe(cleRecetteMaracas, creerMaracas());
        recette.shape("C", "B");
        recette.setIngredient('C', capteur);
        recette.setIngredient('B', Material.STICK);
        getServer().addRecipe(recette);
    }

    // Clic droit avec les maracas : la musique se joue
    @EventHandler
    public void onClicMaracas(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!estMaracas(e.getItem())) return;

        e.setCancelled(true); // pas de pose de bloc, quelle que soit la main
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player joueur = e.getPlayer();
        if (!joueur.hasPermission("berger.maracas")) return;

        long maintenant = System.currentTimeMillis();
        Long dernier = dernierChant.get(joueur.getUniqueId());
        if (dernier != null && maintenant - dernier < DUREE_CHANT_MS) return;
        dernierChant.put(joueur.getUniqueId(), maintenant);
        jouerCucaracha(joueur);
    }

    // Les joueurs de la liste maracas-immunises (ou avec la permission berger.maracas.immunite)
    // ne sont jamais touchés par les maracas
    private boolean estImmunise(Player joueur) {
        if (joueur.hasPermission("berger.maracas.immunite")) return true;
        for (String nom : getConfig().getStringList("maracas-immunises")) {
            if (nom.trim().equalsIgnoreCase(joueur.getName())) return true;
        }
        return false;
    }

    // Coup de maracas sur un joueur ou n'importe quel mob (zombie, squelette...) :
    // il danse et lâche tout ce qu'il porte
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCoupMaracas(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player attaquant) || !(e.getEntity() instanceof LivingEntity cible)) return;
        if (cible.equals(attaquant) || cible instanceof ArmorStand) return;
        if (cible.getPersistentDataContainer().has(cleBerger, PersistentDataType.BYTE)) return;
        if (!estMaracas(attaquant.getInventory().getItemInMainHand())) return;
        if (!attaquant.hasPermission("berger.maracas")) return;
        if (cible instanceof Player joueurCible && estImmunise(joueurCible)) return;

        long maintenant = System.currentTimeMillis();
        long attente = getConfig().getLong("maracas-cooldown-secondes", 10) * 1000L;
        Long dernier = dernierMaracas.get(attaquant.getUniqueId());
        if (dernier != null && maintenant - dernier < attente) return;
        dernierMaracas.put(attaquant.getUniqueId(), maintenant);

        jouerCucaracha(cible);
        faireDanser(cible);
    }

    // Joue la mélodie à l'endroit où se trouve le joueur, note après note
    private void jouerCucaracha(LivingEntity joueur) {
        long delai = 0;
        for (int[] note : CUCARACHA) {
            final int ton = note[0];
            if (ton >= 0) {
                getServer().getScheduler().runTaskLater(this, () -> {
                    if (!joueur.isValid()) return;
                    Location l = joueur.getLocation();
                    float hauteur = (float) Math.pow(2.0, (ton - 12) / 12.0);
                    joueur.getWorld().playSound(l, Sound.BLOCK_NOTE_BLOCK_GUITAR, SoundCategory.RECORDS, 2.0f, hauteur);
                    joueur.getWorld().spawnParticle(Particle.NOTE, l.clone().add(0, 2.2, 0), 1, 0.3, 0.2, 0.3, 0.0);
                }, delai);
            }
            delai += note[1];
        }
    }

    // Tout l'inventaire (armure, main gauche comprises) ou tout l'équipement du mob tombe par terre
    private void lacherEquipement(LivingEntity cible) {
        Location lieu = cible.getLocation();
        World monde = lieu.getWorld();

        if (cible instanceof Player joueur) {
            PlayerInventory inv = joueur.getInventory();
            for (ItemStack objet : inv.getContents()) {
                if (objet != null && objet.getType() != Material.AIR) {
                    monde.dropItemNaturally(lieu, objet);
                }
            }
            inv.clear();
            return;
        }

        EntityEquipment equipement = cible.getEquipment();
        if (equipement != null) {
            for (EquipmentSlot emplacement : EquipmentSlot.values()) {
                try {
                    ItemStack objet = equipement.getItem(emplacement);
                    if (objet != null && objet.getType() != Material.AIR) {
                        monde.dropItemNaturally(lieu, objet.clone());
                        equipement.setItem(emplacement, null);
                    }
                } catch (IllegalArgumentException | UnsupportedOperationException ignore) {
                    // ce mob n'a pas cet emplacement
                }
            }
        }
        // Villageois, chevaux, lamas... : leur inventaire aussi
        if (cible instanceof InventoryHolder titulaire) {
            Inventory inv = titulaire.getInventory();
            for (ItemStack objet : inv.getContents()) {
                if (objet != null && objet.getType() != Material.AIR) {
                    monde.dropItemNaturally(lieu, objet);
                }
            }
            inv.clear();
        }
    }

    // La cible tourne sur elle-même, saute et agite les bras ; ce qu'elle porte tombe par terre
    private void faireDanser(LivingEntity cible) {
        if (getConfig().getBoolean("maracas-fait-lacher-inventaire", true)) {
            lacherEquipement(cible);
        }

        int duree = Math.max(1, getConfig().getInt("maracas-danse-secondes", 5)) * 20;
        int[] ecoules = {0};
        getServer().getScheduler().runTaskTimer(this, tache -> {
            if (!cible.isValid() || cible.isDead() || ecoules[0] >= duree) {
                tache.cancel();
                return;
            }
            Location l = cible.getLocation();
            cible.setRotation(l.getYaw() + 40f, l.getPitch());
            if (ecoules[0] % 4 == 0) {
                cible.swingMainHand();
            } else {
                cible.swingOffHand();
            }
            if (ecoules[0] % 10 == 0 && cible.isOnGround()) {
                cible.setVelocity(cible.getVelocity().setY(0.35));
            }
            ecoules[0] += 2;
        }, 0L, 2L);
    }

    // ------------------------------------------------------------------
    // Duplicateur de TNT : un dropper spécial. Clic droit dessus avec des TNT en main
    // (sans être accroupi) : le stack de TNT est multiplié.
    // ------------------------------------------------------------------

    private ItemStack creerDuplicateur() {
        ItemStack objet = new ItemStack(Material.DROPPER);
        ItemMeta meta = objet.getItemMeta();
        meta.displayName(texte(getConfig().getString("duplicateur-nom", "&cDuplicateur de TNT")).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(cleDuplicateur, PersistentDataType.BYTE, (byte) 1);
        objet.setItemMeta(meta);
        return objet;
    }

    private boolean estObjetDuplicateur(ItemStack objet) {
        return objet != null && objet.getType() == Material.DROPPER && objet.hasItemMeta()
                && objet.getItemMeta().getPersistentDataContainer().has(cleDuplicateur, PersistentDataType.BYTE);
    }

    private boolean estBlocDuplicateur(Block bloc) {
        return bloc.getType() == Material.DROPPER && bloc.getState() instanceof Dropper dropper
                && dropper.getPersistentDataContainer().has(cleDuplicateur, PersistentDataType.BYTE);
    }

    // Recette : dropper au centre, 8 TNT autour
    private void ajouterRecetteDuplicateur() {
        if (!getConfig().getBoolean("crafts-actifs", false)) return;
        ShapedRecipe recette = new ShapedRecipe(cleRecetteDuplicateur, creerDuplicateur());
        recette.shape("TTT", "TDT", "TTT");
        recette.setIngredient('T', Material.TNT);
        recette.setIngredient('D', Material.DROPPER);
        getServer().addRecipe(recette);
    }

    // Le bloc posé garde la marque du duplicateur
    @EventHandler(ignoreCancelled = true)
    public void onPoseDuplicateur(BlockPlaceEvent e) {
        if (!estObjetDuplicateur(e.getItemInHand())) return;
        if (e.getBlockPlaced().getState() instanceof Dropper dropper) {
            dropper.getPersistentDataContainer().set(cleDuplicateur, PersistentDataType.BYTE, (byte) 1);
            boolean ok = dropper.update(true);
            e.getPlayer().sendMessage(ok
                    ? Component.text("Duplicateur de TNT posé : clic droit dessus avec des TNT en main.", NamedTextColor.GREEN)
                    : rouge("Le duplicateur n'a pas pu être activé."));
        }
    }

    // Cassé, il redonne un duplicateur (pas un dropper normal)
    @EventHandler(ignoreCancelled = true)
    public void onCasseDuplicateur(BlockBreakEvent e) {
        if (!estBlocDuplicateur(e.getBlock())) return;
        e.setDropItems(false);
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) {
            Location l = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
            l.getWorld().dropItemNaturally(l, creerDuplicateur());
        }
    }

    @EventHandler
    public void onClicDuplicateur(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block bloc = e.getClickedBlock();
        if (bloc == null || !estBlocDuplicateur(bloc)) return;
        Player joueur = e.getPlayer();
        ItemStack main = joueur.getInventory().getItemInMainHand();
        // accroupi sans TNT : on ouvre le dropper normalement ; avec des TNT, on duplique même accroupi
        if (joueur.isSneaking() && main.getType() != Material.TNT) return;

        e.setCancelled(true);
        if (!joueur.hasPermission("berger.duplicateur")) return;
        if (main.getType() != Material.TNT) {
            joueur.sendMessage(Component.text("Tiens des TNT en main et fais clic droit sur le duplicateur.", NamedTextColor.GRAY));
            return;
        }
        int fois = Math.max(2, getConfig().getInt("duplicateur-multiplicateur", 2));
        int nouveau = Math.min(Material.TNT.getMaxStackSize(), main.getAmount() * fois);
        if (nouveau <= main.getAmount()) {
            joueur.sendMessage(Component.text("Ton stack de TNT est déjà plein.", NamedTextColor.GRAY));
            return;
        }
        ItemStack stack = main.clone();
        stack.setAmount(nouveau);
        joueur.getInventory().setItemInMainHand(stack);
        Location l = bloc.getLocation().add(0.5, 1.1, 0.5);
        l.getWorld().playSound(l, Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.6f);
        l.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l, 12, 0.3, 0.2, 0.3, 0.0);
    }

    // ------------------------------------------------------------------
    // Duplicateur de TNT en redstone : un piston qui pousse ou tire un bloc de TNT
    // fait apparaître du TNT en plus. Géré par le plugin, sans réglage de Paper.
    // ------------------------------------------------------------------

    private final Map<Long, Integer> dernierPistonTnt = new HashMap<>();

    private void dupliquerTntPiston(Block piston, List<Block> deplaces) {
        if (!getConfig().getBoolean("piston-duplique-tnt", true)) return;
        int tick = Bukkit.getCurrentTick();
        int delai = Math.max(0, getConfig().getInt("piston-tnt-delai-ticks", 20));
        Integer dernier = dernierPistonTnt.get(piston.getBlockKey());
        if (dernier != null && tick - dernier < delai) return;

        int quantite = Math.max(1, Math.min(getConfig().getInt("piston-tnt-quantite", 1), 64));
        boolean fait = false;
        for (Block bloc : deplaces) {
            if (bloc.getType() == Material.TNT) {
                Location l = bloc.getLocation().add(0.5, 0.5, 0.5);
                bloc.getWorld().dropItem(l, new ItemStack(Material.TNT, quantite));
                fait = true;
            }
        }
        if (fait) {
            if (dernierPistonTnt.size() > 2000) dernierPistonTnt.clear();
            dernierPistonTnt.put(piston.getBlockKey(), tick);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPousse(BlockPistonExtendEvent e) {
        dupliquerTntPiston(e.getBlock(), e.getBlocks());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonTire(BlockPistonRetractEvent e) {
        dupliquerTntPiston(e.getBlock(), e.getBlocks());
    }

    // ------------------------------------------------------------------
    // Retour de la TNT : quand un mouvement de piston allume une TNT (elle disparaît),
    // un bloc de TNT réapparaît au même endroit un instant plus tard.
    // ------------------------------------------------------------------

    private record MouvementPiston(UUID monde, int x, int y, int z, int tick) {}

    private final List<MouvementPiston> mouvementsPiston = new ArrayList<>();
    private final Map<Long, Integer> dernierRetourTnt = new HashMap<>();

    private void noterMouvementPiston(Block piston) {
        if (!getConfig().getBoolean("piston-tnt-respawn", true)) return;
        int tick = Bukkit.getCurrentTick();
        mouvementsPiston.removeIf(m -> tick - m.tick() > 20);
        if (mouvementsPiston.size() > 500) mouvementsPiston.clear();
        mouvementsPiston.add(new MouvementPiston(piston.getWorld().getUID(), piston.getX(), piston.getY(), piston.getZ(), tick));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonPousseNote(BlockPistonExtendEvent e) {
        noterMouvementPiston(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonTireNote(BlockPistonRetractEvent e) {
        noterMouvementPiston(e.getBlock());
    }

    // Une TNT allumée par la redstone peu après un mouvement de piston proche : elle revient
    @EventHandler(ignoreCancelled = true)
    public void onTntAllumee(TNTPrimeEvent e) {
        if (!getConfig().getBoolean("piston-tnt-respawn", true)) return;
        if (e.getCause() != TNTPrimeEvent.PrimeCause.REDSTONE) return;

        Block bloc = e.getBlock();
        int tick = Bukkit.getCurrentTick();
        int rayon = Math.max(1, getConfig().getInt("piston-tnt-rayon", 6));
        boolean pistonProche = false;
        for (MouvementPiston m : mouvementsPiston) {
            if (tick - m.tick() > 10 || !m.monde().equals(bloc.getWorld().getUID())) continue;
            long dx = m.x() - bloc.getX();
            long dy = m.y() - bloc.getY();
            long dz = m.z() - bloc.getZ();
            if (dx * dx + dy * dy + dz * dz <= (long) rayon * rayon) {
                pistonProche = true;
                break;
            }
        }
        if (!pistonProche) return;

        // Au plus un retour par endroit et par pause, pour éviter une boucle infinie
        long cle = bloc.getBlockKey();
        Integer dernier = dernierRetourTnt.get(cle);
        int pause = Math.max(1, getConfig().getInt("piston-tnt-respawn-pause-ticks", 20));
        if (dernier != null && tick - dernier < pause) return;
        if (dernierRetourTnt.size() > 2000) dernierRetourTnt.clear();
        dernierRetourTnt.put(cle, tick);

        Location lieu = bloc.getLocation();
        int delai = Math.max(1, getConfig().getInt("piston-tnt-respawn-delai-ticks", 2));
        getServer().getScheduler().runTaskLater(this, () -> {
            Block b = lieu.getBlock();
            if (b.getType().isAir()) b.setType(Material.TNT, false); // sans mise à jour : elle ne se rallume pas aussitôt
        }, delai);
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
