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
        Insights.Summary s=Insights.summarize(Arrays.asList(tx("DEBIT","Food",10000),tx("DEBIT","Food",10000),tx("DEBIT","Travel",10000)));
        assertTrue(Insights.roasts(s).get(0).body.contains("67%"));
        assertFalse(Insights.roasts(s).get(0).share.contains("₹"));
    }
}
