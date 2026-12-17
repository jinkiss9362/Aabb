package com.marketmonitor.widget;
import android.app.job.*;
import android.content.*;
import android.os.*;
public final class RefreshJob extends JobService {
private static final int ID=3103;
private JobParameters current;
static void ensure(Context c){JobScheduler s=c.getSystemService(JobScheduler.class);if(s==null)return;try{if(s.getPendingJob(ID)==null)s.schedule(new JobInfo.Builder(ID,new ComponentName(c,RefreshJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(15*60*1000L).build());}catch(RuntimeException e){android.util.Log.w("MarketMonitor","Job schedule failed",e);}}
static void cancel(Context c){JobScheduler s=c.getSystemService(JobScheduler.class);if(s!=null)s.cancel(ID);}
@Override public boolean onStartJob(JobParameters p){if(!MarketWidget.active(this)){cancel(this);return false;}current=p;Context c=getApplicationContext();Quotes.refresh(c,"자동",()->new Handler(Looper.getMainLooper()).post(()->{if(current==p){current=null;MarketWidget.draw(c);jobFinished(p,false);}}));return true;}
@Override public boolean onStopJob(JobParameters p){if(current==p)current=null;return true;}
}