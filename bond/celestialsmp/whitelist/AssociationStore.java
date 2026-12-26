package bond.celestialsmp.whitelist;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

public final class AssociationStore {
   private final Path file;
   private final Properties data = new Properties();

   public AssociationStore(Path var1) throws IOException {
      this.file = var1;
      if (Files.exists(var1, new LinkOption[0])) {
         BufferedReader var2 = Files.newBufferedReader(var1);

         try {
            this.data.load(var2);
         } catch (Throwable var6) {
            if (var2 != null) {
               try {
                  var2.close();
               } catch (Throwable var5) {
                  var6.addSuppressed(var5);
               }
            }

            throw var6;
         }

         if (var2 != null) {
            var2.close();
         }
      }

   }

   public synchronized void put(UUID var1, String var2, String var3) throws IOException {
      this.data.setProperty(var1.toString(), var2 + ":" + var3);
      this.save();
   }

   public synchronized List<UUID> ownedBy(String var1) {
      return this.data.stringPropertyNames().stream().filter((var2) -> this.data.getProperty(var2).startsWith(var1 + ":")).map(UUID::fromString).toList();
   }

   public synchronized Set<String> owners() {
      HashSet var1 = new HashSet();

      for(String var3 : this.data.stringPropertyNames()) {
         var1.add(this.data.getProperty(var3).split(":")[0]);
      }

      return var1;
   }

   public synchronized void forget(UUID var1) throws IOException {
      this.data.remove(var1.toString());
      this.save();
   }

   private void save() throws IOException {
      Files.createDirectories(this.file.toAbsolutePath().getParent());
      Path var1 = this.file.resolveSibling(String.valueOf(this.file.getFileName()) + ".tmp");
      BufferedWriter var2 = Files.newBufferedWriter(var1);

      try {
         this.data.store(var2, "Do not edit while the server runs");
      } catch (Throwable var6) {
         if (var2 != null) {
            try {
               var2.close();
            } catch (Throwable var5) {
               var6.addSuppressed(var5);
            }
         }

         throw var6;
      }

      if (var2 != null) {
         var2.close();
      }

      Files.move(var1, this.file, StandardCopyOption.REPLACE_EXISTING);
   }
}
