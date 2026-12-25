package com.example.spendmind;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class InsightsTest {
    private Ledger.Tx tx(String dir,String cat,long amount){Ledger.Tx x=new Ledger.Tx();x.direction=dir;x.category=cat;x.amount=amount;x.channel="UPI";x.merchant="Test";return x;}
    @Test public void transfersRefundsAndUnknownDoNotInflateIncomeOrSpending(){
        Ledger.Tx out=tx("DEBIT","Transfer",50000),in=tx("CREDIT","Transfer",50000);
        out.linked=2L;in.linked=1L;
        Insights.Summary s=Insights.summarize(Arrays.asList(out,in,tx("DEBIT","Food",25000),tx("CREDIT","Salary",100000),tx("REFUND","Shopping",3000),tx("CARD_PAYMENT","Transfer",25000),tx("UNKNOWN","",900)));
        assertEquals(25000,s.spent);assertEquals(100000,s.income);assertEquals(3000,s.refunds);assertEquals(75000,s.transfers);assertEquals(900,s.unclassified);
    }
    @Test public void roastUsesRealAggregateAndDoesNotRevealAccount(){
        Insights.Summary s=Insights.summarize(Arrays.asList(tx("DEBIT","Food",22000),tx("DEBIT","Food",28000),tx("DEBIT","Travel",10000)));
        assertTrue(Insights.roasts(s).get(0).body.contains("83%"));
        assertFalse(Insights.roasts(s).get(0).share.contains("₹"));
    }

    @Test public void cashSavingsInvestmentAndInsuranceAreNotRoastedAsIndulgences(){
        Ledger.Tx cash=tx("DEBIT","Cash",200000);cash.channel="ATM";
        Insights.Summary s=Insights.summarize(Arrays.asList(cash,tx("DEBIT","Savings",100000),tx("DEBIT","Investment",500000),tx("CREDIT","Investment",120000),tx("DEBIT","Insurance",300000),tx("DEBIT","Fuel",100000),tx("CREDIT","Salary",1000000)));
        assertEquals(400000,s.spent);assertEquals(200000,s.cashWithdrawn);
        assertEquals(500000,s.invested);assertEquals(120000,s.investmentIn);assertEquals(100000,s.saved);assertEquals(1000000,s.income);
        assertEquals("NO ROAST. YET.",Insights.roasts(s).get(0).title);
        assertEquals("",Insights.roasts(s).get(0).share);
    }
    @Test public void repeatedMerchantRoastIncludesEvidenceAndAction(){
        Ledger.Tx a=tx("DEBIT","Food",18000), b=tx("DEBIT","Food",21000),c=tx("DEBIT","Food",24000);
        a.merchant="swiggy@upi";b.merchant="Swiggy";c.merchant="Swiggy";
        Insights.Summary s=Insights.summarize(Arrays.asList(a,b,c));
        Insights.Roast r=Insights.roasts(s).get(0);
        assertTrue(r.body.contains("3 confirmed Swiggy purchases"));
        assertTrue(r.body.contains("Replace one delivery"));
        assertFalse(r.share.contains("₹"));
    }
    @Test public void budgetOverrunRoastAndReviewDoesNotBecomeBehaviorEvidence(){
        Ledger.Tx a=tx("DEBIT","Shopping",120000);a.merchant="Amazon";
        Ledger.Tx b=tx("DEBIT","Shopping",500000);b.review=true;
        Insights.Summary s=Insights.summarize(Arrays.asList(a,b));
        Map<String,Long> budgets=new HashMap<>();budgets.put("Shopping",100000L);budgets.put("Insurance",1L);
        assertTrue(Insights.roasts(s,budgets).get(0).body.contains("₹200 over"));
        assertEquals(500000,s.unknownPurpose);
    }
}
