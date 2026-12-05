package net.redeorbit.smp.quest;

import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

public final class QuestSystemProbe {
    public static void main(String[] args) throws Exception {
        var catalogDir = Files.createTempDirectory("orbit-quest-catalog-").toFile();
        QuestCatalog full = QuestCatalog.load(catalogDir);
        require(full.forPeriod(QuestCatalog.Period.DAILY).size() >= 50, "daily catalogue below 50");
        require(full.forPeriod(QuestCatalog.Period.WEEKLY).size() >= 40, "weekly catalogue below 40");
        require(full.forPeriod(QuestCatalog.Period.MONTHLY).size() >= 30, "monthly catalogue below 30");
        require(full.all().stream().map(QuestCatalog.Definition::id).distinct().count() == full.all().size(), "duplicate mission IDs");

        var testDir = Files.createTempDirectory("orbit-quest-store-").toFile();
        Files.writeString(testDir.toPath().resolve("daily.yml"), """
                missions:
                  probe_compound:
                    name: "Probe composto"
                    description: "Dois objetivos persistentes"
                    category: "TESTE"
                    icon: "PAPER"
                    reward-lumens: "1.00"
                    reward-ethers: 0
                    enabled: true
                    logic: "AND"
                    objectives:
                      - id: "stone"
                        type: "MINE"
                        target: "STONE"
                        amount: 2
                      - id: "zombie"
                        type: "KILL"
                        target: "ZOMBIE"
                        amount: 1
                """);
        Files.writeString(testDir.toPath().resolve("weekly.yml"), "missions: {}\n");
        Files.writeString(testDir.toPath().resolve("monthly.yml"), "missions: {}\n");
        QuestCatalog small = QuestCatalog.load(testDir);
        UUID player = UUID.randomUUID();
        String key = "2099-01-01";
        String assignmentId;
        try (QuestStore store = new QuestStore(testDir.toPath().resolve("progress.db").toFile())) {
            var rows = store.assignments(player, QuestCatalog.Period.DAILY, key, small.forPeriod(QuestCatalog.Period.DAILY).size(), small.forPeriod(QuestCatalog.Period.DAILY)).join();
            var probe = rows.stream().filter(row -> row.name().equals("Probe composto")).findFirst().orElseThrow();
            assignmentId = probe.id();
            require(store.beginClaim(assignmentId, player).join() == null, "incomplete quest claim accepted");
            store.progress(player, QuestCatalog.Period.DAILY, key, QuestCatalog.Type.MINE, "STONE", 1, "mine-a").join();
        }
        try (QuestStore store = new QuestStore(testDir.toPath().resolve("progress.db").toFile())) {
            var rows = store.assignments(player, QuestCatalog.Period.DAILY, key, small.forPeriod(QuestCatalog.Period.DAILY).size(), small.forPeriod(QuestCatalog.Period.DAILY)).join();
            var probe = rows.stream().filter(row -> row.name().equals("Probe composto")).findFirst().orElseThrow();
            require(probe.objectives().getFirst().progress() == 1, "progress lost after database reopen: "+probe.objectives());
            store.progress(player, QuestCatalog.Period.DAILY, key, QuestCatalog.Type.MINE, "STONE", 1, "mine-b").join();
            require(store.progress(player, QuestCatalog.Period.DAILY, key, QuestCatalog.Type.KILL, "ZOMBIE", 1, "kill-z").join().size() == 1, "compound completion not detected once");
            require(store.beginClaim(assignmentId, UUID.randomUUID()).join() == null, "another player claimed assignment");
            var claim = store.beginClaim(assignmentId, player).join();
            require(claim != null && claim.complete() && claim.rewardCents() == 100, "completed quest not claimable");
            store.finishClaim(assignmentId).join();
            require(store.pending(player).join().isEmpty(), "claimed reward still pending");
            require(store.beginClaim(assignmentId, player).join() == null, "duplicate claim accepted");
        }
        System.out.println("QuestSystemProbe: PASS (catalogue, assignment, compound progress, persistence, claim gate)");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
