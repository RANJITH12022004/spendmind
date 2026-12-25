package com.example.spendmind;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmsParserTest {
    @Test public void debitAndBalance(){
        SmsParser.Result r=SmsParser.parse("VK-HDFCBK","Rs 1,234.56 debited from your HDFC Bank A/c XX1234 on 21-Dec-26 to Swiggy. UPI Ref 123456789012. Avl Bal INR 9,876.54");
        assertTrue(r.actionable());assertEquals(Long.valueOf(123456),r.amount);assertEquals(Long.valueOf(987654),r.balance);
        assertEquals("DEBIT",r.direction);assertEquals("1234",r.last4);assertEquals("HDFC",r.bank);assertEquals("Food",r.category);assertEquals("Swiggy",r.merchant);assertEquals("123456789012",r.reference);
    }
    @Test public void balancesWithoutCurrency(){
        SmsParser.Result r=SmsParser.parse("VM-CANBNK","A/c XX4444 credited with Rs 500 via NEFT; Ref 123456789012. Available balance 4500");
        assertEquals(Long.valueOf(50000),r.amount);assertEquals(Long.valueOf(450000),r.balance);assertEquals("CREDIT",r.direction);
    }
    @Test public void creditCardLimitNotCash(){
        SmsParser.Result r=SmsParser.parse("JD-ICICIT","INR 2,499.00 spent on ICICI Bank Credit Card XX9876 at AMAZON on 25-Dec. Avail limit: INR 45,000.00");
        assertEquals("CARD",r.kind);assertEquals("9876",r.last4);assertEquals("DEBIT",r.direction);assertEquals(Long.valueOf(249900),r.amount);assertNull(r.balance);assertEquals(Long.valueOf(4500000),r.availableCredit);
    }
    @Test public void referenceAndVpa(){
        SmsParser.Result r=SmsParser.parse("VM-BOBSMS","Your A/c **2345 is debited for Rs 850.00 on 12-12-26 towards UPI/merchant@upi. Bal: Rs 15,520.10");
        assertEquals("Bank of Baroda",r.bank);assertEquals("merchant@upi",r.merchant);assertTrue(r.review);
    }
    @Test public void otpAndPromotionsNotFinancial(){
        assertFalse(SmsParser.parse("AX-AXISBK","OTP 334488 for Rs. 5,000 transaction, never share").financial);
        assertFalse(SmsParser.parse("VM-HDFCBK","Pre-approved loan INR 5,00,000. Apply now").financial);
    }
    @Test public void otpSafetyDisclaimerDoesNotDropRealTransaction(){
        assertTrue(SmsParser.parse("VM-HDFCBK","INR 20 debited from A/c XX1234 to Swiggy. Never share OTP.").actionable());
    }
    @Test public void failedPaymentIsTraceOnly(){
        SmsParser.Result r=SmsParser.parse("VM-HDFCBK","Rs 499 payment failed. Account XX1234 not debited.");assertTrue(r.financial);assertFalse(r.actionable());assertTrue(r.failed);
    }
    @Test public void billReminderNotExpense(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","Your SBI card payment of INR 5,000 is due on Jan 12.");assertTrue(r.pending);assertFalse(r.actionable());
    }
    @Test public void refundNotIncome(){
        SmsParser.Result r=SmsParser.parse("VM-HDFCBK","HDFC Bank A/c XX1234: refund of ₹599 credited by Amazon. Available balance Rs 10000");assertEquals("REFUND",r.direction);assertEquals(Long.valueOf(59900),r.amount);
    }
    @Test public void uncertainTypeNeverDefaultsToDebit(){
        SmsParser.Result r=SmsParser.parse("VM-IDFCFB","A/c XX3333 transaction of Rs. 99.99 via UPI reference 123123123123");assertEquals("UNKNOWN",r.direction);assertTrue(r.review);
    }
    @Test public void balanceOnlyDoesNotCreateExpense(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","Your A/c XX4567 has balance INR 15,999.00");assertEquals(Long.valueOf(1599900),r.balance);assertFalse(r.actionable());
    }
    @Test public void cardPaymentIsTransfer(){
        SmsParser.Result r=SmsParser.parse("VM-ICICIT","Your ICICI Bank Credit Card ending 7654 payment of INR 1,200 received. Thank you");assertEquals("CARD_PAYMENT",r.direction);assertEquals("Transfer",r.category);
    }
    @Test public void missingAmountPreservedForReview(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","Your A/c XX1234 was debited. Contact your bank for details.");assertTrue(r.financial);assertFalse(r.actionable());assertTrue(r.reason.startsWith("Unparsed"));
    }
    @Test public void salarySeparatelyClassified(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","Dear Customer, your Ac X4567 credited by INR 25,000.00 on 25Dec from SALARY. Avl Bal Rs.55,000.00");
        assertEquals(Long.valueOf(2500000),r.amount);assertEquals("Salary",r.category);assertEquals("CREDIT",r.direction);
    }
    @Test public void signedBankBalancesNeverBecomePositive(){
        String[] negative={"Avl Bal -Rs.500.00","Avl Bal Rs.-500.00","Avl Bal: -500.00","Avl Bal ₹−500.00"};
        for(String suffix:negative){
            SmsParser.Result r=SmsParser.parse("VM-SBIUPI","Rs.100.00 debited from A/c XX1234. "+suffix);
            assertEquals(suffix,Long.valueOf(-50000),r.balance);
            assertEquals(suffix,Long.valueOf(10000),r.amount);
        }
        for(String suffix:new String[]{"Avl Bal Rs.500.00","Avl Bal: +Rs.500.00"}){
            SmsParser.Result r=SmsParser.parse("VM-SBIUPI","Rs.100.00 debited from A/c XX1234. "+suffix);
            assertEquals(Long.valueOf(50000),r.balance);
            assertEquals(Long.valueOf(10000),r.amount);
        }
    }
    @Test public void signedBalanceOnlyIsNotTransaction(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","A/c XX1234 Avl Bal -Rs.500.00");
        assertEquals(Long.valueOf(-50000),r.balance);assertFalse(r.actionable());
    }
    @Test public void negativeOrAmbiguousLimitsDoNotBecomePositive(){
        for(String suffix:new String[]{"Available limit -Rs.500.00","Available limit -Rs.-500.00"}){
            SmsParser.Result r=SmsParser.parse("VM-HDFCBK","Credit card ending 1234 used for Rs.100.00. "+suffix);
            assertNull(r.availableCredit);assertNull(r.balance);assertEquals(Long.valueOf(10000),r.amount);
        }
    }

    @Test public void merchantTaxonomyPrioritizesGroceriesAndSpecificBrands(){
        String[][] cases={{"Swiggy","Food"},{"Zomato","Food"},{"Swiggy Instamart","Groceries"},{"Blinkit","Groceries"},{"Zepto","Groceries"},{"DMart","Groceries"},{"BigBasket","Groceries"},{"Amazon","Shopping"},{"Flipkart","Shopping"},{"Amazon Prime","Subscriptions"},{"HPCL","Fuel"},{"IndianOil","Fuel"},{"Care Health insurance premium","Insurance"},{"Groww SIP","Investment"},{"Zerodha stock trade","Investment"},{"Fixed deposit","Savings"}};
        for(String[] x:cases){
            SmsParser.Result r=SmsParser.parse("VM-HDFCBK","HDFC Bank A/c XX1234 debited Rs.650 at "+x[0]+" on 25 Dec. Avl Bal Rs.9000");
            assertEquals(x[0],x[1],r.category);assertEquals(x[0],"DEBIT",r.direction);
        }
    }
    @Test public void investmentInflowAndSalaryViaNeftAreClassifiedIndependentlyOfChannel(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","SBI A/c XX1234 credited Rs.2500 from Groww via NEFT. Avl Bal Rs.3000");
        assertEquals("CREDIT",r.direction);assertEquals("Investment",r.category);assertEquals("NEFT",r.channel);
        r=SmsParser.parse("VM-SBIUPI","SBI A/c XX1234 credited Rs.35000 from SALARY via NEFT. Avl Bal Rs.45000");
        assertEquals("Salary",r.category);assertEquals("NEFT",r.channel);
    }
    @Test public void paymentChannelDoesNotInventMerchantOrPurpose(){
        SmsParser.Result r=SmsParser.parse("VM-SBIUPI","SBI A/c XX1234 debited Rs.250 via UPI Ref 234567891234. Avl Bal Rs.3000");
        assertTrue(r.review);assertEquals("",r.category);assertEquals("",r.merchant);
    }
}
