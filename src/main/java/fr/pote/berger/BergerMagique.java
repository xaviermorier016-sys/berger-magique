package fr.pote.berger;

import io.papermc.paper.event.player.PlayerTradeEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.List;

public class BergerMagique extends JavaPlugin implements Listener {

    private NamespacedKey cleBerger;
    private NamespacedKey cleEchanges;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cleBerger = new NamespacedKey(this, "berger_magique");
        cleEchanges = new NamespacedKey(this, "echanges");
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("berger").setExecutor(this);
    }

    // /berger : fait apparaître le berger magique à ta position (tout le monde par défaut)
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player joueur)) {
            sender.sendMessage("Commande réservée aux joueurs.");
            return true;
        }
        joueur.getWorld().spawn(joueur.getLocation(), Villager.class, this::transformer);
        joueur.sendMessage("Berger magique créé.");
        return true;
    }

    // Transforme un villageois (nouveau ou existant) en berger magique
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

    // Échanges de départ : un trade de berger tout simple
    private List<MerchantRecipe> recettesDebut() {
        MerchantRecipe laine = new MerchantRecipe(new ItemStack(Material.EMERALD, 1), 0, Integer.MAX_VALUE, false);
        laine.addIngredient(new ItemStack(Material.WHITE_WOOL, 10));
        List<MerchantRecipe> liste = new ArrayList<>();
        liste.add(laine);
        return liste;
    }

    // Une fois maître : 1 bloc de terre -> un stack complet de chaque bloc de la config
    private List<MerchantRecipe> recettesMaitre() {
        List<MerchantRecipe> liste = recettesDebut();
        for (String nom : getConfig().getStringList("blocs")) {
            Material m = Material.matchMaterial(nom);
            if (m == null || !m.isItem()) {
                getLogger().warning("Bloc inconnu dans la config : " + nom);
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
}
