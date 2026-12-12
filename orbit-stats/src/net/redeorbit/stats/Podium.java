package net.redeorbit.stats;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;

import de.oliver.fancynpcs.api.skins.SkinData;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pódio do lobby: nove NPCs do FancyNpcs (NPC_TopAbates_N, NPC_TopTempo_N, NPC_TopVitorias_N) mostram skin e nome do
 * top 1 a 3. Posição vazia vira "#N Sem posição" com a skin de reserva.
 */
final class Podium {
    private final OrbitStats plugin;
    private final String fallbackSkin;
    private final Map<String, String> skins = new HashMap<>();
    private final Map<String, String> texts = new HashMap<>();
    /** Skins resolvidas pelo SkinsRestorer (valor e assinatura); vazio quando o jogador não tem skin encontrável. */
    private final Map<UUID, String[]> textures = new ConcurrentHashMap<>();
    private static final String[] NONE = new String[0];
    /** Nomes mostrados por entidades de texto próprias: o nome do FancyNpcs some em NPC de jogador com skin carregada depois. */
    private final Map<String, org.bukkit.entity.TextDisplay> nameTags = new HashMap<>();
    private static final Map<String, String> PREFIX = new LinkedHashMap<>();
    static {
        PREFIX.put("NPC_TopAbates_", "kills");
        PREFIX.put("NPC_TopTempo_", "playtime");
        PREFIX.put("NPC_TopVitorias_", "wins");
    }

    Podium(OrbitStats plugin, String fallbackSkin) {
        this.plugin = plugin;
        this.fallbackSkin = fallbackSkin;
    }

    /** Fora da thread principal: busca a skin de cada jogador do pódio no SkinsRestorer (serve também para nick pirata). */
    void resolve(List<Database.Row> rows) {
        if (!org.bukkit.Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")) return;
        try {
            var api = net.skinsrestorer.api.SkinsRestorerProvider.get();
            for (Database.Row row : rows) {
                if (textures.containsKey(row.id())) continue;
                String[] found = NONE;
                try {
                    var property = api.getPlayerStorage().getSkinOfPlayer(row.id());
                    if (property.isEmpty()) property = api.getPlayerStorage().getSkinForPlayer(row.id(), row.name());
                    if (property.isPresent()) found = new String[] { property.get().getValue(), property.get().getSignature() };
                } catch (Exception | LinkageError ignored) { }
                textures.put(row.id(), found);
            }
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().warning("SkinsRestorer indisponível para o pódio: " + e.getMessage());
        }
    }

    private void refresh(Npc npc, String name) {
        try { npc.updateForAll(); }
        catch (RuntimeException e) { plugin.getLogger().warning("Não consegui atualizar o NPC " + name + ": " + e.getMessage()); }
    }

    /** Remove os textos do pódio (desligar o plugin). */
    void clear() {
        for (org.bukkit.entity.TextDisplay display : nameTags.values()) if (display.isValid()) display.remove();
        nameTags.clear();
    }

    /** Texto flutuante com o nome acima do NPC; recriado se a entidade sumiu (chunk descarregado). */
    private void showName(Npc npc, String name, String text) {
        try {
            org.bukkit.Location base = npc.getData().getLocation();
            if (base == null || base.getWorld() == null || !base.getWorld().isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
            net.kyori.adventure.text.Component component = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(text);
            org.bukkit.entity.TextDisplay display = nameTags.get(name);
            if (display == null || !display.isValid()) {
                double height = 1.95 * Math.max(.1, npc.getData().getScale());
                org.bukkit.Location at = base.clone().add(0, height, 0);
                display = base.getWorld().spawn(at, org.bukkit.entity.TextDisplay.class, entity -> {
                    entity.setPersistent(false);
                    entity.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                    entity.setShadowed(true);
                    entity.setDefaultBackground(false);
                    entity.setSeeThrough(false);
                    entity.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
                    entity.setViewRange(1.0f);
                });
                nameTags.put(name, display);
            }
            display.text(component);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Não consegui mostrar o nome do NPC " + name + ": " + e.getMessage());
        }
    }

    /** Roda na thread principal. */
    void update() {
        var manager = FancyNpcsPlugin.get().getNpcManager();
        for (Map.Entry<String, String> entry : PREFIX.entrySet()) {
            String kind = entry.getValue();
            for (int position = 1; position <= 3; position++) {
                String name = entry.getKey() + position;
                Npc npc = manager.getNpc(name);
                if (npc == null) continue;
                Database.Row row = plugin.row(kind, position);
                String text = Fmt.label(kind, position, row);
                String[] tex = row == null ? null : textures.get(row.id());
                boolean resolved = tex != null && tex.length == 2;
                // Sem skin encontrada (nick pirata): usa a reserva, sem consultar o Mojang pelo nome.
                String skin = row == null || (tex != null && !resolved) ? fallbackSkin : row.name();
                if (resolved) skin = row.name() + "#" + Integer.toHexString(tex[0].hashCode());
                showName(npc, name, text);
                boolean skinChanged = !skin.equals(skins.get(name));
                boolean textChanged = !text.equals(texts.get(name));
                if (!skinChanged && !textChanged) continue;
                // Marca antes: a falha de uma skin não pode repetir o erro a cada atualização.
                skins.put(name, skin);
                texts.put(name, text);
                try {
                    npc.getData().setDisplayName("<empty>");
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Não consegui definir o nome do NPC " + name + ": " + e.getMessage());
                }
                if (skinChanged) {
                    try {
                        if (resolved) npc.getData().setSkinData(new SkinData(row.name(), SkinData.SkinVariant.AUTO, tex[0], tex[1]));
                        else npc.getData().setSkin(skin);
                    } catch (RuntimeException e) {
                        plugin.getLogger().warning("Skin '" + skin + "' do NPC " + name + " falhou, usando a reserva: " + e.getMessage());
                        try { npc.getData().setSkin(fallbackSkin); } catch (RuntimeException ignored) { }
                    }
                }
                // Sem recriar o NPC: o FancyNpcs carrega a skin em segundo plano e atualiza sozinho.
                refresh(npc, name);
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> refresh(npc, name), 60L);
            }
        }
    }
}
