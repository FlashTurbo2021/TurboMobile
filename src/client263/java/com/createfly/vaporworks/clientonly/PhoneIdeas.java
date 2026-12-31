package com.createfly.vaporworks.clientonly;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PhoneIdeas {
    public record Topic(long id, String room, String nick, String body, int replyCount) {}
    public record Reply(boolean admin, String body, long at) {}
    public record Page(List<Topic> topics, long nextBefore) {}
    public record Discussion(Topic topic, List<Reply> replies, long nextBefore) {}

    private record Request(String id, String room, long deadline) {}
    private record Draft(String id, long topic, String body) {}

    private static final long TIMEOUT = 20_000_000_000L;
    private static final Page EMPTY = new Page(List.of(), 0);
    private static String scope = "", message = "";
    private static Request request;
    private static Draft draft;
    private static int accepted, replied, revision;
    private static Page page = EMPTY;
    private static Discussion discussion;

    private PhoneIdeas() {}

    public static boolean send(String text) {
        return submit("idea", 0, 0, text, "Напиши свою идею");
    }

    public static void list(long before) {
        submit("idea_threads", 0, before, null, "");
    }

    public static void open(long topic, long before) {
        submit("idea_thread", topic, before, null, "");
    }

    public static void reply(long topic, String text) {
        submit("idea_reply", topic, 0, text, "Напиши ответ");
    }

    private static boolean submit(String op, long topic, long before, String text, String emptyMessage) {
        if (pending()) return false;
        var packet = new JsonObject();
        String id = UUID.randomUUID().toString();
        if (text != null) {
            String body = text.strip();
            if (body.isEmpty()) {
                message = emptyMessage;
                revision++;
                return false;
            }
            if (draft == null || draft.topic != topic || !draft.body.equals(body)) draft = new Draft(id, topic, body);
            id = draft.id;
            packet.addProperty("body", body);
        }
        packet.addProperty("id", id);
        packet.addProperty("op", op);
        if (topic != 0) packet.addProperty("topic", topic);
        if (before != 0) packet.addProperty("before", before);
        if (!RelayClient.enqueue(packet)) {
            message = RelayClient.status;
            revision++;
            return false;
        }
        request = new Request(id, RelayClient.room, System.nanoTime() + TIMEOUT);
        if (op.equals("idea_thread") && discussion != null && discussion.topic.id != topic) discussion = null;
        message = text == null ? "Загрузка…" : "Отправляем…";
        revision++;
        return true;
    }

    private static void ensureScope() {
        String next = RelayClient.endpoint + '\n' + RelayClient.account;
        if (scope.equals(next)) return;
        scope = next;
        request = null;
        draft = null;
        page = EMPTY;
        discussion = null;
        message = "";
        revision++;
    }

    public static boolean pending() {
        ensureScope();
        if (request != null && (!request.room.equals(RelayClient.room) || System.nanoTime() - request.deadline >= 0)) {
            request = null;
            message = "Сервис не подтвердил запрос";
            revision++;
        }
        return request != null;
    }

    public static String message() { return message; }
    public static int accepted() { return accepted; }
    public static int replied() { return replied; }
    public static int revision() { pending(); return revision; }
    public static Page page() { ensureScope(); return page; }
    public static Discussion discussion() { ensureScope(); return discussion; }

    static void complete(JsonObject sent, JsonObject result, String failure) {
        if (!pending() || !sent.has("id") || !request.id.equals(sent.get("id").getAsString())
                || !sent.get("op").getAsString().startsWith("idea")) return;
        request = null;
        revision++;
        if (failure != null) {
            message = failure;
            return;
        }
        if (result == null || !result.has("idea") || !result.get("idea").isJsonObject()) {
            message = "Сервис MAX ещё не поддерживает обсуждения";
            return;
        }
        var receipt = result.getAsJsonObject("idea");
        if (receipt.has("error")) {
            message = receipt.get("error").getAsString();
            return;
        }
        try {
            message = "";
            switch (sent.get("op").getAsString()) {
                case "idea" -> {
                    if (!sent.get("id").equals(receipt.get("id"))) throw new IllegalArgumentException();
                    accepted++;
                    draft = null;
                    message = "Идея передана автору";
                }
                case "idea_threads" -> {
                    var topics = new ArrayList<Topic>();
                    for (var entry : receipt.getAsJsonArray("rows")) topics.add(topic(entry.getAsJsonObject()));
                    page = new Page(List.copyOf(topics), next(receipt));
                }
                case "idea_thread", "idea_reply" -> {
                    var topic = topic(receipt.getAsJsonObject("topic"));
                    if (sent.get("topic").getAsLong() != topic.id) throw new IllegalArgumentException();
                    var replies = new ArrayList<Reply>();
                    for (var entry : receipt.getAsJsonArray("replies")) {
                        var reply = entry.getAsJsonObject();
                        replies.add(new Reply(reply.get("role").getAsString().equals("admin"),
                                reply.get("body").getAsString(), reply.get("at").getAsLong()));
                    }
                    discussion = new Discussion(topic, List.copyOf(replies), next(receipt));
                    if (sent.get("op").getAsString().equals("idea_reply")) {
                        replied++;
                        draft = null;
                        message = "Ответ отправлен";
                    }
                }
            }
        } catch (RuntimeException malformed) {
            message = "Неполный ответ сервиса";
        }
    }

    private static Topic topic(JsonObject entry) {
        return new Topic(entry.get("id").getAsLong(), entry.get("room").getAsString(), entry.get("nick").getAsString(),
                entry.get("body").getAsString(), entry.get("replyCount").getAsInt());
    }

    private static long next(JsonObject entry) {
        var cursor = entry.get("nextBefore");
        return cursor == null || cursor.isJsonNull() ? 0 : cursor.getAsLong();
    }
}
