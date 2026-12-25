package com.example.spendmind;

import java.util.Locale;
import java.util.regex.Pattern;

/** Offline merchant taxonomy. Specific brands outrank generic words; never guesses from payment channel. */
public final class MerchantClassifier {
    private MerchantClassifier(){}
    public static final class Match {
        public final String merchant,category;
        Match(String m,String c){merchant=m;category=c;}
    }
    private static final String[][] RULES={
      {"Instamart","Groceries","insta[ _.-]?mart"},
      {"Blinkit","Groceries","blinkit|grocery delivery|grofers"},
      {"Zepto","Groceries","zepto"},
      {"BigBasket","Groceries","big[ _.-]?basket|bbdaily"},
      {"DMart","Groceries","d[ _.-]?mart|avenue supermarts"},
      {"JioMart","Groceries","jio[ _.-]?mart"},
      {"Swiggy","Food","swiggy"},
      {"Zomato","Food","zomato"},
      {"Domino's","Food","dominos|domino's|dominoes"},
      {"Cafe Coffee Day","Food","cafe coffee|coffee day|ccd"},
      {"McDonald's","Food","mcdonald"},
      {"Amazon","Shopping","amazon(?![ _.-]?prime)"},
      {"Flipkart","Shopping","flipkart"},
      {"Myntra","Shopping","myntra"},
      {"Ajio","Shopping","ajio"},
      {"Meesho","Shopping","meesho"},
      {"Uber","Transport","uber"},
      {"Ola","Transport","ola[ _.-]?(?:cab|ride)|\\bola\\b"},
      {"Rapido","Transport","rapido"},
      {"IRCTC","Travel","irctc"},
      {"redBus","Travel","redbus"},
      {"IndianOil","Fuel","indian[ _.-]?oil|iocl|indianoil"},
      {"HPCL","Fuel","hpcl|hindustan petroleum"},
      {"BPCL","Fuel","bpcl|bharat petroleum"},
      {"Shell","Fuel","shell petrol|shell fuel"},
      {"Netflix","Subscriptions","netflix"},
      {"Spotify","Subscriptions","spotify"},
      {"Amazon Prime","Subscriptions","amazon[ _.-]?prime|primevideo"},
      {"YouTube Premium","Subscriptions","youtube[ _.-]?premium"},
      {"Hotstar","Subscriptions","hotstar"},
      {"LIC","Insurance","\\blic\\b|life insurance corporation"},
      {"Care Health","Insurance","care health|carehealth"},
      {"HDFC Life","Insurance","hdfc[ _.-]?life"},
      {"ICICI Lombard","Insurance","icici[ _.-]?lombard"},
      {"Max Life","Insurance","max[ _.-]?life|axis max life"},
      {"Star Health","Insurance","star[ _.-]?health"},
      {"ACKO","Insurance","acko"},
      {"Groww","Investment","groww"},
      {"Zerodha","Investment","zerodha|kite[ _.-]?zerodha"},
      {"Upstox","Investment","upstox"},
      {"Angel One","Investment","angel[ _.-]?(?:one|broking)"},
      {"INDmoney","Investment","indmoney"},
      {"Kuvera","Investment","kuvera"},
      {"Paytm Money","Investment","paytm[ _.-]?money"},
      {"Coin","Investment","coin[ _.-]?by[ _.-]?zerodha"}
    };
    private static boolean has(String text,String regex){return Pattern.compile(regex,Pattern.CASE_INSENSITIVE).matcher(text).find();}
    public static Match classify(String merchant,String body){
        String m=merchant==null?"":merchant.trim(), text=(m+" "+(body==null?"":body)).toLowerCase(Locale.ROOT);
        for(String[] r:RULES) if(has(text,r[2]))return new Match(r[0],r[1]);
        if(has(text,"insurance premium|premium payment|policy premium|motor insurance|health insurance|life insurance"))return new Match(m,"Insurance");
        if(has(text,"petrol pump|fuel station|diesel purchase|petroleum|fuel purchase"))return new Match(m,"Fuel");
        if(has(text,"\\bsip\\b|systematic investment plan|mutual fund|stock purchase|equity purchase|brokerage|demat|securities purchase|stock trade"))return new Match(m,"Investment");
        if(has(text,"fixed deposit|recurring deposit|savings goal|savings allocation"))return new Match(m,"Savings");
        if(has(text,"electricity bill|water bill|gas bill|broadband bill|mobile recharge"))return new Match(m,"Bills");
        if(has(text,"restaurant|cafe|coffee shop"))return new Match(m,"Food");
        if(has(text,"grocery|supermarket|super mart"))return new Match(m,"Groceries");
        return new Match(m,"");
    }
}
