package com.example.spendmind;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Ledger extends SQLiteOpenHelper {
    public static final String[] CATEGORIES={"Food","Transport","Shopping","Groceries","Fuel","Insurance","Bills","Rent","Subscriptions","Health","Entertainment","Travel","Education","Cash","Salary","Other income","Investment","Savings","Transfer","Refund","Other"};
    public static final long DAY=86400000L;
    public Ledger(Context c){super(c.getApplicationContext(),"spendmind_v2.db",null,2);}
    @Override public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE accounts(id INTEGER PRIMARY KEY, bank TEXT NOT NULL, kind TEXT NOT NULL, last4 TEXT NOT NULL, label TEXT NOT NULL, UNIQUE(bank,kind,last4))");
        db.execSQL("CREATE TABLE tx(id INTEGER PRIMARY KEY, account_id INTEGER REFERENCES accounts(id), amount INTEGER NOT NULL CHECK(amount>=0), direction TEXT NOT NULL, category TEXT NOT NULL, merchant TEXT NOT NULL, channel TEXT NOT NULL, reference TEXT NOT NULL, happened INTEGER NOT NULL, review INTEGER NOT NULL CHECK(review IN(0,1)), transfer_hint INTEGER NOT NULL DEFAULT 0, linked_id INTEGER REFERENCES tx(id), note TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY, fingerprint TEXT NOT NULL UNIQUE, sender TEXT NOT NULL, body TEXT NOT NULL, happened INTEGER NOT NULL, state TEXT NOT NULL, tx_id INTEGER REFERENCES tx(id) ON DELETE SET NULL, content_key TEXT, sent_at INTEGER NOT NULL DEFAULT 0, live_seen INTEGER NOT NULL DEFAULT 0, inbox_id TEXT)");
        db.execSQL("CREATE TABLE snapshots(id INTEGER PRIMARY KEY, account_id INTEGER NOT NULL REFERENCES accounts(id), amount INTEGER NOT NULL, happened INTEGER NOT NULL, source TEXT NOT NULL, msg_id INTEGER REFERENCES messages(id), UNIQUE(account_id,happened,source))");
        db.execSQL("CREATE TABLE merchant_rules(merchant TEXT PRIMARY KEY COLLATE NOCASE,category TEXT NOT NULL)");
        db.execSQL("CREATE TABLE budgets(category TEXT PRIMARY KEY, amount INTEGER NOT NULL CHECK(amount>0))");
        db.execSQL("CREATE TABLE goals(id INTEGER PRIMARY KEY, title TEXT NOT NULL, target INTEGER NOT NULL, saved INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX tx_time ON tx(happened DESC)");
        db.execSQL("CREATE INDEX tx_account ON tx(account_id,happened)");
        db.execSQL("CREATE INDEX tx_reference ON tx(account_id,reference,direction,amount)");
        db.execSQL("CREATE INDEX msg_tx ON messages(tx_id)");
        createIngestIndexes(db);
        db.execSQL("CREATE INDEX snapshot_account ON snapshots(account_id,happened DESC)");
    }
    private static void createIngestIndexes(SQLiteDatabase db){
        db.execSQL("CREATE UNIQUE INDEX msg_inbox_id ON messages(inbox_id) WHERE inbox_id IS NOT NULL");
        db.execSQL("CREATE INDEX msg_content_time ON messages(content_key,happened)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int old,int next){
        if(old<2){
            db.execSQL("ALTER TABLE messages ADD COLUMN content_key TEXT");
            db.execSQL("ALTER TABLE messages ADD COLUMN sent_at INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN live_seen INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN inbox_id TEXT");
            createIngestIndexes(db);
            // Preserve every existing transaction, message, category and preference.
            // Older exact fingerprints remain usable; never silently delete historical duplicates.
            try(Cursor c=db.rawQuery("SELECT id,sender,body FROM messages",null)){
                while(c.moveToNext())db.update("messages",cv("content_key",fingerprint(c.getString(1),c.getString(2),0)),"id=?",new String[]{""+c.getLong(0)});
            }
        }
    }
    private static ContentValues cv(Object... pairs){ContentValues v=new ContentValues();for(int i=0;i<pairs.length;i+=2){String k=(String)pairs[i];Object o=pairs[i+1];if(o==null)v.putNull(k);else if(o instanceof Long)v.put(k,(Long)o);else if(o instanceof Integer)v.put(k,(Integer)o);else v.put(k,String.valueOf(o));}return v;}
    private static long scalar(SQLiteDatabase db,String sql,String... args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst()&&!c.isNull(0)?c.getLong(0):0;}}
    private static String fingerprint(String sender,String body,long time){
        try{byte[] h=MessageDigest.getInstance("SHA-256").digest((sender.toUpperCase(Locale.ROOT).trim()+"\n"+body.trim().replaceAll("\\s+"," ")+"\n"+time).getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte v:h)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}catch(Exception ex){throw new IllegalStateException(ex);}
    }
    private static String accountLabel(String bank,String kind,String last){return bank+" · "+(kind.equals("CARD")?"Credit card":"Account")+(last.isEmpty()?"":" •"+last);}
    private long ensureAccount(SQLiteDatabase db,String bank,String kind,String last){
        long id=scalar(db,"SELECT id FROM accounts WHERE bank=? AND kind=? AND last4=?",bank,kind,last);
        if(id>0)return id;
        id=db.insertOrThrow("accounts",null,cv("bank",bank,"kind",kind,"last4",last,"label",accountLabel(bank,kind,last)));
        return id;
    }
    public synchronized long addAccount(String bank,String kind,String last,String label){
        if(bank.trim().isEmpty()||(!last.isEmpty()&&!last.matches("[0-9]{4}")))throw new IllegalArgumentException("Enter an institution and four ending digits (or leave blank)");
        SQLiteDatabase d=getWritableDatabase();long id=ensureAccount(d,bank.trim(),kind,last);
        if(!label.trim().isEmpty())renameAccount(id,label.trim());return id;
    }
    public synchronized void renameAccount(long id,String label){getWritableDatabase().update("accounts",cv("label",label),"id=?",new String[]{""+id});}
    public synchronized void setBalance(long id,long amount,long time){
        getWritableDatabase().insertWithOnConflict("snapshots",null,cv("account_id",id,"amount",amount,"happened",time,"source","Manual"),SQLiteDatabase.CONFLICT_REPLACE);
    }
    public static final class Ingest {public boolean financial,duplicate,needsReview,recorded,needsMessageReview;public long transactionId,messageId;}
    public synchronized Ingest ingestLive(String sender,String body,long sentAt,long receivedAt){return ingest(sender,body,sentAt,receivedAt,null,true);}
    public synchronized Ingest ingestInbox(String sender,String body,long sentAt,long receivedAt,String inboxId){return ingest(sender,body,sentAt,receivedAt,inboxId,false);}
    // Sender's service-center timestamp and device receipt timestamp can differ.
    // Match live and inbox copies one-to-one, using the stable provider row ID for repeat imports.
    private synchronized Ingest ingest(String sender,String body,long sentAt,long time,String inboxId,boolean live){
        Ingest out=new Ingest();if(body==null||body.trim().isEmpty())return out;
        sender=sender==null?"Unknown":sender;SmsParser.Result p=SmsParser.parse(sender,body);out.financial=p.financial;if(!p.financial)return out;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            String key=fingerprint(sender,body,0);
            // An inbox row is authoritative: distinguish identical legitimate payments with distinct IDs.
            long match=inboxId==null?0:scalar(db,"SELECT id FROM messages WHERE inbox_id=?",inboxId);
            long canonical=sentAt>0?sentAt:time;
            String pair=live?"live_seen=0 AND inbox_id IS NOT NULL":"live_seen=1 AND inbox_id IS NULL";
            if(match==0){
                // Exact PDU date_sent first, then a bounded receipt-time match for providers that omit it.
                if(sentAt>0)match=scalar(db,"SELECT id FROM messages WHERE content_key=? AND "+pair+" AND sent_at=? ORDER BY abs(happened-?),id LIMIT 1",key,""+sentAt,""+time);
                if(match==0)match=scalar(db,"SELECT id FROM messages WHERE content_key=? AND "+pair+" AND abs(happened-?)<=120000 ORDER BY abs(happened-?),id LIMIT 1",key,""+time,""+time);
                // Legacy exact fingerprints only; don't discard historical records on ambiguous matches.
                if(match==0&&!live)match=scalar(db,"SELECT id FROM messages WHERE inbox_id IS NULL AND live_seen=0 AND content_key=? AND (fingerprint=? OR fingerprint=?) ORDER BY id LIMIT 1",key,fingerprint(sender,body,canonical),fingerprint(sender,body,time));
            }
            String fp=live?fingerprint(sender,body,canonical):fingerprint(sender,body+"\n#provider:"+inboxId,canonical);
            if(match==0&&live)match=scalar(db,"SELECT id FROM messages WHERE fingerprint=?",fp);
            if(match>0){
                if(live)db.update("messages",cv("live_seen",1),"id=?",new String[]{""+match});
                else db.update("messages",cv("inbox_id",inboxId),"id=?",new String[]{""+match});
                out.duplicate=true;out.messageId=match;db.setTransactionSuccessful();return out;
            }
            Long account=(p.bank.equals("Unknown")||p.last4.isEmpty())?null:ensureAccount(db,p.bank,p.kind,p.last4);
            long msg=db.insertOrThrow("messages",null,cv("fingerprint",fp,"sender",sender,"body",body,"happened",time,"state",p.reason.isEmpty()?"Parsed":p.reason,"content_key",key,"sent_at",sentAt,"live_seen",live?1:0,"inbox_id",inboxId));
            out.messageId=msg;out.needsMessageReview=p.reason.startsWith("Unparsed");
            if(account!=null&&p.balance!=null&&!p.failed&&(p.kind.equals("BANK")&&!p.pending||p.kind.equals("CARD")&&body.toLowerCase(Locale.ROOT).contains("outstanding"))){
                db.insertWithOnConflict("snapshots",null,cv("account_id",account,"amount",p.balance,"happened",time,"source","Bank SMS","msg_id",msg),SQLiteDatabase.CONFLICT_IGNORE);
            }
            if(account!=null&&p.availableCredit!=null&&!p.failed){
                db.insertWithOnConflict("snapshots",null,cv("account_id",account,"amount",p.availableCredit,"happened",time,"source","Card available limit","msg_id",msg),SQLiteDatabase.CONFLICT_IGNORE);
            }
            if(p.actionable()){
                if(!p.merchant.isEmpty()&&!p.transferHint&&!p.direction.equals(SmsParser.PAYMENT)&&!p.direction.equals(SmsParser.REFUND)){
                    try(Cursor rule=db.rawQuery("SELECT category FROM merchant_rules WHERE merchant=? COLLATE NOCASE",new String[]{p.merchant})){if(rule.moveToFirst()){p.category=rule.getString(0);p.review=p.direction.equals(SmsParser.UNKNOWN)||account==null||p.transferHint||p.direction.equals(SmsParser.PAYMENT);}}
                }
                long duplicate=0;
                // Deduplicate repeated alerts only when a bank reference, account, direction and amount agree.
                if(account!=null&&!p.reference.isEmpty()&&!p.direction.equals(SmsParser.UNKNOWN))
                    duplicate=scalar(db,"SELECT id FROM tx WHERE account_id=? AND reference=? AND amount=? AND direction=? AND abs(happened-?)<=? LIMIT 1",""+account,p.reference,""+p.amount,p.direction,""+time,""+(3*DAY));
                if(duplicate>0){db.update("messages",cv("tx_id",duplicate,"state","Duplicate alert"),"id=?",new String[]{""+msg});out.duplicate=true;out.transactionId=duplicate;}
                else {
                    boolean review=p.review||account==null;
                    long id=db.insertOrThrow("tx",null,cv("account_id",account,"amount",p.amount,"direction",p.direction,"category",p.category,"merchant",p.merchant.isEmpty()?sender:p.merchant,"channel",p.channel,"reference",p.reference,"happened",time,"review",review?1:0,"transfer_hint",p.transferHint?1:0));
                    db.update("messages",cv("tx_id",id),"id=?",new String[]{""+msg});out.needsReview=review;out.recorded=true;out.transactionId=id;
                    // The same bank reference, amount and opposing entry across two owned
                    // accounts is strong transfer evidence. Never match on amount alone automatically.
                    if(account!=null&&!p.reference.isEmpty()&&(p.direction.equals("DEBIT")||p.direction.equals("CREDIT")||p.direction.equals("CARD_PAYMENT"))){
                        String opposite=p.direction.equals("DEBIT")?"('CREDIT','CARD_PAYMENT')":"('DEBIT')";
                        String[] args={""+id,""+account,""+p.amount,p.reference,""+time,""+(2*DAY)};
                        String where=" FROM tx WHERE id<>? AND account_id IS NOT NULL AND account_id<>? AND amount=? AND reference=? AND direction IN "+opposite+" AND linked_id IS NULL AND abs(happened-?)<=?";
                        if(scalar(db,"SELECT COUNT(*)"+where,args)==1){
                            long other=scalar(db,"SELECT id"+where,args);link(db,id,other);out.needsReview=false;
                        }
                    }
                }
            }
            db.setTransactionSuccessful();return out;
        }finally{db.endTransaction();}
    }
    private static void link(SQLiteDatabase d,long a,long b){
        d.update("tx",cv("linked_id",b,"category","Transfer","review",0),"id=?",new String[]{""+a});
        d.update("tx",cv("linked_id",a,"category","Transfer","review",0),"id=?",new String[]{""+b});
    }
    public static final class Account {public long id; public String bank,kind,last4,label;public Long balance,reportedBalance,availableCredit;public long availableCreditAt;public long verifiedAt;public String source;}
    public static final class Tx {public long id,amount,when; public Long account,linked; public String direction,category,merchant,channel,reference,accountLabel,accountKind,note;public boolean review; public boolean isTransfer(){return linked!=null||category.equals("Transfer")||direction.equals(SmsParser.PAYMENT)||direction.equals(SmsParser.TRANSFER);} }
    public static final class Message {public long id,when;public String sender,body,state;public Long tx;}
    private static Long nullable(Cursor c,int index){return c.isNull(index)?null:c.getLong(index);}
    public synchronized List<Account> accounts(){
        SQLiteDatabase d=getReadableDatabase();List<Account> list=new ArrayList<>();
        try(Cursor c=d.rawQuery("SELECT id,bank,kind,last4,label FROM accounts ORDER BY label",null)){while(c.moveToNext()){
            Account a=new Account();a.id=c.getLong(0);a.bank=c.getString(1);a.kind=c.getString(2);a.last4=c.getString(3);a.label=c.getString(4);
            try(Cursor s=d.rawQuery("SELECT amount,happened,source FROM snapshots WHERE account_id=? AND source<>'Card available limit' ORDER BY happened DESC,id DESC LIMIT 1",new String[]{""+a.id})){if(s.moveToFirst()){
                a.reportedBalance=s.getLong(0);a.verifiedAt=s.getLong(1);a.source=s.getString(2);
                // Bank balance = credits/refunds - debits. For cards the manual snapshot is outstanding liability.
                // Payment alerts on cards lower liability; ambiguous events are not applied until confirmed.
                long delta=scalar(d,"SELECT COALESCE(SUM(CASE WHEN direction IN ('CREDIT','REFUND') THEN amount WHEN direction='DEBIT' THEN -amount WHEN direction='CARD_PAYMENT' AND ?='CARD' THEN amount ELSE 0 END),0) FROM tx WHERE account_id=? AND happened>? AND direction<>'UNKNOWN'",a.kind,""+a.id,""+a.verifiedAt);
                a.balance=a.kind.equals("CARD")?a.reportedBalance-delta:a.reportedBalance+delta;
            }}
            if(a.kind.equals("CARD"))try(Cursor l=d.rawQuery("SELECT amount,happened FROM snapshots WHERE account_id=? AND source='Card available limit' ORDER BY happened DESC LIMIT 1",new String[]{""+a.id})){if(l.moveToFirst()){a.availableCredit=l.getLong(0);a.availableCreditAt=l.getLong(1);}}
            list.add(a);
        }}return list;
    }
    private static final String SELECT="SELECT t.id,t.account_id,t.amount,t.direction,t.category,t.merchant,t.channel,t.reference,t.happened,t.review,t.linked_id,COALESCE(a.label,'Unassigned account'),COALESCE(a.kind,''),t.note FROM tx t LEFT JOIN accounts a ON a.id=t.account_id ";
    private static Tx tx(Cursor c){Tx t=new Tx();t.id=c.getLong(0);t.account=nullable(c,1);t.amount=c.getLong(2);t.direction=c.getString(3);t.category=c.getString(4);t.merchant=c.getString(5);t.channel=c.getString(6);t.reference=c.getString(7);t.when=c.getLong(8);t.review=c.getInt(9)>0;t.linked=nullable(c,10);t.accountLabel=c.getString(11);t.accountKind=c.getString(12);t.note=c.getString(13);return t;}
    public synchronized List<Tx> transactions(long from,long until,boolean review,Long account,String query,int limit){
        List<Tx> list=new ArrayList<>();StringBuilder where=new StringBuilder("WHERE happened>=? AND happened<?");List<String> args=new ArrayList<>(Arrays.asList(""+from,""+until));
        if(review)where.append(" AND review=1");
        if(account!=null){where.append(" AND account_id=?");args.add(""+account);}
        if(query!=null&&!query.trim().isEmpty()){where.append(" AND (merchant LIKE ? OR category LIKE ? OR channel LIKE ? OR reference LIKE ? OR a.label LIKE ?)");for(int i=0;i<5;i++)args.add("%"+query.trim()+"%");}
        try(Cursor c=getReadableDatabase().rawQuery(SELECT+where+" ORDER BY happened DESC,t.id DESC LIMIT "+Math.max(1,limit),args.toArray(new String[0]))){while(c.moveToNext())list.add(tx(c));}return list;
    }
    public synchronized Tx transaction(long id){try(Cursor c=getReadableDatabase().rawQuery(SELECT+" WHERE t.id=?",new String[]{""+id})){return c.moveToFirst()?tx(c):null;}}
    public synchronized List<Message> messages(Long txId,int limit){
        List<Message> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,sender,body,happened,state,tx_id FROM messages "+(txId==null?"":"WHERE tx_id=? ")+"ORDER BY happened DESC LIMIT "+Math.max(1,limit),txId==null?null:new String[]{""+txId})){while(c.moveToNext()){Message m=new Message();m.id=c.getLong(0);m.sender=c.getString(1);m.body=c.getString(2);m.when=c.getLong(3);m.state=c.getString(4);m.tx=nullable(c,5);out.add(m);}}return out;
    }
    public synchronized long manual(Long account,long amount,String direction,String category,String merchant,String note,long time){
        return getWritableDatabase().insertOrThrow("tx",null,cv("account_id",account,"amount",amount,"direction",direction,"category",category,"merchant",merchant,"channel","Manual","reference","","happened",time,"review",account==null||category.isEmpty()?1:0,"note",note));
    }
    public synchronized void edit(long id,Long account,long amount,String direction,String category,String merchant,String note){
        if(amount<=0)throw new IllegalArgumentException("Amount must be positive");
        Tx t=transaction(id);if(t==null)return;SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
            if(t.linked!=null&&(!Objects.equals(t.account,account)||t.amount!=amount||!t.direction.equals(direction)||!category.equals("Transfer"))){
                d.update("tx",cv("linked_id",null,"review",1,"category",""),"id=?",new String[]{""+t.linked});d.update("tx",cv("linked_id",null),"id=?",new String[]{""+id});
            }
            d.update("tx",cv("account_id",account,"amount",amount,"direction",direction,"category",category,"merchant",merchant,"note",note,"review",account==null||direction.equals("UNKNOWN")||category.isEmpty()?1:0),"id=?",new String[]{""+id});
            d.setTransactionSuccessful();
        }finally{d.endTransaction();}
    }
    public synchronized List<Tx> candidates(Tx t){
        if(t.account==null||!t.direction.equals("DEBIT")&&!t.direction.equals("CREDIT")&&!t.direction.equals("CARD_PAYMENT"))return Collections.emptyList();
        List<Tx> out=new ArrayList<>();for(Tx x:transactions(t.when-2*DAY,t.when+2*DAY,false,null,null,1000)){
            if(x.id!=t.id&&x.account!=null&&!x.account.equals(t.account)&&x.amount==t.amount&&x.linked==null&&((t.direction.equals("DEBIT")&&(x.direction.equals("CREDIT")||x.direction.equals("CARD_PAYMENT")))||((t.direction.equals("CREDIT")||t.direction.equals("CARD_PAYMENT"))&&x.direction.equals("DEBIT"))))out.add(x);
        }return out;
    }
    public synchronized void confirmLink(long a,long b){
        Tx t=transaction(a);if(t==null||t.linked!=null||candidates(t).stream().noneMatch(x->x.id==b))throw new IllegalArgumentException("Transactions no longer match");
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{link(d,a,b);d.setTransactionSuccessful();}finally{d.endTransaction();}
    }
    public synchronized int pending(){return (int)scalar(getReadableDatabase(),"SELECT COUNT(*) FROM tx WHERE review=1");}
    public synchronized int messageCount(){return (int)scalar(getReadableDatabase(),"SELECT COUNT(*) FROM messages");}
    public synchronized void delete(long id){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{Tx t=transaction(id);if(t!=null&&t.linked!=null)d.update("tx",cv("linked_id",null,"category","","review",1),"id=?",new String[]{""+t.linked});d.update("tx",cv("linked_id",null),"id=?",new String[]{""+id});d.delete("tx","id=?",new String[]{""+id});d.setTransactionSuccessful();}finally{d.endTransaction();}}
    public synchronized Map<String,Long> budgets(){Map<String,Long> out=new TreeMap<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT category,amount FROM budgets ORDER BY category",null)){while(c.moveToNext())out.put(c.getString(0),c.getLong(1));}return out;}
    public synchronized void budget(String category,long amount){if(amount<=0)getWritableDatabase().delete("budgets","category=?",new String[]{category});else getWritableDatabase().insertWithOnConflict("budgets",null,cv("category",category,"amount",amount),SQLiteDatabase.CONFLICT_REPLACE);}
    public static final class Goal{public long id,target,saved;public String title;}
    public synchronized List<Goal> goals(){List<Goal> out=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT id,title,target,saved FROM goals ORDER BY id",null)){while(c.moveToNext()){Goal g=new Goal();g.id=c.getLong(0);g.title=c.getString(1);g.target=c.getLong(2);g.saved=c.getLong(3);out.add(g);}}return out;}
    public synchronized void goal(Long id,String title,long target,long saved){if(id==null)getWritableDatabase().insertOrThrow("goals",null,cv("title",title,"target",target,"saved",saved));else getWritableDatabase().update("goals",cv("title",title,"target",target,"saved",saved),"id=?",new String[]{""+id});}
    public synchronized void deleteGoal(long id){getWritableDatabase().delete("goals","id=?",new String[]{""+id});}
    public synchronized long fromMessage(long messageId,Long account,long amount,String direction,String category,String merchant){
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
            long when;try(Cursor c=d.rawQuery("SELECT happened,tx_id FROM messages WHERE id=?",new String[]{""+messageId})){if(!c.moveToFirst()||!c.isNull(1))throw new IllegalArgumentException("Message already linked");when=c.getLong(0);}
            long tx=d.insertOrThrow("tx",null,cv("account_id",account,"amount",amount,"direction",direction,"category",category,"merchant",merchant,"channel","Reviewed SMS","reference","","happened",when,"review",account==null||direction.equals("UNKNOWN")||category.isEmpty()?1:0));
            d.update("messages",cv("tx_id",tx,"state","Manually reviewed"),"id=?",new String[]{""+messageId});d.setTransactionSuccessful();return tx;
        }finally{d.endTransaction();}
    }
    public synchronized void rememberMerchant(String merchant,String category){if(merchant!=null&&!merchant.trim().isEmpty()&&!category.isEmpty())getWritableDatabase().insertWithOnConflict("merchant_rules",null,cv("merchant",merchant.trim(),"category",category),SQLiteDatabase.CONFLICT_REPLACE);}
    public synchronized Message message(long id){try(Cursor c=getReadableDatabase().rawQuery("SELECT id,sender,body,happened,state,tx_id FROM messages WHERE id=?",new String[]{""+id})){if(!c.moveToFirst())return null;Message m=new Message();m.id=c.getLong(0);m.sender=c.getString(1);m.body=c.getString(2);m.when=c.getLong(3);m.state=c.getString(4);m.tx=nullable(c,5);return m;}}
    public synchronized int unparsed(){return (int)scalar(getReadableDatabase(),"SELECT COUNT(*) FROM messages WHERE tx_id IS NULL AND state LIKE 'Unparsed%'");}
    public synchronized List<Message> messageSearch(String search,boolean unparsed,int limit){
        List<Message> out=new ArrayList<>();StringBuilder sql=new StringBuilder("SELECT id,sender,body,happened,state,tx_id FROM messages WHERE 1=1");List<String> args=new ArrayList<>();
        if(unparsed)sql.append(" AND tx_id IS NULL AND state LIKE 'Unparsed%'");
        if(search!=null&&!search.trim().isEmpty()){sql.append(" AND (sender LIKE ? OR body LIKE ? OR state LIKE ?)");for(int i=0;i<3;i++)args.add("%"+search.trim()+"%");}
        try(Cursor c=getReadableDatabase().rawQuery(sql+" ORDER BY happened DESC LIMIT "+Math.max(1,limit),args.toArray(new String[0]))){while(c.moveToNext()){Message m=new Message();m.id=c.getLong(0);m.sender=c.getString(1);m.body=c.getString(2);m.when=c.getLong(3);m.state=c.getString(4);m.tx=nullable(c,5);out.add(m);}}return out;
    }
}
