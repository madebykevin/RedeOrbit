package net.redeorbit.party.test;

import net.redeorbit.party.common.Protocol;
import net.redeorbit.party.velocity.PartyService;
import net.redeorbit.party.velocity.PartyService.Code;
import net.redeorbit.party.velocity.PartyService.EventType;
import net.redeorbit.party.velocity.PartyStore;

import java.io.DataInputStream;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class PartyServiceTest {
    private static int failures;
    private static int passed;

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("PASS  " + name); } else { failures++; System.out.println("FAIL  " + name); }
    }

    private static final AtomicLong NOW = new AtomicLong(1_000_000);
    private static final List<PartyService.PartyEvent> EVENTS = new ArrayList<>();

    private static PartyService service() {
        NOW.set(1_000_000);
        EVENTS.clear();
        PartyService s = new PartyService(PartyService.Settings.defaults(), NOW::get);
        s.setListener(e -> { synchronized (EVENTS) { EVENTS.add(e); } });
        return s;
    }

    private static boolean saw(EventType type) { synchronized (EVENTS) { return EVENTS.stream().anyMatch(e -> e.type() == type); } }

    public static void main(String[] args) throws Exception {
        UUID steve = UUID.randomUUID(), alex = UUID.randomUUID(), notch = UUID.randomUUID(), ender = UUID.randomUUID(), herobrine = UUID.randomUUID();

        // criação e regra de uma Party por jogador
        PartyService s = service();
        var created = s.create(steve);
        check("criar Party", created.ok() && created.party().leader().equals(steve));
        check("criar de novo não duplica", s.create(steve).code() == Code.ALREADY_IN_PARTY && s.allParties().size() == 1);

        // convite
        NOW.addAndGet(10_000);
        var inv = s.invite(steve, alex);
        check("convidar", inv.ok());
        check("convite duplicado bloqueado", service2(s, steve, alex).code() == Code.INVITE_EXISTS);
        NOW.addAndGet(10_000);
        check("aceitar entra na mesma Party", s.accept(alex, steve, false).ok() && s.partyOf(alex).id().equals(created.party().id()));
        check("evento MEMBER_JOINED", saw(EventType.MEMBER_JOINED));

        // convite automático cria Party sem duplicar
        PartyService auto = service();
        var first = auto.invite(notch, herobrine);
        NOW.addAndGet(10_000);
        var second = auto.invite(notch, ender);
        check("convidar sem Party cria uma única Party", first.ok() && second.ok() && auto.allParties().size() == 1);

        // capacidade
        NOW.addAndGet(10_000); s.invite(steve, notch);
        NOW.addAndGet(10_000); s.accept(notch, steve, false);
        NOW.addAndGet(10_000); s.invite(steve, ender);
        NOW.addAndGet(10_000); check("4º integrante entra", s.accept(ender, steve, false).ok() && s.partyOf(steve).members().size() == 4);
        NOW.addAndGet(10_000); check("quinto integrante bloqueado no convite", s.invite(steve, herobrine).code() == Code.PARTY_FULL);

        // liderança
        check("membro não expulsa líder", s.kick(alex, steve).code() == Code.NOT_LEADER);
        check("líder não pode ser expulso", s.kick(steve, steve).code() == Code.LEADER_PROTECTED);
        check("membro não dissolve", s.disband(alex).code() == Code.NOT_LEADER);
        check("membro não transfere liderança", s.transferLeader(alex, notch).code() == Code.NOT_LEADER);
        check("líder expulsa membro", s.kick(steve, ender).ok() && s.partyOf(ender) == null);
        check("evento MEMBER_KICKED", saw(EventType.MEMBER_KICKED));
        check("transferir liderança", s.transferLeader(steve, alex).ok() && s.partyOf(alex).leader().equals(alex));
        check("líder sai e liderança passa a outro", s.leave(alex).ok() && s.partyOf(steve).leader().equals(steve) && s.partyOf(steve).members().size() == 2);
        check("sair sem Party falha", s.leave(herobrine).code() == Code.NOT_IN_PARTY);

        // troca de Party exige fluxo explícito
        PartyService swap = service();
        swap.create(steve); swap.create(alex);
        NOW.addAndGet(10_000); swap.invite(steve, alex);
        check("aceitar já estando em outra Party é recusado", swap.accept(alex, steve, false).code() == Code.ALREADY_IN_PARTY && swap.partyOf(alex).leader().equals(alex));
        check("trocar de Party com confirmação", swap.accept(alex, steve, true).ok() && swap.partyOf(alex).leader().equals(steve) && swap.allParties().size() == 1);

        // expiração
        PartyService exp = service();
        exp.invite(steve, alex);
        NOW.addAndGet(61_000);
        check("convite vencido não pode ser aceito", exp.accept(alex, steve, false).code() == Code.INVITE_EXPIRED);
        exp.tick();
        check("evento INVITE_EXPIRED na limpeza", saw(EventType.INVITE_EXPIRED) && exp.pendingInviteCount() == 0);

        // recusar
        PartyService dec = service();
        dec.invite(steve, alex);
        check("recusar convite", dec.decline(alex, steve).ok() && dec.invitesFor(alex).isEmpty());

        // cooldown
        PartyService cool = service();
        cool.invite(steve, alex);
        NOW.addAndGet(1_000);
        check("cooldown de convites", cool.invite(steve, notch).code() == Code.COOLDOWN);
        NOW.addAndGet(5_000);
        check("convite após cooldown", cool.invite(steve, notch).ok());
        check("convite para si mesmo bloqueado", cool.invite(steve, steve).code() == Code.SELF);

        // presença: reconexão dentro do prazo e remoção depois dele
        PartyService pres = service();
        pres.create(steve); NOW.addAndGet(10_000); pres.invite(steve, alex); pres.accept(alex, steve, false);
        pres.markOffline(alex);
        NOW.addAndGet(120_000); pres.tick();
        check("offline dentro do prazo continua na Party", pres.partyOf(alex) != null);
        pres.markOnline(alex);
        NOW.addAndGet(400_000); pres.tick();
        check("reconectar zera o prazo", pres.partyOf(alex) != null);
        pres.markOffline(alex);
        NOW.addAndGet(301_000); pres.tick();
        check("offline além do prazo é removido", pres.partyOf(alex) == null && pres.partyOf(steve) != null);
        pres.markOffline(steve);
        NOW.addAndGet(301_000); pres.tick();
        check("Party vazia é dissolvida", pres.allParties().isEmpty());

        // dissolver
        PartyService dis = service();
        dis.create(steve); NOW.addAndGet(10_000); dis.invite(steve, alex); dis.accept(alex, steve, false);
        check("líder dissolve e libera todos", dis.disband(steve).ok() && dis.partyOf(alex) == null && dis.partyOf(steve) == null);
        check("evento DISBANDED", saw(EventType.DISBANDED));

        // concorrência: 20 jogadores aceitam ao mesmo tempo em uma Party com 1 vaga livre
        PartyService conc = service();
        conc.create(steve);
        List<UUID> guests = new ArrayList<>();
        for (int i = 0; i < 20; i++) guests.add(UUID.randomUUID());
        NOW.addAndGet(10_000);
        for (UUID g : guests) { conc.invite(steve, g); NOW.addAndGet(5_001); }
        NOW.addAndGet(-100_000); // mantém todos os convites válidos
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger okCount = new AtomicInteger();
        for (UUID g : guests) pool.submit(() -> { try { go.await(); } catch (InterruptedException ignored) { } if (conc.accept(g, steve, false).ok()) okCount.incrementAndGet(); });
        go.countDown();
        pool.shutdown();
        pool.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
        check("concorrência respeita o limite de 4", conc.partyOf(steve).members().size() <= 4 && okCount.get() == conc.partyOf(steve).members().size() - 1);

        // uma Party por jogador sob concorrência
        PartyService one = service();
        AtomicInteger created2 = new AtomicInteger();
        ExecutorService pool2 = Executors.newFixedThreadPool(10);
        CountDownLatch go2 = new CountDownLatch(1);
        for (int i = 0; i < 10; i++) pool2.submit(() -> { try { go2.await(); } catch (InterruptedException ignored) { } if (one.create(steve).ok()) created2.incrementAndGet(); });
        go2.countDown(); pool2.shutdown(); pool2.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
        check("criação simultânea gera uma Party só", created2.get() == 1 && one.allParties().size() == 1);

        // persistência
        Path dir = Files.createTempDirectory("orbit-party-test");
        PartyStore store = new PartyStore(dir.resolve("parties.json"));
        PartyService persisted = service();
        persisted.setPersister(parties -> { try { store.save(parties); } catch (Exception e) { throw new RuntimeException(e); } });
        persisted.create(steve); NOW.addAndGet(10_000); persisted.invite(steve, alex); persisted.accept(alex, steve, false);
        PartyService reloaded = service();
        reloaded.restore(store.load());
        check("Party restaurada após reinício", reloaded.partyOf(alex) != null && reloaded.partyOf(alex).members().size() == 2 && reloaded.partyOf(steve).leader().equals(steve));
        check("restaurados começam offline com prazo", reloaded.isOffline(alex));
        Files.writeString(dir.resolve("parties.json"), "{ lixo");
        boolean empty = store.load().isEmpty();
        boolean moved = !Files.exists(dir.resolve("parties.json"));
        check("arquivo corrompido vira backup e carrega vazio", empty && moved);

        // protocolo
        var snap = new Protocol.Snapshot("abc", steve,
                List.of(new Protocol.MemberInfo(steve, "Steve", "smp", "ONLINE", true), new Protocol.MemberInfo(alex, "Alex", "randomkits", "IN_MATCH", false)),
                4, List.of(new Protocol.OnlineInfo("Notch", "creative", false)), "COMPACT");
        var decoded = Protocol.decodeSnapshot(Protocol.encodeSnapshot(snap));
        check("snapshot ida e volta", decoded.equals(snap));
        check("snapshot sem Party", !Protocol.decodeSnapshot(Protocol.encodeSnapshot(new Protocol.Snapshot(null, null, List.of(), 4, List.of(), "ON"))).hasParty());

        System.out.println("TESTES: " + passed + " aprovados, " + failures + " falhas");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static PartyService.Result service2(PartyService s, UUID from, UUID to) {
        NOW.addAndGet(6_000);
        return s.invite(from, to);
    }
}
