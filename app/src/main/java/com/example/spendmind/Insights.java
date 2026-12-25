package com.example.spendmind;
import java.util.*;
import java.text.NumberFormat;
import java.math.BigDecimal;

/** Separates consumption from allocations and payment routes. All figures are recorded flows, not bank/market valuation. */
public final class Insights {
    public static final class Habit {
        public String merchant,category; public long amount; public int count;
        Habit(String m,String c){merchant=m;category=c;}
    }
    public static final class Summary {
        public long income,spent,refunds,transfers,unclassified,invested,investmentIn,saved,savingsIn,cashWithdrawn,discretionary,unknownPurpose;
        public int count,confirmedCount;
        public final Map<String,Long> categories=new HashMap<>(),channels=new HashMap<>(),incomeSources=new HashMap<>(),allocations=new HashMap<>(),confirmedCategories=new HashMap<>();
        public final Map<String,Integer> categoryCounts=new HashMap<>();
        public final Map<String,Habit> habits=new HashMap<>();
        public long netRecorded(){return income+refunds+investmentIn+savingsIn-spent-invested-saved-cashWithdrawn;}
    }
    private static final Set<String> ROASTABLE=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("Food","Shopping","Subscriptions","Entertainment")));
    private static String category(Ledger.Tx t){return t.category==null||t.category.isEmpty()?"Uncategorized":t.category;}
    private static boolean cashMovement(Ledger.Tx t,String cat){return cat.equals("Cash")&&("ATM".equals(t.channel)||"Cash".equals(t.channel));}
    public static Summary summarize(List<Ledger.Tx> rows){
        Summary s=new Summary();
        for(Ledger.Tx t:rows){
            String cat=category(t);
            if("UNKNOWN".equals(t.direction)){s.unclassified+=t.amount;continue;}
            if(t.isTransfer()){if("DEBIT".equals(t.direction)||"CARD_PAYMENT".equals(t.direction)&&t.linked==null)s.transfers+=t.amount;continue;}
            if("REFUND".equals(t.direction)){s.refunds+=t.amount;continue;}
            if(cat.equals("Investment")){
                if("DEBIT".equals(t.direction)){s.invested+=t.amount;s.allocations.merge("Investments",t.amount,Long::sum);}
                else if("CREDIT".equals(t.direction))s.investmentIn+=t.amount;
                continue;
            }
            if(cat.equals("Savings")){
                if("DEBIT".equals(t.direction)){s.saved+=t.amount;s.allocations.merge("Savings",t.amount,Long::sum);}
                else if("CREDIT".equals(t.direction))s.savingsIn+=t.amount;
                continue;
            }
            if("DEBIT".equals(t.direction)){
                if(cashMovement(t,cat)){s.cashWithdrawn+=t.amount;continue;}
                s.spent+=t.amount;s.count++;s.categories.merge(cat,t.amount,Long::sum);s.channels.merge(t.channel==null?"Other":t.channel,t.amount,Long::sum);
                if(t.review||cat.equals("Uncategorized")){s.unknownPurpose+=t.amount;continue;}
                s.confirmedCount++;
                s.confirmedCategories.merge(cat,t.amount,Long::sum);s.categoryCounts.merge(cat,1,Integer::sum);
                if(ROASTABLE.contains(cat)){
                    s.discretionary+=t.amount;
                    String merchant=t.merchant==null?"":t.merchant.trim();
                    MerchantClassifier.Match brand=MerchantClassifier.classify(merchant,"");
                    if(!brand.merchant.isEmpty()&&brand.category.equals(cat))merchant=brand.merchant;
                    if(!merchant.isEmpty()){
                        String key=merchant.toLowerCase(Locale.ROOT)+"\n"+cat;
                        Habit h=s.habits.get(key);if(h==null){h=new Habit(merchant,cat);s.habits.put(key,h);}h.amount+=t.amount;h.count++;
                    }
                }
            }else if("CREDIT".equals(t.direction)){s.income+=t.amount;s.incomeSources.merge(t.merchant==null||t.merchant.isEmpty()?"Unknown source":t.merchant,t.amount,Long::sum);}
        }return s;
    }
    public static final class Roast {public final String title,body,share;Roast(String t,String b,String s){title=t;body=b;share=s;}}
    private static String money(long paise){return "₹"+NumberFormat.getNumberInstance(new Locale("en","IN")).format(BigDecimal.valueOf(paise,2));}
    private static String intervention(String category){
        switch(category){
            case "Food":return "Replace one delivery this week with a planned meal.";
            case "Shopping":return "Put nonessential purchases on a 24-hour waitlist before checking out.";
            case "Subscriptions":return "Review recurring charges and cancel only the ones you no longer use.";
            case "Entertainment":return "Pick a weekly entertainment limit before the next booking.";
            default:return "Set a category limit and compare the next week's spending.";
        }
    }
    private static String punchline(String cat){
        switch(cat){
            case "Food":return "Your kitchen has filed for abandonment.";
            case "Shopping":return "Your cart is doing cardio. Your savings aren't.";
            case "Subscriptions":return "Your subscriptions have more commitment than you do.";
            case "Entertainment":return "Your wallet wasn't invited to the party.";
            default:return "Your budget needs an intervention.";
        }
    }
    public static List<Roast> roasts(Summary s){return roasts(s,Collections.emptyMap());}
    public static List<Roast> roasts(Summary s,Map<String,Long> budgets){
        List<Roast> r=new ArrayList<>();Set<String> covered=new HashSet<>();
        // Only discretionary, classified, confirmed behavior; no roasts for rent, insurance, fuel, investing or cash withdrawals.
        for(String cat:new TreeSet<>(budgets.keySet())){
            long limit=budgets.get(cat),actual=s.confirmedCategories.getOrDefault(cat,0L);
            if(ROASTABLE.contains(cat)&&limit>0&&actual>limit){
                r.add(new Roast(punchline(cat),cat+" is "+money(actual-limit)+" over your "+money(limit)+" monthly budget. "+intervention(cat),punchline(cat)+" Time to rein in discretionary spending."));
                covered.add(cat);
            }
        }
        List<Habit> frequent=new ArrayList<>(s.habits.values());
        frequent.sort(Comparator.<Habit>comparingInt(h->h.count).reversed().thenComparing(Comparator.comparingLong((Habit h)->h.amount).reversed()).thenComparing(h->h.merchant));
        for(Habit h:frequent){
            if(r.size()>=3)break;
            if(h.count>=3&&h.amount>=30000&&!covered.contains(h.category)){
                r.add(new Roast(punchline(h.category),h.count+" confirmed "+h.merchant+" purchases this month, totaling "+money(h.amount)+". "+intervention(h.category),punchline(h.category)+" One habit to change this week."));
                covered.add(h.category);
            }
        }
        if(s.confirmedCount>=3&&s.discretionary>=30000&&r.size()<3){
            List<String> cats=new ArrayList<>(ROASTABLE);cats.sort(Comparator.<String>comparingLong(c->s.confirmedCategories.getOrDefault(c,0L)).reversed().thenComparing(c->c));
            for(String c:cats){
                long sum=s.confirmedCategories.getOrDefault(c,0L);long pct=s.spent>0?Math.round(100.0*sum/s.spent):0;
                if(!covered.contains(c)&&sum>=30000&&pct>=35&&s.categoryCounts.getOrDefault(c,0)>=2){
                    r.add(new Roast(punchline(c),pct+"% of recorded consumption went to "+c.toLowerCase(Locale.ROOT)+" across "+s.categoryCounts.get(c)+" confirmed purchases. "+intervention(c),punchline(c)+" "+pct+"% of my recorded spending. Time for a change."));
                    covered.add(c);break;
                }
            }
        }
        if(r.size()<3&&s.confirmedCount>=3&&s.income>0&&s.discretionary>=s.income*.5){
            r.add(new Roast("Your salary is running a speedrun.",Math.round(100.0*s.discretionary/s.income)+"% of recorded income went to discretionary purchases. Set a weekly discretionary cap and leave room for bills and savings.","My discretionary spending needs a speed limit."));
        }
        if(r.isEmpty())r.add(new Roast("NO ROAST. YET.","There is not enough confirmed discretionary spending to draw a useful conclusion. Keep recording and checking categories.",""));
        if(s.unknownPurpose>0||s.unclassified>0)r.add(new Roast("THE UNFINISHED LEDGER","Some recorded amounts still need review. Confirm their purpose before drawing spending conclusions.",""));
        return r;
    }
}
