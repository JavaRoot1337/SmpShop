package ru.javaroot.smpshop.cmd;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.gui.CatGui;
import ru.javaroot.smpshop.gui.ItemsGui;
import ru.javaroot.smpshop.hook.econ.EconSvc;
import ru.javaroot.smpshop.plat.Exec;
import ru.javaroot.smpshop.srv.LimitSvc;
import ru.javaroot.smpshop.srv.ShopCat;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

public final class SrvShopCmd {
    public static final String PERM_RESET_LIMITS = "smpshop.admin.resetlimits";

    private final Logger log;
    private final CfgLoad cfgLoad;
    private final Exec exec;
    private final EconSvc econ;
    private final LimitSvc limits;
    private final CatGui catGui;
    private final ItemsGui itemsGui;
    private final BooleanSupplier readySup;
    private final LongSupplier reloadAct;

    public SrvShopCmd(Logger log, CfgLoad cfgLoad, Exec exec, EconSvc econ, LimitSvc limits,
                      CatGui catGui, ItemsGui itemsGui, BooleanSupplier readySup, LongSupplier reloadAct) {
        this.log = log;
        this.cfgLoad = cfgLoad;
        this.exec = exec;
        this.econ = econ;
        this.limits = limits;
        this.catGui = catGui;
        this.itemsGui = itemsGui;
        this.readySup = readySup;
        this.reloadAct = reloadAct;
    }

    public void register(Commands cmds, ShopCmd chestCmd) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("shop")
                .requires(s -> s.getSender().hasPermission(ShopCmd.PERM_USE))
                .executes(ctx -> openMain(ctx.getSource().getSender()))
                .then(Commands.literal("help").executes(ctx -> {
                    cfgLoad.msg().send(ctx.getSource().getSender(), "help");
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("reload")
                        .requires(s -> s.getSender().hasPermission(ShopCmd.PERM_ADMIN_RELOAD))
                        .executes(ctx -> reload(ctx.getSource().getSender())))
                .then(Commands.literal("resetlimits")
                        .requires(s -> s.getSender().hasPermission(PERM_RESET_LIMITS))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    suggestOnline(b);
                                    return b.buildFuture();
                                })
                                .executes(ctx -> resetLimits(ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "player")))))
                .then(Commands.argument("category", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            suggestCategories(ctx.getSource().getSender(), b);
                            return b.buildFuture();
                        })
                        .executes(ctx -> openCategory(ctx.getSource().getSender(),
                                StringArgumentType.getString(ctx, "category"))));
        chestCmd.attachChestSubcommands(root);
        cmds.register(root.build(), "Открыть серверный магазин", List.of());
    }

    private int openMain(CommandSender snd) {
        Player p = requireReady(snd);
        if (p == null) {
            return Command.SINGLE_SUCCESS;
        }
        catGui.open(p);
        return Command.SINGLE_SUCCESS;
    }

    private int openCategory(CommandSender snd, String id) {
        Player p = requireReady(snd);
        if (p == null) {
            return Command.SINGLE_SUCCESS;
        }
        ShopCat cat = cfgLoad.cats().category(id);
        if (cat == null) {
            cfgLoad.msg().send(p, "srv-category-missing", Map.of("category", id));
            return Command.SINGLE_SUCCESS;
        }
        if (!p.hasPermission(cat.permission())) {
            cfgLoad.msg().send(p, "srv-category-no-perm", Map.of("category", cat.id()));
            return Command.SINGLE_SUCCESS;
        }
        itemsGui.open(p, cat, 0);
        return Command.SINGLE_SUCCESS;
    }

    public int resetLimits(CommandSender snd, String name) {
        if (!readySup.getAsBoolean()) {
            cfgLoad.msg().send(snd, "loading");
            return Command.SINGLE_SUCCESS;
        }
        Player online = Bukkit.getPlayerExact(name);
        UUID targetId = online != null ? online.getUniqueId() : resolveCached(name);
        if (targetId == null) {
            cfgLoad.msg().send(snd, "shop-not-found");
            return Command.SINGLE_SUCCESS;
        }
        limits.resetPlayer(targetId).whenComplete((ignored, err) -> exec.sender(snd, () -> {
            if (err != null) {
                log.warning("Не удалось сбросить лимиты игрока " + name + ": " + err.getMessage());
                cfgLoad.msg().send(snd, "reload-failed");
                return;
            }
            cfgLoad.msg().send(snd, "srv-limits-reset", Map.of("player", name));
        }));
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandSender snd) {
        if (exec.async(() -> {
            try {
                long ms = reloadAct.getAsLong();
                exec.sender(snd, () -> cfgLoad.msg().send(snd, "reload", Map.of("ms", ms)));
            } catch (RuntimeException ex) {
                log.warning("Не удалось перезагрузить конфигурацию: " + ex.getMessage());
                exec.sender(snd, () -> cfgLoad.msg().send(snd, "reload-failed"));
            }
        }) != Exec.Result.SCHEDULED) {
            cfgLoad.msg().send(snd, "reload-failed");
        }
        return Command.SINGLE_SUCCESS;
    }

    private Player requireReady(CommandSender snd) {
        if (!(snd instanceof Player p)) {
            cfgLoad.msg().send(snd, "no-player");
            return null;
        }
        if (!readySup.getAsBoolean()) {
            cfgLoad.msg().send(p, "loading");
            return null;
        }
        if (!cfgLoad.cfg().srvCfg().enabled()) {
            cfgLoad.msg().send(p, "srv-disabled");
            return null;
        }
        if (!econ.available()) {
            cfgLoad.msg().send(p, "srv-economy-missing");
            return null;
        }
        return p;
    }

    private void suggestCategories(CommandSender snd, SuggestionsBuilder b) {
        String rem = b.getRemaining().toLowerCase(Locale.ROOT);
        for (ShopCat cat : cfgLoad.cats().categories().values()) {
            if (cat.id().startsWith(rem) && snd.hasPermission(cat.permission())) {
                b.suggest(cat.id());
            }
        }
    }

    private static UUID resolveCached(String name) {
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached == null ? null : cached.getUniqueId();
    }

    private static void suggestOnline(SuggestionsBuilder b) {
        String rem = b.getRemaining().toLowerCase(Locale.ROOT);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(rem)) {
                b.suggest(p.getName());
            }
        }
    }
}
