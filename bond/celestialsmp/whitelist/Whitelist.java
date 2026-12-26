package bond.celestialsmp.whitelist;

import java.util.UUID;

public interface Whitelist {
   boolean contains(String var1);

   UUID add(String var1);

   void remove(UUID var1);
}
