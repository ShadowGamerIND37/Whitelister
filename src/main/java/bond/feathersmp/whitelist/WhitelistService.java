package bond.feathersmp.whitelist;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public final class WhitelistService {
   private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
   private final Whitelist whitelist;
   private final AssociationStore store;
   private final Executor mainThread;
   private final Supplier<Settings> settings;
   private final Logger log;

   public WhitelistService(Whitelist var1, AssociationStore var2, Executor var3, Supplier<Settings> var4, Logger var5) {
      this.whitelist = var1;
      this.store = var2;
      this.mainThread = var3;
      this.settings = var4;
      this.log = var5;
   }

   public void submit(DiscordBot var1, String var2, String var3, String var4) {
      String var5 = var4 == null ? "" : var4.strip();
      this.mainThread.execute(() -> {
         Settings var5x = (Settings)this.settings.get();
         if (var5x == null) {
            this.log.warning("Ignored whitelist request: plugin settings are not loaded yet");
            return;
         }

         if (!NAME.matcher(var5).matches()) {
            this.reply(var1, var3, var5x, "Invalid username", var5x.invalid(), var2, "");
         } else {
            try {
               if (this.whitelist.contains(var5)) {
                  this.reply(var1, var3, var5x, "Already whitelisted", var5x.duplicate(), var2, var5);
                  return;
               }

               UUID var6 = this.whitelist.add(var5);
               if (var6 == null) {
                  if (this.whitelist.contains(var5)) {
                     this.log.warning(var5 + " was whitelisted but its UUID is unknown, so the Discord link could not be saved");
                     this.reply(var1, var3, var5x, var5x.title(), var5x.description(), var2, var5);
                     return;
                  }

                  throw new IllegalStateException("server did not add the entry");
               }

               try {
                  this.store.put(var6, var2, var5);
               } catch (Exception var8) {
                  this.log.log(Level.SEVERE, var5 + " was whitelisted but the Discord link could not be saved", var8);
               }

               this.log.info("Whitelisted " + var5 + " for Discord user " + var2);
               this.reply(var1, var3, var5x, var5x.title(), var5x.description(), var2, var5);
            } catch (Exception var9) {
               this.log.log(Level.SEVERE, "Could not whitelist " + var5, var9);
               this.reply(var1, var3, var5x, "Whitelist failed", var5x.failure(), var2, var5);
            }

         }
      });
   }

   private void reply(DiscordBot var1, String var2, Settings var3, String var4, String var5, String var6, String var7) {
      String var8 = var5.replace("{user}", "<@" + var6 + ">").replace("{server}", var3.serverIp()).replace("{username}", var7.replace("_", "\\_")).strip();
      var1.deleteMessage(var2);
      var1.sendEmbed(var4, var8, var3.color());
   }

   public void memberLeft(String var1) {
      Settings var2 = (Settings)this.settings.get();
      if (var2 != null && var2.leaveDetection()) {
         this.mainThread.execute(() -> {
            for(UUID var3 : this.store.ownedBy(var1)) {
               try {
                  this.whitelist.remove(var3);
                  this.store.forget(var3);
                  Logger var10000 = this.log;
                  String var10001 = String.valueOf(var3);
                  var10000.info("Removed whitelist entry " + var10001 + ": Discord user " + var1 + " left");
               } catch (Exception var5) {
                  this.log.log(Level.SEVERE, "Could not remove whitelist entry " + String.valueOf(var3), var5);
               }
            }

         });
      }
   }

   public Set<String> linkedUsers() {
      return this.store.owners();
   }
}
