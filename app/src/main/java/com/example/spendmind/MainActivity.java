package com.example.spendmind;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Telephony;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.math.BigDecimal;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff0B0B0B, WHITE=0xffF6F6F6, INK=WHITE, MUTED=0xffB4B4B4, LINE=0xff303030, GREEN=WHITE, PALE=0xff262626, ORANGE=0xffEF4444, SURFACE=0xff171717, BLACK=0xff0B0B0B;
    private Typeface dots;
    private static final String[] DIRECTIONS={"DEBIT","CREDIT","REFUND","CARD_PAYMENT","UNKNOWN"};
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private AlertDialog activeReview;private Ledger db; private LinearLayout root,content,nav;private ScrollView scroll;
    private int page=0,period=0,maxRows=100;private boolean reviewOnly=false,importing=false,wantsImport=false,dialogShowing=false;
    private Long accountFilter=null;private String query="";private String importStatus="";private long queuedReview=0;
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){render();long id=i.getLongExtra("reviewId",0);if(id>0){if(dialogShowing)queuedReview=id;else editTransaction(id);}else if(i.getLongExtra("messageId",0)>0&&!dialogShowing){Ledger.Message m=db.message(i.getLongExtra("messageId",0));if(m!=null&&m.tx==null)reviewMessage(m);}}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);db=new Ledger(this);try{dots=Typeface.createFromAsset(getAssets(),"fonts/Doto.ttf");}catch(Exception e){dots=Typeface.MONOSPACE;}
        Window w=getWindow();w.setStatusBarColor(BG);w.setNavigationBarColor(BG);w.getDecorView().setSystemUiVisibility(0);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}return insets;});
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);content=column();content.setPadding(dp(18),dp(15),dp(18),dp(22));scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));nav=row();nav.setPadding(dp(8),dp(6),dp(8),dp(6));nav.setBackgroundColor(BG);root.addView(nav,new LinearLayout.LayoutParams(-1,dp(64)));setContentView(root);
        IntentFilter f=new IntentFilter(SmsReceiver.CHANGED);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f);
        render();handleIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    @Override protected void onResume(){super.onResume();if(db!=null)render();}
    @Override protected void onDestroy(){try{unregisterReceiver(updates);}catch(Exception ignored){}io.shutdown();if(db!=null)db.close();super.onDestroy();}
    private void handleIntent(Intent i){long id=i.getLongExtra("reviewId",0);if(id>0){i.removeExtra("reviewId");editTransaction(id);}else {long raw=i.getLongExtra("messageId",0);i.removeExtra("messageId");if(raw>0){Ledger.Message m=db.message(raw);if(m!=null&&m.tx==null)reviewMessage(m);}}}
    private int dp(float d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private GradientDrawable shape(int fill,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    private TextView text(String value,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(sp);t.setIncludeFontPadding(true);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));t.setLineSpacing(dp(2),1);return t;}
    private void line(LinearLayout box,String value,int size,int color,boolean bold){box.addView(text(value,size,color,bold),new LinearLayout.LayoutParams(-1,-2));}
    private TextView dotText(String value,int size,int color){TextView t=text(value,size,color,true);t.setTypeface(dots);t.setLetterSpacing(.015f);t.setIncludeFontPadding(false);return t;}
    private void dotLine(LinearLayout box,String value,int size,int color){box.addView(dotText(value,size,color),new LinearLayout.LayoutParams(-1,-2));}
    private void micro(LinearLayout box,String value,int color){TextView t=text(value.toUpperCase(Locale.ROOT),10,color,true);t.setLetterSpacing(.12f);box.addView(t,new LinearLayout.LayoutParams(-1,-2));}
    private TextView number(String value,int size,int color){TextView t=text(value,size,color,true);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setLetterSpacing(-.04f);return t;}
    private void gap(LinearLayout p,int h){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void separator(LinearLayout p){View v=new View(this);v.setBackgroundColor(LINE);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(10);lp.bottomMargin=dp(10);p.addView(v,lp);}
    private LinearLayout card(LinearLayout parent){LinearLayout c=column();c.setPadding(dp(14),dp(13),dp(14),dp(13));c.setBackground(shape(SURFACE,17,LINE));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(9);parent.addView(c,lp);return c;}
    private TextView button(String label,boolean main,Runnable action){
        TextView b=text(label,13,main?BLACK:WHITE,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(12),dp(9),dp(12),dp(9));b.setMinHeight(dp(48));b.setBackground(shape(main?WHITE:PALE,24,main?0:LINE));b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->action.run());return b;
    }
    private void action(LinearLayout p,String label,boolean primary,Runnable r){TextView b=button(label,primary,r);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);p.addView(b,lp);}
    private void pair(LinearLayout p,String a,Runnable ar,String b,Runnable br){LinearLayout r=row();TextView left=button(a,false,ar),right=button(b,true,br);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(6);r.addView(left,lp);r.addView(right,new LinearLayout.LayoutParams(0,-2,1));p.addView(r);}
    private void header(String title,String subtitle){
        LinearLayout brand=row();TextView logo=dotText("SPENDMIND",17,WHITE);brand.addView(logo,new LinearLayout.LayoutParams(0,-2,1));
        TextView local=text("●  LOCAL  /  02",10,ORANGE,true);local.setLetterSpacing(.10f);brand.addView(local);content.addView(brand);
        gap(content,18);dotLine(content,title.toUpperCase(Locale.ROOT),31,WHITE);gap(content,5);line(content,subtitle,12,MUTED,false);gap(content,16);
    }
    private void section(String title,String subtitle){gap(content,7);dotLine(content,title.toUpperCase(Locale.ROOT),17,WHITE);if(!subtitle.isEmpty()){gap(content,3);line(content,subtitle,12,MUTED,false);}gap(content,9);}
    private void navigate(int dest){page=dest;maxRows=100;render();scroll.smoothScrollTo(0,0);}
    private String money(long paise){return "₹"+NumberFormat.getNumberInstance(new Locale("en","IN")).format(BigDecimal.valueOf(paise,2));}
    private String date(long ms){return new SimpleDateFormat("d MMM, h:mm a",Locale.ENGLISH).format(new Date(ms));}
    private String shortDate(long ms){return new SimpleDateFormat("d MMM yyyy",Locale.ENGLISH).format(new Date(ms));}
    private long[] range(){Calendar c=Calendar.getInstance();c.set(Calendar.DAY_OF_MONTH,1);c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);if(period==2)return new long[]{0,Long.MAX_VALUE};if(period==1){long end=c.getTimeInMillis();c.add(Calendar.MONTH,-1);return new long[]{c.getTimeInMillis(),end};}long from=c.getTimeInMillis();c.add(Calendar.MONTH,1);return new long[]{from,c.getTimeInMillis()};}
    private long[] month(){int old=period;period=0;long[] r=range();period=old;return r;}
    private List<Ledger.Tx> rowsFor(long[] r){return db.transactions(r[0],r[1],false,null,null,1000000);}
    private void render(){
        if(isFinishing()||isDestroyed())return;content.removeAllViews();nav.removeAllViews();
        String[] labels={"Overview","Ledger","Accounts","Insights"},icons={"●","≡","▤","✳"};
        for(int n=0;n<labels.length;n++){final int dest=n;LinearLayout b=column();b.setGravity(Gravity.CENTER);b.setPadding(0,dp(4),0,dp(4));b.setBackground(shape(page==n?WHITE:BG,19,0));TextView icon=text(icons[n],18,page==n?ORANGE:MUTED,true);icon.setGravity(Gravity.CENTER);TextView title=text(labels[n],11,page==n?BLACK:MUTED,page==n);title.setGravity(Gravity.CENTER);b.addView(icon);b.addView(title);b.setContentDescription(labels[n]+(page==n?", selected":""));b.setFocusable(true);b.setClickable(true);b.setOnClickListener(v->navigate(dest));nav.addView(b,new LinearLayout.LayoutParams(0,-1,1));}
        if(page==0)overview();else if(page==1)ledgerPage();else if(page==2)accountsPage();else insightsPage();
    }
    private void metric(LinearLayout parent,String label,long value,String detail){
        LinearLayout box=column();box.setPadding(dp(13),dp(12),dp(13),dp(12));box.setBackground(shape(SURFACE,16,LINE));
        micro(box,label,MUTED);gap(box,6);box.addView(number(money(value),22,WHITE));if(!detail.isEmpty())line(box,detail,11,MUTED,false);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);parent.addView(box,lp);
    }
    private void overview(){
        header("Overview","One ledger. Every account.");
        long[] r=month();Insights.Summary summary=Insights.summarize(rowsFor(r));List<Ledger.Account> accounts=db.accounts();
        LinearLayout hero=card(content);hero.setBackground(shape(WHITE,20,0));micro(hero,"●  RECORDED SPENDING / THIS MONTH",0xffCA2424);gap(hero,8);
        hero.addView(number(money(summary.spent),36,BLACK));line(hero,summary.count+" recorded expenses · excludes allocations",12,0xff4B4B4B,false);
        gap(content,2);LinearLayout a=row();metric(a,"Income",summary.income,"Recorded credits");metric(a,"Allocated",summary.invested+summary.saved,"Savings + investments");content.addView(a);gap(content,8);
        LinearLayout b=row();metric(b,"Invested",summary.invested,"Contributions");metric(b,"Saved",summary.saved,"Allocations");content.addView(b);gap(content,9);
        if(summary.cashWithdrawn>0||summary.refunds>0||summary.unclassified>0){
            LinearLayout flow=card(content);micro(flow,"OTHER MONEY MOVEMENT",MUTED);
            if(summary.cashWithdrawn>0)line(flow,"Cash withdrawn  ·  "+money(summary.cashWithdrawn),13,WHITE,false);
            if(summary.refunds>0)line(flow,"Refunds  ·  "+money(summary.refunds),13,WHITE,false);
            if(summary.unclassified>0)line(flow,"Unconfirmed direction  ·  "+money(summary.unclassified),13,ORANGE,false);
        }
        int pending=db.pending();if(pending>0){LinearLayout attention=card(content);micro(attention,"●  NEEDS REVIEW",ORANGE);gap(attention,4);line(attention,pending+" transactions",19,WHITE,true);line(attention,"Confirm missing categories or account details.",12,MUTED,false);action(attention,"Review transactions",true,()->{reviewOnly=true;accountFilter=null;query="";period=2;navigate(1);});}
        LinearLayout ingest=card(content);dotLine(ingest,"SMS INBOX",17,WHITE);gap(ingest,6);line(ingest,db.messageCount()+" financial messages"+(importStatus.isEmpty()?"":" · "+importStatus),12,MUTED,false);line(ingest,"Private. On this device.",12,MUTED,false);
        if(db.unparsed()>0)action(ingest,db.unparsed()+" SMS need amount review",false,()->traceSearch("",true,100));
        pair(ingest,"Message trace",()->traceSearch("",false,100),importing?"Importing…":"Import history",this::startImport);if(!hasSms())action(ingest,"Enable SMS permissions",false,()->requestSms(false));
        section("Your accounts","Reported and estimated balances");
        long cash=0,cardDebt=0;int knownBank=0,knownCard=0,unknown=0;for(Ledger.Account z:accounts){if(z.balance==null)unknown++;else if(z.kind.equals("CARD")){cardDebt+=z.balance;knownCard++;}else{cash+=z.balance;knownBank++;}}
        LinearLayout ac=card(content);micro(ac,"BANK BALANCES",MUTED);gap(ac,4);ac.addView(number(knownBank==0?"Not available":money(cash),30,WHITE));line(ac,"Card outstanding: "+(knownCard==0?"Not available":money(cardDebt)),13,MUTED,false);if(unknown>0)line(ac,unknown+" accounts without confirmed balances",12,ORANGE,false);action(ac,"View accounts",false,()->navigate(2));
        section("Recent activity","Source messages remain traceable");
        List<Ledger.Tx> recent=db.transactions(0,Long.MAX_VALUE,false,null,null,5);if(recent.isEmpty())line(content,"No transactions yet. Import SMS or add one manually.",14,MUTED,false);else for(Ledger.Tx t:recent)transactionCard(t);
        action(content,"Add transaction",true,this::manual);
    }
    private boolean hasSms(){return checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED&&checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED;}
    private void requestSms(boolean importAfter){wantsImport=importAfter;List<String> p=new ArrayList<>();if(checkSelfPermission(Manifest.permission.READ_SMS)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.READ_SMS);if(checkSelfPermission(Manifest.permission.RECEIVE_SMS)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.RECEIVE_SMS);if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.POST_NOTIFICATIONS);if(!p.isEmpty())requestPermissions(p.toArray(new String[0]),49);else if(importAfter)importHistory();}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==49){if(wantsImport&&checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED)importHistory();else if(!hasSms())toast("SMS permission is needed for automatic tracking; manual entry still works.");wantsImport=false;render();}}
    private void startImport(){if(importing)return;new AlertDialog.Builder(this).setTitle("Import financial SMS").setMessage("Scan your complete inbox locally. Non-financial messages and verification codes are ignored. Re-imports will not duplicate identical alerts.").setNegativeButton("Cancel",null).setPositiveButton("Import",(d,w)->requestSms(true)).show();}
    private void importHistory(){
        if(importing)return;importing=true;importStatus="Scanning inbox…";render();
        io.execute(()->{int scanned=0,financial=0,inserted=0,duplicates=0,review=0;String error=null;
            try(Ledger worker=new Ledger(getApplicationContext());Cursor c=getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI,new String[]{Telephony.Sms.ADDRESS,Telephony.Sms.BODY,Telephony.Sms.DATE,Telephony.Sms.DATE_SENT,Telephony.Sms._ID},null,null,Telephony.Sms.DATE+" ASC")){
                if(c==null)throw new IllegalStateException("Inbox inaccessible");
                while(c.moveToNext()){scanned++;Ledger.Ingest x=worker.ingestInbox(c.getString(0),c.getString(1),c.getLong(3),c.getLong(2),c.getString(4));if(x.financial)financial++;if(x.duplicate)duplicates++;if(x.recorded)inserted++;if(x.needsReview)review++;
                    if(scanned%250==0){final int n=scanned;runOnUiThread(()->{if(!isDestroyed()){importStatus=n+" scanned";render();}});}
                }
            }catch(Exception e){error=e.getClass().getSimpleName()+": "+e.getMessage();}
            final String status=error==null?scanned+" scanned · "+inserted+" new · "+duplicates+" duplicates": "Import interrupted: "+error;
            final String detail="Scanned "+scanned+" messages\nFinancial alerts: "+financial+"\nNew transactions: "+inserted+"\nDuplicate alerts: "+duplicates+"\nNew reviews: "+review;
            runOnUiThread(()->{if(isDestroyed())return;importing=false;importStatus=status;render();new AlertDialog.Builder(this).setTitle(status.startsWith("Import interrupted")?"Import incomplete":"History imported").setMessage(status.startsWith("Import interrupted")?status+"\n"+detail+"\nYou can retry safely.":detail).setPositiveButton("Done",null).show();});
        });
    }
    private void ledgerPage(){
        header("Ledger","Search by merchant, category, payment channel or account.");
        LinearLayout options=card(content);
        pair(options,reviewOnly?"Review only ✓":"All transactions",()->{reviewOnly=!reviewOnly;maxRows=100;render();}, "Add transaction",this::manual);
        Spinner periods=spinner(new String[]{"This month","Last month","All time"},period);options.addView(periods);periods.setOnItemSelectedListener(listener(i->{if(i!=period){period=i;maxRows=100;render();}}));
        List<Ledger.Account> acc=db.accounts();String[] names=new String[acc.size()+1];names[0]="All accounts";int selected=0;for(int i=0;i<acc.size();i++){names[i+1]=acc.get(i).label;if(Objects.equals(accountFilter,acc.get(i).id))selected=i+1;}
        Spinner account=spinner(names,selected);options.addView(account);account.setOnItemSelectedListener(listener(i->{Long pick=i==0?null:acc.get(i-1).id;if(!Objects.equals(accountFilter,pick)){accountFilter=pick;maxRows=100;render();}}));
        EditText search=field("Search transactions",query,false);options.addView(search);pair(options,"Clear",()->{query="";render();},"Search",()->{query=search.getText().toString();maxRows=100;render();});
        long[] r=range();List<Ledger.Tx> list=db.transactions(r[0],r[1],reviewOnly,accountFilter,query,maxRows);line(content,list.size()+" shown"+(reviewOnly?" · needs review":""),13,MUTED,true);gap(content,8);
        if(list.isEmpty())line(content,"Nothing matches these filters.",15,MUTED,false);
        for(Ledger.Tx t:list)transactionCard(t);
        if(list.size()==maxRows)action(content,"Show more",false,()->{maxRows+=100;render();});
    }
    private void transactionCard(Ledger.Tx t){
        LinearLayout c=card(content);LinearLayout row=row();LinearLayout left=column();line(left,t.merchant.isEmpty()?"Unknown merchant":t.merchant,16,INK,true);line(left,(t.category.isEmpty()?"Uncategorized":t.category)+" · "+t.channel,12,MUTED,false);row.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        String sign=t.direction.equals("DEBIT")?"−":t.direction.equals("CREDIT")||t.direction.equals("REFUND")?"+":"";TextView amount=number(sign+money(t.amount),17,t.isTransfer()?MUTED:WHITE);amount.setGravity(Gravity.END);row.addView(amount);c.addView(row);gap(c,7);line(c,t.accountLabel+" · "+date(t.when),12,MUTED,false);if(t.review)line(c,"Needs review",12,ORANGE,true);else if(t.isTransfer())line(c,"Transfer / card payment",12,GREEN,true);c.setOnClickListener(v->editTransaction(t.id));c.setClickable(true);c.setFocusable(true);
    }
    private interface Pick{void choose(int i);}
    private AdapterView.OnItemSelectedListener listener(Pick pick){return new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){pick.choose(i);}public void onNothingSelected(AdapterView<?> p){}};}
    private Spinner spinner(String[] values,int position){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,values);s.setAdapter(a);s.setSelection(Math.max(0,Math.min(position,values.length-1)));s.setMinimumHeight(dp(48));return s;}
    private EditText field(String hint,String value,boolean numeric){EditText f=new EditText(this);f.setSingleLine(true);f.setTextColor(INK);f.setHintTextColor(MUTED);f.setTextSize(16);f.setHint(hint);f.setText(value);f.setSelectAllOnFocus(false);if(numeric)f.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);f.setMinimumHeight(dp(48));return f;}
    private LinearLayout form(){LinearLayout l=column();l.setPadding(dp(20),dp(8),dp(20),dp(10));return l;}
    private ScrollView formScroll(LinearLayout f){ScrollView v=new ScrollView(this);v.addView(f);return v;}
    private void labelled(LinearLayout p,String label,View v){gap(p,8);line(p,label,13,MUTED,true);p.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private int index(String[] a,String value){for(int i=0;i<a.length;i++)if(a[i].equals(value))return i;return 0;}
    private static String[] categories(){String[] c=new String[Ledger.CATEGORIES.length+1];c[0]="";System.arraycopy(Ledger.CATEGORIES,0,c,1,Ledger.CATEGORIES.length);return c;}
    private String[] accountNames(List<Ledger.Account> a){String[] n=new String[a.size()+1];n[0]="Unassigned (review)";for(int i=0;i<a.size();i++)n[i+1]=a.get(i).label;return n;}
    private Long accountId(Spinner s,List<Ledger.Account> a){return s.getSelectedItemPosition()==0?null:a.get(s.getSelectedItemPosition()-1).id;}
    private void editTransaction(long id){
        Ledger.Tx t=db.transaction(id);if(t==null)return;if(dialogShowing){queuedReview=id;return;}dialogShowing=true;
        LinearLayout f=form();micro(f,"TRANSACTION / "+t.channel,MUTED);line(f,date(t.when),12,MUTED,false);EditText correctedAmount=field("Amount in rupees",BigDecimal.valueOf(t.amount,2).toPlainString(),true);labelled(f,"Amount (₹)",correctedAmount);
        EditText merchant=field("Merchant",t.merchant,false),note=field("Optional note",t.note,false);
        List<Ledger.Account> accounts=db.accounts();int accountIndex=0;for(int i=0;i<accounts.size();i++)if(Objects.equals(t.account,accounts.get(i).id))accountIndex=i+1;
        Spinner account=spinner(accountNames(accounts),accountIndex),direction=spinner(DIRECTIONS,index(DIRECTIONS,t.direction)),cat=spinner(categories(),index(categories(),t.category));
        labelled(f,"What was this for?",cat);labelled(f,"Account / card",account);labelled(f,"Transaction type",direction);labelled(f,"Merchant or income source",merchant);labelled(f,"Note",note);
        CheckBox remember=new CheckBox(this);remember.setText("Remember this merchant category");f.addView(remember);
        action(f,"Show original SMS",false,()->trace(t.id));List<Ledger.Tx> candidates=db.candidates(t);if(!candidates.isEmpty())action(f,"Match own-account transfer",false,()->{if(activeReview!=null)activeReview.dismiss();matchTransfer(t,candidates);});
        action(f,"Delete transaction",false,()->new AlertDialog.Builder(this).setTitle("Remove transaction?").setMessage("The original message trace is retained.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{db.delete(t.id);if(activeReview!=null)activeReview.dismiss();render();}).show());
        AlertDialog d=new AlertDialog.Builder(this).setTitle(t.review?"Review transaction":"Transaction details").setView(formScroll(f)).setNegativeButton("Later",null).setPositiveButton("Save",null).create();
        activeReview=d;d.setOnDismissListener(x->{activeReview=null;dialogShowing=false;if(queuedReview>0){long q=queuedReview;queuedReview=0;if(q!=id)editTransaction(q);}});d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            long value=amount(correctedAmount);if(value<=0)throw new IllegalArgumentException("Positive amount required");
            db.edit(id,accountId(account,accounts),value,DIRECTIONS[direction.getSelectedItemPosition()],categories()[cat.getSelectedItemPosition()],merchant.getText().toString().trim(),note.getText().toString());
            if(remember.isChecked())db.rememberMerchant(merchant.getText().toString(),categories()[cat.getSelectedItemPosition()]);
            d.dismiss();render();
        }catch(Exception e){correctedAmount.setError("Enter a valid positive amount");}});
    }
    private void matchTransfer(Ledger.Tx t,List<Ledger.Tx> c){String[] n=new String[c.size()];for(int i=0;i<c.size();i++)n[i]=c.get(i).accountLabel+" · "+date(c.get(i).when)+" · "+c.get(i).merchant;new AlertDialog.Builder(this).setTitle("Link the matching transfer").setItems(n,(d,i)->{try{db.confirmLink(t.id,c.get(i).id);render();toast("Linked. Excluded from spending and income.");}catch(Exception e){toast(e.getMessage());}}).setNegativeButton("Cancel",null).show();}
    private void manual(){
        LinearLayout f=form();EditText amount=field("Amount in rupees","",true),merchant=field("Merchant / source","",false),note=field("Optional note","",false);
        List<Ledger.Account> accounts=db.accounts();Spinner account=spinner(accountNames(accounts),0),dir=spinner(DIRECTIONS,0),category=spinner(categories(),0);
        labelled(f,"Amount",amount);labelled(f,"Account",account);labelled(f,"Direction",dir);labelled(f,"Category",category);labelled(f,"Merchant",merchant);labelled(f,"Note",note);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Add transaction").setView(formScroll(f)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{long value=amount(amount);if(value<=0)throw new IllegalArgumentException("Enter a positive amount");db.manual(accountId(account,accounts),value,DIRECTIONS[dir.getSelectedItemPosition()],categories()[category.getSelectedItemPosition()],merchant.getText().toString().trim(),note.getText().toString(),System.currentTimeMillis());d.dismiss();render();}catch(Exception e){amount.setError("Enter a valid positive amount");}});
    }
    private long amount(EditText f){return new BigDecimal(f.getText().toString().trim().replace(",","")).movePointRight(2).longValueExact();}
    private void trace(Long tx){List<Ledger.Message> m=db.messages(tx,100);LinearLayout f=form();if(m.isEmpty())line(f,"No message trace. This may be a manual transaction.",14,MUTED,false);for(Ledger.Message x:m)traceCard(f,x);new AlertDialog.Builder(this).setTitle("Source message trace").setView(formScroll(f)).setPositiveButton("Close",null).show();}
    private void traceCard(LinearLayout f,Ledger.Message x){LinearLayout c=card(f);line(c,x.sender+" · "+date(x.when),13,GREEN,true);line(c,x.state,12,MUTED,true);gap(c,4);line(c,x.body,14,INK,false);if(x.tx!=null)action(c,"Open linked transaction",false,()->editTransaction(x.tx));else if(x.state.startsWith("Unparsed"))action(c,"Review missing amount",false,()->reviewMessage(x));}
    private void traceSearch(String search,boolean unparsed,int limit){
        LinearLayout f=form();EditText filter=field("Search sender, account digits or SMS",search,false);f.addView(filter);
        List<Ledger.Message> list=db.messageSearch(search,unparsed,limit);line(f,list.size()+" messages shown",13,MUTED,false);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(unparsed?"SMS needing amount review":"Financial message trace").setView(formScroll(f)).setPositiveButton("Close",null).create();
        pair(f,unparsed?"Show all":"Unparsed only",()->{d.dismiss();traceSearch(search,!unparsed,100);},"Search",()->{d.dismiss();traceSearch(filter.getText().toString(),unparsed,100);});
        for(Ledger.Message m:list)traceCard(f,m);
        if(list.size()==limit)action(f,"Show more",false,()->{d.dismiss();traceSearch(search,unparsed,limit+100);});d.show();
    }
    private void reviewMessage(Ledger.Message m){
        LinearLayout f=form();line(f,m.body,14,MUTED,false);EditText value=field("Amount","",true),merchant=field("Merchant",m.sender,false);
        List<Ledger.Account> a=db.accounts();Spinner account=spinner(accountNames(a),0),dir=spinner(DIRECTIONS,0),cat=spinner(categories(),0);
        labelled(f,"Confirmed amount",value);labelled(f,"Account",account);labelled(f,"Direction",dir);labelled(f,"Category",cat);labelled(f,"Merchant",merchant);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Review SMS").setView(formScroll(f)).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{long n=amount(value);if(n<=0)throw new Exception();db.fromMessage(m.id,accountId(account,a),n,DIRECTIONS[dir.getSelectedItemPosition()],categories()[cat.getSelectedItemPosition()],merchant.getText().toString());d.dismiss();render();}catch(Exception ex){value.setError("Check the amount or whether this message is already linked");}});
    }
    private void accountsPage(){
        header("Accounts","Balances and histories for each bank or card.");action(content,"Add account or credit card",true,this::addAccount);gap(content,15);
        List<Ledger.Account> accounts=db.accounts();if(accounts.isEmpty())line(content,"Accounts are identified by bank, instrument type and ending digits. Add one manually or import financial SMS.",15,MUTED,false);
        for(Ledger.Account a:accounts){LinearLayout c=card(content);line(c,a.label,18,INK,true);line(c,a.kind.equals("CARD")?"Credit card · outstanding amount":"Bank account · available balance",12,MUTED,false);
            gap(c,8);c.addView(number(a.balance==null?"Balance unknown":money(a.balance),26,WHITE));
            if(a.balance!=null){line(c,"Last confirmed "+money(a.reportedBalance)+" · "+shortDate(a.verifiedAt)+" · "+a.source,12,MUTED,false);if(!Objects.equals(a.balance,a.reportedBalance))line(c,"Estimate includes subsequent recorded transactions.",12,MUTED,false);}
            else line(c,"Set an opening/current balance, or wait for a supported bank SMS.",12,MUTED,false);
            if(a.availableCredit!=null)line(c,"Available credit: "+money(a.availableCredit)+" · "+shortDate(a.availableCreditAt),12,MUTED,false);
            pair(c,"View history",()->{accountFilter=a.id;reviewOnly=false;period=2;query="";navigate(1);},"Set balance",()->setBalance(a));action(c,"Rename account",false,()->rename(a));
        }
    }
    private void addAccount(){LinearLayout f=form();EditText bank=field("Bank or provider","",false),last=field("Last four digits","",true),label=field("Optional nickname","",false);Spinner type=spinner(new String[]{"Bank account","Credit card","Cash / wallet"},0);labelled(f,"Provider",bank);labelled(f,"Instrument",type);labelled(f,"Ending digits (optional)",last);labelled(f,"Nickname",label);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("New account").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Create",null).create();d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{String[] kinds={"BANK","CARD","WALLET"};db.addAccount(bank.getText().toString(),kinds[type.getSelectedItemPosition()],last.getText().toString().trim(),label.getText().toString());d.dismiss();render();}catch(Exception e){bank.setError(e.getMessage());}});
    }
    private void setBalance(Ledger.Account a){EditText field=field("Enter current amount",a.balance==null?"":BigDecimal.valueOf(a.balance,2).toPlainString(),true);LinearLayout f=form();line(f,a.kind.equals("CARD")?"Enter the outstanding amount owed, not the available limit.":"Enter the actual available balance right now.",14,MUTED,false);f.addView(field);AlertDialog d=new AlertDialog.Builder(this).setTitle("Confirm balance").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{long value=amount(field);db.setBalance(a.id,value,System.currentTimeMillis());d.dismiss();render();}catch(Exception e){field.setError("Enter a valid balance");}});}
    private void rename(Ledger.Account a){EditText field=field("Name",a.label,false);LinearLayout f=form();f.addView(field);new AlertDialog.Builder(this).setTitle("Rename account").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{if(!field.getText().toString().trim().isEmpty())db.renameAccount(a.id,field.getText().toString().trim());render();}).show();}
    private void insightsPage(){
        header("Insights","Understand the habits behind the numbers.");
        Insights.Summary s=Insights.summarize(rowsFor(month()));
        section("Money allocation","This month / recorded local activity");
        LinearLayout m=row();metric(m,"Investment",s.invested,"Contributed");metric(m,"Savings",s.saved,"Set aside");content.addView(m);gap(content,8);
        LinearLayout m2=row();metric(m2,"Cash withdrawn",s.cashWithdrawn,"Not consumption");metric(m2,"Transfers",s.transfers,"Not spending");content.addView(m2);gap(content,8);
        if(s.investmentIn>0||s.savingsIn>0){LinearLayout c=card(content);line(c,"Investment withdrawals: "+money(s.investmentIn),13,MUTED,false);line(c,"Savings released: "+money(s.savingsIn),13,MUTED,false);}
        section("Spending by category","Consumption only");breakdown(s.categories,s.spent);
        section("Merchant habits","Confirmed discretionary transactions");
        List<Insights.Habit> habits=new ArrayList<>(s.habits.values());habits.sort((x,y)->Long.compare(y.amount,x.amount));
        if(habits.isEmpty())line(content,"Not enough confirmed merchant activity.",12,MUTED,false);else {LinearLayout c=card(content);int n=0;for(Insights.Habit h:habits){if(n++>=6)break;line(c,h.merchant+"  /  "+h.count+" purchases",14,WHITE,true);line(c,h.category+"  ·  "+money(h.amount),12,MUTED,false);separator(c);}}
        section("Payment channels","Where recorded spending moves");breakdown(s.channels,s.spent);section("Income sources","Recorded credits, excluding transfers");breakdown(s.incomeSources,s.income);
        section("Roast cards","Real evidence. One action.");
        int n=1;for(Insights.Roast roast:Insights.roasts(s,db.budgets())){LinearLayout c=card(content);micro(c,"●  SPEND CHECK  /  "+String.format(Locale.ROOT,"%02d",n++),ORANGE);gap(c,9);line(c,roast.title,22,WHITE,true);gap(c,6);line(c,roast.body,14,MUTED,false);if(!roast.share.isEmpty())action(c,"Share roast",false,()->shareRoast(roast));}
        section("Budgets and goals","Manage limits and savings.");action(content,"Manage budgets & goals",true,()->planning(s));
    }
    private void breakdown(Map<String,Long> values,long total){LinearLayout c=card(content);if(values.isEmpty()||total<=0){line(c,"Not enough recorded activity.",14,MUTED,false);return;}List<Map.Entry<String,Long>> entries=new ArrayList<>(values.entrySet());entries.sort((a,b)->Long.compare(b.getValue(),a.getValue()));for(Map.Entry<String,Long> e:entries){line(c,e.getKey()+"    "+money(e.getValue()),14,INK,true);bar(c,e.getValue(),total);gap(c,12);}}
    private void bar(LinearLayout c,long value,long max){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(max<=0?0:(int)Math.min(100,Math.round(value*100.0/max)));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(WHITE));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(PALE));c.addView(bar,new LinearLayout.LayoutParams(-1,dp(9)));}
    private void shareRoast(Insights.Roast roast){
        try{
            java.io.File dir=new java.io.File(getCacheDir(),"roasts");dir.mkdirs();
            java.io.File old[]=dir.listFiles();if(old!=null)for(java.io.File f:old)if(System.currentTimeMillis()-f.lastModified()>Ledger.DAY)f.delete();
            String name="roast-"+UUID.randomUUID()+".png";java.io.File file=new java.io.File(dir,name);
            android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(1080,1350,android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas=new android.graphics.Canvas(bmp);canvas.drawColor(BLACK);
            android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);paint.setColor(ORANGE);paint.setTypeface(dots);paint.setTextSize(32);canvas.drawText("SPENDMIND / MONEY ROAST",72,120,paint);
            paint.setColor(WHITE);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));paint.setTextSize(86);int y=drawWrapped(canvas,paint,roast.title,72,280,936,103);
            paint.setColor(MUTED);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(44);drawWrapped(canvas,paint,roast.share,72,Math.max(620,y+100),936,59);
            paint.setColor(MUTED);paint.setTextSize(28);canvas.drawText("PRIVATE BY DESIGN  /  SHARE ONLY WHAT YOU CHOOSE",72,1250,paint);
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}bmp.recycle();
            android.net.Uri uri=android.net.Uri.parse("content://com.example.spendmind.roasts/"+name);
            Intent i=new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("SpendMind roast",uri));startActivity(Intent.createChooser(i,"Share roast card"));
        }catch(Exception ex){toast("Could not create card");}
    }
    private int drawWrapped(android.graphics.Canvas canvas,android.graphics.Paint p,String value,int x,int y,int width,int step){String line="";for(String word:value.split(" ")){String next=line.isEmpty()?word:line+" "+word;if(!line.isEmpty()&&p.measureText(next)>width){canvas.drawText(line,x,y,p);y+=step;line=word;}else line=next;}if(!line.isEmpty()){canvas.drawText(line,x,y,p);y+=step;}return y;}

    private void planning(Insights.Summary s){LinearLayout f=form();line(f,"Monthly budgets",20,INK,true);for(Map.Entry<String,Long> b:db.budgets().entrySet()){LinearLayout c=card(f);long spent=s.categories.getOrDefault(b.getKey(),0L);line(c,b.getKey()+" · "+money(spent)+" / "+money(b.getValue()),15,INK,true);bar(c,spent,b.getValue());if(spent>b.getValue())line(c,"Above budget",13,ORANGE,true);action(c,"Edit limit",false,()->budget(b.getKey(),b.getValue()));}action(f,"Add a budget",false,()->budget("",0));gap(f,12);line(f,"Savings goals",20,INK,true);for(Ledger.Goal g:db.goals()){LinearLayout c=card(f);line(c,g.title+" · "+money(g.saved)+" / "+money(g.target),15,INK,true);bar(c,g.saved,g.target);action(c,"Update goal",false,()->goal(g));}action(f,"Add a savings goal",false,()->goal(null));new AlertDialog.Builder(this).setTitle("Plan").setView(formScroll(f)).setPositiveButton("Close",null).show();}
    private void budget(String category,long initial){LinearLayout f=form();Spinner cat=spinner(Ledger.CATEGORIES,index(Ledger.CATEGORIES,category));EditText v=field("Monthly limit",initial==0?"":BigDecimal.valueOf(initial,2).toPlainString(),true);labelled(f,"Category",cat);labelled(f,"Limit in rupees (0 removes it)",v);AlertDialog d=new AlertDialog.Builder(this).setTitle("Budget").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{try{long n=amount(v);if(n<0)throw new Exception();db.budget(Ledger.CATEGORIES[cat.getSelectedItemPosition()],n);d.dismiss();toast("Budget saved");render();}catch(Exception e){v.setError("Enter a valid limit");}});}
    private void goal(Ledger.Goal g){LinearLayout f=form();EditText title=field("Goal name",g==null?"":g.title,false),target=field("Target",g==null?"":BigDecimal.valueOf(g.target,2).toPlainString(),true),saved=field("Saved so far",g==null?"0":BigDecimal.valueOf(g.saved,2).toPlainString(),true);labelled(f,"Name",title);labelled(f,"Target",target);labelled(f,"Saved",saved);AlertDialog d=new AlertDialog.Builder(this).setTitle("Savings goal").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{try{long a=amount(target),b=amount(saved);if(a<=0||b<0||title.getText().toString().trim().isEmpty())throw new Exception();db.goal(g==null?null:g.id,title.getText().toString().trim(),a,b);d.dismiss();toast("Goal saved");render();}catch(Exception e){target.setError("Check name, target and saved amount");}});}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
