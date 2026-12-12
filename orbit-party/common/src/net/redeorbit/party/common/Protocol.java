package net.redeorbit.party.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Contrato entre o núcleo no Velocity e os módulos Paper. Canal único: {@link #CHANNEL}.
 * O Velocity descarta mensagens deste canal vindas de clientes, então só backends podem falar com ele.
 */
public final class Protocol {
    public static final String CHANNEL = "orbit:party";
    public static final int VERSION = 1;

    /** Paper -> Velocity. */
    public static final byte C_COMMAND = 1;
    public static final byte C_STATE = 2;
    public static final byte C_HELLO = 3;

    /** Velocity -> Paper. */
    public static final byte S_SNAPSHOT = 1;
    public static final byte S_OPEN_UI = 2;
    public static final byte S_TELEPORT = 3;
    public static final byte S_QUEUE_JOIN = 4;

    public static final int MAX_MEMBERS_HARD_LIMIT = 4;
    public static final int MAX_ONLINE_LIST = 400;

    private Protocol() { }

    public record MemberInfo(UUID uuid, String name, String server, String state, boolean leader) { }

    public record OnlineInfo(String name, String server, boolean inParty) { }

    /** Estado da Party de um jogador e, opcionalmente, a lista de jogadores da rede. */
    public record Snapshot(String partyId, UUID leader, List<MemberInfo> members, int capacity, List<OnlineInfo> online, String hud) {
        public boolean hasParty() { return partyId != null && !partyId.isEmpty(); }
    }

    public static byte[] encodeSnapshot(Snapshot snapshot) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(S_SNAPSHOT);
        writeSnapshotBody(out, snapshot);
        return bytes.toByteArray();
    }

    public static void writeSnapshotBody(DataOutputStream out, Snapshot s) throws IOException {
        out.writeInt(VERSION);
        out.writeUTF(s.partyId() == null ? "" : s.partyId());
        out.writeUTF(s.leader() == null ? "" : s.leader().toString());
        out.writeInt(s.capacity());
        out.writeUTF(s.hud() == null ? "ON" : s.hud());
        out.writeInt(s.members().size());
        for (MemberInfo m : s.members()) {
            out.writeUTF(m.uuid().toString());
            out.writeUTF(m.name());
            out.writeUTF(m.server() == null ? "" : m.server());
            out.writeUTF(m.state());
            out.writeBoolean(m.leader());
        }
        List<OnlineInfo> online = s.online() == null ? List.of() : s.online();
        int count = Math.min(online.size(), MAX_ONLINE_LIST);
        out.writeInt(count);
        for (int i = 0; i < count; i++) {
            OnlineInfo o = online.get(i);
            out.writeUTF(o.name());
            out.writeUTF(o.server() == null ? "" : o.server());
            out.writeBoolean(o.inParty());
        }
    }

    public static Snapshot readSnapshotBody(DataInputStream in) throws IOException {
        int version = in.readInt();
        if (version != VERSION) throw new IOException("Versão de protocolo desconhecida: " + version);
        String id = in.readUTF();
        String leaderText = in.readUTF();
        int capacity = in.readInt();
        String hud = in.readUTF();
        int members = in.readInt();
        if (members < 0 || members > MAX_MEMBERS_HARD_LIMIT) throw new IOException("Quantidade de membros inválida");
        List<MemberInfo> list = new ArrayList<>();
        for (int i = 0; i < members; i++) {
            list.add(new MemberInfo(UUID.fromString(in.readUTF()), in.readUTF(), in.readUTF(), in.readUTF(), in.readBoolean()));
        }
        int online = in.readInt();
        if (online < 0 || online > MAX_ONLINE_LIST) throw new IOException("Lista online inválida");
        List<OnlineInfo> onlineList = new ArrayList<>();
        for (int i = 0; i < online; i++) onlineList.add(new OnlineInfo(in.readUTF(), in.readUTF(), in.readBoolean()));
        return new Snapshot(id.isEmpty() ? null : id, leaderText.isEmpty() ? null : UUID.fromString(leaderText), list, capacity, onlineList, hud);
    }

    public static Snapshot decodeSnapshot(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        if (in.readByte() != S_SNAPSHOT) throw new IOException("Tipo inesperado");
        return readSnapshotBody(in);
    }

    public static byte[] encodeCommand(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(C_COMMAND);
        out.writeUTF(text);
        return bytes.toByteArray();
    }

    public static byte[] encodeState(String state) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(C_STATE);
        out.writeUTF(state);
        return bytes.toByteArray();
    }
}
