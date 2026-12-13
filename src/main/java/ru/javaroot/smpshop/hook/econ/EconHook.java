package ru.javaroot.smpshop.hook.econ;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface EconHook {
    String name();

    CompletableFuture<Double> balance(UUID playerId);

    CompletableFuture<Boolean> has(UUID playerId, double amount);

    CompletableFuture<Boolean> withdraw(UUID playerId, double amount);

    CompletableFuture<Boolean> deposit(UUID playerId, double amount);
}
