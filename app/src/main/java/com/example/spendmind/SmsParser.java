package com.example.spendmind;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** Deterministic financial SMS parser. Never guess an unknown transaction's direction. */
public final class SmsParser {
    public static final String DEBIT="DEBIT", CREDIT="CREDIT", REFUND="REFUND", UNKNOWN="UNKNOWN",
            TRANSFER="TRANSFER", PAYMENT="CARD_PAYMENT";
    public static final class Result {
        public String bank="Unknown", kind="BANK", last4="", direction=UNKNOWN, merchant="", category="", reference="", channel="Other";
        public Long amount, balance, availableCredit;
        public boolean financial, review, failed, pending, transferHint;
        public String reason="";
        public boolean actionable() { return financial && !failed && !pending && amount != null; }
    }
    private static final String NUMBER="([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String CURRENCY="(?:INR\\.?|RS\\.?|₹)\\s*";
    private static final Pattern MONEY=Pattern.compile("(?i)"+CURRENCY+NUMBER);
    private static final Pattern BALANCE=Pattern.compile("(?i)(?:av(?:ai)?l(?:able)?\\.?\\s*(?:bal(?:ance)?|limit)|a/?c\\s*bal(?:ance)?|(?:closing|current|remaining|new|available|total available|outstanding)\\s*bal(?:ance)?|bal(?:ance)?\\s*(?:is|:|=)?)\\s*[:=.]?\\s*(?:is\\s*)?"+"([+−-]?)\\s*(?:"+CURRENCY+"([+−-]?)\\s*)?"+NUMBER);
    private static final Pattern ACCOUNT=Pattern.compile("(?i)(?:a\\s*/?\\s*c(?:count)?|acct|account|card|ending(?:\\s+in)?|xx+|\\*{2,})\\s*(?:no\\.?|number|ending(?:\\s+in)?|number ending|[:.-])*\\s*(?:[xX*•\\s-]*)([0-9]{4})(?![0-9])");
    private static final Pattern REF=Pattern.compile("(?i)(?:UPI\\s*(?:ref(?:erence)?|txn\\s*(?:id|no)?)|UTR|RRN|IMPS\\s*(?:ref|txn)?|ref(?:erence)?(?:\\s*(?:no|id))?|txn(?:\\s*(?:id|no))?)\\s*[:#.-]?\\s*([A-Z0-9]{6,})");
    private static final Pattern MERCHANT=Pattern.compile("(?i)\\b(?:at|towards|to|from|via)\\s+([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,45})(?=\\s+(?:on|ref|upi ref|txn|avl|bal|available|using|via|dated|a/c|account)\\b|[;,.]|$)");
    private static final Pattern UPI=Pattern.compile("(?i)\\b([a-z0-9._-]{2,}@[a-z0-9._-]{2,})\\b");
    private static boolean has(String t,String re){return Pattern.compile(re,Pattern.CASE_INSENSITIVE).matcher(t).find();}
    private static Long paise(String n){
        try { BigDecimal v=new BigDecimal(n.replace(",","")); if(v.signum()<0||v.compareTo(new BigDecimal("1000000000000"))>=0)return null;
            return v.movePointRight(2).setScale(0,RoundingMode.UNNECESSARY).longValueExact(); }catch(Exception e){return null;}
    }
    // A bank balance can be negative. Never interpret its sign as punctuation.
    private static Long signedBalance(Matcher m){
        String before=m.group(1), after=m.group(2);
        if(!before.isEmpty() && after!=null && !after.isEmpty())return null;
        String sign=!before.isEmpty()?before:after;
        Long amount=paise(m.group(3));
        return amount==null?null:("-".equals(sign)||"−".equals(sign))?-amount:amount;
    }
    private static String bank(String sender,String text){
        String t=text.toUpperCase(Locale.ROOT);
        String[][] rules={{"Bank of Baroda","BANK OF BARODA|BOB|BARODA|BOBSMS"},{"SBI","STATE BANK|SBI|SBIN"},{"HDFC","HDFC"},{"ICICI","ICICI"},{"Axis Bank","AXIS"},{"Kotak","KOTAK|KMBL"},{"PNB","PUNJAB NATIONAL|PNB"},{"Canara Bank","CANARA|CANBNK"},{"Union Bank","UNION BANK|UBIN"},{"IDFC FIRST","IDFC"},{"IndusInd","INDUSIND|INDBNK"},{"Federal Bank","FEDERAL|FEDBNK"},{"YES Bank","YES BANK|YESBNK"},{"IDBI","IDBI"},{"Bank of India","BANK OF INDIA|BOI"},{"Indian Bank","INDIAN BANK|INDBNK"},{"RBL Bank","RBL"},{"AU Small Finance","AU BANK|AUBANK"},{"Standard Chartered","STANDARD CHARTERED|SCBANK"},{"HSBC","HSBC"},{"Citibank","CITIBANK|CITIBK"},{"American Express","AMEX|AMERICAN EXPRESS"},{"Paytm Payments Bank","PAYTM PAYMENTS BANK|PAYTMB"},{"Airtel Payments Bank","AIRTEL PAYMENTS BANK|AIRBNK"},{"Jio Payments Bank","JIO PAYMENTS BANK"}};
        // Registered sender IDs take precedence over merchant/bank names in message text.
        String s=sender.toUpperCase(Locale.ROOT);
        for(String[] r:rules)if(has(s,"(?:^|[^A-Z])(?:"+r[1]+")(?:$|[^A-Z]|SMS|BK|BNK|TXN|UPI)"))return r[0];
        for(String[] r:rules)for(String p:r[1].split("\\|"))if(p.length()>=3&&!p.contains(" ")&&s.contains(p))return r[0];
        String match="Unknown";int first=Integer.MAX_VALUE;
        for(String[] r:rules){
            Matcher m=Pattern.compile("(?:^|[^A-Z])(?:"+r[1]+")(?:$|[^A-Z]|SMS|BK|BNK|TXN|UPI)").matcher(t);
            if(m.find()&&m.start()<first){first=m.start();match=r[0];}
        }
        return match;
    }
    public static Result parse(String sender,String body){
        Result r=new Result(); if(body==null||body.trim().isEmpty())return r;
        sender=sender==null?"":sender; String t=body.replace('\u00a0',' ').replaceAll("\\s+"," ").trim(), lower=t.toLowerCase(Locale.ROOT);
        r.bank=bank(sender,t);
        boolean otp=has(lower,"\\b(?:otp|one.time password|verification code|authentication code)\\b");
        boolean promo=has(lower,"\\b(?:pre.approved|apply now|eligible for|cashback offer|offer valid|discount|loan offer)\\b");
        boolean debit=has(lower,"\\b(?:debited|debit|dr|spent|withdrawn|withdrawal|purchase|paid|sent|deducted|charged|used)\\b");
        boolean credit=has(lower,"\\b(?:credited|credit|cr|received|deposited|salary|refund(?:ed)?|reversal|reversed|cashback)\\b");
        // "credit card" is an instrument, not a credit transaction.
        String withoutInstrument=lower.replaceAll("credit[ -]?card","").replaceAll("debit[ -]?card","");
        credit=has(withoutInstrument,"\\b(?:credited|credit|cr|received|deposited|salary|refund(?:ed)?|reversal|reversed|cashback)\\b");
        debit=has(withoutInstrument,"\\b(?:debited|debit|dr|spent|withdrawn|withdrawal|purchase|paid|sent|deducted|charged|used)\\b");
        r.failed=has(lower,"\\b(?:failed|declined|unsuccessful|not successful|not debited|not credited|cancelled|canceled)\\b");
        r.pending=has(lower,"\\b(?:pending|initiated|requested|processing|will be debited|will be credited|due on|payment due|statement generated|bill due|due date|minimum amount due|mandate registered|autopay scheduled)\\b");
        if((otp&&(!debit&&!credit||has(lower,"\\b(?:otp|verification code|one.time password)\\s*(?:is|:|for)?\\s*[0-9]{4,8}\\b")))||promo)return r;
        boolean bankAccountExplicit=has(lower,"\\b(?:a/?c|acct|account)\\s*(?:no\\.?|ending)?\\s*[:x*0-9]");
        boolean instrument=has(lower,"\\b(?:credit[ -]?card|card ending|card no|card\\s*[*xX]+|amex)\\b")||r.bank.equals("American Express");
        if(bankAccountExplicit&&debit||has(lower,"\\b(?:debit[ -]?card|atm card)\\b"))instrument=false;
        r.kind=instrument?"CARD":"BANK";
        Matcher a=ACCOUNT.matcher(t);if(a.find())r.last4=a.group(1);
        Matcher ref=REF.matcher(t);if(ref.find())r.reference=ref.group(1).toUpperCase(Locale.ROOT);
        Matcher b=BALANCE.matcher(t);int balanceStart=-1,balanceEnd=-1;
        if(b.find()){r.balance=signedBalance(b);balanceStart=b.start();balanceEnd=b.end();if(r.kind.equals("CARD")&&has(b.group(),"available|avl|avail|limit")){r.availableCredit=r.balance!=null&&r.balance>=0?r.balance:null;r.balance=null;}}
        Matcher m=MONEY.matcher(t);int best=-999;
        while(m.find()){
            if(m.start()>=balanceStart&&m.start()<balanceEnd)continue;
            String near=lower.substring(Math.max(0,m.start()-36),Math.min(lower.length(),m.end()+36));
            int score=0;if(has(near,"debited|credited|spent|paid|withdrawn|received|refund|purchase|sent|charged"))score+=6;
            if(has(near,"balance|avl bal|available limit|minimum due|total due|credit limit"))score-=2;
            if(score>best){best=score;r.amount=paise(m.group(1));}
        }
        if(r.amount==null && (debit||credit)) {
            Matcher alt=Pattern.compile("(?i)"+NUMBER+"\\s*(?:INR|RS\\.?)(?![A-Z])").matcher(t);
            if(alt.find())r.amount=paise(alt.group(1));
        }
        r.financial=(r.amount!=null||r.balance!=null||r.availableCredit!=null)&&(debit||credit||r.failed||r.pending||r.balance!=null||r.availableCredit!=null||!r.bank.equals("Unknown")&&has(lower,"transaction|payment|upi|neft|imps|card"))||!r.bank.equals("Unknown")&&(debit||credit||has(lower,"transaction|payment"))&&!r.failed&&!r.pending;
        if(!r.financial)return r;
        if(has(lower,"refund(?:ed)?|reversal|reversed|cashback credited"))r.direction=REFUND;
        else if(has(lower,"credit[ -]?card (?:bill|payment)|payment (?:received|towards|for) (?:your )?(?:credit[ -]?card|card)|(?:card|bill) payment")||r.kind.equals("CARD")&&has(lower,"payment")&&credit){r.direction=r.kind.equals("CARD")?PAYMENT:debit?DEBIT:UNKNOWN;r.category="Transfer";r.transferHint=true;}
        else if(debit&&!credit)r.direction=DEBIT;
        else if(credit&&!debit)r.direction=CREDIT;
        else if(debit&&credit){
            int di=first(lower,"debited|spent|withdrawn|paid|sent"),ci=first(lower,"credited|received|deposited");
            if(di>=0&&(ci<0||di<ci))r.direction=DEBIT;else if(ci>=0&&(di<0||ci<di))r.direction=CREDIT;
        }
        if(has(lower,"\\b(?:upi|vpa)\\b"))r.channel="UPI";else if(has(lower,"\\b(?:imps|neft|rtgs)\\b"))r.channel=has(lower,"\\bimps\\b")?"IMPS":has(lower,"\\bneft\\b")?"NEFT":"RTGS";
        else if(has(lower,"\\b(?:atm|withdrawn|withdrawal)\\b")){r.channel="ATM";r.category="Cash";}
        else if(has(lower,"\\b(?:pos|card|purchase)\\b"))r.channel="Card";
        else if(has(lower,"\\b(?:salary|payroll)\\b")){r.channel="Salary";r.category="Salary";}
        Matcher u=UPI.matcher(t);if(u.find())r.merchant=u.group(1);else {
            String prep=r.direction.equals(CREDIT)||r.direction.equals(REFUND)?"from|at|towards":"at|towards|to";
            Matcher specific=Pattern.compile("(?i)\\b(?:"+prep+")\\s+([^;,.]{2,55}?)(?=\\s+(?:on|ref|upi ref|txn|avl|bal|available|using|via|dated|a/c|account|by)\\b|[;,.]|$)").matcher(t);
            if(specific.find())r.merchant=specific.group(1).trim();else {Matcher merchant=MERCHANT.matcher(t);if(merchant.find())r.merchant=merchant.group(1).trim();}
            if(has(r.merchant,"(?i)^(?:your|a/c|account|card|upi reference|neft|imps|rtgs)\\b"))r.merchant="";
        }
        if(has(r.merchant,"(?i)^(?:upi|neft|imps|rtgs|ref|txn|avl|balance|using|via)(?:\\b|$)"))r.merchant="";
        if(r.category.isEmpty()){
            if(r.direction.equals(CREDIT)&&has(withoutInstrument,"\\bsalary\\b|\\bpayroll\\b"))r.category="Salary";
            else {
                MerchantClassifier.Match match=MerchantClassifier.classify(r.merchant,t);
                if(!match.category.isEmpty()){
                    // Preserve the VPA/source in raw message trace; use canonical brand for habit grouping.
                    if(!match.merchant.isEmpty() && !r.merchant.contains("@"))r.merchant=match.merchant;
                    r.category=match.category;
                }
            }
        }
        r.transferHint=r.transferHint||has(lower,"self transfer|own account|own a/c|self a/c|credit[ -]?card (?:bill|payment)");
        r.review=r.actionable()&&(r.direction.equals(UNKNOWN)||r.bank.equals("Unknown")||r.last4.isEmpty()||r.category.isEmpty()||r.direction.equals(PAYMENT)||r.transferHint);
        if(r.failed)r.reason="Failed / declined";else if(r.pending)r.reason="Pending / informational";else if(r.amount==null)r.reason=r.balance!=null||r.availableCredit!=null?"Balance only":"Unparsed: missing transaction amount";else if(r.review)r.reason="Confirm account, direction or category";
        return r;
    }
    private static int first(String s,String re){Matcher m=Pattern.compile(re).matcher(s);return m.find()?m.start():-1;}
}
