package ru.mirea.furniture.web;

/** Параметры доставки из запроса (address нужен только при оформлении заказа). */
public record DeliveryRequest(Long zoneId, Integer floor, Boolean hasElevator, Boolean needAssembly,
                              String address) {

    public int floorOrDefault() {
        return floor == null ? 1 : floor;
    }

    public boolean elevatorOrDefault() {
        return hasElevator == null || hasElevator;
    }

    public boolean assemblyOrDefault() {
        return needAssembly != null && needAssembly;
    }
}
