package com.example.spendmind;
import java.util.*;
public final class Insights {
    public static final class Summary {
        public long income,spent,refunds,transfers,unclassified; public int count;
        public final Map<String,Long> categories=new HashMap<>(),channels=new HashMap<>(),incomeSources=new HashMap<>();
    }
    public static Summary summarize(List<Ledger.Tx> rows){
        Summary s=new Summary();
        for(Ledger.Tx t:rows){
            if(t.direction.equals("UNKNOWN")){s.unclassified+=t.amount;continue;}
            if(t.isTransfer()){if(t.direction.equals("DEBIT")||t.direction.equals("CARD_PAYMENT")&&t.linked==null)s.transfers+=t.amount;continue;}
            if(t.direction.equals("DEBIT")){s.spent+=t.amount;s.count++;s.categories.merge(t.category.isEmpty()?"Uncategorized":t.category,t.amount,Long::sum);s.channels.merge(t.channel,t.amount,Long::sum);}
            else if(t.direction.equals("REFUND"))s.refunds+=t.amount;
            else if(t.direction.equals("CREDIT")){s.income+=t.amount;s.incomeSources.merge(t.merchant,t.amount,Long::sum);}
        }return s;
    }
    public static final class Roast {public String title,body,share;Roast(String t,String b,String s){title=t;body=b;share=s;}}
    public static List<Roast> roasts(Summary s){
        List<Roast> r=new ArrayList<>();
        if(s.count<3||s.spent<=0){r.add(new Roast("Your wallet is being mysterious","At least three recorded expenses are needed for meaningful roast cards.",""));return r;}
        Map.Entry<String,Long> top=Collections.max(s.categories.entrySet(),Map.Entry.comparingByValue());
        long pct=Math.round(top.getValue()*100.0/s.spent);
        String category=top.getKey();String line;
        switch(category){case "Food":line="Your kitchen is basically a museum at this point.";break;case "Transport":line="Your wallet might qualify for frequent-flyer miles.";break;case "Shopping":line="Your cart has more commitment than most relationships.";break;case "Subscriptions":line="Your recurring payments have formed a union.";break;default:line="Your budget has chosen a main character.";}
        r.add(new Roast(category+" has entered the chat",pct+"% of recorded spending went to "+category.toLowerCase(Locale.ROOT)+". "+line,line+" ("+pct+"% of my recorded spending)"));
        if(s.income>0&&s.spent>s.income)r.add(new Roast("Budget: left the conversation","Recorded spending exceeded recorded income this month. A transfer or missing income could change the result.","My budget left the conversation."));
        else if(s.income>0&&s.spent*100.0/s.income>=80)r.add(new Roast("Salary speedrun","Your recorded expenses consumed at least 80% of recorded income.","My salary is doing a speedrun."));
        else r.add(new Roast("Main character energy",s.count+" recorded expenses this month. Each one had a little plot twist.","My wallet has main character energy."));
        if(s.categories.getOrDefault("Uncategorized",0L)>0)r.add(new Roast("The mystery budget","Some expenses have no category. Your financial detective career starts here.","My budget has a mystery subplot."));
        return r;
    }
}
