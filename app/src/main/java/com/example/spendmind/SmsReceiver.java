package com.example.spendmind;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SmsReceiver extends BroadcastReceiver {
    public static final String CHANGED="com.example.spendmind.LEDGER_CHANGED";
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    @Override public void onReceive(Context context,Intent intent){
        if(!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction()))return;
        SmsMessage[] pieces=Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if(pieces==null||pieces.length==0)return;
        Context app=context.getApplicationContext();PendingResult pending=goAsync();
        WORK.execute(()->{try(Ledger ledger=new Ledger(app)){
            StringBuilder body=new StringBuilder();for(SmsMessage piece:pieces)if(piece!=null&&piece.getMessageBody()!=null)body.append(piece.getMessageBody());
            if(pieces[0]==null)return;
            Ledger.Ingest result=ledger.ingestLive(pieces[0].getOriginatingAddress(),body.toString(),pieces[0].getTimestampMillis(),System.currentTimeMillis());
            if(result.needsReview)notifyReview(app,result.transactionId,0L);else if(result.needsMessageReview)notifyReview(app,0L,result.messageId);
            app.sendBroadcast(new Intent(CHANGED).setPackage(app.getPackageName()).putExtra("reviewId",result.needsReview?result.transactionId:0L).putExtra("messageId",result.needsMessageReview?result.messageId:0L));
        }finally{pending.finish();}});
    }
    private static void notifyReview(Context context,long id,long messageId){
        NotificationManager nm=context.getSystemService(NotificationManager.class);if(nm==null)return;
        if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel("review","Transaction review",NotificationManager.IMPORTANCE_HIGH));
        Intent open=new Intent(context,MainActivity.class).putExtra("reviewId",id).putExtra("messageId",messageId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int requestId=(int)((id>0?id:-messageId)&0x7fffffff);
        PendingIntent pi=PendingIntent.getActivity(context,requestId,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,"review"):new Notification.Builder(context);
        nb.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("SpendMind · What was this for?")
          .setContentText("Tap to confirm the transaction category.").setContentIntent(pi).setAutoCancel(true)
          .setVisibility(Notification.VISIBILITY_PRIVATE).setPriority(Notification.PRIORITY_HIGH);
        if(Build.VERSION.SDK_INT<33||context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)nm.notify(requestId,nb.build());
    }
}
