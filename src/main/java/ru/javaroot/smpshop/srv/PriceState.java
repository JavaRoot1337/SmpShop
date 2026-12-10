package ru.javaroot.smpshop.srv;

public record PriceState(
        String itemKey,
        double buyPrice,
        double sellPrice,
        long updatedAt
) {
}
