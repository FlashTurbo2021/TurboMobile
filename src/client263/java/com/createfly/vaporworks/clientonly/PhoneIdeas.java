package com.createfly.vaporworks.clientonly;

import com.google.gson.JsonObject;

import java.util.UUID;

public final class PhoneIdeas {
    private static final long TIMEOUT = 20_000_000_000L;
    private static String room = "", pending = "", message = "";
    private static long deadline;
    private static int accepted;

    private PhoneIdeas() {}

    public static boolean send(String text) {
        if (pending()) return false;
        String body = text.strip();
        if (body.isEmpty()) {
            message = "Напиши свою идею";
            return false;
        }
        var packet = new JsonObject();
        String id = UUID.randomUUID().toString();
        packet.addProperty("op", "idea");
        packet.addProperty("id", id);
        packet.addProperty("body", body);
        if (!RelayClient.enqueue(packet)) {
            message = RelayClient.status;
            return false;
        }
        room = RelayClient.room;
        pending = id;
        deadline = System.nanoTime() + TIMEOUT;
        message = "Отправляем…";
        return true;
    }

    public static boolean pending() {
        if (!pending.isEmpty() && (!room.equals(RelayClient.room) || System.nanoTime() - deadline >= 0)) {
            pending = "";
            message = "Сервис не подтвердил отправку";
        }
        return !pending.isEmpty();
    }

    public static String message() {
        pending();
        return message;
    }

    public static int accepted() { return accepted; }

    static void complete(JsonObject request, JsonObject result, String failure) {
        if (!request.has("op") || !request.get("op").getAsString().equals("idea")
                || !pending.equals(request.get("id").getAsString())) return;
        pending = "";
        if (failure != null) {
            message = failure;
        } else if (result == null || !result.has("idea") || !result.get("idea").isJsonObject()) {
            message = "Сервис MAX ещё не поддерживает идеи";
        } else {
            var receipt = result.getAsJsonObject("idea");
            if (!receipt.has("id") || !receipt.get("id").equals(request.get("id"))) {
                message = "Сервис не подтвердил отправку";
            } else if (receipt.has("error")) message = receipt.get("error").getAsString();
            else {
                accepted++;
                message = "Идея передана автору";
            }
        }
    }
}
