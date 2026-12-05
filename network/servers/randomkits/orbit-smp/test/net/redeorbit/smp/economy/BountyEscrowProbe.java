package net.redeorbit.smp.economy;

import java.nio.file.Files;
import java.util.UUID;

public final class BountyEscrowProbe {
    private static int checks;
    public static void main(String[] args)throws Exception{
        var file=Files.createTempDirectory("orbit-bounty").resolve("economy.db").toFile();
        UUID sponsorA=UUID.randomUUID(),sponsorB=UUID.randomUUID(),target=UUID.randomUUID(),hunter=UUID.randomUUID();
        UUID claim;
        try(EconomyStore store=new EconomyStore(file,10_000)){
            var a=store.contributeBounty(UUID.randomUUID(),sponsorA,"SponsorA",target,"Target",2_500,100,10_000,20_000,50_000,100,0).get();
            var b=store.contributeBounty(UUID.randomUUID(),sponsorB,"SponsorB",target,"Target",3_000,100,10_000,20_000,50_000,100,0).get();
            check(a.status().equals("CREATED")&&b.status().equals("INCREASED"),"stacking transitions");
            check(b.totalCents()==5_500&&b.contributors()==2,"stacked amount and count");
            var sponsorAudit=store.bountyAdminHistory(System.currentTimeMillis()-60_000,"SponsorA","Target",25,0).get();
            check(sponsorAudit.size()==1&&sponsorAudit.get(0).action().equals("CONTRIBUTION")&&sponsorAudit.get(0).amountCents()==2_500,"admin audit filters by sponsor and target: "+sponsorAudit);
            check(store.bountyAdminHistory(System.currentTimeMillis()+60_000,"","",25,0).get().isEmpty(),"admin audit period filter excludes future records");
            check(store.findAccountByName("SponsorA").get().id().equals(sponsorA),"stored accounts can be resolved case-insensitively by name");
            check(store.balance(sponsorA,"SponsorA").get()==7_500&&store.balance(sponsorB,"SponsorB").get()==7_000,"funds reserved from each sponsor");
            UUID duplicateTarget=UUID.randomUUID(),duplicateSponsor=UUID.randomUUID(),duplicateOperation=UUID.randomUUID();
            check(store.contributeBounty(duplicateOperation,duplicateSponsor,"Duplicate",duplicateTarget,"DuplicateTarget",1_000,100,10_000,20_000,50_000,100,0).get().status().equals("CREATED"),"first idempotent operation creates reward");
            check(store.contributeBounty(duplicateOperation,duplicateSponsor,"Duplicate",duplicateTarget,"DuplicateTarget",1_000,100,10_000,20_000,50_000,100,0).get().status().equals("DUPLICATE"),"repeated operation id cannot debit twice");
            check(store.balance(duplicateSponsor,"Duplicate").get()==9_000&&store.bounty(duplicateTarget).get().totalCents()==1_000,"duplicate operation leaves balance and escrow unchanged");
            UUID poor=UUID.randomUUID(),poorTarget=UUID.randomUUID();
            check(store.contributeBounty(UUID.randomUUID(),poor,"Poor",poorTarget,"PoorTarget",15_000,100,20_000,20_000,50_000,100,0).get().status().equals("FUNDS"),"insufficient funds rejected");
            check(store.balance(poor,"Poor").get()==10_000,"insufficient funds do not debit");
            expectInvalid(()->store.contributeBounty(UUID.randomUUID(),UUID.randomUUID(),"Zero",UUID.randomUUID(),"Target",0,100,10_000,10_000,10_000,10,0).get(),"zero contribution rejected");
            expectInvalid(()->store.contributeBounty(UUID.randomUUID(),UUID.randomUUID(),"Negative",UUID.randomUUID(),"Target",-1,100,10_000,10_000,10_000,10,0).get(),"negative contribution rejected");
            UUID overflowTarget=UUID.randomUUID(),overflowSponsor=UUID.randomUUID();
            store.contributeBounty(UUID.randomUUID(),overflowSponsor,"Overflow",overflowTarget,"OverflowTarget",100,100,10_000,10_000,Long.MAX_VALUE,100,0).get();
            expectInvalid(()->store.contributeBounty(UUID.randomUUID(),overflowSponsor,"Overflow",overflowTarget,"OverflowTarget",Long.MAX_VALUE,100,Long.MAX_VALUE,Long.MAX_VALUE,Long.MAX_VALUE,100,0).get(),"reward total overflow rejected");
            check(store.balance(overflowSponsor,"Overflow").get()==9_900&&store.bounty(overflowTarget).get().totalCents()==100,"overflow rollback preserves escrow and balance");
            UUID manyTarget=UUID.randomUUID();
            for(int i=0;i<100;i++){
                UUID sponsor=UUID.randomUUID();
                var result=store.contributeBounty(UUID.randomUUID(),sponsor,"Sponsor"+i,manyTarget,"HundredTarget",100,100,1_000,10_000,100_000,1_000,0).get();
                if(i==0)check(result.status().equals("CREATED"),"first of one hundred sponsors creates bounty");
            }
            var many=store.bounty(manyTarget).get();
            check(many.contributors()==100&&many.totalCents()==10_000,"one hundred sponsors stack without artificial cap");
            var capped=store.contributeBounty(UUID.randomUUID(),sponsorB,"SponsorB",target,"Target",45_000,100,50_000,50_000,50_000,100,0).get();
            check(capped.status().equals("TARGET_CAP")&&store.balance(sponsorB,"SponsorB").get()==7_000,"target total cap rejects without debiting");
            var paid=store.settleBounty(UUID.randomUUID(),target,"Target",hunter,"Hunter","",86_400_000).get();claim=paid.claimId();
            check(paid.status().equals("PAID")&&paid.amountCents()==5_500,"full reward pays one hunter");
            check(store.balance(hunter,"Hunter").get()==15_500,"payout credited once");
            check(store.settleBounty(claim,target,"Target",hunter,"Hunter","",86_400_000).get().status().equals("DUPLICATE"),"duplicate claim rejected");
            check(store.bounty(target).get().status()==2,"target bounty closed");
            UUID reverseSponsor=UUID.randomUUID();store.contributeBounty(UUID.randomUUID(),reverseSponsor,"Reverse",hunter,"Hunter",2_000,100,10_000,20_000,50_000,100,0).get();
            var review=store.settleBounty(UUID.randomUUID(),hunter,"Hunter",target,"Target","",86_400_000).get();
            check(review.status().equals("REVIEW"),"reversed pair payout sent to review");
            check(store.resolveBountyClaim(review.claimId(),UUID.randomUUID(),"Admin",false).get().status().equals("REFUNDED"),"admin review cancellation refunds");
            check(store.balance(reverseSponsor,"Reverse").get()==10_000,"review refund returns to original sponsor");
            UUID cancelTarget=UUID.randomUUID(),cancelA=UUID.randomUUID(),cancelB=UUID.randomUUID();
            store.contributeBounty(UUID.randomUUID(),cancelA,"CancelA",cancelTarget,"CancelTarget",1_000,100,10_000,20_000,50_000,100,0).get();
            store.contributeBounty(UUID.randomUUID(),cancelB,"CancelB",cancelTarget,"CancelTarget",2_000,100,10_000,20_000,50_000,100,0).get();
            check(store.cancelBounty(cancelTarget,UUID.randomUUID(),"Admin").get().status().equals("REFUNDED"),"admin cancellation refunds active bounty");
            check(store.balance(cancelA,"CancelA").get()==10_000&&store.balance(cancelB,"CancelB").get()==10_000,"individual sponsors fully refunded");
            UUID selfSponsor=UUID.randomUUID(),selfTarget=UUID.randomUUID();
            store.contributeBounty(UUID.randomUUID(),selfSponsor,"SelfSponsor",selfTarget,"SelfTarget",2_000,100,10_000,20_000,50_000,100,0).get();
            var selfFundedClaim=store.settleBounty(UUID.randomUUID(),selfTarget,"SelfTarget",selfSponsor,"SelfSponsor","",86_400_000).get();
            check(selfFundedClaim.status().equals("REVIEW"),"hunter funding target bounty is held for review");
            check(store.resolveBountyClaim(selfFundedClaim.claimId(),UUID.randomUUID(),"Admin",false).get().status().equals("REFUNDED"),"self-funded attempt refunds escrow through review");
        }
        try(EconomyStore reopened=new EconomyStore(file,10_000)){
            check(reopened.bounty(target).get().status()==2,"bounty state persists after database reopen");
            check(reopened.balance(hunter,"Hunter").get()==15_500,"payout persists after database reopen");
        }
        System.out.println("Orbit Bounty escrow probe: "+checks+" checks passed");
    }
    private static void expectInvalid(java.util.concurrent.Callable<?> action,String message)throws Exception{try{action.call();throw new AssertionError(message);}catch(java.util.concurrent.ExecutionException ex){if(!(ex.getCause() instanceof IllegalArgumentException||ex.getCause() instanceof ArithmeticException))throw new AssertionError(message,ex.getCause());checks++;}}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
