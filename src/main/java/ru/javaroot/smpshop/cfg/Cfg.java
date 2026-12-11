package ru.javaroot.smpshop.cfg;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

public record Cfg(
        int minPrice,
        int maxPrice,
        int maxPerPlayer,
        int plusMaxPerPlayer,
        int menuSize,
        int placementTimeoutSec,
        String sqliteFile,
        int txTimeoutSec,
        int shutdownTimeoutSec,
        SoundCfg sellerSound,
        SoundCfg buyerSound,
        boolean offlineNotify,
        boolean joinNotify,
        int httpMaxConcurrent,
        int httpConnectTimeoutSec,
        int httpRequestTimeoutSec,
        int httpResponseLimitBytes,
        boolean tgEnabled,
        String tgToken,
        int tgPollIntervalSec,
        int tgLongPollSec,
        int tgCodeTimeoutSec,
        String tgApiBaseUrl,
        boolean tgReferralBot,
        String tgUserBot,
        boolean dsEnabled,
        DbCfg dbCfg,
        SrvCfg srvCfg
) {
    public static Cfg from(FileConfiguration raw, Plugin plug) {
        int minPrice = raw.getInt("shop.min-price", 1);
        int maxPrice = raw.getInt("shop.max-price", 2304);
        int regularLimit = raw.getInt("shop.max-per-player", 10);
        int plusLimit = raw.getInt("shop.plus-max-per-player", 50);
        int menuSize = raw.getInt("shop.menu-size", 36);
        List<Integer> allowedSizes = raw.getIntegerList("shop.allowed-menu-sizes");
        int timeoutSec = raw.getInt("shop.pending-placement-timeout-seconds", 60);

        if (minPrice < 1 || maxPrice < minPrice) {
            throw new IllegalStateException("Неверный диапазон цен в config.yml");
        }
        if (regularLimit < 1 || plusLimit < regularLimit || timeoutSec < 1) {
            throw new IllegalStateException("Неверные лимиты или таймаут магазина в config.yml");
        }
        if (!allowedSizes.contains(menuSize) || menuSize % 9 != 0 || menuSize < 9 || menuSize > 54) {
            throw new IllegalStateException("Неверный размер меню shop.menu-size: " + menuSize);
        }

        String sqliteFile = raw.getString("storage.sqlite-file", "shops.db");
        validateSqlitePath(plug, sqliteFile);
        int txTimeout = raw.getInt("storage.transaction-timeout-seconds", 10);
        int shutdownTimeout = raw.getInt("storage.shutdown-timeout-seconds", 10);
        if (txTimeout < 1 || shutdownTimeout < 1 || shutdownTimeout > 300) {
            throw new IllegalStateException("Неверные таймауты storage в config.yml");
        }

        DbCfg dbCfg = DbCfg.from(raw);
        SrvCfg srvCfg = SrvCfg.from(raw);

        SoundCfg sellerSound = SoundCfg.from(raw, "sounds.seller-sale", "entity.player.levelup", 0.9f);
        SoundCfg buyerSound = SoundCfg.from(raw, "sounds.buyer-purchase", "block.vault.insert_item_fail", 1.0f);

        int httpMax = raw.getInt("integrations.http.max-concurrent", 4);
        int httpConn = raw.getInt("integrations.http.connect-timeout-seconds", 10);
        int httpReq = raw.getInt("integrations.http.request-timeout-seconds", 15);
        int httpLimit = raw.getInt("integrations.http.response-limit-bytes", 1048576);
        if (httpMax < 1 || httpMax > 64 || httpConn < 1 || httpConn > 120
                || httpReq < 1 || httpReq > 300 || httpLimit < 1024 || httpLimit > 16 * 1024 * 1024) {
            throw new IllegalStateException("Неверные параметры integrations.http в config.yml");
        }

        int tgPoll = raw.getInt("integrations.telegram.poll-interval-seconds", 2);
        int tgLongPoll = raw.getInt("integrations.telegram.poll-long-poll-seconds", 1);
        int tgCodeTimeout = raw.getInt("integrations.telegram.link-code-timeout-seconds", 300);
        String tgApi = raw.getString("integrations.telegram.api-base-url", "https://api.telegram.org/bot");
        if (tgPoll < 1 || tgLongPoll < 0 || tgLongPoll > 60 || tgCodeTimeout < 1
                || tgApi == null || !tgApi.startsWith("https://api.telegram.org/bot")) {
            throw new IllegalStateException("Неверные параметры integrations.telegram в config.yml");
        }

        String userBot = raw.getString("integrations.telegram.user-bot", "");
        String normalizedBot = userBot == null ? "" : userBot.trim().replaceFirst("^@", "");

        return new Cfg(
                minPrice,
                maxPrice,
                regularLimit,
                plusLimit,
                menuSize,
                timeoutSec,
                sqliteFile,
                txTimeout,
                shutdownTimeout,
                sellerSound,
                buyerSound,
                raw.getBoolean("notifications.offline-enabled", true),
                raw.getBoolean("notifications.join-message-enabled", true),
                httpMax,
                httpConn,
                httpReq,
                httpLimit,
                raw.getBoolean("integrations.telegram.enabled", false),
                raw.getString("integrations.telegram.bot-token", ""),
                tgPoll,
                tgLongPoll,
                tgCodeTimeout,
                tgApi,
                raw.getBoolean("integrations.telegram.referral-bot", true),
                normalizedBot,
                raw.getBoolean("integrations.discord.enabled", false),
                dbCfg,
                srvCfg
        );
    }

    private static void validateSqlitePath(Plugin plug, String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalStateException("Пустой storage.sqlite-file в config.yml");
        }
        try {
            File root = plug.getDataFolder().getCanonicalFile();
            File target = new File(root, fileName).getCanonicalFile();
            if (target.equals(root) || !target.toPath().startsWith(root.toPath())) {
                throw new IllegalStateException("Путь storage.sqlite-file выходит за папку плагина");
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Не удалось проверить путь storage.sqlite-file", ex);
        }
    }

    public record SoundCfg(boolean enabled, String name, float volume, float pitch) {
        private static SoundCfg from(FileConfiguration raw, String path, String defSound, float defPitch) {
            boolean enabled = raw.getBoolean(path + ".enabled", true);
            String sound = raw.getString(path + ".sound", defSound);
            float volume = (float) raw.getDouble(path + ".volume", 1.0);
            float pitch = (float) raw.getDouble(path + ".pitch", defPitch);
            if (!Float.isFinite(volume) || volume < 0 || !Float.isFinite(pitch) || pitch <= 0 || pitch > 2) {
                throw new IllegalStateException("Неверная громкость или тон звука: " + path);
            }
            return new SoundCfg(enabled, sound, volume, pitch);
        }
    }

    public record DbCfg(
            String type,
            String host,
            int port,
            String database,
            String user,
            String password,
            boolean useSsl,
            int poolSize,
            int maxLifetimeMin
    ) {
        private static DbCfg from(FileConfiguration raw) {
            String type = raw.getString("storage.type", "sqlite").trim().toLowerCase(Locale.ROOT);
            if (!type.equals("sqlite") && !type.equals("mysql")) {
                throw new IllegalStateException("Неверный storage.type в config.yml: " + type);
            }
            String host = raw.getString("storage.mysql.host", "localhost").trim();
            int port = raw.getInt("storage.mysql.port", 3306);
            String database = raw.getString("storage.mysql.database", "smpshop").trim();
            String user = raw.getString("storage.mysql.user", "root").trim();
            String password = raw.getString("storage.mysql.password", "");
            boolean useSsl = raw.getBoolean("storage.mysql.use-ssl", false);
            int poolSize = raw.getInt("storage.mysql.pool-size", 6);
            int maxLife = raw.getInt("storage.mysql.max-lifetime-minutes", 25);
            if (port < 1 || port > 65535 || poolSize < 1 || poolSize > 32 || maxLife < 1 || maxLife > 120) {
                throw new IllegalStateException("Неверные параметры storage.mysql в config.yml");
            }
            if (type.equals("mysql") && (host.isBlank() || database.isBlank() || user.isBlank())) {
                throw new IllegalStateException("Не заполнены параметры подключения storage.mysql");
            }
            return new DbCfg(type, host, port, database, user, password == null ? "" : password, useSsl, poolSize, maxLife);
        }

        public boolean isMysql() {
            return "mysql".equals(type);
        }
    }

    public record SrvCfg(
            boolean enabled,
            String economy,
            String currencySymbol,
            boolean dropOnFull,
            long clickCooldownMs,
            int menuSize,
            boolean decorEnabled,
            Material decorMat,
            String decorName,
            boolean decorBorderOnly,
            boolean dynEnabled,
            int priceRecoverySec,
            double priceRecoveryStepPct,
            int priceSaveSec,
            boolean limitsEnabled,
            int resetHour,
            int limitsSaveSec,
            SoundCfg buySound,
            SoundCfg sellSound
    ) {
        private static SrvCfg from(FileConfiguration raw) {
            boolean enabled = raw.getBoolean("server-shop.enabled", true);
            String economy = raw.getString("server-shop.economy", "auto").trim().toLowerCase(Locale.ROOT);
            if (!economy.equals("auto") && !economy.equals("vault")
                    && !economy.equals("playerpoints") && !economy.equals("ore")) {
                throw new IllegalStateException("Неверный server-shop.economy в config.yml: " + economy);
            }
            String symbol = raw.getString("server-shop.currency-symbol", "монет");
            boolean dropOnFull = raw.getBoolean("server-shop.drop-on-full", false);
            long cooldown = raw.getLong("server-shop.click-cooldown-ms", 175L);
            int menuSize = raw.getInt("server-shop.menu-size", 54);
            if (cooldown < 0 || cooldown > 2000) {
                throw new IllegalStateException("Неверный server-shop.click-cooldown-ms в config.yml");
            }
            if (menuSize < 27 || menuSize > 54 || menuSize % 9 != 0) {
                throw new IllegalStateException("Неверный server-shop.menu-size в config.yml: " + menuSize);
            }
            boolean decorEnabled = raw.getBoolean("server-shop.decor.enabled", true);
            String matName = raw.getString("server-shop.decor.material", "GRAY_STAINED_GLASS_PANE");
            Material decorMat = Material.matchMaterial(matName.trim().toUpperCase(Locale.ROOT));
            if (decorMat == null || decorMat == Material.AIR || decorMat == Material.CAVE_AIR || decorMat == Material.VOID_AIR) {
                decorMat = Material.GRAY_STAINED_GLASS_PANE;
            }
            String decorName = raw.getString("server-shop.decor.name", " ");
            boolean borderOnly = raw.getBoolean("server-shop.decor.border-only", true);

            boolean dynEnabled = raw.getBoolean("server-shop.dynamic-prices.enabled", true);
            int recoverySec = raw.getInt("server-shop.dynamic-prices.recovery-interval-seconds", 60);
            double recoveryPct = raw.getDouble("server-shop.dynamic-prices.recovery-step-percent", 2.5);
            int priceSaveSec = raw.getInt("server-shop.dynamic-prices.save-interval-seconds", 120);
            if (recoverySec < 5 || !Double.isFinite(recoveryPct) || recoveryPct <= 0.0 || recoveryPct > 100.0 || priceSaveSec < 10) {
                throw new IllegalStateException("Неверные параметры server-shop.dynamic-prices в config.yml");
            }

            boolean limitsEnabled = raw.getBoolean("server-shop.limits.enabled", true);
            int resetHour = raw.getInt("server-shop.limits.reset-hour", 0);
            int limitsSaveSec = raw.getInt("server-shop.limits.save-interval-seconds", 120);
            if (resetHour < 0 || resetHour > 23 || limitsSaveSec < 10) {
                throw new IllegalStateException("Неверные параметры server-shop.limits в config.yml");
            }

            SoundCfg buySound = SoundCfg.from(raw, "sounds.server-buy", "entity.experience_orb.pickup", 1.2f);
            SoundCfg sellSound = SoundCfg.from(raw, "sounds.server-sell", "entity.player.levelup", 1.1f);

            return new SrvCfg(
                    enabled,
                    economy,
                    symbol == null ? "монет" : symbol,
                    dropOnFull,
                    cooldown,
                    menuSize,
                    decorEnabled,
                    decorMat,
                    decorName == null ? " " : decorName,
                    borderOnly,
                    dynEnabled,
                    recoverySec,
                    recoveryPct,
                    priceSaveSec,
                    limitsEnabled,
                    resetHour,
                    limitsSaveSec,
                    buySound,
                    sellSound
            );
        }
    }
}
