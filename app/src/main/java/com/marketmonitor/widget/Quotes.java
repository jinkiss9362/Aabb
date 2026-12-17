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
static final String[] SYMBOLS={"FUT","^SOX","NQ=F","^TNX","DGS2","KRW=X","DX-Y.NYB","CL=F","BZ=F","^VIX","ES=F","KOSPI","KOSDAQ","^IXIC","YM=F","BAMLH0A0HYM2","T10Y2Y"};
static final String[] LINKS={"https://m.stock.naver.com/domestic/index/FUT/total","https://indexes.nasdaq.com/Index/Overview/SOX","https://finance.yahoo.com/quote/NQ%3DF/","https://finance.yahoo.com/quote/%5ETNX/","https://fred.stlouisfed.org/series/DGS2","https://finance.yahoo.com/quote/KRW%3DX/","https://finance.yahoo.com/quote/DX-Y.NYB/","https://finance.yahoo.com/quote/CL%3DF/","https://finance.yahoo.com/quote/BZ%3DF/","https://finance.yahoo.com/quote/%5EVIX/","https://finance.yahoo.com/quote/ES%3DF/","https://m.stock.naver.com/domestic/index/KOSPI/total","https://m.stock.naver.com/domestic/index/KOSDAQ/total","https://finance.yahoo.com/quote/%5EIXIC/","https://finance.yahoo.com/quote/YM%3DF/","https://fred.stlouisfed.org/series/BAMLH0A0HYM2","https://fred.stlouisfed.org/series/T10Y2Y"};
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
static String text(String url) throws Exception {return text(url,1800);}
static String text(String url,int timeout) throws Exception {HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();conn.setConnectTimeout(timeout);conn.setReadTimeout(timeout);conn.setRequestProperty("User-Agent","Mozilla/5.0 MarketMonitor/0.3.1");conn.setRequestProperty("Accept","application/json,text/csv,*/*");try{if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>1500000)throw new IOException("response too large");}return out.toString("UTF-8");}}finally{conn.disconnect();}}
static Quote naver(String code)throws Exception {
JSONObject j=new JSONObject(text("https://m.stock.naver.com/api/index/"+code+"/basic"));
double v=number(j.optString("closePrice")),c=number(j.optString("fluctuationsRatio"));
String direction=j.optJSONObject("compareToPreviousPrice")==null?"":j.optJSONObject("compareToPreviousPrice").optString("code");
if("5".equals(direction)||"4".equals(direction))c=-Math.abs(c);
String t=j.optString("localTradedAt",j.optString("localTradedTime","시각 미제공"));if(t.length()>16)t=t.substring(0,16).replace('T',' ');if(t.length()==16)t=t.substring(5);return checked(v,c,t,"Naver");
}
static Quote fred(String symbol,boolean bp)throws Exception {
String start=LocalDate.now(KST).minusDays(40).toString();
String csv=text("https://fred.stlouisfed.org/graph/fredgraph.csv?id="+symbol+"&cosd="+start);
double last=Double.NaN,prev=Double.NaN;String date="";
for(String line:csv.split("\\r?\\n")){String[] p=line.replace("\"","").split(",");if(p.length<2||!p[0].matches("\\d{4}-\\d{2}-\\d{2}"))continue;double v=number(p[1]);if(Double.isFinite(v)){prev=last;last=v;date=p[0];}}
if(!Double.isFinite(last)||LocalDate.parse(date).isBefore(LocalDate.now(KST).minusDays(10)))throw new IOException("FRED missing or stale");
return new Quote(last,Double.isFinite(prev)?(bp?(last-prev)*100:(last/prev-1)*100):Double.NaN,date,"FRED·일간",false);
}
static Quote dailyQuote(TreeMap<String,Double> rates,String source)throws IOException{
if(rates.isEmpty())throw new IOException("daily data missing");
Map.Entry<String,Double> last=rates.lastEntry(),prev=rates.lowerEntry(last.getKey());
LocalDate d=LocalDate.parse(last.getKey()); LocalDate now=LocalDate.now(KST);
if(d.isBefore(now.minusDays(10))||d.isAfter(now))throw new IOException("daily data stale");
return new Quote(last.getValue(),prev==null?Double.NaN:(last.getValue()-prev.getValue())*100,last.getKey(),source,false);
}
static Quote fredTable(String symbol)throws Exception {
String html=text("https://fred.stlouisfed.org/data/"+symbol,2700);
String plain=html.replaceAll("(?is)<script\\b[^>]*>.*?</script>|<style\\b[^>]*>.*?</style>"," ").replaceAll("(?s)<[^>]+>"," ").replace("&nbsp;"," ").replace("&#160;"," ").replace("&minus;","-");
java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\s+(-?\\d+(?:\\.\\d+)?)(?![\\d.-])").matcher(plain);
TreeMap<String,Double> rates=new TreeMap<>();
while(matcher.find()){double v=number(matcher.group(2));if(Double.isFinite(v)&&v>=0&&v<100)rates.put(matcher.group(1),v);}
return dailyQuote(rates,"FRED·일간");
}
static Quote treasury(int index)throws Exception{
LocalDate now=LocalDate.now(KST);
String month=DateTimeFormatter.ofPattern("yyyyMM").format(now);
String url="https://home.treasury.gov/resource-center/data-chart-center/interest-rates/pages/xml?data=daily_treasury_yield_curve&field_tdr_date_value";
String xml=text(url+(now.getDayOfMonth()<7?"="+now.getYear():"_month="+month),2700);
java.util.regex.Matcher m=java.util.regex.Pattern.compile("<m:properties(?:\\s[^>]*)?>(.*?)</m:properties>",java.util.regex.Pattern.DOTALL).matcher(xml);
TreeMap<String,Double> rates=new TreeMap<>();
while(m.find()){String row=m.group(1);java.util.regex.Matcher d=java.util.regex.Pattern.compile("<d:NEW_DATE[^>]*>(\\d{4}-\\d{2}-\\d{2})").matcher(row);java.util.regex.Matcher v2=java.util.regex.Pattern.compile("<d:BC_2YEAR[^>]*>([^<]+)").matcher(row);java.util.regex.Matcher v10=java.util.regex.Pattern.compile("<d:BC_10YEAR[^>]*>([^<]+)").matcher(row);if(d.find()&&v2.find()){double a=number(v2.group(1));double b=v10.find()?number(v10.group(1)):Double.NaN;double value=index==4?a:b-a;if(Double.isFinite(value)&&Double.isFinite(a)&&a>0&&(index==4||b>0))rates.put(d.group(1),value);}}
return dailyQuote(rates,"Treasury·일간");
}
static Quote yahoo(int i,String host)throws Exception {
String symbol=URLEncoder.encode(SYMBOLS[i],"UTF-8");JSONObject root=new JSONObject(text("https://"+host+".finance.yahoo.com/v8/finance/chart/"+symbol+"?range=1d&interval=5m"));JSONObject m=root.getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta");if(!SYMBOLS[i].equalsIgnoreCase(m.optString("symbol")))throw new IOException("symbol mismatch");double v=m.optDouble("regularMarketPrice",Double.NaN),p=m.optDouble("chartPreviousClose",m.optDouble("previousClose",Double.NaN));return checked(v,Double.isFinite(p)&&p!=0?(i==3?(v-p)*100:(v/p-1)*100):Double.NaN,stamp(m.optLong("regularMarketTime")),"Yahoo");
}
static Quote fetch(int i)throws Exception {
if(i==0||i==11||i==12)return naver(SYMBOLS[i]);
if(i==4||i==16){try{return treasury(i);}catch(Exception e){return fred(SYMBOLS[i],true);}}
if(i==15){try{return fred(SYMBOLS[i],true);}catch(Exception e){return fredTable(SYMBOLS[i]);}}
try{return yahoo(i,"query1");}catch(Exception e){try{return yahoo(i,"query2");}catch(Exception e2){if(i==5)return fred("DEXKOUS",false);if(i==3)return fred("DGS10",true);throw e2;}}
}
static double number(String s){try{return Double.parseDouble(s.replace(",","").replace("%","").replace("−","-").trim());}catch(Exception e){return Double.NaN;}}
static Quote checked(double v,double c,String t,String s)throws IOException{if(!Double.isFinite(v)||v<=0)throw new IOException("invalid quote");return new Quote(v,c,t,s,false);}
static void refresh(Context context,Runnable done){refresh(context,"앱",done);}
static synchronized void refresh(Context context,String mode,Runnable done){Context c=context.getApplicationContext();if(done!=null)callbacks.add(done);if(running)return;running=true;CONTROLLER.execute(()->{try{Future<News.Result> nf=News.start();List<Callable<Quote>> jobs=new ArrayList<>();for(int i=0;i<N;i++){final int index=i;jobs.add(()->fetch(index));}List<Future<Quote>> results=NETWORK.invokeAll(jobs,8,TimeUnit.SECONDS);SharedPreferences.Editor e=prefs(c).edit();int ok=0;for(int i=0;i<N;i++){Quote q;try{q=results.get(i).get();ok++;}catch(Exception ex){Quote old=cached(c,i);q=new Quote(old.value,old.change,old.time,old.source,true);}try{e.putString("q"+i,q.json().toString());}catch(JSONException ignored){}}e.putString("status",mode+" "+stamp(System.currentTimeMillis()/1000)+" KST · "+ok+"/"+N+" 성공");e.putLong("last_"+mode,System.currentTimeMillis());e.apply();try{News.save(c,nf.get(100,TimeUnit.MILLISECONDS));}catch(Exception ex){nf.cancel(true);News.failed(c);}}catch(InterruptedException ex){Thread.currentThread().interrupt();}finally{List<Runnable> pending;synchronized(Quotes.class){running=false;pending=new ArrayList<>(callbacks);callbacks.clear();}for(Runnable r:pending){try{r.run();}catch(Exception ignored){}}}});}
static String value(Quote q,int i){return Double.isFinite(q.value)?String.format(Locale.US,"%,.2f",q.value)+(i==3||i==4||i==15||i==16?"%":""):"—";}
static String change(Quote q,int i){return Double.isFinite(q.change)?String.format(Locale.US,"%+.2f%s",q.change,(i==3||i==4||i==15||i==16)?" bp":"%"):"—";}
static String detail(Quote q){return (q.failed?(Double.isFinite(q.value)?"이전값·실패 ":"조회 실패 "):"")+(q.source.isEmpty()?"":q.source+" ")+q.time;}
static int color(Quote q){return q.failed||!Double.isFinite(q.change)||q.change==0?0xffa9bdd0:q.change>0?0xffff6477:0xff62a8ff;}
static int valueColor(Quote q,int i){if(q.failed||!Double.isFinite(q.value))return 0xff91a8bc; if((i==3&&q.value>=5)||(i==9&&q.value>=30)||(i==15&&q.value>=5))return 0xffffb36b;return 0xfff1f5f9;}
}