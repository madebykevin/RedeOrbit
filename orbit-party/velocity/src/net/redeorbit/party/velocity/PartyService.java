package net.redeorbit.party.velocity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Fonte única da verdade das Parties da rede. Não depende de Velocity nem de Paper.
 * Toda mutação roda sob um único lock; os eventos são entregues depois que o lock é liberado.
 */
public final class PartyService {
    public enum Code {
        OK, SELF, ALREADY_IN_PARTY, NOT_IN_PARTY, PARTY_FULL, NOT_LEADER, TARGET_ALREADY_MEMBER, TARGET_NOT_MEMBER,
        LEADER_PROTECTED, COOLDOWN, INVITE_EXISTS, NO_INVITE, INVITE_EXPIRED, INVITES_DISABLED
    }

    public enum EventType {
        CREATED, DISBANDED, MEMBER_JOINED, MEMBER_LEFT, MEMBER_KICKED, LEADER_CHANGED,
        INVITE_CREATED, INVITE_ACCEPTED, INVITE_DECLINED, INVITE_EXPIRED, MEMBER_OFFLINE, MEMBER_ONLINE
    }

    /** {@code audience} são os jogadores que devem ser avisados (inclui quem acabou de sair). */
    public record PartyEvent(EventType type, String partyId, UUID subject, UUID actor, List<UUID> audience) { }

    public record PartyView(String id, UUID leader, List<UUID> members, long createdAt) {
        public boolean isMember(UUID id) { return members.contains(id); }
    }

    public record Invite(String id, String partyId, UUID from, UUID to, long expiresAt) { }

    public record Result(Code code, PartyView party, Invite invite) {
        public boolean ok() { return code == Code.OK; }
    }

    public record Settings(int maxMembers, long inviteExpirationMs, long inviteCooldownMs, boolean membersCanInvite,
                           long offlineGraceMs) {
        public static Settings defaults() { return new Settings(4, 60_000, 5_000, true, 300_000); }
    }

    private static final class Party {
        final String id;
        UUID leader;
        final LinkedHashSet<UUID> members = new LinkedHashSet<>();
        final long createdAt;
        Party(String id, UUID leader, long createdAt) { this.id = id; this.leader = leader; this.createdAt = createdAt; members.add(leader); }
        PartyView view() { return new PartyView(id, leader, List.copyOf(members), createdAt); }
    }

    private final Object lock = new Object();
    private final Map<String, Party> parties = new HashMap<>();
    private final Map<UUID, String> partyOf = new HashMap<>();
    private final Map<String, Invite> invites = new HashMap<>();
    private final Map<UUID, Long> lastInviteAt = new HashMap<>();
    private final Map<UUID, Long> offlineSince = new HashMap<>();
    private final LongSupplier clock;
    private volatile Settings settings;
    private volatile Consumer<PartyEvent> listener = e -> { };
    private volatile Consumer<Collection<PartyView>> persister = p -> { };

    public PartyService(Settings settings, LongSupplier clock) {
        this.settings = settings;
        this.clock = clock;
    }

    public void setListener(Consumer<PartyEvent> listener) { this.listener = listener; }
    public void setPersister(Consumer<Collection<PartyView>> persister) { this.persister = persister; }
    public void setSettings(Settings settings) { this.settings = settings; }
    public Settings settings() { return settings; }

    // ---------- consulta ----------
    public PartyView partyOf(UUID player) {
        synchronized (lock) {
            String id = partyOf.get(player);
            Party party = id == null ? null : parties.get(id);
            return party == null ? null : party.view();
        }
    }

    public PartyView party(String id) {
        synchronized (lock) { Party p = parties.get(id); return p == null ? null : p.view(); }
    }

    public List<PartyView> allParties() {
        synchronized (lock) { List<PartyView> out = new ArrayList<>(); for (Party p : parties.values()) out.add(p.view()); return out; }
    }

    public int pendingInviteCount() { synchronized (lock) { return invites.size(); } }

    public List<Invite> invitesFor(UUID to) {
        synchronized (lock) {
            long now = clock.getAsLong();
            List<Invite> out = new ArrayList<>();
            for (Invite i : invites.values()) if (i.to().equals(to) && i.expiresAt() > now) out.add(i);
            return out;
        }
    }

    public boolean isOffline(UUID player) { synchronized (lock) { return offlineSince.containsKey(player); } }

    // ---------- operações ----------
    public Result create(UUID player) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            Party existing = partyOfLocked(player);
            if (existing != null) return new Result(Code.ALREADY_IN_PARTY, existing.view(), null);
            Party party = createLocked(player, events);
            result = new Result(Code.OK, party.view(), null);
        }
        finish(events);
        return result;
    }

    /** Convida {@code to}. Se {@code from} não tem Party, cria uma (sem duplicar em cliques seguidos). */
    public Result invite(UUID from, UUID to) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            if (from.equals(to)) return new Result(Code.SELF, null, null);
            long now = clock.getAsLong();
            Party party = partyOfLocked(from);
            if (party != null && !party.leader.equals(from) && !settings.membersCanInvite()) return new Result(Code.INVITES_DISABLED, party.view(), null);
            Long last = lastInviteAt.get(from);
            if (last != null && now - last < settings.inviteCooldownMs()) return new Result(Code.COOLDOWN, party == null ? null : party.view(), null);
            if (party != null && party.members.contains(to)) return new Result(Code.TARGET_ALREADY_MEMBER, party.view(), null);
            if (party != null && party.members.size() >= settings.maxMembers()) return new Result(Code.PARTY_FULL, party.view(), null);
            if (party != null) {
                for (Invite i : invites.values()) if (i.partyId().equals(party.id) && i.to().equals(to) && i.expiresAt() > now) return new Result(Code.INVITE_EXISTS, party.view(), i);
            }
            if (party == null) party = createLocked(from, events);
            Invite invite = new Invite(UUID.randomUUID().toString().substring(0, 8), party.id, from, to, now + settings.inviteExpirationMs());
            invites.put(invite.id(), invite);
            lastInviteAt.put(from, now);
            events.add(new PartyEvent(EventType.INVITE_CREATED, party.id, to, from, List.of(from, to)));
            result = new Result(Code.OK, party.view(), invite);
        }
        finish(events);
        return result;
    }

    /**
     * Aceita um convite. {@code from} pode ser nulo se houver só um convite válido.
     * Quem já tem Party só entra se {@code leaveCurrent} for verdadeiro (fluxo explícito de troca).
     */
    public Result accept(UUID to, UUID from, boolean leaveCurrent) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            long now = clock.getAsLong();
            Invite invite = findInviteLocked(to, from, now);
            if (invite == null) return new Result(hasExpiredLocked(to, from, now) ? Code.INVITE_EXPIRED : Code.NO_INVITE, null, null);
            Party target = parties.get(invite.partyId());
            if (target == null) { invites.remove(invite.id()); return new Result(Code.NO_INVITE, null, null); }
            Party current = partyOfLocked(to);
            if (current != null && current.id.equals(target.id)) { invites.remove(invite.id()); return new Result(Code.ALREADY_IN_PARTY, current.view(), invite); }
            if (target.members.size() >= settings.maxMembers()) return new Result(Code.PARTY_FULL, target.view(), invite);
            if (current != null) {
                if (!leaveCurrent) return new Result(Code.ALREADY_IN_PARTY, current.view(), invite);
                removeLocked(current, to, EventType.MEMBER_LEFT, to, events);
            }
            target.members.add(to);
            partyOf.put(to, target.id);
            invites.keySet().removeIf(id -> invites.get(id).to().equals(to));
            events.add(new PartyEvent(EventType.INVITE_ACCEPTED, target.id, to, invite.from(), List.copyOf(target.members)));
            events.add(new PartyEvent(EventType.MEMBER_JOINED, target.id, to, to, List.copyOf(target.members)));
            result = new Result(Code.OK, target.view(), invite);
        }
        finish(events);
        return result;
    }

    public Result decline(UUID to, UUID from) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            long now = clock.getAsLong();
            Invite invite = findInviteLocked(to, from, now);
            if (invite == null) return new Result(Code.NO_INVITE, null, null);
            invites.remove(invite.id());
            Party party = parties.get(invite.partyId());
            events.add(new PartyEvent(EventType.INVITE_DECLINED, invite.partyId(), to, invite.from(), List.of(invite.from(), to)));
            result = new Result(Code.OK, party == null ? null : party.view(), invite);
        }
        finish(events);
        return result;
    }

    public Result leave(UUID player) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            Party party = partyOfLocked(player);
            if (party == null) return new Result(Code.NOT_IN_PARTY, null, null);
            PartyView before = party.view();
            removeLocked(party, player, EventType.MEMBER_LEFT, player, events);
            result = new Result(Code.OK, before, null);
        }
        finish(events);
        return result;
    }

    public Result kick(UUID actor, UUID target) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            Party party = partyOfLocked(actor);
            if (party == null) return new Result(Code.NOT_IN_PARTY, null, null);
            if (!party.leader.equals(actor)) return new Result(Code.NOT_LEADER, party.view(), null);
            if (target.equals(party.leader)) return new Result(Code.LEADER_PROTECTED, party.view(), null);
            if (!party.members.contains(target)) return new Result(Code.TARGET_NOT_MEMBER, party.view(), null);
            PartyView before = party.view();
            removeLocked(party, target, EventType.MEMBER_KICKED, actor, events);
            result = new Result(Code.OK, before, null);
        }
        finish(events);
        return result;
    }

    public Result transferLeader(UUID actor, UUID target) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            Party party = partyOfLocked(actor);
            if (party == null) return new Result(Code.NOT_IN_PARTY, null, null);
            if (!party.leader.equals(actor)) return new Result(Code.NOT_LEADER, party.view(), null);
            if (target.equals(actor)) return new Result(Code.SELF, party.view(), null);
            if (!party.members.contains(target)) return new Result(Code.TARGET_NOT_MEMBER, party.view(), null);
            party.leader = target;
            events.add(new PartyEvent(EventType.LEADER_CHANGED, party.id, target, actor, List.copyOf(party.members)));
            result = new Result(Code.OK, party.view(), null);
        }
        finish(events);
        return result;
    }

    public Result disband(UUID actor) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            Party party = partyOfLocked(actor);
            if (party == null) return new Result(Code.NOT_IN_PARTY, null, null);
            if (!party.leader.equals(actor)) return new Result(Code.NOT_LEADER, party.view(), null);
            PartyView before = party.view();
            disbandLocked(party, actor, events);
            result = new Result(Code.OK, before, null);
        }
        finish(events);
        return result;
    }

    /** Dissolução administrativa. */
    public Result adminDisband(String partyId, UUID admin) {
        List<PartyEvent> events = new ArrayList<>();
        Result result;
        synchronized (lock) {
            Party party = parties.get(partyId);
            if (party == null) return new Result(Code.NOT_IN_PARTY, null, null);
            PartyView before = party.view();
            disbandLocked(party, admin, events);
            result = new Result(Code.OK, before, null);
        }
        finish(events);
        return result;
    }

    // ---------- presença e limpeza ----------
    public void markOffline(UUID player) {
        List<PartyEvent> events = new ArrayList<>();
        synchronized (lock) {
            Party party = partyOfLocked(player);
            if (party == null) return;
            offlineSince.put(player, clock.getAsLong());
            events.add(new PartyEvent(EventType.MEMBER_OFFLINE, party.id, player, player, List.copyOf(party.members)));
        }
        finish(events);
    }

    public void markOnline(UUID player) {
        List<PartyEvent> events = new ArrayList<>();
        synchronized (lock) {
            if (offlineSince.remove(player) == null) return;
            Party party = partyOfLocked(player);
            if (party == null) return;
            events.add(new PartyEvent(EventType.MEMBER_ONLINE, party.id, player, player, List.copyOf(party.members)));
        }
        finish(events);
    }

    /** Expira convites e remove quem ficou offline além do prazo. Chamar periodicamente. */
    public void tick() {
        List<PartyEvent> events = new ArrayList<>();
        synchronized (lock) {
            long now = clock.getAsLong();
            Iterator<Invite> it = invites.values().iterator();
            while (it.hasNext()) {
                Invite i = it.next();
                if (i.expiresAt() <= now) {
                    it.remove();
                    events.add(new PartyEvent(EventType.INVITE_EXPIRED, i.partyId(), i.to(), i.from(), List.of(i.from(), i.to())));
                }
            }
            lastInviteAt.values().removeIf(t -> now - t > 3_600_000L);
            for (Map.Entry<UUID, Long> e : new ArrayList<>(offlineSince.entrySet())) {
                if (now - e.getValue() < settings.offlineGraceMs()) continue;
                UUID player = e.getKey();
                offlineSince.remove(player);
                Party party = partyOfLocked(player);
                if (party != null) removeLocked(party, player, EventType.MEMBER_LEFT, player, events);
            }
        }
        finish(events);
    }

    /** Restaura Parties salvas. Todos começam offline, com o prazo de reconexão reiniciado. */
    public void restore(Collection<PartyView> saved) {
        synchronized (lock) {
            long now = clock.getAsLong();
            for (PartyView view : saved) {
                if (view.members().isEmpty() || view.members().size() > settings.maxMembers()) continue;
                boolean conflict = false;
                for (UUID m : view.members()) if (partyOf.containsKey(m)) conflict = true;
                if (conflict) continue;
                UUID leader = view.members().contains(view.leader()) ? view.leader() : view.members().get(0);
                Party party = new Party(view.id(), leader, view.createdAt());
                party.members.clear();
                party.members.addAll(view.members());
                parties.put(party.id, party);
                for (UUID m : party.members) { partyOf.put(m, party.id); offlineSince.put(m, now); }
            }
        }
    }

    // ---------- internos (sempre sob o lock) ----------
    private Party partyOfLocked(UUID player) {
        String id = partyOf.get(player);
        return id == null ? null : parties.get(id);
    }

    private Party createLocked(UUID leader, List<PartyEvent> events) {
        Party party = new Party(UUID.randomUUID().toString().substring(0, 8), leader, clock.getAsLong());
        parties.put(party.id, party);
        partyOf.put(leader, party.id);
        events.add(new PartyEvent(EventType.CREATED, party.id, leader, leader, List.of(leader)));
        return party;
    }

    private void removeLocked(Party party, UUID player, EventType type, UUID actor, List<PartyEvent> events) {
        List<UUID> audience = new ArrayList<>(party.members);
        party.members.remove(player);
        partyOf.remove(player);
        offlineSince.remove(player);
        events.add(new PartyEvent(type, party.id, player, actor, audience));
        if (party.members.isEmpty()) { parties.remove(party.id); removeInvitesOf(party.id); events.add(new PartyEvent(EventType.DISBANDED, party.id, actor, actor, List.of(player))); return; }
        if (party.leader.equals(player)) {
            party.leader = nextLeaderLocked(party);
            events.add(new PartyEvent(EventType.LEADER_CHANGED, party.id, party.leader, player, List.copyOf(party.members)));
        }
    }

    /** Prefere um membro online, na ordem de entrada. */
    private UUID nextLeaderLocked(Party party) {
        for (UUID m : party.members) if (!offlineSince.containsKey(m)) return m;
        return party.members.iterator().next();
    }

    private void disbandLocked(Party party, UUID actor, List<PartyEvent> events) {
        List<UUID> audience = new ArrayList<>(party.members);
        for (UUID m : party.members) { partyOf.remove(m); offlineSince.remove(m); }
        parties.remove(party.id);
        removeInvitesOf(party.id);
        events.add(new PartyEvent(EventType.DISBANDED, party.id, actor, actor, audience));
    }

    private void removeInvitesOf(String partyId) { invites.values().removeIf(i -> i.partyId().equals(partyId)); }

    private Invite findInviteLocked(UUID to, UUID from, long now) {
        Invite found = null;
        for (Invite i : invites.values()) {
            if (!i.to().equals(to) || i.expiresAt() <= now) continue;
            if (from != null && !i.from().equals(from)) continue;
            if (found == null || i.expiresAt() > found.expiresAt()) found = i;
        }
        return found;
    }

    private boolean hasExpiredLocked(UUID to, UUID from, long now) {
        for (Invite i : invites.values()) if (i.to().equals(to) && (from == null || i.from().equals(from)) && i.expiresAt() <= now) return true;
        return false;
    }

    private void finish(List<PartyEvent> events) {
        if (events.isEmpty()) return;
        boolean persist = false;
        for (PartyEvent e : events) {
            switch (e.type()) {
                case CREATED, DISBANDED, MEMBER_JOINED, MEMBER_LEFT, MEMBER_KICKED, LEADER_CHANGED -> persist = true;
                default -> { }
            }
        }
        if (persist) persister.accept(allParties());
        for (PartyEvent e : events) {
            try { listener.accept(e); } catch (RuntimeException ignored) { }
        }
    }
}
