package bond.feathersmp.whitelist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Minimal JSON parser/serializer (no external dependencies).
 *
 * <p>Parsed values use {@link LinkedHashMap} for objects, {@link ArrayList} for
 * arrays, {@link String} for strings, {@link Long} for integers, {@link Double}
 * for decimals, {@link Boolean} for booleans and {@code null} for JSON null.
 */
public final class Json {
   private final String s;
   private int i;

   private Json(String var1) {
      this.s = var1;
   }

   public static Object parse(String var0) {
      if (var0 == null) {
         throw new IllegalArgumentException("JSON input is null");
      }

      Json var1 = new Json(var0);
      Object var2 = var1.value();
      var1.ws();
      if (var1.i != var1.s.length()) {
         throw new IllegalArgumentException("Trailing characters after JSON value at index " + var1.i);
      }

      return var2;
   }

   private Object value() {
      this.ws();
      if (this.i >= this.s.length()) {
         throw new IllegalArgumentException("Unexpected end of JSON input");
      }

      char var1 = this.s.charAt(this.i);
      if (var1 == '{') {
         return this.object();
      } else if (var1 == '[') {
         return this.array();
      } else if (var1 == '"') {
         return this.string();
      } else {
         return this.literal();
      }
   }

   private Map<String, Object> object() {
      LinkedHashMap var1 = new LinkedHashMap();
      ++this.i;
      this.ws();
      if (this.peek('}')) {
         ++this.i;
         return var1;
      }

      while (true) {
         this.ws();
         if (!this.peek('"')) {
            throw new IllegalArgumentException("Expected string key in object at index " + this.i);
         }

         String var2 = this.string();
         this.ws();
         if (!this.peek(':')) {
            throw new IllegalArgumentException("Expected ':' in object at index " + this.i);
         }

         ++this.i;
         var1.put(var2, this.value());
         this.ws();
         if (this.peek(',')) {
            ++this.i;
         } else if (this.peek('}')) {
            ++this.i;
            return var1;
         } else {
            throw new IllegalArgumentException("Expected ',' or '}' in object at index " + this.i);
         }
      }
   }

   private List<Object> array() {
      ArrayList var1 = new ArrayList();
      ++this.i;
      this.ws();
      if (this.peek(']')) {
         ++this.i;
         return var1;
      }

      while (true) {
         var1.add(this.value());
         this.ws();
         if (this.peek(',')) {
            ++this.i;
         } else if (this.peek(']')) {
            ++this.i;
            return var1;
         } else {
            throw new IllegalArgumentException("Expected ',' or ']' in array at index " + this.i);
         }
      }
   }

   private Object literal() {
      int var1 = this.i;

      while (this.i < this.s.length() && ",}] \r\n\t".indexOf(this.s.charAt(this.i)) < 0) {
         ++this.i;
      }

      String var2 = this.s.substring(var1, this.i);
      switch (var2) {
         case "true":
            return true;
         case "false":
            return false;
         case "null":
            return null;
         default:
            if (var2.isEmpty()) {
               throw new IllegalArgumentException("Expected a JSON value at index " + var1);
            }

            try {
               return var2.matches("-?\\d+") ? Long.parseLong(var2) : Double.parseDouble(var2);
            } catch (NumberFormatException var3) {
               throw new IllegalArgumentException("Invalid JSON number '" + var2 + "' at index " + var1, var3);
            }
      }
   }

   private String string() {
      StringBuilder var1 = new StringBuilder();
      ++this.i;

      while (true) {
         if (this.i >= this.s.length()) {
            throw new IllegalArgumentException("Unterminated string in JSON input");
         }

         char var2 = this.s.charAt(this.i);
         if (var2 == '"') {
            ++this.i;
            return var1.toString();
         }

         if (var2 != '\\') {
            var1.append(var2);
            ++this.i;
         } else {
            ++this.i;
            if (this.i >= this.s.length()) {
               throw new IllegalArgumentException("Unterminated escape sequence in JSON string");
            }

            char var3 = this.s.charAt(this.i);
            switch (var3) {
               case 'b':
                  var1.append('\b');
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
                  if (this.i + 4 >= this.s.length()) {
                     throw new IllegalArgumentException("Truncated \\u escape in JSON string");
                  }

                  try {
                     var1.append((char)Integer.parseInt(this.s.substring(this.i + 1, this.i + 5), 16));
                  } catch (NumberFormatException var4) {
                     throw new IllegalArgumentException("Invalid \\u escape in JSON string", var4);
                  }

                  this.i += 4;
                  break;
               case '"':
               case '\\':
               case '/':
                  var1.append(var3);
                  break;
               default:
                  throw new IllegalArgumentException("Invalid escape '\\" + var3 + "' in JSON string");
            }

            ++this.i;
         }
      }
   }

   private boolean peek(char var1) {
      return this.i < this.s.length() && this.s.charAt(this.i) == var1;
   }

   private void ws() {
      while (this.i < this.s.length() && Character.isWhitespace(this.s.charAt(this.i))) {
         ++this.i;
      }
   }

   public static String write(Object var0) {
      if (var0 == null) {
         return "null";
      } else if (var0 instanceof Number || var0 instanceof Boolean) {
         return var0.toString();
      } else if (var0 instanceof Map) {
         Map var1 = (Map)var0;
         StringJoiner var2 = new StringJoiner(",", "{", "}");
         var1.forEach((var3, var4) -> var2.add(write(var3.toString()) + ":" + write(var4)));
         return var2.toString();
      } else if (var0 instanceof List) {
         List var1 = (List)var0;
         StringJoiner var2 = new StringJoiner(",", "[", "]");
         var1.forEach((var3) -> var2.add(write(var3)));
         return var2.toString();
      } else {
         StringBuilder var1 = new StringBuilder("\"");

         for (char var2 : var0.toString().toCharArray()) {
            if (var2 == '"' || var2 == '\\') {
               var1.append('\\').append(var2);
            } else if (var2 < ' ') {
               var1.append(String.format("\\u%04x", (int)var2));
            } else {
               var1.append(var2);
            }
         }

         return var1.append('"').toString();
      }
   }
}
