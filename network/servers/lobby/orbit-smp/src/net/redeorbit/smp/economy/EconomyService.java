package net.redeorbit.smp.economy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Public Orbit SMP economy API. All amounts are integer minor units (cents). */
public interface EconomyService {
    record Entry(long cents, String type, String otherName, long createdAt) {}
    record Rank(String name, long cents) {}
    record Mutation(boolean applied, long balance) {}
    record ItemLine(String material, int amount) {}
    record MarketOrder(UUID id, UUID accountId, String kind, long cents, int status, List<ItemLine> items) {}
    record PurchaseResult(UUID orderId, String failure) {}
    record Auction(UUID id,UUID sellerId,String sellerName,String material,String itemName,long price,long expiresAt,byte[] itemData) {}
    record Mail(UUID id,UUID accountId,String reason,byte[] itemData) {}
    record Clan(UUID id,String name,String tag,UUID leader,String description,long bankCents,int members) {}
    record ClanMember(UUID clanId,String clanName,String tag,UUID leader,String description,long bankCents,String role) {}
    record ClanDetails(UUID id,String name,String tag,UUID leader,String description,long bankCents,int members,String color,byte[] bannerData,long createdAt) {}
    record ClanRosterMember(UUID playerId,String playerName,String role,long joinedAt) {}
    record ClanPendingInvite(UUID targetId,String targetName,String inviterName,long expiresAt) {}
    record ClanRolePermission(String role,String permission,boolean allowed) {}
    record ClanHome(String world,double x,double y,double z,float yaw,float pitch) {}
    record ClanInvite(UUID clanId,String clanName,String inviter,long expiresAt,String targetName) {}
    record ClanTransfer(UUID clanId,String clanName,String leaderName,long expiresAt) {}
    record ClanRelation(UUID clanId,String clanName,String tag,String relation,String status,boolean incoming,long expiresAt) {}
    record ClanBankEntry(String actorName,String type,long delta,long createdAt,String description) {}
    record ClanActivity(String type,String actorName,String targetName,String detail,long createdAt) {}
    record ClanBankHistoryPage(List<ClanBankEntry> entries,boolean hasNext) {}
    record SoulStats(long souls,long kills,long deaths,long streak,long bestStreak) {}
    record SoulRank(String name,long souls,long kills) {}
    record ClanRank(String name,String tag,long souls,int members) {}
    record PlaytimeRank(String name,long millis) {}
    record DeathResult(boolean processed,boolean soulAwarded,SoulStats killerStats,SoulStats victimStats) {}
    record KitOrder(UUID id,UUID accountId,String kitId,long createdAt,List<byte[]> items) {}
    record TradeSettlement(boolean completed,String reason) {}
    record DailyResult(boolean claimed,long nextClaimAt,long rewardCents,String reason) {}
    record Bounty(UUID targetId,String targetName,long totalCents,int contributors,int status,long createdAt,long updatedAt) {}
    record BountyContribution(UUID id,UUID targetId,String targetName,UUID sponsorId,String sponsorName,long amountCents,int status,String source,long createdAt) {}
    record BountyClaim(UUID id,UUID targetId,String targetName,UUID hunterId,String hunterName,long amountCents,int status,String reason,long createdAt) {}
    record BountyAdminRecord(String id,String action,String actorName,String targetName,long amountCents,int status,String detail,long createdAt) {}
    record BountySighting(UUID id,UUID targetId,String targetName,String world,String dimension,int x,int z,long seenAt,long publishedAt,long expiresAt) {}
    record BountyMutation(String status,long totalCents,int contributors) {}
    record AccountLookup(UUID id,String name) {}
    record BountySettlement(String status,UUID claimId,long amountCents,String reason) {}
    CompletableFuture<Long> balance(UUID accountId, String lastKnownName);
    CompletableFuture<Boolean> transfer(UUID from, String fromName, UUID to, String toName, long cents);
    CompletableFuture<Mutation> adjust(UUID accountId, String name, long deltaCents, String reason);
    CompletableFuture<Mutation> grantQuestRewardOnce(UUID accountId, String name, String claimId, long cents);
    CompletableFuture<Long> setBalance(UUID accountId, String name, long cents, String reason);
    CompletableFuture<List<Entry>> history(UUID accountId, int limit);
    CompletableFuture<List<Entry>> activitiesSince(UUID accountId,long since);
    CompletableFuture<List<Rank>> top(int limit, int offset);
    CompletableFuture<Void> registerMarketStock(String productId,int initialStock);
    CompletableFuture<Boolean> setMarketStock(String productId,int stock);
    CompletableFuture<PurchaseResult> beginMarketPurchase(UUID accountId,String name,String productId,String material,int amount,long totalCents);
    CompletableFuture<UUID> beginMarketSale(UUID accountId,String name,long totalCents,List<ItemLine> items);
    CompletableFuture<Boolean> markMarketSaleRemoving(UUID orderId);
    CompletableFuture<Boolean> completeMarketSale(UUID orderId);
    CompletableFuture<Boolean> completeMarketPurchase(UUID orderId);
    CompletableFuture<Boolean> cancelPendingMarketSale(UUID orderId);
    CompletableFuture<List<MarketOrder>> pendingMarketOrders(UUID accountId);
    CompletableFuture<Boolean> marketOrderPending(UUID orderId);
    CompletableFuture<UUID> createAuction(UUID sellerId,String sellerName,String material,String itemName,byte[] itemData,long price,long expiresAt);
    CompletableFuture<Boolean> activateAuction(UUID auctionId);
    CompletableFuture<Boolean> abortPendingAuction(UUID sellerId,UUID auctionId);
    CompletableFuture<List<Auction>> pendingAuctions(UUID sellerId);
    CompletableFuture<Boolean> cancelAuction(UUID sellerId,UUID auctionId);
    CompletableFuture<Boolean> buyAuction(UUID buyerId,String buyerName,UUID auctionId,long taxBasisPoints);
    CompletableFuture<Boolean> buyAuctionFromClan(UUID buyerId,String buyerName,UUID auctionId,long taxBasisPoints);
    CompletableFuture<List<Auction>> auctions(int limit,int offset,String search);
    CompletableFuture<List<Auction>> playerAuctions(UUID sellerId);
    CompletableFuture<Integer> expireAuctions(long now);
    CompletableFuture<List<Mail>> pendingMail(UUID accountId);
    CompletableFuture<Boolean> completeMail(UUID mailId);
    CompletableFuture<Boolean> auctionPending(UUID auctionId);
    CompletableFuture<String> createClan(UUID leader,String leaderName,String name,String tag);
    CompletableFuture<ClanMember> clanOf(UUID playerId);
    CompletableFuture<ClanDetails> clanDetails(UUID playerId);
    CompletableFuture<Clan> clanByName(String name);
    CompletableFuture<List<String>> clanMembers(UUID clanId);
    CompletableFuture<List<ClanRosterMember>> clanRoster(UUID clanId);
    CompletableFuture<List<ClanPendingInvite>> clanPendingInvites(UUID actor);
    CompletableFuture<Boolean> cancelClanInvite(UUID actor,UUID target);
    CompletableFuture<Boolean> inviteToClan(UUID inviter,String inviterName,UUID target,String targetName,long expiresAt);
    CompletableFuture<Boolean> acceptClanInvite(UUID target,String clanName);
    CompletableFuture<Boolean> declineClanInvite(UUID target);
    CompletableFuture<ClanInvite> clanInvite(UUID target);
    CompletableFuture<Boolean> leaveClan(UUID playerId);
    CompletableFuture<Boolean> kickClanMember(UUID actor,UUID target);
    CompletableFuture<Boolean> setClanRole(UUID actor,UUID target,String role);
    CompletableFuture<List<ClanRolePermission>> clanRolePermissions(UUID actor);
    CompletableFuture<Boolean> setClanRolePermission(UUID actor,String role,String permission,boolean allowed);
    CompletableFuture<Boolean> setClanColor(UUID actor,String hexColor);
    CompletableFuture<Boolean> setClanBanner(UUID actor,byte[] bannerData);
    CompletableFuture<Boolean> disbandClan(UUID actor);
    CompletableFuture<Boolean> proposeClanLeadership(UUID actor,UUID target,long expiresAt);
    CompletableFuture<Boolean> acceptClanLeadership(UUID target);
    CompletableFuture<ClanTransfer> clanLeadershipTransfer(UUID target);
    CompletableFuture<Boolean> setClanDescription(UUID actor,String description);
    CompletableFuture<Boolean> setClanTag(UUID actor,String tag);
    CompletableFuture<Boolean> depositClanBank(UUID playerId,String playerName,long cents);
    CompletableFuture<Boolean> withdrawClanBank(UUID playerId,String playerName,long cents);
    CompletableFuture<ClanBankHistoryPage> clanBankHistory(UUID playerId,int offset,int limit);
    CompletableFuture<List<ClanActivity>> clanActivities(UUID playerId,long since,int limit);
    CompletableFuture<Boolean> setClanHome(UUID actor,ClanHome home);
    CompletableFuture<ClanHome> clanHome(UUID playerId);
    CompletableFuture<Boolean> deleteClanHome(UUID actor);
    CompletableFuture<List<Clan>> clanTop(int limit);
    CompletableFuture<List<Clan>> topClans(int limit,int offset);
    CompletableFuture<String> requestClanAlliance(UUID actor,String targetClan,long expiresAt);
    CompletableFuture<Boolean> respondClanAlliance(UUID actor,String targetClan,boolean accept);
    CompletableFuture<Boolean> cancelClanAlliance(UUID actor,String targetClan);
    CompletableFuture<Boolean> setClanEnemy(UUID actor,String targetClan);
    CompletableFuture<Boolean> removeClanRelation(UUID actor,String targetClan,String relation);
    CompletableFuture<List<ClanRelation>> clanRelations(UUID actor,String relation);
    CompletableFuture<DeathResult> recordDeath(UUID deathId,UUID victim,String victimName,UUID killer,String killerName,long soulReward,long pairCooldownMillis);
    CompletableFuture<SoulStats> awardEntitySouls(UUID accountId,String playerName,long amount);
    CompletableFuture<SoulStats> soulStats(UUID player,String playerName);
    CompletableFuture<List<SoulRank>> topSouls(int limit,int offset);
    CompletableFuture<List<Rank>> topStreaks(int limit,int offset);
    CompletableFuture<List<PlaytimeRank>> topPlaytime(int limit,int offset);
    CompletableFuture<List<ClanRank>> topClanSouls(int limit,int offset);
    CompletableFuture<Void> startPlaySession(UUID accountId,String playerName,long now);
    CompletableFuture<Boolean> endPlaySession(UUID accountId,long now);
    CompletableFuture<PurchaseResult> beginKitClaim(UUID accountId,String kitId,long cooldownMillis,List<byte[]> itemData);
    CompletableFuture<Long> kitCooldownRemaining(UUID accountId,String kitId,long cooldownMillis);
    CompletableFuture<Integer> migrateLegacyKitCooldowns();
    CompletableFuture<List<KitOrder>> pendingKitOrders(UUID accountId);
    CompletableFuture<Boolean> completeKitOrder(UUID orderId);
    CompletableFuture<Boolean> kitOrderPending(UUID orderId);
    CompletableFuture<TradeSettlement> settlePlayerTrade(UUID tradeId,UUID playerA,String nameA,UUID playerB,String nameB,long aPays,long bPays,List<byte[]> itemsToA,List<byte[]> itemsToB);
    CompletableFuture<Void> queueMailboxItem(UUID accountId,String accountName,String reason,byte[] itemData);
    CompletableFuture<DailyResult> claimDaily(UUID accountId,String accountName,long cooldownMillis,long rewardCents,List<byte[]> items);
    CompletableFuture<BountyMutation> contributeBounty(UUID operationId,UUID sponsorId,String sponsorName,UUID targetId,String targetName,long cents,long minimumCents,long maxContributionCents,long sponsorTargetCapCents,long targetTotalCapCents,int maxContributions,long intervalMillis);
    CompletableFuture<AccountLookup> findAccountByName(String name);
    CompletableFuture<BountySettlement> settleBounty(UUID deathId,UUID targetId,String targetName,UUID hunterId,String hunterName,String riskReason,long pairCooldownMillis);
    CompletableFuture<BountySettlement> resolveBountyClaim(UUID claimId,UUID adminId,String adminName,boolean release);
    CompletableFuture<BountySettlement> cancelBounty(UUID targetId,UUID adminId,String adminName);
    CompletableFuture<Bounty> bounty(UUID targetId);
    CompletableFuture<List<Bounty>> bounties(int limit,int offset,String order);
    CompletableFuture<List<BountyContribution>> bountyContributions(UUID accountId,int limit,int offset);
    CompletableFuture<List<BountyClaim>> bountyClaims(UUID accountId,int limit,int offset);
    CompletableFuture<List<BountyClaim>> pendingBountyClaims(int limit,int offset);
    CompletableFuture<List<BountyAdminRecord>> bountyAdminHistory(long sinceMillis,String actorFilter,String targetFilter,int limit,int offset);
    CompletableFuture<Void> saveBountySighting(BountySighting sighting,int retentionPerTarget);
    CompletableFuture<List<BountySighting>> bountySightings(UUID targetId,int limit);
    CompletableFuture<List<BountySighting>> recentBountySightings(int limit);
}
