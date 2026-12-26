package bond.celestialsmp.whitelist;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.RemoteServerCommandEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class CelestialWhitelist extends JavaPlugin implements Listener, Whitelist {
   private volatile Settings settings;
   private WhitelistService service;
   private DiscordBot bot;

   public void onEnable() {
      this.saveDefaultConfig();

      try {
         AssociationStore var1 = new AssociationStore(this.getDataFolder().toPath().resolve("associations.properties"));
         this.service = new WhitelistService(this, var1, (var1x) -> {
            if (this.isEnabled()) {
               Bukkit.getScheduler().runTask(this, var1x);
            }

         }, () -> this.settings, this.getLogger());
      } catch (Exception var2) {
         this.getLogger().severe("Cannot read associations.properties: " + var2.getMessage());
         this.getServer().getPluginManager().disablePlugin(this);
         return;
      }

      this.getServer().getPluginManager().registerEvents(this, this);
      if (!Bukkit.hasWhitelist()) {
         this.getLogger().warning("The whitelist is OFF. Run /whitelist on to enforce it.");
      }

      this.apply(Bukkit.getConsoleSender());
   }

   public void onDisable() {
      if (this.bot != null) {
         this.bot.shutdown();
      }

      this.bot = null;
   }

   private void apply(CommandSender var1) {
      Settings var2;
      try {
         var2 = this.load();
      } catch (Exception var4) {
         var1.sendMessage("[CelestialWhitelist] Failed to load config.yml: " + var4.getMessage());
         return;
      }

      boolean var3 = this.bot == null || this.bot.isDead() || var2.connectionChanged(this.settings);
      this.settings = var2;
      if (!var3) {
         var1.sendMessage("[CelestialWhitelist] Reloaded. Messages updated.");
      } else {
         if (this.bot != null) {
            this.bot.shutdown();
         }

         this.bot = new DiscordBot(var2, this.service, this.getLogger());
         var1.sendMessage("[CelestialWhitelist] Connecting to Discord...");
         this.bot.start().orTimeout(20L, TimeUnit.SECONDS).whenComplete((var2x, var3x) -> {
            if (this.isEnabled()) {
               Bukkit.getScheduler().runTask(this, () -> var1.sendMessage(var3x == null ? "[CelestialWhitelist] Success: Discord connected." : "[CelestialWhitelist] Failed: " + var3x.getMessage() + " (see console)"));
            }
         });
      }
   }

   private Settings load() throws Exception {
      YamlConfiguration var1 = new YamlConfiguration();
      var1.load(new File(this.getDataFolder(), "config.yml"));
      String var2 = required(var1, "discord.token");
      String var3 = snowflake(var1, "discord.guild-id");
      String var4 = snowflake(var1, "discord.channel-id");
      return new Settings(var2, var3, var4, required(var1, "minecraft.server-ip"), Integer.parseInt(var1.getString("success-embed.color", "#8B5CF6").replace("#", ""), 16), required(var1, "success-embed.title"), required(var1, "success-embed.description"), required(var1, "messages.already-whitelisted"), required(var1, "messages.invalid-username"), required(var1, "messages.failure"), var1.getBoolean("leave-detection.enabled", true));
   }

   private static String required(YamlConfiguration var0, String var1) {
      String var2 = var0.getString(var1, "").strip();
      if (!var2.isEmpty() && !var2.startsWith("PUT_")) {
         return var2;
      } else {
         throw new IllegalArgumentException("set " + var1);
      }
   }

   private static String snowflake(YamlConfiguration var0, String var1) {
      String var2 = required(var0, var1);
      if (!var2.matches("\\d{15,22}")) {
         throw new IllegalArgumentException(var1 + " must be a quoted numeric ID");
      } else {
         return var2;
      }
   }

   private static UUID offlineId(String var0) {
      return UUID.nameUUIDFromBytes(("OfflinePlayer:" + var0).getBytes(StandardCharsets.UTF_8));
   }

   public boolean contains(String var1) {
      boolean var2 = Bukkit.getOnlineMode();
      return Bukkit.getWhitelistedPlayers().stream().anyMatch((var2x) -> var2 ? var1.equalsIgnoreCase(var2x.getName()) : offlineId(var1).equals(var2x.getUniqueId()));
   }

   public UUID add(String var1) {
      OfflinePlayer var2 = Bukkit.getOfflinePlayer(var1);
      if (!Bukkit.getOnlineMode() && !var2.getUniqueId().equals(offlineId(var1))) {
         throw new IllegalStateException("server cache holds " + var1 + " with different capitalisation (" + var2.getName() + ")");
      } else {
         var2.setWhitelisted(true);
         return var2.isWhitelisted() ? var2.getUniqueId() : null;
      }
   }

   public void remove(UUID var1) {
      for(OfflinePlayer var3 : Bukkit.getWhitelistedPlayers()) {
         if (var3.getUniqueId().equals(var1)) {
            var3.setWhitelisted(false);
         }
      }

   }

   private boolean handleReload(CommandSender var1, String var2) {
      if (!var2.strip().toLowerCase(Locale.ROOT).matches("/?(minecraft:)?whitelist\\s+reload")) {
         return false;
      } else if (!var1.hasPermission("celestialsmp.whitelist.reload")) {
         return false;
      } else {
         Bukkit.reloadWhitelist();
         this.apply(var1);
         return true;
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onPlayerCommand(PlayerCommandPreprocessEvent var1) {
      if (this.handleReload(var1.getPlayer(), var1.getMessage())) {
         var1.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onConsoleCommand(ServerCommandEvent var1) {
      if (this.handleReload(var1.getSender(), var1.getCommand())) {
         var1.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onRconCommand(RemoteServerCommandEvent var1) {
      if (this.handleReload(var1.getSender(), var1.getCommand())) {
         var1.setCancelled(true);
      }

   }
}
