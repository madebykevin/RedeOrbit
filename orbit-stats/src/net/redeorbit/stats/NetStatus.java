package net.redeorbit.stats;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Estado dos servidores da rede (ligado/desligado e jogadores online), lido pelo ping de status do Minecraft em cada
 * porta de backend. Alimenta o draw de modos do lobby: %orbitnet_&lt;servidor&gt;_online%, %orbitnet_&lt;servidor&gt;_status%
 * (on/off) e as categorias aventura, minigames, sandbox e total.
 */
final class NetStatus {
    record Info(boolean up, int online) { }

    private final Map<String, Integer> ports = new LinkedHashMap<>();
    private final Map<String, List<String>> categories = new LinkedHashMap<>();
    private final Map<String, Info> state = new ConcurrentHashMap<>();

    NetStatus(Map<String, Integer> ports, Map<String, List<String>> categories) {
        this.ports.putAll(ports);
        this.categories.putAll(categories);
        for (String key : ports.keySet()) state.put(key, new Info(false, 0));
    }

    /** Roda fora da thread principal. */
    void poll() {
        for (Map.Entry<String, Integer> e : ports.entrySet()) state.put(e.getKey(), ping(e.getValue()));
    }

    Info of(String key) { return state.getOrDefault(key.toLowerCase(Locale.ROOT), new Info(false, 0)); }

    int onlineOf(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.equals("total")) return state.values().stream().mapToInt(Info::online).sum();
        List<String> members = categories.get(k);
        if (members != null) return members.stream().mapToInt(m -> of(m).online()).sum();
        return of(k).online();
    }

    boolean known(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        return k.equals("total") || ports.containsKey(k) || categories.containsKey(k);
    }

    boolean isServer(String key) { return ports.containsKey(key.toLowerCase(Locale.ROOT)); }

    private static Info ping(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 800);
            socket.setSoTimeout(1500);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            ByteArrayOutputStream hs = new ByteArrayOutputStream();
            DataOutputStream h = new DataOutputStream(hs);
            writeVarInt(h, 0);
            writeVarInt(h, 767);
            byte[] host = "127.0.0.1".getBytes(StandardCharsets.UTF_8);
            writeVarInt(h, host.length);
            h.write(host);
            h.writeShort(port);
            writeVarInt(h, 1);
            writeVarInt(out, hs.size());
            out.write(hs.toByteArray());
            writeVarInt(out, 1);
            out.writeByte(0);
            out.flush();

            readVarInt(in);
            readVarInt(in);
            int length = readVarInt(in);
            byte[] data = new byte[length];
            in.readFully(data);
            JsonObject json = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            int online = json.has("players") ? json.getAsJsonObject("players").get("online").getAsInt() : 0;
            return new Info(true, online);
        } catch (IOException | RuntimeException e) {
            return new Info(false, 0);
        }
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) { out.writeByte((value & 0x7F) | 0x80); value >>>= 7; }
        out.writeByte(value);
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int value = 0, position = 0;
        while (true) {
            int b = in.readUnsignedByte();
            value |= (b & 0x7F) << position;
            if ((b & 0x80) == 0) return value;
            position += 7;
            if (position >= 35) throw new IOException("VarInt grande demais");
        }
    }
}
