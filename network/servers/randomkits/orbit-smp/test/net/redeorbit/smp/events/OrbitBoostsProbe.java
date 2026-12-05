/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.redeorbit.smp.events.OrbitBoosts
 *  org.yaml.snakeyaml.Yaml
 */
package net.redeorbit.smp.events;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.redeorbit.smp.events.OrbitBoosts;
import org.yaml.snakeyaml.Yaml;

public final class OrbitBoostsProbe {
    private static int checks;

    public static void main(String[] stringArray) throws Exception {
        OrbitBoostsProbe.check(OrbitBoosts.clampPercent((int)-4) == 0, "percentual negativo limitado");
        OrbitBoostsProbe.check(OrbitBoosts.clampPercent((int)125) == 100, "percentual m\u00e1ximo limitado");
        OrbitBoostsProbe.check(OrbitBoosts.clampDuration((int)2) == 15, "dura\u00e7\u00e3o m\u00ednima limitada");
        OrbitBoostsProbe.check(OrbitBoosts.clampDuration((int)300) == 240, "dura\u00e7\u00e3o m\u00e1xima limitada");
        OrbitBoostsProbe.check(OrbitBoosts.subtractElapsed((long)90000L, (long)30000L) == 60000L, "tempo real descontado");
        OrbitBoostsProbe.check(OrbitBoosts.subtractElapsed((long)10000L, (long)30000L) == 0L, "tempo nunca fica negativo");
        for (String string : stringArray) {
            OrbitBoostsProbe.checkUtf8(Path.of(string, new String[0]));
        }
        System.out.println("OrbitBoosts probe: " + checks + " verifica\u00e7\u00f5es passaram (pol\u00edticas e UTF-8).");
    }

    private static void checkUtf8(Path path) throws Exception {
        Map map;
        String string = Files.readString(path, StandardCharsets.UTF_8);
        OrbitBoostsProbe.check(!string.contains("\ufffd"), String.valueOf(path.getFileName()) + " sem caractere de substitui\u00e7\u00e3o");
        for (String string2 : new String[]{"Converg\u00c3\u00aancia", "N\u00c3\u00a3o foi", "Mar\u00c3\u00a9s", "\u00e2\u20ac\u201d"}) {
            OrbitBoostsProbe.check(!string.contains(string2), String.valueOf(path.getFileName()) + " sem mojibake " + string2);
        }
        if (path.getFileName().toString().equals("OrbitBoosts.java")) {
            OrbitBoostsProbe.check(string.contains("Converg\u00eancia Astral"), "acentos UTF-8 preservados");
            OrbitBoostsProbe.check(string.contains("\u2726"), "glifo de estrela preservado");
            OrbitBoostsProbe.check(string.contains("\u2014"), "travess\u00e3o preservado");
            OrbitBoostsProbe.check(string.contains("case \"item\",\"token\"->createBoostToken"), "comando para entregar token est\u00e1 ligado");
            OrbitBoostsProbe.check(string.contains("tokenActivationPending"), "ativa\u00e7\u00e3o ass\u00edncrona do token protegida");
            OrbitBoostsProbe.check(string.contains("EventPriority.MONITOR,ignoreCancelled=true) public void onBreak"), "eventos n\u00e3o contam quebra cancelada");
            OrbitBoostsProbe.check(string.contains("private boolean hostAllowed(CommandSender sender)"), "permiss\u00e3o pr\u00f3pria para anfitri\u00f5es de eventos");
            OrbitBoostsProbe.check(string.contains("private void hostEvent(CommandSender s,String[] a)"), "comando direto de in\u00edcio e agendamento");
        }
        if (path.getFileName().toString().equals("config.yml")) {
            Object object = new Yaml().load(string);
            OrbitBoostsProbe.check(object instanceof Map, "config.yml \u00e9 YAML v\u00e1lido");
            Object v = ((Map)object).get("orbit-events");
            OrbitBoostsProbe.check(v instanceof Map, "configura\u00e7\u00e3o Orbit Events encontrada");
            Map map2 = (Map)v;
            Map map3 = (Map)map2.get("automatic");
            map = (Map)map3.get("fallback");
            OrbitBoostsProbe.check("16:00".equals(map.get("afternoon")), "fallback da tarde configurado");
            OrbitBoostsProbe.check("20:30".equals(map.get("evening")), "fallback da noite configurado");
            OrbitBoostsProbe.check("America/Sao_Paulo".equals(map2.get("timezone")), "fuso hor\u00e1rio de S\u00e3o Paulo configurado");
        }
        if (path.getFileName().toString().equals("plugin.yml")) {
            Object object = new Yaml().load(string);
            OrbitBoostsProbe.check(object instanceof Map, "plugin.yml \u00e9 YAML v\u00e1lido");
            Map map4 = (Map)object;
            Map map5 = (Map)map4.get("commands");
            OrbitBoostsProbe.check(map5.containsKey("eventos") && map5.containsKey("boosts"), "comandos de eventos e boosts registrados");
            Map map6 = (Map)map5.get("eventos");
            OrbitBoostsProbe.check(((List)map6.get("aliases")).contains("evento"), "atalho singular /evento registrado");
            map = (Map)map4.get("permissions");
            OrbitBoostsProbe.check(map.containsKey("orbitsmp.events.host"), "permiss\u00e3o independente para parceiros anfitri\u00f5es");
        }
    }

    private static void check(boolean bl, String string) {
        ++checks;
        if (!bl) {
            throw new AssertionError((Object)string);
        }
    }
}
