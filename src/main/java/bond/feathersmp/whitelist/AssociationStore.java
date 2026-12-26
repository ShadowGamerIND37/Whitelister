package bond.feathersmp.whitelist;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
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
      if (Files.exists(var1)) {
         try (BufferedReader var2 = Files.newBufferedReader(var1, StandardCharsets.UTF_8)) {
            this.data.load(var2);
         }
      }
   }

   public synchronized void put(UUID var1, String var2, String var3) throws IOException {
      this.data.setProperty(var1.toString(), var2 + ":" + var3);
      this.save();
   }

   public synchronized List<UUID> ownedBy(String var1) {
      ArrayList var2 = new ArrayList();

      for (String var3 : this.data.stringPropertyNames()) {
         String var4 = this.data.getProperty(var3);
         if (var4 != null && var4.startsWith(var1 + ":")) {
            try {
               var2.add(UUID.fromString(var3));
            } catch (IllegalArgumentException var5) {
               // Skip corrupt entries instead of failing the whole lookup.
            }
         }
      }

      return var2;
   }

   public synchronized Set<String> owners() {
      HashSet var1 = new HashSet();

      for (String var2 : this.data.stringPropertyNames()) {
         String var3 = this.data.getProperty(var2);
         if (var3 != null && !var3.isEmpty()) {
            var1.add(var3.split(":", 2)[0]);
         }
      }

      return var1;
   }

   public synchronized void forget(UUID var1) throws IOException {
      if (this.data.remove(var1.toString()) != null) {
         this.save();
      }
   }

   private void save() throws IOException {
      Path var1 = this.file.toAbsolutePath().getParent();
      if (var1 != null) {
         Files.createDirectories(var1);
      }

      Path var2 = this.file.resolveSibling(String.valueOf(this.file.getFileName()) + ".tmp");

      try (BufferedWriter var3 = Files.newBufferedWriter(var2, StandardCharsets.UTF_8)) {
         this.data.store(var3, "Do not edit while the server runs");
      }

      Files.move(var2, this.file, StandardCopyOption.REPLACE_EXISTING);
   }
}
