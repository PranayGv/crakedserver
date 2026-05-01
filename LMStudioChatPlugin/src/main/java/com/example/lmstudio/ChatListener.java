package com.example.lmstudio;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatListener implements Listener {

    private final LMStudioChatPlugin plugin;
    private final String triggerPrefix;
    private final PlainTextComponentSerializer serializer;

    // Pattern to match [CMD:/command args] in AI responses
    private static final Pattern CMD_PATTERN = Pattern.compile("\\[CMD:\\s*/(.+?)\\]");

    public ChatListener(LMStudioChatPlugin plugin, String triggerPrefix) {
        this.plugin = plugin;
        this.triggerPrefix = triggerPrefix.toLowerCase();
        this.serializer = PlainTextComponentSerializer.plainText();
    }

    @EventHandler
    public void onPlayerChat(AsyncChatEvent event) {
        String message = serializer.serialize(event.message());
        
        if (message.toLowerCase().startsWith(triggerPrefix)) {
            event.setCancelled(true);
            
            String prompt = message.substring(triggerPrefix.length()).trim();
            if (prompt.isEmpty()) {
                event.getPlayer().sendMessage(Component.text("Usage: " + triggerPrefix + " <question>", NamedTextColor.RED));
                return;
            }

            // Broadcast the user's original message
            Bukkit.broadcast(
                    Component.text("<" + event.getPlayer().getName() + "> ", NamedTextColor.WHITE)
                            .append(Component.text(message, NamedTextColor.GRAY))
            );

            // Inform player the AI is thinking
            event.getPlayer().sendMessage(Component.text("AI is thinking...", NamedTextColor.GRAY).decorate(TextDecoration.ITALIC));

            // Gather player data on the main thread, then send the prompt async
            Player sender = event.getPlayer();
            CompletableFuture<String> contextFuture = new CompletableFuture<>();

            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    String context = buildPlayerContext(sender);
                    contextFuture.complete(context);
                } catch (Exception e) {
                    contextFuture.complete("[Could not gather player data]");
                }
            });

            contextFuture.thenCompose(context -> {
                String enrichedPrompt = context + "\n\n--- Player Question ---\n" + prompt;
                return plugin.getAiClient().sendPrompt(enrichedPrompt);
            }).thenAccept(reply -> {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    // Parse and execute any commands in the AI's reply
                    String displayText = processCommandsInReply(reply);

                    // Broadcast the text portion of the reply
                    if (!displayText.isBlank()) {
                        Bukkit.broadcast(
                                Component.text("[AI] ", NamedTextColor.LIGHT_PURPLE)
                                        .append(Component.text(displayText.trim(), NamedTextColor.WHITE))
                        );
                    }
                });
            });
        }
    }

    /**
     * Parses [CMD:/command] tags from the AI response, executes them
     * as console commands, and returns the remaining display text.
     */
    private String processCommandsInReply(String reply) {
        Matcher matcher = CMD_PATTERN.matcher(reply);
        List<String> commands = new ArrayList<>();

        while (matcher.find()) {
            commands.add(matcher.group(1).trim());
        }

        // Execute each command from the server console (full permissions)
        for (String cmd : commands) {
            try {
                plugin.getLogger().info("[AI Command] Executing: /" + cmd);
                Bukkit.broadcast(
                        Component.text("[AI] ", NamedTextColor.LIGHT_PURPLE)
                                .append(Component.text("Executing: /", NamedTextColor.GOLD))
                                .append(Component.text(cmd, NamedTextColor.YELLOW))
                );
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            } catch (Exception e) {
                plugin.getLogger().warning("[AI Command] Failed to execute /" + cmd + ": " + e.getMessage());
                Bukkit.broadcast(
                        Component.text("[AI] ", NamedTextColor.LIGHT_PURPLE)
                                .append(Component.text("Failed to run: /" + cmd, NamedTextColor.RED))
                );
            }
        }

        // Strip all [CMD:...] tags from the reply to get pure text
        return CMD_PATTERN.matcher(reply).replaceAll("").trim();
    }

    /**
     * Builds a comprehensive context string with all live player data.
     * MUST be called on the main server thread.
     */
    private String buildPlayerContext(Player askingPlayer) {
        StringBuilder sb = new StringBuilder();

        sb.append("=== LIVE SERVER STATE ===\n");
        sb.append("Server Time: ").append(askingPlayer.getWorld().getTime()).append(" ticks (")
          .append(ticksToTimeString(askingPlayer.getWorld().getTime())).append(")\n");
        sb.append("Weather: ").append(askingPlayer.getWorld().hasStorm() ? "Rainy/Stormy" : "Clear").append("\n");
        sb.append("World: ").append(askingPlayer.getWorld().getName()).append("\n");
        sb.append("Difficulty: ").append(askingPlayer.getWorld().getDifficulty()).append("\n\n");

        // All online players
        Collection<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers();
        sb.append("=== ONLINE PLAYERS (").append(onlinePlayers.size()).append(") ===\n");

        for (Player p : onlinePlayers) {
            sb.append("\n--- ").append(p.getName());
            if (p.getName().equals(askingPlayer.getName())) {
                sb.append(" [ASKING PLAYER]");
            }
            sb.append(" ---\n");

            // Health & Hunger
            sb.append("  Health: ").append(String.format("%.1f", p.getHealth()))
              .append("/").append(String.format("%.1f", p.getMaxHealth()))
              .append(" (").append((int)(p.getHealth() / p.getMaxHealth() * 100)).append("%)\n");
            sb.append("  Food Level: ").append(p.getFoodLevel()).append("/20\n");
            sb.append("  Saturation: ").append(String.format("%.1f", p.getSaturation())).append("\n");

            // XP
            sb.append("  XP Level: ").append(p.getLevel()).append("\n");
            sb.append("  XP Progress: ").append(String.format("%.0f%%", p.getExp() * 100)).append("\n");

            // Location
            Location loc = p.getLocation();
            sb.append("  Position: X=").append(loc.getBlockX())
              .append(" Y=").append(loc.getBlockY())
              .append(" Z=").append(loc.getBlockZ())
              .append(" (").append(loc.getWorld().getEnvironment()).append(")\n");
            sb.append("  Biome: ").append(loc.getBlock().getBiome()).append("\n");

            // Game Mode
            sb.append("  Game Mode: ").append(p.getGameMode()).append("\n");

            // Armor
            PlayerInventory inv = p.getInventory();
            sb.append("  Armor: ");
            sb.append("Helmet=").append(itemName(inv.getHelmet()));
            sb.append(", Chest=").append(itemName(inv.getChestplate()));
            sb.append(", Legs=").append(itemName(inv.getLeggings()));
            sb.append(", Boots=").append(itemName(inv.getBoots()));
            sb.append("\n");

            // Main hand & off hand
            sb.append("  Main Hand: ").append(itemName(inv.getItemInMainHand())).append("\n");
            sb.append("  Off Hand: ").append(itemName(inv.getItemInOffHand())).append("\n");

            // Inventory summary (non-empty slots)
            List<String> inventoryItems = new ArrayList<>();
            for (ItemStack item : inv.getContents()) {
                if (item != null && item.getType() != Material.AIR) {
                    inventoryItems.add(item.getType().name().toLowerCase().replace('_', ' ') + " x" + item.getAmount());
                }
            }
            if (!inventoryItems.isEmpty()) {
                sb.append("  Inventory (").append(inventoryItems.size()).append(" stacks): ");
                sb.append(String.join(", ", inventoryItems)).append("\n");
            } else {
                sb.append("  Inventory: Empty\n");
            }

            // Active effects
            Collection<PotionEffect> effects = p.getActivePotionEffects();
            if (!effects.isEmpty()) {
                sb.append("  Active Effects: ");
                List<String> effectNames = new ArrayList<>();
                for (PotionEffect effect : effects) {
                    effectNames.add(effect.getType().getKey().getKey() + " " + (effect.getAmplifier() + 1)
                            + " (" + (effect.getDuration() / 20) + "s)");
                }
                sb.append(String.join(", ", effectNames)).append("\n");
            }

            // Stats
            sb.append("  Deaths: ").append(p.getStatistic(Statistic.DEATHS)).append("\n");
            sb.append("  Mob Kills: ").append(p.getStatistic(Statistic.MOB_KILLS)).append("\n");
            sb.append("  Player Kills: ").append(p.getStatistic(Statistic.PLAYER_KILLS)).append("\n");
            sb.append("  Play Time: ").append(ticksToPlayTime(p.getStatistic(Statistic.PLAY_ONE_MINUTE))).append("\n");

            // Is flying, sneaking, sprinting
            sb.append("  Flying: ").append(p.isFlying()).append(", Sneaking: ").append(p.isSneaking())
              .append(", Sprinting: ").append(p.isSprinting()).append("\n");

            // Op status
            sb.append("  Is OP: ").append(p.isOp()).append("\n");
        }

        // Command capability instructions
        sb.append("\n=== COMMAND CAPABILITY ===\n");
        sb.append("You can execute Minecraft server commands by including [CMD:/command] in your response.\n");
        sb.append("Commands run as console with full permissions. You may include multiple commands.\n");
        sb.append("Examples:\n");
        sb.append("  [CMD:/give pranay347 diamond 64] - Give items\n");
        sb.append("  [CMD:/tp pranay347 100 64 200] - Teleport player\n");
        sb.append("  [CMD:/effect give pranay347 speed 60 2] - Give effects\n");
        sb.append("  [CMD:/gamemode creative pranay347] - Change game mode\n");
        sb.append("  [CMD:/time set day] - Change time\n");
        sb.append("  [CMD:/weather clear] - Change weather\n");
        sb.append("  [CMD:/kill pranay347] - Kill a player\n");
        sb.append("  [CMD:/say Hello everyone!] - Server announcement\n");
        sb.append("Always use the exact player name from the data above. Execute commands when the player asks you to do something actionable.\n");

        return sb.toString();
    }

    private String itemName(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return "Empty";
        return item.getType().name().toLowerCase().replace('_', ' ');
    }

    private String ticksToTimeString(long ticks) {
        long hours = (ticks / 1000 + 6) % 24;
        long minutes = (ticks % 1000) * 60 / 1000;
        return String.format("%02d:%02d", hours, minutes);
    }

    private String ticksToPlayTime(int ticks) {
        int totalSeconds = ticks / 20;
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }
}
