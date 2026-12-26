package bond.feathersmp.whitelist;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public final class DiscordBot {
   private static final String PLUGIN_VERSION = "2.0.0";
   private static final int INTENT_GUILD_MEMBERS = 1 << 1;
   private static final int INTENT_GUILD_MESSAGES = 1 << 9;
   private static final int INTENT_MESSAGE_CONTENT = 1 << 15;
   private final Settings cfg;
   private final WhitelistService service;
   private final Logger log;
   private final String api;
   private final String gateway;
   private final HttpClient http;
   private final ScheduledExecutorService exec;
   private final CompletableFuture<Void> ready;
   private WebSocket socket;
   private CompletableFuture<?> sending;
   private ScheduledFuture<?> heartbeat;
   private String sessionId;
   private String resumeUrl;
   private Long sequence;
   private boolean acked;
   private boolean stopped;
   private boolean reconnecting;
   private int generation;
   private int failures;

   public DiscordBot(Settings var1, WhitelistService var2, Logger var3) {
      this(var1, var2, var3, "https://discord.com/api/v10", "wss://gateway.discord.gg");
   }

   public DiscordBot(Settings var1, WhitelistService var2, Logger var3, String var4, String var5) {
      this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L)).build();
      this.exec = Executors.newSingleThreadScheduledExecutor((var0) -> {
         Thread varThread = new Thread(var0, "FeatherWhitelist-Discord");
         varThread.setDaemon(true);
         return varThread;
      });
      this.ready = new CompletableFuture();
      this.sending = CompletableFuture.completedFuture((Object)null);
      this.acked = true;
      this.cfg = var1;
      this.service = var2;
      this.log = var3;
      this.api = var4;
      this.gateway = var5;
   }

   public CompletableFuture<Void> start() {
      this.exec.execute(this::connect);
      return this.ready;
   }

   public boolean isDead() {
      return this.exec.isShutdown();
   }

   public void shutdown() {
      if (!this.exec.isShutdown()) {
         try {
            this.exec.submit(() -> this.stop("Discord bot stopped")).get(5L, TimeUnit.SECONDS);
         } catch (Exception var2) {
            this.exec.shutdownNow();
         }

      }
   }

   private void stop(String var1) {
      this.stopped = true;
      this.ready.completeExceptionally(new IllegalStateException(var1));
      if (this.heartbeat != null) {
         this.heartbeat.cancel(false);
      }

      if (this.socket != null) {
         try {
            this.socket.sendClose(1000, "bye").get(2L, TimeUnit.SECONDS);
         } catch (Exception var3) {
         }

         this.socket.abort();
      }

      // Note: HttpClient.shutdown() blocks until pending requests finish, which
      // would stall this single-threaded executor. The client's threads are
      // daemon threads, so dropping the reference is enough on reload.
      this.exec.shutdown();
   }

   private void connect() {
      if (!this.stopped) {
         this.reconnecting = false;
         int var1 = ++this.generation;
         String var10000 = this.resumeUrl != null ? this.resumeUrl : this.gateway;
         String var2 = var10000 + "/?v=10&encoding=json";
         this.http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10L)).buildAsync(URI.create(var2), new Listener(var1)).whenComplete((var2x, var3) -> this.onExec(() -> {
               if (var1 != this.generation) {
                  if (var2x != null) {
                     var2x.abort();
                  }

               } else {
                  if (var3 != null) {
                     this.reconnect("connection failed (" + var3.getMessage() + ")");
                  }

               }
            }));
      }
   }

   private void onExec(Runnable var1) {
      try {
         this.exec.execute(var1);
      } catch (RejectedExecutionException var3) {
      }

   }

   private void reconnect(String var1) {
      if (!this.stopped && !this.reconnecting) {
         this.reconnecting = true;
         ++this.generation;
         if (this.heartbeat != null) {
            this.heartbeat.cancel(false);
         }

         if (this.socket != null) {
            this.socket.abort();
         }

         this.socket = null;
         this.sending = CompletableFuture.completedFuture((Object)null);
         long var2 = Math.min(60L, 1L << Math.min(this.failures++, 6));
         this.log.warning("Discord " + var1 + "; reconnecting in " + var2 + "s");

         try {
            this.exec.schedule(this::connect, var2, TimeUnit.SECONDS);
         } catch (RejectedExecutionException var3) {
            this.log.warning("Discord reconnect cancelled (bot is shutting down)");
         }
      }
   }

   private void send(WebSocket var1, int var2, Object var3) {
      LinkedHashMap var4 = new LinkedHashMap();
      var4.put("op", var2);
      var4.put("d", var3);
      String var5 = Json.write(var4);
      this.sending = this.sending.handle((var0, var1x) -> null).thenCompose((var2x) -> var1.sendText(var5, true));
   }

   private void handle(WebSocket var1, Map<?, ?> var2) {
      this.socket = var1;
      Object var3x = var2.get("op");
      if (!(var3x instanceof Number)) {
         this.log.warning("Bad Discord event: missing 'op' field");
         return;
      }

      int var3 = ((Number)var3x).intValue();
      Object var5 = var2.get("s");
      if (var5 instanceof Number var4) {
         this.sequence = var4.longValue();
      }

      Object var8 = var2.get("d");
      switch (var3) {
         case 0:
            Object var9x = var2.get("t");
            if (var9x instanceof String var10 && var8 instanceof Map) {
               this.dispatch(var10, (Map)var8);
            } else {
               this.log.warning("Bad Discord event: missing 't' or 'd' field");
            }

            break;
         case 1:
            this.send(var1, 1, this.sequence);
         case 2:
         case 3:
         case 4:
         case 5:
         case 6:
         case 8:
         default:
            break;
         case 7:
            this.reconnect("requested a reconnect");
            break;
         case 9:
            if (!Boolean.TRUE.equals(var8)) {
               this.sessionId = null;
               this.resumeUrl = null;
               this.sequence = null;
            }

            this.reconnect("invalidated the session");
            break;
         case 10:
            if (!(var8 instanceof Map) || !(((Map)var8).get("heartbeat_interval") instanceof Number)) {
               this.log.warning("Bad Discord event: missing 'heartbeat_interval' field");
               return;
            }

            long var9 = ((Number)((Map)var8).get("heartbeat_interval")).longValue();
            this.acked = true;
            if (this.heartbeat != null) {
               this.heartbeat.cancel(false);
            }

            this.heartbeat = this.exec.scheduleAtFixedRate(() -> {
               if (!this.acked) {
                  this.reconnect("stopped answering heartbeats");
               } else {
                  this.acked = false;
                  this.send(var1, 1, this.sequence);
               }
            }, (long)((double)var9 * Math.random()), var9, TimeUnit.MILLISECONDS);
            if (this.sessionId != null) {
               LinkedHashMap var11 = new LinkedHashMap();
               var11.put("token", this.cfg.token());
               var11.put("session_id", this.sessionId);
               var11.put("seq", this.sequence);
               this.send(var1, 6, var11);
            } else {
               int var7 = INTENT_GUILD_MESSAGES | INTENT_MESSAGE_CONTENT | (this.cfg.leaveDetection() ? INTENT_GUILD_MEMBERS : 0);
               this.send(var1, 2, Map.of("token", this.cfg.token(), "intents", var7, "properties", Map.of("os", osName(), "browser", "FeatherWhitelist", "device", "FeatherWhitelist")));
            }
            break;
         case 11:
            this.acked = true;
      }

   }

   private static String osName() {
      String var0 = System.getProperty("os.name", "linux").toLowerCase(java.util.Locale.ROOT).replace(" ", "");
      return var0.contains("win") ? "windows" : (var0.contains("mac") || var0.contains("darwin") ? "darwin" : "linux");
   }

   private void dispatch(String var1, Map<?, ?> var2) {
      switch (var1) {
         case "READY":
            this.sessionId = (String)var2.get("session_id");
            this.resumeUrl = (String)var2.get("resume_gateway_url");
            this.failures = 0;
            Object var11 = var2.get("user");
            this.log.info("Discord logged in as " + String.valueOf(var11 instanceof Map ? ((Map)var11).get("username") : null));
            this.verifyChannel();
            this.checkDepartedMembers();
            break;
         case "RESUMED":
            this.failures = 0;
            break;
         case "MESSAGE_CREATE":
            Object var12 = var2.get("author");
            Object var13 = var2.get("type");
            Object var14 = var2.get("content");
            if (!(var12 instanceof Map) || !(var13 instanceof Number) || !(var14 instanceof String)) {
               break;
            }

            Map var5 = (Map)var12;
            int var6 = ((Number)var13).intValue();
            String var15 = (String)var14;
            if (var15.isBlank()) {
               break;
            }

            if (this.cfg.guildId().equals(var2.get("guild_id")) && this.cfg.channelId().equals(var2.get("channel_id")) && var2.get("member") != null && var2.get("webhook_id") == null && !Boolean.TRUE.equals(var5.get("bot")) && (var6 == 0 || var6 == 19)) {
               Object var16 = var5.get("id");
               Object var17 = var2.get("id");
               if (var16 instanceof String && var17 instanceof String) {
                  this.service.submit(this, (String)var16, (String)var17, var15);
               }
            }
            break;
         case "GUILD_MEMBER_REMOVE":
            if (this.cfg.guildId().equals(var2.get("guild_id")) && var2.get("user") instanceof Map) {
               Object var18 = ((Map)var2.get("user")).get("id");
               if (var18 instanceof String) {
                  this.service.memberLeft((String)var18);
               }
            }
      }

   }

   private void verifyChannel() {
      this.rest("GET", "/channels/" + this.cfg.channelId(), (String)null, 0).whenComplete((var1, var2) -> {
         if (var2 != null) {
            String var3 = "could not verify channel-id: " + var2.getMessage();
            this.log.severe(var3);
            this.ready.completeExceptionally(new IllegalStateException(var3));
            return;
         }

         boolean var4 = false;
         if (var1.statusCode() == 200) {
            try {
               Object var5 = Json.parse((String)var1.body());
               var4 = var5 instanceof Map && this.cfg.guildId().equals(((Map)var5).get("guild_id"));
            } catch (Exception var6) {
               this.log.warning("Could not parse channel response: " + var6.getMessage());
            }
         }

         if (var4) {
            this.ready.complete(null);
         } else {
            String var7 = "channel-id is not visible to the bot or not in guild-id (HTTP " + var1.statusCode() + ")";
            this.log.severe(var7);
            this.ready.completeExceptionally(new IllegalStateException(var7));
         }

      });
   }

   private void checkDepartedMembers() {
      if (this.cfg.leaveDetection()) {
         for(String var2 : this.service.linkedUsers()) {
            this.rest("GET", "/guilds/" + this.cfg.guildId() + "/members/" + var2, (String)null, 0).whenComplete((var2x, var3) -> {
               if (var3 != null) {
                  this.log.warning("Could not check departed member " + var2 + ": " + var3.getMessage());
                  return;
               }

               if (var2x.statusCode() == 404) {
                  try {
                     Object var4 = Json.parse((String)var2x.body());
                     if (var4 instanceof Map) {
                        Map var5 = (Map)var4;
                        if (Long.valueOf(10007L).equals(var5.get("code"))) {
                           this.service.memberLeft(var2);
                        }
                     }
                  } catch (Exception var6) {
                     this.log.warning("Could not parse member response for " + var2 + ": " + var6.getMessage());
                  }
               }

            });
         }

      }
   }

   public void deleteMessage(String var1) {
      this.report("delete a message", this.rest("DELETE", "/channels/" + this.cfg.channelId() + "/messages/" + var1, (String)null, 0));
   }

   public void sendEmbed(String var1, String var2, int var3) {
      String var4 = Json.write(Map.of("embeds", List.of(Map.of("title", var1, "description", var2, "color", var3)), "allowed_mentions", Map.of("parse", List.of())));
      this.report("send an embed", this.rest("POST", "/channels/" + this.cfg.channelId() + "/messages", var4, 0));
   }

   private void report(String var1, CompletableFuture<HttpResponse<String>> var2) {
      var2.whenComplete((var2x, var3) -> {
         if (var3 != null) {
            this.log.warning("Could not " + var1 + ": " + var3.getMessage());
         } else if (var2x.statusCode() >= 300) {
            this.log.warning("Could not " + var1 + ": HTTP " + var2x.statusCode() + " " + (String)var2x.body());
         }

      });
   }

   private CompletableFuture<HttpResponse<String>> rest(String var1, String var2, String var3, int var4) {
      HttpRequest var5 = HttpRequest.newBuilder(URI.create(this.api + var2)).timeout(Duration.ofSeconds(15L)).header("Authorization", "Bot " + this.cfg.token()).header("Content-Type", "application/json").header("User-Agent", "DiscordBot (https://feathersmp.bond, " + PLUGIN_VERSION + ")").method(var1, var3 == null ? BodyPublishers.noBody() : BodyPublishers.ofString(var3)).build();
      return this.http.sendAsync(var5, BodyHandlers.ofString()).thenCompose((var5x) -> {
         if (var5x.statusCode() == 429 && var4 < 5) {
            double var6 = retryAfterSeconds(var5x);
            Executor var8 = CompletableFuture.delayedExecutor((long)(var6 * 1000.0), TimeUnit.MILLISECONDS);
            return CompletableFuture.supplyAsync(() -> null, var8).thenCompose((var7) -> this.rest(var1, var2, var3, var4 + 1));
         } else {
            return CompletableFuture.completedFuture(var5x);
         }
      });
   }

   private static double retryAfterSeconds(HttpResponse<?> var0) {
      double var1 = var0.headers().firstValue("Retry-After").map((var2) -> {
         try {
            return Double.parseDouble(var2);
         } catch (NumberFormatException var3) {
            return -1.0;
         }
      }).orElse(-1.0);
      if (var1 < 0.0) {
         try {
            Object var2 = Json.parse((String)var0.body());
            if (var2 instanceof Map && ((Map)var2).get("retry_after") instanceof Number) {
               var1 = ((Number)((Map)var2).get("retry_after")).doubleValue();
            }
         } catch (Exception var3) {
         }
      }

      if (var1 < 0.0) {
         return 1.0;
      }

      return Math.min(var1, 60.0);
   }

   private final class Listener implements WebSocket.Listener {
      private final int gen;
      private final StringBuilder buffer = new StringBuilder();

      Listener(int var2) {
         this.gen = var2;
      }

      public void onOpen(WebSocket var1) {
         DiscordBot.this.onExec(() -> {
            if (this.gen == DiscordBot.this.generation) {
               DiscordBot.this.socket = var1;
            } else {
               var1.abort();
            }

         });
         var1.request(1L);
      }

      public CompletionStage<?> onText(WebSocket var1, CharSequence var2, boolean var3) {
         this.buffer.append(var2);
         if (var3) {
            String var4 = this.buffer.toString();
            this.buffer.setLength(0);
            DiscordBot.this.onExec(() -> {
               if (this.gen == DiscordBot.this.generation) {
                  try {
                     DiscordBot.this.handle(var1, (Map)Json.parse(var4));
                  } catch (Exception var4x) {
                     DiscordBot.this.log.warning("Bad Discord event: " + String.valueOf(var4x));
                  }

               }
            });
         }

         var1.request(1L);
         return null;
      }

      public CompletionStage<?> onClose(WebSocket var1, int var2, String var3) {
         DiscordBot.this.onExec(() -> {
            if (this.gen == DiscordBot.this.generation) {
               if (var2 != 4004 && (var2 < 4010 || var2 > 4014)) {
                  if (var2 == 4007 || var2 == 4009) {
                     DiscordBot.this.sessionId = null;
                     DiscordBot.this.resumeUrl = null;
                  }

                  DiscordBot.this.reconnect("closed the connection (" + var2 + ")");
               } else {
                  String var2x = var2 == 4004 ? "the bot token is invalid" : (var2 == 4014 ? "enable Message Content and Server Members intents in the Developer Portal" : "close code " + var2);
                  DiscordBot.this.log.severe("Discord refused the connection: " + var2x);
                  DiscordBot.this.stop(var2x);
               }

            }
         });
         return null;
      }

      public void onError(WebSocket var1, Throwable var2) {
         DiscordBot.this.onExec(() -> {
            if (this.gen == DiscordBot.this.generation) {
               DiscordBot.this.reconnect("socket error (" + var2.getMessage() + ")");
            }

         });
      }
   }
}
