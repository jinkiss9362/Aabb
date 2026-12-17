package com.marketmonitor.widget;
import android.content.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
final class Quotes {
static final String[] SYMBOLS={"FUT","^SOX","NQ=F","^TNX","DGS2","KRW=X","DX-Y.NYB","CL=F","BZ=F","^VIX","ES=F"};
static final String[] LINKS={"https://m.stock.naver.com/domestic/index/FUT/total","https://indexes.nasdaq.com/Index/Overview/SOX","https://finance.yahoo.com/quote/NQ%3DF/","https://finance.yahoo.com/quote/%5ETNX/","https://fred.stlouisfed.org/series/DGS2","https://finance.yahoo.com/quote/KRW%3DX/","https://finance.yahoo.com/quote/DX-Y.NYB/","https://finance.yahoo.com/quote/CL%3DF/","https://finance.yahoo.com/quote/BZ%3DF/","https://finance.yahoo.com/quote/%5EVIX/","https://finance.yahoo.com/quote/ES%3DF/"};
static final int N=SYMBOLS.length;
static final ExecutorService CONTROLLER=Executors.newSingleThreadExecutor(), NETWORK=Executors.newFixedThreadPool(N);
static final ZoneId KST=ZoneId.of("Asia/Seoul");
static boolean running=false;
static final ArrayList<Runnable> callbacks=new ArrayList<>();
static final class Quote {
final double value,change; final String time,source; final boolean failed;
Quote(double v,double c,String t,String s,boolean f){value=v;change=c;time=t;source=s;failed=f;}
JSONObject json() throws JSONException {JSONObject j=new JSONObject();if(Double.isFinite(value))j.put("v",value);if(Double.isFinite(change))j.put("c",change);j.put("t",time);j.put("s",source);j.put("f",failed);return j;}
static Quote from(String str){try{JSONObject j=new JSONObject(str);return new Quote(j.optDouble("v",Double.NaN),j.optDouble("c",Double.NaN),j.optString("t","시각 미제공"),j.optString("s",""),j.optBoolean("f"));}catch(Exception e){return new Quote(Double.NaN,Double.NaN,"미조회","",false);}}
}
static SharedPreferences prefs(Context c){return c.getSharedPreferences("quotes",Context.MODE_PRIVATE);}
static Quote cached(Context c,int i){return Quote.from(prefs(c).getString("q"+i,""));}
static String stamp(long seconds){if(seconds<=0)return "시각 미제공";return DateTimeFormatter.ofPattern("MM/dd HH:mm",Locale.KOREA).format(Instant.ofEpochSecond(seconds).atZone(KST));}
static String text(String url) throws Exception {HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();conn.setConnectTimeout(2800);conn.setReadTimeout(2800);conn.setRequestProperty("User-Agent","Mozilla/5.0 MarketMonitor/0.1");conn.setRequestProperty("Accept","application/json,text/csv,*/*");try{if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>1500000)throw new IOException("response too large");}return out.toString("UTF-8");}}finally{conn.disconnect();}}
static Quote fetch(int i) throws Exception {
if(i==0){JSONObject j=new JSONObject(text("https://m.stock.naver.com/api/index/FUT/basic"));double v=number(j.optString("closePrice")),c=number(j.optString("fluctuationsRatio"));String t=j.optString("localTradedAt",j.optString("localTradedTime","시각 미제공"));if(t.length()>16)t=t.substring(0,16).replace('T',' ');if(t.length()==16)t=t.substring(5);return checked(v,c,t,"Naver");}
if(i==4){String start=LocalDate.now(KST).minusDays(21).toString();String csv=text("https://fred.stlouisfed.org/graph/fredgraph.csv?id=DGS2&cosd="+start);double last=Double.NaN,prev=Double.NaN;String date="";for(String line:csv.split("\\r?\\n")){String[] p=line.split(",");if(p.length<2||!p[0].matches("\\d{4}-\\d{2}-\\d{2}"))continue;double v=number(p[1]);if(Double.isFinite(v)){prev=last;last=v;date=p[0];}}return checked(last,Double.isFinite(prev)?(last-prev)*100:Double.NaN,date,"FRED·일간");}
String symbol=URLEncoder.encode(SYMBOLS[i],"UTF-8");JSONObject root=new JSONObject(text("https://query1.finance.yahoo.com/v8/finance/chart/"+symbol+"?range=1d&interval=5m"));JSONObject m=root.getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta");if(!SYMBOLS[i].equalsIgnoreCase(m.optString("symbol")))throw new IOException("symbol mismatch");double v=m.optDouble("regularMarketPrice",Double.NaN),p=m.optDouble("chartPreviousClose",m.optDouble("previousClose",Double.NaN));return checked(v,Double.isFinite(p)&&p!=0?(i==3?(v-p)*100:(v/p-1)*100):Double.NaN,stamp(m.optLong("regularMarketTime")),"Yahoo");
}
static double number(String s){try{return Double.parseDouble(s.replace(",","").replace("%","").replace("−","-").trim());}catch(Exception e){return Double.NaN;}}
static Quote checked(double v,double c,String t,String s)throws IOException{if(!Double.isFinite(v)||v<=0)throw new IOException("invalid quote");return new Quote(v,c,t,s,false);}
static synchronized void refresh(Context context,Runnable done){Context c=context.getApplicationContext();if(done!=null)callbacks.add(done);if(running)return;running=true;CONTROLLER.execute(()->{try{List<Callable<Quote>> jobs=new ArrayList<>();for(int i=0;i<N;i++){final int index=i;jobs.add(()->fetch(index));}List<Future<Quote>> results=NETWORK.invokeAll(jobs,7,TimeUnit.SECONDS);SharedPreferences.Editor e=prefs(c).edit();int ok=0;for(int i=0;i<N;i++){Quote q;try{q=results.get(i).get();ok++;}catch(Exception ex){Quote old=cached(c,i);q=new Quote(old.value,old.change,old.time,old.source,true);}try{e.putString("q"+i,q.json().toString());}catch(JSONException ignored){}}e.putString("status","조회 "+stamp(System.currentTimeMillis()/1000)+" KST · "+ok+"/"+N+" 성공");e.apply();}catch(InterruptedException ex){Thread.currentThread().interrupt();}finally{List<Runnable> pending;synchronized(Quotes.class){running=false;pending=new ArrayList<>(callbacks);callbacks.clear();}for(Runnable r:pending){try{r.run();}catch(Exception ignored){}}}});}
static String value(Quote q,int i){return Double.isFinite(q.value)?String.format(Locale.US,"%,.2f",q.value)+(i==3||i==4?"%":""):"—";}
static String change(Quote q,int i){return Double.isFinite(q.change)?String.format(Locale.US,"%+.2f%s",q.change,(i==3||i==4)?" bp":"%"):"—";}
static String detail(Quote q){return (q.failed?(Double.isFinite(q.value)?"실패·이전값 ":"조회 실패 "):"")+(q.source.isEmpty()?"":q.source+" ")+q.time;}
static int color(Quote q){return q.failed||!Double.isFinite(q.change)||q.change==0?0xffa9bdd0:q.change>0?0xffff6477:0xff62a8ff;}
}