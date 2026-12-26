# FeatherWhitelist

Discord-driven whitelisting for **FeatherSmp**: players post their Minecraft
username in a Discord channel and are whitelisted automatically. Players who
leave the Discord server are removed from the whitelist again.

## Requirements

- Java 21
- Spigot / Paper 1.21+ (server whitelist enabled: `whitelist on`)
- A Discord bot with the **Message Content** and **Server Members** privileged
  intents enabled in the Developer Portal

## Build

```bash
mvn package
```

The plugin jar is written to `target/FeatherWhitelist-2.0.0.jar`.
CI (`.github/workflows/build.yml`) builds the same jar on every push and
uploads it as a workflow artifact.

## Install

1. Put the jar in `plugins/` and start the server once to generate
   `plugins/FeatherWhitelist/config.yml`.
2. Fill in `discord.token`, `discord.guild-id` and `discord.channel-id`
   (keep the quotes around the IDs), then restart.
3. Invite the bot to your server with the `View Channel`, `Read Messages`,
   `Send Messages` and `Manage Messages` permissions.
4. Run `/whitelist on` (if not already on). Players can now post their
   Minecraft username in the configured channel to get whitelisted.

## Reload

`/whitelist reload` (permission `feathersmp.whitelist.reload`, default `op`)
reloads the config and reconnects the bot if the connection settings changed.

## Config

See `src/main/resources/config.yml` for all options, including the success
embed (`success-embed.*`) and the `leave-detection.enabled` toggle.
