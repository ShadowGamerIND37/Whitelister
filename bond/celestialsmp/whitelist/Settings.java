package bond.celestialsmp.whitelist;

public record Settings(String token, String guildId, String channelId, String serverIp, int color, String title, String description, String duplicate, String invalid, String failure, boolean leaveDetection) {
   public boolean connectionChanged(Settings var1) {
      return var1 == null || !this.token.equals(var1.token) || !this.guildId.equals(var1.guildId) || !this.channelId.equals(var1.channelId) || this.leaveDetection != var1.leaveDetection;
   }

   public String toString() {
      return "Settings[token hidden]";
   }
}
