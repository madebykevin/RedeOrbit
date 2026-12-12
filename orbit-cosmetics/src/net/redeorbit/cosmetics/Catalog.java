package net.redeorbit.cosmetics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Catálogo da loja de Éteres: 10 emotes (desligados por enquanto), 16 auras, 13 skins de arma e 3 de armadura. Preços padrão; o config.yml pode sobrescrever. */
final class Catalog {
    enum Cat {
        EMOTE("emote", "Emotes"), AURA("aura", "Auras"), SKIN("skin", "Skins de armas e armaduras");
        final String key, label;
        Cat(String key, String label) { this.key = key; this.label = label; }
        static Cat of(String text) {
            if (text == null) return null;
            String k = text.toLowerCase(Locale.ROOT);
            return switch (k) {
                case "emote", "emotes" -> EMOTE;
                case "aura", "auras" -> AURA;
                case "skin", "skins", "ferramenta", "ferramentas", "arma", "armas", "armadura", "armaduras", "armor", "weapons" -> SKIN;
                default -> null;
            };
        }
    }

    /** {@code duo}: emote em dupla. {@code tool}: material das skins (SWORD, AXE, PICKAXE, BOW, MACE) ou ARMOR para conjunto de armadura. */
    record Item(String id, Cat cat, String name, String desc, int price, boolean duo, String tool) { }

    static final List<Item> ALL = List.of(
            new Item("acenar", Cat.EMOTE, "Acenar", "Um aceno simples e elegante, com brilho nas pontas.", 250, false, null),
            new Item("reverencia", Cat.EMOTE, "Reverência", "Uma reverência cercada por pétalas.", 300, false, null),
            new Item("aplauso", Cat.EMOTE, "Aplauso Cósmico", "Palmas que soltam faíscas de luz.", 500, false, null),
            new Item("girar", Cat.EMOTE, "Giro do Cometa", "Um giro suave deixando um anel de poeira estelar.", 600, false, null),
            new Item("meditar", Cat.EMOTE, "Meditação Lunar", "Runas sobem em volta de você em silêncio.", 900, false, null),
            new Item("coracao-orbital", Cat.EMOTE, "Coração Orbital", "Um coração de luz desenhado no ar.", 1200, false, null),
            new Item("danca-estelar", Cat.EMOTE, "Dança Estelar", "Estrelas giram em órbita enquanto você dança.", 2000, false, null),
            new Item("nebulosa-viva", Cat.EMOTE, "Nebulosa Viva", "Uma galáxia inteira gira ao seu redor. Prestígio.", 3500, false, null),
            new Item("aperto-de-maos", Cat.EMOTE, "Aperto de Mãos (dupla)", "Cumprimento com outro jogador, ligado por um feixe de luz.", 800, true, null),
            new Item("danca-sincronizada", Cat.EMOTE, "Dança Sincronizada (dupla)", "Dois jogadores giram em sincronia ligados por uma hélice de luz.", 2500, true, null),

            new Item("aurora", Cat.AURA, "Aurora", "Quatro fitas de luz verde e violeta ondulam em volta de você.", 900, false, null),
            new Item("nebulosa", Cat.AURA, "Nebulosa", "Nuvens rosadas e azuis cheias de estrelas giram ao seu redor.", 800, false, null),
            new Item("chuva-de-estrelas", Cat.AURA, "Chuva de Estrelas", "Estrelas cadentes caem devagar do alto sobre você.", 450, false, null),
            new Item("anel-orbital", Cat.AURA, "Anel Orbital", "Um anel de planeta inclinado gira na sua cintura e uma lua corre por ele.", 1600, false, null),
            new Item("pulso-solar", Cat.AURA, "Pulso Solar", "Um sol brilha no chão e ondas de luz dourada se expandem.", 1400, false, null),
            new Item("halo-celestial", Cat.AURA, "Halo Celestial", "Dois aros dourados giram em sentidos opostos sobre a sua cabeça.", 900, false, null),
            new Item("vaga-lumes", Cat.AURA, "Vaga-lumes", "Pontinhos de luz verde piscam e vagam ao seu redor.", 350, false, null),
            new Item("lotus-lunar", Cat.AURA, "Lótus Lunar", "Um lótus abre e fecha aos seus pés enquanto luas crescentes sobem.", 1500, false, null),
            new Item("cometas", Cat.AURA, "Cometas", "Dois cometas azuis orbitam você deixando cauda de luz.", 750, false, null),
            new Item("runas-arcanas", Cat.AURA, "Runas Arcanas", "Um círculo mágico gira no chão e runas flutuam em volta de você.", 1800, false, null),
            new Item("cristais-de-gelo", Cat.AURA, "Cristais de Gelo", "Cristais azuis orbitam enquanto flocos de neve caem.", 500, false, null),
            new Item("brasas-vivas", Cat.AURA, "Brasas Vivas", "Brasas quentes sobem em espiral e se apagam no ar.", 400, false, null),
            new Item("eclipse", Cat.AURA, "Eclipse", "Um sol negro com coroa de fogo gira atrás das suas costas. Prestígio.", 2800, false, null),
            new Item("mare-cristalina", Cat.AURA, "Maré Cristalina", "Bolhas de água cristalina sobem em espiral.", 400, false, null),
            new Item("constelacao", Cat.AURA, "Constelação", "Estrelas ligadas por fios de luz giram devagar.", 700, false, null),
            new Item("asas-celestiais", Cat.AURA, "Asas Celestiais", "Asas de penas de luz batem devagar nas suas costas. Prestígio máximo.", 4000, false, null),

            new Item("espada-cosmica", Cat.SKIN, "Espada Cósmica", "Skin para qualquer espada que você possua.", 1500, false, "SWORD"),
            new Item("machado-nebuloso", Cat.SKIN, "Machado Nebuloso", "Skin para qualquer machado que você possua.", 1800, false, "AXE"),
            new Item("picareta-estelar", Cat.SKIN, "Picareta Estelar", "Skin para qualquer picareta que você possua.", 1200, false, "PICKAXE"),
            new Item("lamina-supernova", Cat.SKIN, "Lâmina Supernova", "Espada de fogo estelar com ondas de luz saindo do núcleo.", 2200, false, "SWORD"),
            new Item("gume-buraco-negro", Cat.SKIN, "Gume do Buraco Negro", "Espada negra com um disco de acreção girando na guarda.", 3000, false, "SWORD"),
            new Item("sabre-aurora", Cat.SKIN, "Sabre Aurora", "Espada curva com ondas de aurora boreal correndo pela lâmina.", 1600, false, "SWORD"),
            new Item("espada-eclipse", Cat.SKIN, "Espada do Eclipse", "Espada negra de fio dourado com um eclipse na guarda.", 2500, false, "SWORD"),
            new Item("machado-meteoro", Cat.SKIN, "Machado Meteoro", "Machado de rocha de meteoro com rachaduras de lava pulsando.", 1800, false, "AXE"),
            new Item("machado-europa", Cat.SKIN, "Machado de Europa", "Machado de gelo com rachaduras que brilham.", 1600, false, "AXE"),
            new Item("picareta-asteroide", Cat.SKIN, "Picareta Asteroide", "Picareta de rocha com minérios coloridos piscando.", 1200, false, "PICKAXE"),
            new Item("picareta-quasar", Cat.SKIN, "Picareta Quasar", "Picareta com núcleo branco e jatos de energia nas pontas.", 2000, false, "PICKAXE"),
            new Item("arco-constelacao", Cat.SKIN, "Arco Constelação", "Arco de estrelas ligadas por linhas de luz, com flecha estelar.", 2200, false, "BOW"),
            new Item("maca-pulsar", Cat.SKIN, "Maça Pulsar", "Maça de nêutrons com um anel de luz girando em volta.", 2800, false, "MACE"),
            new Item("armadura-nebulosa", Cat.SKIN, "Armadura Nebulosa", "Conjunto: placas de nebulosa com estrelas e visor rosa.", 3000, false, "ARMOR"),
            new Item("armadura-astronauta", Cat.SKIN, "Traje Astronauta Orbit", "Conjunto: traje branco com faixas roxas e visor espelhado.", 3500, false, "ARMOR"),
            new Item("armadura-supernova", Cat.SKIN, "Armadura Supernova", "Conjunto: placas de carvão com rachaduras de lava e ouro.", 4000, false, "ARMOR"));

    private Catalog() { }

    static List<Item> of(Cat cat) {
        List<Item> out = new ArrayList<>();
        for (Item item : ALL) if (item.cat() == cat) out.add(item);
        return out;
    }

    static Item byId(String id) {
        if (id == null) return null;
        for (Item item : ALL) if (item.id().equalsIgnoreCase(id)) return item;
        return null;
    }
}
