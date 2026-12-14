package ru.javaroot.smpshop.srv;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import ru.javaroot.smpshop.db.SrvRepo;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class StatsSvc implements Listener {
    private final Logger log;
    private final SrvRepo repo;
    private final Map<UUID, SrvRepo.PlayerStats> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Integer>> counts = new ConcurrentHashMap<>();

    public StatsSvc(Logger log, SrvRepo repo) {
        this.log = log;
        this.repo = repo;
    }

    public SrvRepo.PlayerStats cached(UUID playerId) {
        SrvRepo.PlayerStats st = cache.get(playerId);
        return st == null ? new SrvRepo.PlayerStats(0.0, 0.0, "") : st;
    }

    public void load(UUID playerId) {
        repo.loadStats(playerId).thenAccept(st -> cache.put(playerId, st)).exceptionally(ex -> {
            log.log(Level.WARNING, "Не удалось загрузить статистику игрока " + playerId, ex);
            return null;
        });
    }

    public void recordBuy(UUID playerId, String itemKey, int amount, double total) {
        int itemCount = counts.computeIfAbsent(playerId, ignored -> new ConcurrentHashMap<>())
                .merge(itemKey, amount, Integer::sum);
        cache.compute(playerId, (ignored, cur) -> {
            double spent = (cur == null ? 0.0 : cur.spent()) + total;
            double earned = cur == null ? 0.0 : cur.earned();
            String top = (cur == null || cur.topItemKey().isEmpty() || itemCount > 0)
                    ? pickTop(playerId, cur == null ? "" : cur.topItemKey(), itemKey, itemCount)
                    : cur.topItemKey();
            return new SrvRepo.PlayerStats(spent, earned, top);
        });
    }

    public void recordSell(UUID playerId, String itemKey, int amount, double total) {
        int itemCount = counts.computeIfAbsent(playerId, ignored -> new ConcurrentHashMap<>())
                .merge(itemKey, amount, Integer::sum);
        cache.compute(playerId, (ignored, cur) -> {
            double spent = cur == null ? 0.0 : cur.spent();
            double earned = (cur == null ? 0.0 : cur.earned()) + total;
            String top = pickTop(playerId, cur == null ? "" : cur.topItemKey(), itemKey, itemCount);
            return new SrvRepo.PlayerStats(spent, earned, top);
        });
    }

    private String pickTop(UUID playerId, String currentTop, String candidate, int candidateCount) {
        if (currentTop == null || currentTop.isEmpty()) {
            return candidate;
        }
        Map<String, Integer> map = counts.get(playerId);
        if (map == null) {
            return candidate;
        }
        int curCount = map.getOrDefault(currentTop, 0);
        return candidateCount >= curCount ? candidate : currentTop;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        cache.remove(id);
        counts.remove(id);
    }
}
