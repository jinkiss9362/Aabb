package com.marketmonitor.widget;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.widget.*;
public final class MainActivity extends Activity {
private final Handler handler=new Handler(Looper.getMainLooper());
private boolean visible=false;
private final Runnable ticker=new Runnable(){public void run(){if(visible){refresh();handler.postDelayed(this,30000);}}};
@Override public void onCreate(Bundle state){super.onCreate(state);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);View dashboard=getLayoutInflater().inflate(R.layout.dashboard,scroll,false);scroll.addView(dashboard);setContentView(scroll);findViewById(R.id.refresh).setOnClickListener(v->refresh());findViewById(R.id.open_app).setOnClickListener(v->{AppWidgetManager m=AppWidgetManager.getInstance(this);if(m.isRequestPinAppWidgetSupported())m.requestPinAppWidget(new ComponentName(this,MarketWidget.class),null,null);else Toast.makeText(this,"홈 화면에서 위젯을 추가하세요.",Toast.LENGTH_SHORT).show();});findViewById(R.id.night).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://sonmul.co.kr/futures/KOSPI200_NIGHT")));}catch(Exception e){Toast.makeText(this,"브라우저를 열 수 없습니다.",Toast.LENGTH_SHORT).show();}});for(int i=0;i<Quotes.N;i++){final int index=i;findViewById(MarketWidget.CARD[i]).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Quotes.LINKS[index])));}catch(Exception e){Toast.makeText(this,"브라우저를 열 수 없습니다.",Toast.LENGTH_SHORT).show();}});}((TextView)findViewById(R.id.footer)).setText("제목: 홈 위젯 추가 · 주황: 위험 참고 · 시세 지연 가능");draw();}
@Override protected void onResume(){super.onResume();visible=true;handler.removeCallbacks(ticker);handler.post(ticker);}
@Override protected void onPause(){visible=false;handler.removeCallbacks(ticker);super.onPause();}
private void refresh(){((TextView)findViewById(R.id.status)).setText("시세 조회 중…");Quotes.refresh(this,()->{MarketWidget.draw(getApplicationContext());runOnUiThread(()->{if(!isDestroyed())draw();});});}
private void draw(){((TextView)findViewById(R.id.status)).setText(Quotes.prefs(this).getString("status","투자판단 모델 · 시세 미조회"));for(int i=0;i<Quotes.N;i++){Quotes.Quote q=Quotes.cached(this,i);((TextView)findViewById(MarketWidget.VALUE[i])).setText(Quotes.value(q,i));((TextView)findViewById(MarketWidget.VALUE[i])).setTextColor(Quotes.valueColor(q,i));TextView change=findViewById(MarketWidget.CHANGE[i]);change.setText(Quotes.change(q,i));change.setTextColor(Quotes.color(q));((TextView)findViewById(MarketWidget.TIME[i])).setText(Quotes.detail(q));}}
}