package net.simpleraces.director;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * File based remote control: the filming machine drops op files into {@code sr_director/inbox}, results go to
 * {@code sr_director/outbox/<id>.json}, a live {@code status.json} and an append-only {@code director.log}.
 * Every file is written to a temp name first and renamed, so a reader never sees half a file.
 */
final class DirectorIo {
    static final Logger LOG = LoggerFactory.getLogger("SR-Director");
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static final Gson GSON_COMPACT = new GsonBuilder().disableHtmlEscaping().create();

    private static Path root;

    private DirectorIo() {}

    static Path root() {
        if (root == null) {
            root = Minecraft.getInstance().gameDirectory.toPath().resolve("sr_director");
            for (String sub : new String[]{"inbox", "outbox", "scenes", "out", "shots"}) {
                try {
                    Files.createDirectories(root.resolve(sub));
                } catch (IOException e) {
                    LOG.error("Cannot create {}", root.resolve(sub), e);
                }
            }
        }
        return root;
    }

    static Path dir(String sub) {
        return root().resolve(sub);
    }

    /** Lists pending op files in name order and parses them; unreadable files are moved aside. */
    static List<JsonObject> pollInbox() {
        List<JsonObject> ops = new ArrayList<>();
        Path inbox = dir("inbox");
        List<Path> files;
        try (Stream<Path> s = Files.list(inbox)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            return ops;
        }
        for (Path f : files) {
            try {
                String text = Files.readString(f, StandardCharsets.UTF_8);
                JsonElement el = JsonParser.parseString(text);
                Files.deleteIfExists(f);
                if (el.isJsonObject()) {
                    JsonObject op = el.getAsJsonObject();
                    if (!op.has("id")) {
                        String n = f.getFileName().toString();
                        op.addProperty("id", n.substring(0, n.length() - 5));
                    }
                    ops.add(op);
                }
            } catch (Exception e) {
                log("Bad op file " + f.getFileName() + ": " + e);
                try {
                    Files.move(f, f.resolveSibling(f.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                }
            }
        }
        return ops;
    }

    static void writeAtomic(Path target, String text) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.writeString(target, text, StandardCharsets.UTF_8);
            } catch (IOException e2) {
                LOG.error("Cannot write {}", target, e2);
            }
        }
    }

    static void result(String id, JsonObject result) {
        result.addProperty("id", id);
        writeAtomic(dir("outbox").resolve(id + ".json"), GSON.toJson(result));
        log("result " + id + " -> " + (result.has("ok") ? result.get("ok") : "?")
                + (result.has("error") ? " " + result.get("error").getAsString() : ""));
    }

    static void status(JsonObject status) {
        writeAtomic(root().resolve("status.json"), GSON.toJson(status));
    }

    static synchronized void log(String line) {
        LOG.info(line);
        try {
            Files.writeString(root().resolve("director.log"), LocalTime.now().withNano(0) + " " + line + "\n",
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }
}
