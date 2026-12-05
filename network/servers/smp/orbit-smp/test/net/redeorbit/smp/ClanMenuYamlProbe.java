package net.redeorbit.smp;

import org.yaml.snakeyaml.Yaml;

import java.io.FileInputStream;
import java.nio.file.Path;
import java.util.Map;

public final class ClanMenuYamlProbe {
    private static int checks;

    public static void main(String[] args) throws Exception {
        Path menus = Path.of(args[0]);
        Map<?, ?> root = load(menus.resolve("smp_clans.yml"));
        check("<dark_purple>{smp_clan_name}</dark_purple>".equals(root.get("title")), "clan title uses player placeholder");

        Map<?, ?> relations = load(menus.resolve("smp_clan_relations.yml"));
        check(((Number) relations.get("rows")).intValue() == 6, "relations menu has six rows");
        int relationSlots = dynamicEntries(relations, "orbit.smp.clan.relation.item|");
        check(relationSlots == 28, "relations has 28 dynamic slots, found " + relationSlots);
        check(action(relations, "49").equals("orbit.smp.clan.nav|root"), "relations back action exists");
        check(rightAction(relations, "10").equals("orbit.smp.clan.relation.decline|0"), "incoming relation can be declined");
        check(action(relations, "47").equals("orbit.smp.clan.relation.create|ALLY"), "alliance creation is wired");
        check(action(relations, "51").equals("orbit.smp.clan.relation.create|ENEMY"), "rivalry creation is wired");

        Map<?, ?> invites = load(menus.resolve("smp_clan_invites.yml"));
        check(((Number) invites.get("rows")).intValue() == 6, "invites menu has six rows");
        check(dynamicEntries(invites, "orbit.smp.clan.invite.cancel|") == 28, "invites has 28 dynamic slots");
        check(action(invites, "49").equals("orbit.smp.clan.nav|root"), "invites back action exists");

        Map<?, ?> settings = load(menus.resolve("smp_clan_settings.yml"));
        check(action(settings, "13").equals("orbit.smp.clan.setting|color"), "clan color setting is wired");
        check(action(settings, "16").equals("orbit.smp.clan.confirm.request|disband"), "disband requires confirmation");

        Map<?, ?> stats = load(menus.resolve("smp_clan_stats.yml"));
        check(action(stats, "13").equals("orbit.smp.clan.stats|open"), "stats opens current clan summary");

        Map<?, ?> members = load(menus.resolve("smp_clan_members.yml"));
        check(action(members, "10").equals("orbit.smp.clan.member.select|0"), "member head invokes its dynamic profile renderer");

        Map<?, ?> banner = load(menus.resolve("smp_clan_banner.yml"));
        check("WHITE_BANNER".equals(item(banner, "9").get("material")), "banner palette keeps its configured first color");
        check("ORANGE_BANNER".equals(item(banner, "10").get("material")), "banner palette keeps its configured second color");

        System.out.println("OrbitSMP clan menu YAML probe: " + checks + " checks passed");
    }

    private static Map<?, ?> load(Path path) throws Exception {
        try (FileInputStream input = new FileInputStream(path.toFile())) {
            return new Yaml().load(input);
        }
    }

    private static int dynamicEntries(Map<?, ?> menu, String prefix) {
        Map<?, ?> items = (Map<?, ?>) menu.get("items");
        int count = 0;
        for (Object itemValue : items.values()) {
            Map<?, ?> item = (Map<?, ?>) itemValue;
            Map<?, ?> actions = (Map<?, ?>) item.get("actions");
            boolean found = false;
            for (Object clickValue : actions.values()) {
                for (Object actionValue : (Iterable<?>) clickValue) {
                    Map<?, ?> action = (Map<?, ?>) actionValue;
                    if ("CUSTOM".equals(action.get("type")) && String.valueOf(action.get("value")).startsWith(prefix)) found = true;
                }
            }
            if (found) count++;
        }
        return count;
    }

    private static String action(Map<?, ?> menu, String slot) {
        Map<?, ?> items = (Map<?, ?>) menu.get("items");
        Map<?, ?> item = (Map<?, ?>) items.get(slot);
        Map<?, ?> actions = (Map<?, ?>) item.get("actions");
        Map<?, ?> first = (Map<?, ?>) ((Iterable<?>) actions.get("left")).iterator().next();
        return String.valueOf(first.get("value"));
    }

    private static String rightAction(Map<?, ?> menu, String slot) {
        Map<?, ?> items = (Map<?, ?>) menu.get("items");
        Map<?, ?> item = (Map<?, ?>) items.get(slot);
        Map<?, ?> actions = (Map<?, ?>) item.get("actions");
        Map<?, ?> first = (Map<?, ?>) ((Iterable<?>) actions.get("right")).iterator().next();
        return String.valueOf(first.get("value"));
    }

    private static Map<?, ?> item(Map<?, ?> menu, String slot) {
        return (Map<?, ?>) ((Map<?, ?>) menu.get("items")).get(slot);
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError(name);
    }
}
