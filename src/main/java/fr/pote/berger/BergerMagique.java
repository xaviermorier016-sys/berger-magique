package fr.pote.berger;

import io.papermc.paper.event.player.PlayerTradeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class BergerMagique extends JavaPlugin implements Listener {

    private NamespacedKey cleBerger;
    private NamespacedKey cleEchanges;
    private NamespacedKey cleCanon;
    private NamespacedKey cleTnt;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cleBerger = new NamespacedKey(this, "berger_magique");
        cleEchanges = new NamespacedKey(this, "echanges");
        cleCanon = new NamespacedKey(this, "canon_orbital");
        cleTnt = new NamespacedKey(this, "tnt_orbital");
        getServer().getPluginManager().registerEvents(this, this);
        ajouterRecetteCanon();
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

    // Par défaut, les TNT du canon ne cassent aucun bloc (réglable dans config.yml)
    @EventHandler
    public void onExplosion(EntityExplodeEvent e) {
        if (!e.getEntity().getPersistentDataContainer().has(cleTnt, PersistentDataType.BYTE)) return;
        if (!getConfig().getBoolean("canon-casse-les-blocs", false)) {
            e.blockList().clear();
        }
    }

    // Par défaut, les TNT du canon ne blessent pas les joueurs (réglable dans config.yml)
    @EventHandler
    public void onDegats(EntityDamageByEntityEvent e) {
        if (!e.getDamager().getPersistentDataContainer().has(cleTnt, PersistentDataType.BYTE)) return;
        if (e.getEntity() instanceof Player && !getConfig().getBoolean("canon-degats-joueurs", false)) {
            e.setCancelled(true);
        }
    }
}
