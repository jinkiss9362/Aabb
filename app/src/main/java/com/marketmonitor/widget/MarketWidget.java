package com.marketmonitor.widget;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.widget.RemoteViews;
public final class MarketWidget extends AppWidgetProvider {
static final String REFRESH="com.marketmonitor.widget.REFRESH";
static final int[] CARD={R.id.card0,R.id.card1,R.id.card2,R.id.card3,R.id.card4,R.id.card5,R.id.card6,R.id.card7,R.id.card8,R.id.card9,R.id.card10,R.id.card11,R.id.card12,R.id.card13,R.id.card14,R.id.card15,R.id.card16};
static final int[] VALUE={R.id.value0,R.id.value1,R.id.value2,R.id.value3,R.id.value4,R.id.value5,R.id.value6,R.id.value7,R.id.value8,R.id.value9,R.id.value10,R.id.value11,R.id.value12,R.id.value13,R.id.value14,R.id.value15,R.id.value16};
static final int[] CHANGE={R.id.change0,R.id.change1,R.id.change2,R.id.change3,R.id.change4,R.id.change5,R.id.change6,R.id.change7,R.id.change8,R.id.change9,R.id.change10,R.id.change11,R.id.change12,R.id.change13,R.id.change14,R.id.change15,R.id.change16};
static final int[] TIME={R.id.time0,R.id.time1,R.id.time2,R.id.time3,R.id.time4,R.id.time5,R.id.time6,R.id.time7,R.id.time8,R.id.time9,R.id.time10,R.id.time11,R.id.time12,R.id.time13,R.id.time14,R.id.time15,R.id.time16};
static boolean active(Context c){return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,MarketWidget.class)).length>0;}
static void draw(Context c){draw(c,false);}
static void draw(Context c,boolean busy){AppWidgetManager m=AppWidgetManager.getInstance(c);for(int id:m.getAppWidgetIds(new ComponentName(c,MarketWidget.class))){RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.dashboard);v.setTextViewText(R.id.status,busy?"시세 조회 중…":Quotes.prefs(c).getString("status","투자판단 모델 · 시세 미조회"));News.render(c,v);v.setOnClickPendingIntent(R.id.refresh,PendingIntent.getBroadcast(c,id,new Intent(c,MarketWidget.class).setAction(REFRESH),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));v.setOnClickPendingIntent(R.id.open_app,PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE));v.setOnClickPendingIntent(R.id.night,PendingIntent.getActivity(c,99,new Intent(Intent.ACTION_VIEW,Uri.parse("https://sonmul.co.kr/futures/KOSPI200_NIGHT")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));for(int i=0;i<Quotes.N;i++){Quotes.Quote q=Quotes.cached(c,i);v.setTextViewText(VALUE[i],Quotes.value(q,i));v.setTextColor(VALUE[i],Quotes.valueColor(q,i));v.setTextViewText(CHANGE[i],Quotes.change(q,i));v.setTextColor(CHANGE[i],Quotes.color(q));v.setTextViewText(TIME[i],Quotes.detail(q));v.setOnClickPendingIntent(CARD[i],PendingIntent.getActivity(c,100+i,new Intent(Intent.ACTION_VIEW,Uri.parse(Quotes.LINKS[i])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));}m.updateAppWidget(id,v);}}
@Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if(REFRESH.equals(i.getAction()))request(c,"수동");if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())&&active(c)){RefreshJob.ensure(c);request(c,"업데이트");}}
@Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle b){draw(c);}
@Override public void onEnabled(Context c){RefreshJob.ensure(c);}
@Override public void onDisabled(Context c){RefreshJob.cancel(c);}
@Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){RefreshJob.ensure(c);request(c,"위젯");}
private void request(Context c,String mode){Context app=c.getApplicationContext();PendingResult p=goAsync();draw(app,true);Quotes.refresh(app,mode,()->{try{draw(app);}finally{if(p!=null)p.finish();}});}
}