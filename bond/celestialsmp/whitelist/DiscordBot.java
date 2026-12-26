package bond.celestialsmp.whitelist;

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
         Thread var1 = new Thread(var0, "CelestialWhitelist-Discord");
         var1.setDaemon(true);
         return var1;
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

      this.http.shutdown();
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
         this.exec.schedule(this::connect, var2, TimeUnit.SECONDS);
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
      int var3 = ((Number)var2.get("op")).intValue();
      Object var5 = var2.get("s");
      if (var5 instanceof Number var4) {
         this.sequence = var4.longValue();
      }

      Object var8 = var2.get("d");
      switch (var3) {
         case 0:
            this.dispatch((String)var2.get("t"), (Map)var8);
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
               this.send(var1, 6, Map.of("token", this.cfg.token(), "session_id", this.sessionId, "seq", this.sequence));
            } else {
               int var7 = '舁' | (this.cfg.leaveDetection() ? 2 : 0);
               this.send(var1, 2, Map.of("token", this.cfg.token(), "intents", var7, "properties", Map.of("os", "linux", "browser", "cw", "device", "cw")));
            }
            break;
         case 11:
            this.acked = true;
      }

   }

   private void dispatch(String var1, Map<?, ?> var2) {
      switch (var1) {
         case "READY":
            this.sessionId = (String)var2.get("session_id");
            this.resumeUrl = (String)var2.get("resume_gateway_url");
            this.failures = 0;
            Logger var10000 = this.log;
            Map var10001 = (Map)var2.get("user");
            var10000.info("Discord logged in as " + String.valueOf(var10001.get("username")));
            this.verifyChannel();
            this.checkDepartedMembers();
            break;
         case "RESUMED":
            this.failures = 0;
            break;
         case "MESSAGE_CREATE":
            Map var5 = (Map)var2.get("author");
            int var6 = ((Number)var2.get("type")).intValue();
            if (this.cfg.guildId().equals(var2.get("guild_id")) && this.cfg.channelId().equals(var2.get("channel_id")) && var2.get("member") != null && var2.get("webhook_id") == null && !Boolean.TRUE.equals(var5.get("bot")) && (var6 == 0 || var6 == 19)) {
               this.service.submit(this, (String)var5.get("id"), (String)var2.get("id"), (String)var2.get("content"));
            }
            break;
         case "GUILD_MEMBER_REMOVE":
            if (this.cfg.guildId().equals(var2.get("guild_id"))) {
               this.service.memberLeft((String)((Map)var2.get("user")).get("id"));
            }
      }

   }

   private void verifyChannel() {
      this.rest("GET", "/channels/" + this.cfg.channelId(), (String)null, 0).thenAccept((var1) -> {
         boolean var2 = var1.statusCode() == 200 && this.cfg.guildId().equals(((Map)Json.parse((String)var1.body())).get("guild_id"));
         if (var2) {
            this.ready.complete((Object)null);
         } else {
            String var3 = "channel-id is not visible to the bot or not in guild-id (HTTP " + var1.statusCode() + ")";
            this.log.severe(var3);
            this.ready.completeExceptionally(new IllegalStateException(var3));
         }

      });
   }

   private void checkDepartedMembers() {
      if (this.cfg.leaveDetection()) {
         for(String var2 : this.service.linkedUsers()) {
            this.rest("GET", "/guilds/" + this.cfg.guildId() + "/members/" + var2, (String)null, 0).thenAccept((var2x) -> {
               if (var2x.statusCode() == 404) {
                  Object var4 = Json.parse((String)var2x.body());
                  if (var4 instanceof Map) {
                     Map var3 = (Map)var4;
                     if (Long.valueOf(10007L).equals(var3.get("code"))) {
                        this.service.memberLeft(var2);
                     }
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
      HttpRequest var5 = HttpRequest.newBuilder(URI.create(this.api + var2)).timeout(Duration.ofSeconds(15L)).header("Authorization", "Bot " + this.cfg.token()).header("Content-Type", "application/json").header("User-Agent", "DiscordBot (https://celestialsmp.bond, 2.0.0)").method(var1, var3 == null ? BodyPublishers.noBody() : BodyPublishers.ofString(var3)).build();
      return this.http.sendAsync(var5, BodyHandlers.ofString()).thenCompose((var5x) -> {
         if (var5x.statusCode() == 429 && var4 < 5) {
            double var6 = (Double)var5x.headers().firstValue("Retry-After").map(Double::parseDouble).orElse((double)1.0F);
            Executor var8 = CompletableFuture.delayedExecutor((long)(var6 * (double)1000.0F), TimeUnit.MILLISECONDS);
            return CompletableFuture.supplyAsync(() -> null, var8).thenCompose((var5) -> this.rest(var1, var2, var3, var4 + 1));
         } else {
            return CompletableFuture.completedFuture(var5x);
         }
      });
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
