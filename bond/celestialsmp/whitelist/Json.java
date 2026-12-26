package bond.celestialsmp.whitelist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public final class Json {
   private final String s;
   private int i;

   private Json(String var1) {
      this.s = var1;
   }

   public static Object parse(String var0) {
      return (new Json(var0)).value();
   }

   private Object value() {
      this.ws();
      char var1 = this.s.charAt(this.i);
      if (var1 == '{') {
         LinkedHashMap var7 = new LinkedHashMap();
         ++this.i;
         this.ws();

         while(this.s.charAt(this.i) != '}') {
            String var8 = (String)this.value();
            this.ws();
            ++this.i;
            var7.put(var8, this.value());
            this.ws();
            if (this.s.charAt(this.i) == ',') {
               ++this.i;
               this.ws();
            }
         }

         ++this.i;
         return var7;
      } else if (var1 == '[') {
         ArrayList var6 = new ArrayList();
         ++this.i;
         this.ws();

         while(this.s.charAt(this.i) != ']') {
            var6.add(this.value());
            this.ws();
            if (this.s.charAt(this.i) == ',') {
               ++this.i;
               this.ws();
            }
         }

         ++this.i;
         return var6;
      } else if (var1 == '"') {
         return this.string();
      } else {
         int var2;
         for(var2 = this.i; this.i < this.s.length() && ",}] \r\n\t".indexOf(this.s.charAt(this.i)) < 0; ++this.i) {
         }

         Object var10000;
         switch (this.s.substring(var2, this.i)) {
            case "true" -> var10000 = true;
            case "false" -> var10000 = false;
            case "null" -> var10000 = null;
            default -> var10000 = var3.matches("-?\\d+") ? Long.parseLong(var3) : Double.parseDouble(var3);
         }

         return var10000;
      }
   }

   private String string() {
      StringBuilder var1 = new StringBuilder();
      ++this.i;

      for(; this.s.charAt(this.i) != '"'; ++this.i) {
         char var2 = this.s.charAt(this.i);
         if (var2 != '\\') {
            var1.append(var2);
         } else {
            var2 = this.s.charAt(++this.i);
            switch (var2) {
               case 'b':
                  var1.append('\b');
                  break;
               case 'c':
               case 'd':
               case 'e':
               case 'g':
               case 'h':
               case 'i':
               case 'j':
               case 'k':
               case 'l':
               case 'm':
               case 'o':
               case 'p':
               case 'q':
               case 's':
               default:
                  var1.append(var2);
                  break;
               case 'f':
                  var1.append('\f');
                  break;
               case 'n':
                  var1.append('\n');
                  break;
               case 'r':
                  var1.append('\r');
                  break;
               case 't':
                  var1.append('\t');
                  break;
               case 'u':
                  var1.append((char)Integer.parseInt(this.s.substring(this.i + 1, this.i + 5), 16));
                  this.i += 4;
            }
         }
      }

      ++this.i;
      return var1.toString();
   }

   private void ws() {
      while(this.i < this.s.length() && Character.isWhitespace(this.s.charAt(this.i))) {
         ++this.i;
      }

   }

   public static String write(Object var0) {
      if (var0 == null) {
         return "null";
      } else if (!(var0 instanceof Number) && !(var0 instanceof Boolean)) {
         if (var0 instanceof Map) {
            Map var9 = (Map)var0;
            StringJoiner var7 = new StringJoiner(",", "{", "}");
            var9.forEach((var1x, var2x) -> {
               String var10001 = write(var1x.toString());
               var7.add(var10001 + ":" + write(var2x));
            });
            return var7.toString();
         } else if (var0 instanceof List) {
            List var8 = (List)var0;
            StringJoiner var1 = new StringJoiner(",", "[", "]");
            var8.forEach((var1x) -> var1.add(write(var1x)));
            return var1.toString();
         } else {
            StringBuilder var2 = new StringBuilder("\"");

            for(char var6 : var0.toString().toCharArray()) {
               if (var6 != '"' && var6 != '\\') {
                  if (var6 < ' ') {
                     var2.append(String.format("\\u%04x", var6));
                  } else {
                     var2.append(var6);
                  }
               } else {
                  var2.append('\\').append(var6);
               }
            }

            return var2.append('"').toString();
         }
      } else {
         return var0.toString();
      }
   }
}
