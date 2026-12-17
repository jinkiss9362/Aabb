package com.marketmonitor.widget;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.util.Xml;
import android.widget.*;
import org.xmlpull.v1.XmlPullParser;
import org.json.*;
import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;

final class News {
static final String[] FEEDS={"https://www.yna.co.kr/rss/news.xml","https://www.yna.co.kr/rss/economy.xml","https://www.federalreserve.gov/feeds/press_monetary.xml"};
static final String[] SOURCES={"연합뉴스","연합뉴스","Fed"};
static final String FALLBACK="https://www.yna.co.kr/economy/index";
static final ExecutorService POOL=Executors.newFixedThreadPool(4), CONTROL=Executors.newSingleThreadExecutor();
static final long HOUR=3600000L;
static final String[] TOPICS={"연준","fomc","federal reserve","기준금리","금리","국채","물가","cpi","pce","고용","한국은행","통화량","환율","달러","유가","관세","무역","제재","전쟁","휴전","공습","미사일","금융위기","증시","코스피","나스닥","반도체","hbm","엔비디아","삼성전자","하이닉스","ai 투자","인공지능","데이터센터","한화에어로","한화오션","ls일렉트릭","ls electric","파라다이스","레인보우로보틱스","앤트로픽","anthropic","보스턴다이내믹스","방산","조선","신용위험","유상증자","자사주","대규모 수주"};
static final String[] EVENTS={"금리 인상","금리인상","금리 인하","금리인하","기준금리 동결","기준금리 인상","기준금리 인하","금리 동결","금리동결","전쟁 발발","공습","금융위기","디폴트","파산","거래 중단","거래중단","서킷브레이커","긴급","급락","폭락","급등","유상증자","fomc statement","monetary policy statement"};
static final class Item {
String title="",url="",source="";long time;int level;
JSONObject json() throws JSONException{return new JSONObject().put("title",title).put("url",url).put("source",source).put("time",time).put("level",level);}
static Item read(String s){try{JSONObject j=new JSONObject(s);Item a=new Item();a.title=j.getString("title");a.url=j.getString("url");a.source=j.getString("source");a.time=j.getLong("time");a.level=j.getInt("level");return a;}catch(Exception e){return null;}}
}
static final class Result {int success;final ArrayList<Item> items=new ArrayList<>();}
static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("news",Context.MODE_PRIVATE);}
static boolean enabled(Context c){return prefs(c).getBoolean("alerts",false);}
static void enable(Context c,boolean b){prefs(c).edit().putBoolean("alerts",b).apply();}
static boolean contains(String t,String[] words){for(String w:words)if(t.contains(w))return true;return false;}
static int classify(String title,String source){String t=title.toLowerCase(Locale.ROOT);boolean relevant=contains(t,TOPICS)||source.equals("Fed");if(!relevant)return 0;if(contains(t,EVENTS)&&(t.contains("속보")||t.contains("[긴급]")||t.contains("fomc statement")))return 3;if(t.contains("속보")||contains(t,EVENTS)||source.equals("Fed")||t.contains("실적")||t.contains("수주")||t.contains("발표"))return 2;return 1;}
static long date(String s){try{return ZonedDateTime.parse(s,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();}catch(Exception e){try{return OffsetDateTime.parse(s).toInstant().toEpochMilli();}catch(Exception e2){try{java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z",Locale.US);f.setLenient(false);return f.parse(s).getTime();}catch(Exception ignored){return 0;}}}}
static boolean valid(String url){try{Uri u=Uri.parse(url);String h=u.getHost();return "https".equalsIgnoreCase(u.getScheme())&&h!=null&&(h.equals("yna.co.kr")||h.endsWith(".yna.co.kr")||h.equals("federalreserve.gov")||h.endsWith(".federalreserve.gov"));}catch(Exception e){return false;}}
static List<Item> feed(int index)throws Exception {
String xml=Quotes.text(FEEDS[index]);XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);p.setInput(new StringReader(xml));ArrayList<Item> out=new ArrayList<>();Item item=null;boolean rss=false;long now=System.currentTimeMillis();
for(int event=p.getEventType();event!=XmlPullParser.END_DOCUMENT;event=p.next()){
if(event==XmlPullParser.START_TAG){String tag=p.getName();if("rss".equals(tag))rss=true;if("item".equals(tag)){item=new Item();item.source=SOURCES[index];}else if(item!=null){if("title".equals(tag))item.title=p.nextText().replaceAll("\\s+"," ").trim();else if("link".equals(tag))item.url=p.nextText().trim().replaceFirst("^http://","https://");else if("pubDate".equals(tag))item.time=date(p.nextText().trim());}}
else if(event==XmlPullParser.END_TAG&&"item".equals(p.getName())&&item!=null){item.level=classify(item.title,item.source);if(item.level>0&&!item.title.isEmpty()&&valid(item.url)&&item.time>now-24*HOUR&&item.time<=now+5*60000)out.add(item);item=null;}}
if(!rss)throw new IOException("not RSS");return out;
}
static Future<Result> start(){return CONTROL.submit(()->{Result r=new Result();List<Callable<List<Item>>> tasks=new ArrayList<>();for(int i=0;i<FEEDS.length;i++){final int n=i;tasks.add(()->feed(n));}for(Future<List<Item>> f:POOL.invokeAll(tasks,5,TimeUnit.SECONDS)){try{r.items.addAll(f.get());r.success++;}catch(Exception ignored){}}return r;});}
static Item select(List<Item> items){long now=System.currentTimeMillis();Item best=null;int max=-1;for(Item i:items){int score=(now-i.time<=2*HOUR?i.level:0);if(best==null||score>max||(score==max&&i.time>best.time)){best=i;max=score;}}return best;}
static void failed(Context c){prefs(c).edit().putString("health","뉴스 조회 실패").apply();}
static void save(Context c,Result r){if(r.success==0){failed(c);return;}android.content.SharedPreferences p=prefs(c);Item best=select(r.items);if(best!=null)try{p.edit().putString("item",best.json().toString()).apply();}catch(Exception ignored){}else if(r.success==FEEDS.length)p.edit().remove("item").apply();p.edit().putString("health","RSS "+r.success+"/"+FEEDS.length).apply();
Set<String> seen=new HashSet<>(p.getStringSet("seen",Collections.emptySet()));Set<String> next=new HashSet<>();long now=System.currentTimeMillis();boolean initialized=p.getBoolean("initialized",false);ArrayList<Item> alerts=new ArrayList<>();for(Item item:r.items){next.add(item.url);if(initialized&&item.level==3&&now-item.time<=HOUR&&!seen.contains(item.url))alerts.add(item);}if(seen.size()<400)next.addAll(seen);p.edit().putStringSet("seen",next).putBoolean("initialized",true).apply();if(enabled(c)&&!alerts.isEmpty()){Item latest=select(alerts);notify(c,latest);}}
static Item current(Context c){Item i=Item.read(prefs(c).getString("item",""));return i!=null&&System.currentTimeMillis()-i.time<=24*HOUR?i:null;}
static Intent intent(Context c){Item i=current(c);return new Intent(Intent.ACTION_VIEW,Uri.parse(i==null?FALLBACK:i.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);}
static String meta(Context c){Item i=current(c);String health=prefs(c).getString("health","미조회");if(i==null)return "투자 뉴스 · "+health;boolean recent=System.currentTimeMillis()-i.time<=2*HOUR;String level=recent?(i.level==3?"긴급 후보":i.level==2?"중요":"투자 뉴스"):"지난 뉴스";return level+" · "+i.source+" "+Quotes.stamp(i.time/1000)+" · "+health;}
static String title(Context c){Item i=current(c);return i==null?"최근 투자 뉴스 없음 · 터치하여 뉴스 보기":i.title;}
static int color(Context c){Item i=current(c);if(i==null||prefs(c).getString("health","").contains("실패")||System.currentTimeMillis()-i.time>2*HOUR)return 0xffa9bdd0;return i.level==3?0xffff6477:i.level==2?0xffffb36b:0xff62a8ff;}
static void render(Context c,RemoteViews v){v.setTextViewText(R.id.news_meta,meta(c));v.setTextColor(R.id.news_meta,color(c));v.setTextViewText(R.id.news_title,title(c));v.setOnClickPendingIntent(R.id.news_panel,PendingIntent.getActivity(c,98,intent(c),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));}
static void render(Context c,Activity a){TextView m=a.findViewById(R.id.news_meta);m.setText(meta(c));m.setTextColor(color(c));((TextView)a.findViewById(R.id.news_title)).setText(title(c));}
static void notify(Context c,Item i){if(i==null)return;NotificationManager m=c.getSystemService(NotificationManager.class);if(m==null||!m.areNotificationsEnabled())return;try{m.createNotificationChannel(new NotificationChannel("market_urgent","투자 긴급 뉴스 후보",NotificationManager.IMPORTANCE_HIGH));Intent target=new Intent(Intent.ACTION_VIEW,Uri.parse(i.url));PendingIntent p=PendingIntent.getActivity(c, i.url.hashCode(),target,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);m.notify(i.url.hashCode(),new Notification.Builder(c,"market_urgent").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("투자 긴급 뉴스 후보 · "+i.source).setContentText(i.title).setStyle(new Notification.BigTextStyle().bigText(i.title)).setContentIntent(p).setAutoCancel(true).build());}catch(SecurityException ignored){}}
}