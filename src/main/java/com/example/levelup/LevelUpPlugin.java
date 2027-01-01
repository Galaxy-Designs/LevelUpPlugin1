package com.example.levelup;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class LevelUpPlugin extends JavaPlugin implements Listener {
    private Economy economy;
    private LevelStorage storage;
    private boolean worldGuardEnabled;
    private LevelUpExpansion placeholderExpansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        storage = new LevelStorage(this);

        if (!setupEconomy()) {
            getLogger().severe("Vault and a Vault-compatible economy provider are required. Disabling.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        worldGuardEnabled = Bukkit.getPluginManager().getPlugin("WorldGuard") != null;
        if (!worldGuardEnabled) {
            getLogger().warning("WorldGuard not found; region level restrictions are disabled.");
        } else {
            getLogger().info("WorldGuard detected; region minimum-level checks are enabled.");
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholderExpansion = new LevelUpExpansion();
            placeholderExpansion.register();
            getLogger().info("PlaceholderAPI expansion registered: %levelup_level%, %levelup_tag%, and %levelup_nation_colored_name%.");
        } else {
            getLogger().warning("PlaceholderAPI not found; TAB level placeholders will not work.");
        }

        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("levelup") != null) {
            getCommand("levelup").setExecutor((sender, command, label, args) -> handleCommand(sender, args));
        } else {
            getLogger().severe("Command 'levelup' is missing from plugin.yml; disabling.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        for (Player player : Bukkit.getOnlinePlayers()) updateName(player);
        getLogger().info("LevelUpPlugin enabled.");
    }

    private boolean setupEconomy() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        economy = rsp.getProvider();
        return economy != null;
    }

    private boolean handleCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (args.length > 0) {
            if (!sender.hasPermission("levelup.admin")) {
                msg(sender, "no-permission");
                return true;
            }
            if (args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                for (Player player : Bukkit.getOnlinePlayers()) updateName(player);
                msg(sender, "reloaded");
                return true;
            }
            if (args[0].equalsIgnoreCase("set") && args.length == 3) {
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                int level;
                try {
                    level = Integer.parseInt(args[2]);
                } catch (NumberFormatException ex) {
                    msg(sender, "invalid-usage");
                    return true;
                }
                if (level < 0) {
                    msg(sender, "invalid-usage");
                    return true;
                }
                storage.setLevel(target.getUniqueId(), level);
                Player online = target.getPlayer();
                if (online != null) updateName(online);
                String targetName = target.getName() == null ? args[1] : target.getName();
                sender.sendMessage(color(getConfig().getString("messages.prefix", "")
                        + getConfig().getString("messages.level-set", "")
                        .replace("%player%", targetName)
                        .replace("%level%", String.valueOf(level))));
                return true;
            }
            msg(sender, "invalid-usage");
            return true;
        }

        if (!(sender instanceof Player player)) {
            msg(sender, "player-only");
            return true;
        }
        if (!player.hasPermission("levelup.use")) {
            msg(player, "no-permission");
            return true;
        }

        int current = storage.getLevel(player.getUniqueId());
        int max = getConfig().getInt("max-level", 0);
        if (max > 0 && current >= max) {
            msg(player, "max-level");
            return true;
        }

        BigDecimal cost = getCost(current);
        if (!economy.has(player, cost.doubleValue())) {
            send(player, "not-enough-money", "%cost%", format(cost),
                    "%balance%", economy.format(economy.getBalance(player)));
            return true;
        }

        var response = economy.withdrawPlayer(player, cost.doubleValue());
        if (!response.transactionSuccess()) {
            player.sendMessage(color(getConfig().getString("messages.prefix", "")
                    + "&cPayment failed. Please try again."));
            return true;
        }

        int next = current + 1;
        storage.setLevel(player.getUniqueId(), next);
        updateName(player);
        send(player, "level-up", "%level%", String.valueOf(next));
        send(player, "next-cost", "%cost%", format(getCost(next)));
        return true;
    }

    private BigDecimal getCost(int currentLevel) {
        BigDecimal base = BigDecimal.valueOf(getConfig().getDouble("base-cost", 500.0));
        BigDecimal multiplier = BigDecimal.valueOf(getConfig().getDouble("cost-multiplier", 1.5));
        int decimals = Math.max(0, Math.min(6, getConfig().getInt("cost-decimal-places", 2)));
        return base.multiply(multiplier.pow(currentLevel)).setScale(decimals, RoundingMode.HALF_UP);
    }

    private String format(BigDecimal amount) {
        return economy.format(amount.doubleValue());
    }

    private void updateName(Player player) {
        int level = storage.getLevel(player.getUniqueId());
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = "lv" + player.getUniqueId().toString().replace("-", "").substring(0, 14);
        Team team = board.getTeam(teamName);
        if (team == null) team = board.registerNewTeam(teamName);

        String prefix = getConfig().getString("name-prefix", "&7[%level%] ")
                .replace("%level%", String.valueOf(level));
        team.prefix(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                .legacyAmpersand().deserialize(prefix));
        if (!team.hasEntry(player.getName())) team.addEntry(player.getName());
    }


    /**
     * Returns the configured color/style tag for a player's current level.
     * The highest configured numeric threshold not greater than the player's
     * level is used. If no threshold matches, level-prefixes.default is used.
     */
    private String getLevelTag(int level) {
        String fallback = getConfig().getString("level-prefixes.default", "&7[%level%]");
        int bestThreshold = Integer.MIN_VALUE;
        String selected = fallback;

        var section = getConfig().getConfigurationSection("level-prefixes");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                if (key.equalsIgnoreCase("default")) continue;
                try {
                    int threshold = Integer.parseInt(key);
                    if (threshold <= level && threshold > bestThreshold) {
                        bestThreshold = threshold;
                        selected = section.getString(key, fallback);
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore non-numeric keys other than "default".
                }
            }
        }
        return selected.replace("%level%", String.valueOf(level));
    }

    private final class LevelUpExpansion extends PlaceholderExpansion {
        @Override public String getIdentifier() { return "levelup"; }
        @Override public String getAuthor() { return "LevelUpPlugin"; }
        @Override public String getVersion() { return "1.3.4"; }
        @Override public boolean persist() { return true; }

        @Override
        public String onRequest(OfflinePlayer player, String params) {
            if (player == null || player.getUniqueId() == null) return "";
            int level = storage.getLevel(player.getUniqueId());
            if (params.equalsIgnoreCase("level")) return String.valueOf(level);
            if (params.equalsIgnoreCase("tag")) return getLevelTag(level);
            if (params.equalsIgnoreCase("nation_colored_name")) {
                Player online = player.getPlayer();
                if (online == null) return "";
                String nationName = getColoredNationName(online);
                return nationName == null ? "" : nationName;
            }
            return null;
        }
    }

    private java.util.Set<String> applicableRegionIds(org.bukkit.Location location) {
        if (!worldGuardEnabled || location == null || location.getWorld() == null) {
            return java.util.Collections.emptySet();
        }
        var query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ProtectedRegion region : query.getApplicableRegions(BukkitAdapter.adapt(location)).getRegions()) {
            ids.add(region.getId().toLowerCase(java.util.Locale.ROOT));
        }
        return ids;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        updateName(event.getPlayer());
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        int level = storage.getLevel(player.getUniqueId());
        String format = getConfig().getString("chat-format", "&7[%level%] &f%player%&7: %message%");
        var fontSection = getConfig().getConfigurationSection("chat-fonts");
        boolean fontsEnabled = getConfig().getBoolean("chat-fonts.enabled", true);

        // Replace known LevelUp/TaN values and external placeholders with unique
        // markers. Each marker is later rendered as its own Adventure component.
        java.util.Map<String, Component> components = new java.util.LinkedHashMap<>();
        java.util.Map<String, String> fontKeys = new java.util.HashMap<>();
        int[] markerCounter = {0};

        format = replaceChatToken(format, "%level%", Component.text(String.valueOf(level)),
                configuredFont(fontSection, "%level%"), components, fontKeys, markerCounter, fontsEnabled);
        format = replaceChatToken(format, "%tag%",
                LegacyComponentSerializer.legacyAmpersand().deserialize(getLevelTag(level)),
                configuredFont(fontSection, "%tag%"), components, fontKeys, markerCounter, fontsEnabled);
        format = replaceChatToken(format, "%player%", Component.text(player.getName()),
                configuredFont(fontSection, "%player%"), components, fontKeys, markerCounter, fontsEnabled);

        if (format.contains("%tan_player_nation_name%")) {
            String coloredNation = getColoredNationName(player);
            if (coloredNation != null && !coloredNation.isEmpty()) {
                format = replaceChatToken(format, "%tan_player_nation_name%",
                        LegacyComponentSerializer.legacyAmpersand().deserialize(coloredNation),
                        configuredFont(fontSection, "%tan_player_nation_name%"),
                        components, fontKeys, markerCounter, fontsEnabled);
            }
        }

        // Resolve every remaining PlaceholderAPI token individually. This makes
        // arbitrary future placeholders configurable without adding Java code.
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("%[a-zA-Z0-9_:\\-]+%").matcher(format);
        java.util.LinkedHashSet<String> placeholders = new java.util.LinkedHashSet<>();
        while (matcher.find()) {
            String token = matcher.group();
            if (!token.equals("%message%")) placeholders.add(token);
        }
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            for (String token : placeholders) {
                String resolved = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, token);
                if (resolved != null && !resolved.equals(token)) {
                    format = replaceChatToken(format, token,
                            LegacyComponentSerializer.legacyAmpersand().deserialize(resolved),
                            configuredFont(fontSection, token), components, fontKeys,
                            markerCounter, fontsEnabled);
                }
            }
        }

        // Keep the original Adventure message component intact.
        String messageMarker = createChatMarker(markerCounter);
        format = format.replace("%message%", messageMarker);
        components.put(messageMarker, Component.empty()); // replaced with event message in renderer
        fontKeys.put(messageMarker, fontsEnabled ? configuredFont(fontSection, "%message%") : "");

        final String renderedFormat = format;
        final java.util.Map<String, Component> renderedComponents = new java.util.LinkedHashMap<>(components);
        final java.util.Map<String, String> renderedFonts = new java.util.HashMap<>(fontKeys);
        event.renderer((source, displayName, message, viewer) -> {
            String remaining = renderedFormat;
            Component result = Component.empty();
            while (!remaining.isEmpty()) {
                int next = -1;
                String selectedMarker = null;
                for (String marker : renderedComponents.keySet()) {
                    int at = remaining.indexOf(marker);
                    if (at >= 0 && (next < 0 || at < next)) {
                        next = at;
                        selectedMarker = marker;
                    }
                }
                if (next < 0) {
                    result = result.append(LegacyComponentSerializer.legacyAmpersand().deserialize(remaining));
                    break;
                }
                if (next > 0) {
                    result = result.append(LegacyComponentSerializer.legacyAmpersand()
                            .deserialize(remaining.substring(0, next)));
                }
                Component value = selectedMarker.equals(messageMarker)
                        ? message : renderedComponents.get(selectedMarker);
                value = applyChatFont(value, renderedFonts.get(selectedMarker));
                result = result.append(value);
                remaining = remaining.substring(next + selectedMarker.length());
            }
            return result;
        });
    }

    private String replaceChatToken(String format, String token, Component value, String font,
                                    java.util.Map<String, Component> components,
                                    java.util.Map<String, String> fonts, int[] counter,
                                    boolean fontsEnabled) {
        if (!format.contains(token)) return format;
        String marker = createChatMarker(counter);
        components.put(marker, value);
        fonts.put(marker, fontsEnabled ? font : "");
        return format.replace(token, marker);
    }

    private String createChatMarker(int[] counter) {
        return "\u0007LU_CHAT_" + counter[0]++ + "_END\u0007";
    }

    private String configuredFont(org.bukkit.configuration.ConfigurationSection section, String token) {
        if (section == null) return "";
        String font = section.getString(token, "");
        return font == null ? "" : font.trim();
    }

    private Component applyChatFont(Component component, String fontName) {
        if (component == null || fontName == null || fontName.isBlank()) return component;
        try {
            return component.font(Key.key(fontName));
        } catch (IllegalArgumentException ex) {
            getLogger().warning("Invalid resource-pack font key '" + fontName
                    + "' in chat-fonts; leaving that component on its default font.");
            return component;
        }
    }

    /**
     * Gets the player's nation's display name, including its configured colour,
     * through the public-facing TaN 1.0.7 runtime API. Returns null when TaN is
     * absent or the player does not belong to a nation, allowing the original
     * PlaceholderAPI placeholder to retain its normal fallback behaviour.
     */
    private String getColoredNationName(Player player) {
        if (Bukkit.getPluginManager().getPlugin("TownsAndNations") == null) return null;
        try {
            Class<?> tanClass = Class.forName("org.leralix.tan.TownsAndNations");
            Object tanPlugin = tanClass.getMethod("getPlugin").invoke(null);
            if (tanPlugin == null) return null;

            Object playerStorage = tanClass.getMethod("getPlayerDataStorage").invoke(tanPlugin);
            Object tanPlayer = playerStorage.getClass()
                    .getMethod("get", org.bukkit.OfflinePlayer.class).invoke(playerStorage, player);
            if (tanPlayer == null) return null;

            Object nation = tanPlayer.getClass().getMethod("getNation").invoke(tanPlayer);
            if (nation == null) return null;
            Object coloredName = nation.getClass().getMethod("getColoredName").invoke(nation);
            return coloredName == null ? null : coloredName.toString();
        } catch (ReflectiveOperationException | LinkageError ex) {
            getLogger().warning("Could not read the player's coloured nation name from TaN 1.0.7: "
                    + ex.getClass().getSimpleName());
            return null;
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockY() == event.getTo().getBlockY()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;

        Player player = event.getPlayer();
        if (player.hasPermission("levelup.bypass")) return;

        // Compare region membership, not just the highest requirement at each
        // location. This correctly handles overlapping regions and movement
        // between regions that happen to have the same minimum level.
        java.util.Set<String> oldRegions = applicableRegionIds(event.getFrom());
        java.util.Set<String> newRegions = applicableRegionIds(event.getTo());
        int playerLevel = storage.getLevel(player.getUniqueId());

        int required = 0;
        for (String regionId : newRegions) {
            if (oldRegions.contains(regionId)) continue; // already inside this region
            int minimum = getConfig().getInt("region-min-levels." + regionId, 0);
            if (minimum > playerLevel) required = Math.max(required, minimum);
        }

        if (required > playerLevel) {
            event.setTo(event.getFrom());
            send(player, "region-denied", "%required%", String.valueOf(required),
                    "%level%", String.valueOf(playerLevel));
        }
    }

    private void msg(org.bukkit.command.CommandSender sender, String key) {
        sender.sendMessage(color(getConfig().getString("messages.prefix", "")
                + getConfig().getString("messages." + key, "")));
    }

    private void send(Player player, String key, String... replacements) {
        String message = getConfig().getString("messages.prefix", "")
                + getConfig().getString("messages." + key, "");
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            message = message.replace(replacements[i], replacements[i + 1]);
        }
        player.sendMessage(color(message));
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
