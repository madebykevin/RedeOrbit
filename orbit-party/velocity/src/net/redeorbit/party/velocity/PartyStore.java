package net.redeorbit.party.velocity;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Persistência em JSON com gravação atômica (arquivo temporário + rename). */
public final class PartyStore {
    private static final int SCHEMA = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final class FileModel {
        int schema = SCHEMA;
        List<Entry> parties = new ArrayList<>();
    }

    private static final class Entry {
        String id;
        String leader;
        List<String> members = new ArrayList<>();
        long createdAt;
    }

    private final Path file;
    private final Object writeLock = new Object();

    public PartyStore(Path file) { this.file = file; }

    public void save(Collection<PartyService.PartyView> parties) throws IOException {
        FileModel model = new FileModel();
        for (PartyService.PartyView p : parties) {
            Entry e = new Entry();
            e.id = p.id();
            e.leader = p.leader().toString();
            for (UUID m : p.members()) e.members.add(m.toString());
            e.createdAt = p.createdAt();
            model.parties.add(e);
        }
        synchronized (writeLock) {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(model), StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException atomicFailed) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
        }
    }

    public List<PartyService.PartyView> load() throws IOException {
        List<PartyService.PartyView> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        FileModel model;
        try { model = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), FileModel.class); }
        catch (com.google.gson.JsonParseException broken) {
            Files.move(file, file.resolveSibling(file.getFileName() + ".corrompido-" + System.currentTimeMillis()), StandardCopyOption.REPLACE_EXISTING);
            return out;
        }
        if (model == null || model.schema != SCHEMA || model.parties == null) return out;
        for (Entry e : model.parties) {
            try {
                List<UUID> members = new ArrayList<>();
                for (String m : e.members) members.add(UUID.fromString(m));
                if (members.isEmpty()) continue;
                out.add(new PartyService.PartyView(e.id, UUID.fromString(e.leader), members, e.createdAt));
            } catch (IllegalArgumentException | NullPointerException ignored) { }
        }
        return out;
    }
}
