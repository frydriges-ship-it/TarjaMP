package com.tarjamp.music;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import java.util.*;

public class PlayerService extends Service {
    static final String TOGGLE="com.tarjamp.TOGGLE", NEXT="com.tarjamp.NEXT", PREV="com.tarjamp.PREV", STOP="com.tarjamp.STOP";
    static final int NOTICE=8;
    final LocalBinder binder=new LocalBinder();
    final ArrayList<Track> queue=new ArrayList<>();
    MediaPlayer player; android.media.audiofx.Equalizer equalizer; boolean eqEnabled; android.media.audiofx.BassBoost bass; android.media.audiofx.Virtualizer virtualizer; int bassStrength=0,virtualStrength=0,volume=100; float speed=1f; String audioDescription=""; boolean repeatAll=false; int restorePosition=0; long sleepUntil=0; final Handler handler=new Handler(Looper.getMainLooper()); final ArrayDeque<Integer> shuffleBag=new ArrayDeque<>(),history=new ArrayDeque<>(); MediaSession session; AudioManager audio; AudioFocusRequest focus;
    int index=-1; boolean ready=false, playWhenReady=false, foreground=false, resumeOnFocus=false, shuffle=false, repeat=false;
    Runnable listener; String error="";
    class LocalBinder extends Binder { PlayerService service(){ return PlayerService.this; } }
    @Override public IBinder onBind(Intent i){return binder;}
    @Override public void onCreate(){
        super.onCreate(); audio=getSystemService(AudioManager.class);
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{
            if(change==AudioManager.AUDIOFOCUS_GAIN){ if(player!=null&&ready)player.setVolume(volume/100f,volume/100f); if(resumeOnFocus){resumeOnFocus=false; resume();} }
            else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){if(player!=null&&ready)player.setVolume(.2f*volume/100f,.2f*volume/100f);}
            else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){resumeOnFocus=isPlaying();pauseInternal(false);}
            else if(change==AudioManager.AUDIOFOCUS_LOSS){resumeOnFocus=false;pauseInternal(true);}
        }).build();
        session=new MediaSession(this,"TarjaMP"); session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();} @Override public void onPause(){pause();} @Override public void onSkipToNext(){next();} @Override public void onSkipToPrevious(){previous();} @Override public void onSeekTo(long p){seek((int)p);} @Override public void onStop(){stopPlayback();}
        }); session.setActive(true);
        NotificationChannel ch=new NotificationChannel("playback","Воспроизведение",NotificationManager.IMPORTANCE_LOW); getSystemService(NotificationManager.class).createNotificationChannel(ch);
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,filter);
        android.content.SharedPreferences ap=getSharedPreferences("audio",0);bassStrength=ap.getInt("bass",0);virtualStrength=ap.getInt("virtual",0);volume=ap.getInt("volume",100);speed=ap.getFloat("speed",1f);restoreQueue();handler.postDelayed(persistTick,5000);
    }
    final BroadcastReceiver noisy=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){pause();}};
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null){String a=intent.getAction();if(TOGGLE.equals(a))toggle();else if(NEXT.equals(a))next();else if(PREV.equals(a))previous();else if(STOP.equals(a))stopPlayback();}
        return START_NOT_STICKY;
    }
    Track current(){return index>=0&&index<queue.size()?queue.get(index):null;}
    boolean isPlaying(){return ready&&player!=null&&player.isPlaying();}
    int position(){return ready&&player!=null?player.getCurrentPosition():0;}
    int duration(){return ready&&player!=null?player.getDuration():current()==null?0:(int)current().duration;}
    void setQueue(List<Track> list,int selected){queue.clear();queue.addAll(list);shuffleBag.clear();history.clear();open(selected);if(shuffle)refillShuffle();saveQueue();}
    void open(int i){openInternal(i,true,0);}
    void openInternal(int i,boolean autoplay,int position){
        if(i<0||i>=queue.size())return; releasePlayer(); index=i; ready=false; error=""; playWhenReady=autoplay;restorePosition=position;audioDescription="";
        MediaPlayer p=new MediaPlayer();player=p;
        try{
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());p.setDataSource(this,current().uri);
            p.setOnPreparedListener(mp->{if(player!=mp)return;ready=true;attachEq(mp);attachExtras(mp);if(restorePosition>0){mp.seekTo(Math.min(restorePosition,mp.getDuration()));restorePosition=0;}if(playWhenReady)resume();else publish();});
            p.setOnCompletionListener(mp->{if(player!=mp)return;if(repeat)open(index);else if(shuffle&&(!shuffleBag.isEmpty()||repeatAll)||!shuffle&&(index+1<queue.size()||repeatAll))next();else{playWhenReady=false;audio.abandonAudioFocusRequest(focus);publish();savePosition();}});
            p.setOnErrorListener((mp,w,e)->{if(player==mp){error="Не удалось воспроизвести файл";playWhenReady=false;releasePlayer();publish();}return true;});
            p.prepareAsync(); publish();savePosition();readDescription(current());
        }catch(Exception e){error="Не удалось открыть аудиофайл";playWhenReady=false;releasePlayer();publish();}
    }
    void toggle(){if(isPlaying()||playWhenReady&&!ready)pause();else resume();}
    void resume(){if(current()==null)return;if(player==null){open(index);return;}playWhenReady=true;if(!ready){publish();return;}if(!foreground){startForeground(NOTICE,notification(current()));foreground=true;}if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){error="Аудиофокус недоступен";playWhenReady=false;publish();return;}error="";player.setVolume(volume/100f,volume/100f);player.start();applySpeed();publish();}
    void pause(){resumeOnFocus=false;pauseInternal(true);}
    void pauseInternal(boolean abandon){playWhenReady=false;if(isPlaying())player.pause();if(abandon)audio.abandonAudioFocusRequest(focus);publish();savePosition();}
    void seek(int p){if(ready&&player!=null){player.seekTo(Math.max(0,Math.min(p,duration())));publish();savePosition();}}
    void refillShuffle(){shuffleBag.clear();ArrayList<Integer> a=new ArrayList<>();for(int i=0;i<queue.size();i++)if(i!=index)a.add(i);Collections.shuffle(a);shuffleBag.addAll(a);}
    void setShuffle(boolean on){shuffle=on;history.clear();if(on)refillShuffle();else shuffleBag.clear();savePosition();}
    void cycleRepeat(){if(!repeat&&!repeatAll)repeatAll=true;else if(repeatAll){repeatAll=false;repeat=true;}else repeat=false;savePosition();}
    void next(){if(queue.isEmpty())return;int n=(index+1)%queue.size();if(shuffle&&queue.size()>1){if(shuffleBag.isEmpty())refillShuffle();if(!shuffleBag.isEmpty())n=shuffleBag.removeFirst();history.push(index);}open(n);}
    void previous(){if(position()>3000){seek(0);return;}if(!queue.isEmpty()){int n=shuffle&&!history.isEmpty()?history.pop():(index-1+queue.size())%queue.size();open(n);}}
    void moveAt(int from,int to){if(from<0||from>=queue.size()||to<0||to>=queue.size())return;Track item=queue.remove(from);queue.add(to,item);if(index==from)index=to;else if(from<index&&to>=index)index--;else if(from>index&&to<=index)index++;history.clear();if(shuffle)refillShuffle();saveQueue();publish();}
    void removeAt(int i){if(i<0||i>=queue.size())return;if(i==index){if(queue.size()==1){stopPlayback();return;}boolean was=isPlaying();queue.remove(i);index=Math.min(i,queue.size()-1);openInternal(index,was,0);}else{queue.remove(i);if(i<index)index--;}history.clear();if(shuffle)refillShuffle();saveQueue();publish();}
    final Runnable persistTick=new Runnable(){public void run(){savePosition();handler.postDelayed(this,5000);}};
    final Runnable sleepAction=()->{sleepUntil=0;pause();};
    void sleep(int minutes){handler.removeCallbacks(sleepAction);sleepUntil=minutes>0?SystemClock.elapsedRealtime()+minutes*60000L:0;if(minutes>0)handler.postDelayed(sleepAction,minutes*60000L);}
    void savePosition(){if(index<0)return;getSharedPreferences("session",0).edit().putInt("index",index).putInt("position",ready?position():restorePosition).putBoolean("shuffle",shuffle).putBoolean("repeat",repeat).putBoolean("repeatAll",repeatAll).apply();}
    void saveQueue(){try{org.json.JSONArray a=new org.json.JSONArray();for(Track t:queue){org.json.JSONObject j=new org.json.JSONObject();j.put("id",t.id);j.put("duration",t.duration);j.put("albumId",t.albumId);j.put("title",t.title);j.put("artist",t.artist);j.put("album",t.album);j.put("folder",t.folder);j.put("uri",t.uri.toString());a.put(j);}getSharedPreferences("session",0).edit().putString("queue",a.toString()).apply();savePosition();}catch(Exception ignored){}}
    void restoreQueue(){android.content.SharedPreferences sp=getSharedPreferences("session",0);try{org.json.JSONArray a=new org.json.JSONArray(sp.getString("queue","[]"));for(int i=0;i<a.length();i++){org.json.JSONObject j=a.getJSONObject(i);queue.add(new Track(j.getLong("id"),j.getLong("duration"),j.getLong("albumId"),j.getString("title"),j.getString("artist"),j.getString("album"),android.net.Uri.parse(j.getString("uri")),j.getString("folder")));}shuffle=sp.getBoolean("shuffle",false);repeat=sp.getBoolean("repeat",false);repeatAll=sp.getBoolean("repeatAll",false);if(!queue.isEmpty()){int i=Math.max(0,Math.min(queue.size()-1,sp.getInt("index",0)));openInternal(i,false,sp.getInt("position",0));if(shuffle)refillShuffle();}}catch(Exception ignored){}}
    void attachExtras(MediaPlayer mp){try{bass=new android.media.audiofx.BassBoost(0,mp.getAudioSessionId());bass.setStrength((short)bassStrength);bass.setEnabled(bassStrength>0);}catch(Exception ignored){}try{virtualizer=new android.media.audiofx.Virtualizer(0,mp.getAudioSessionId());virtualizer.setStrength((short)virtualStrength);virtualizer.setEnabled(virtualStrength>0);}catch(Exception ignored){}mp.setVolume(volume/100f,volume/100f);}
    void setBass(int v){bassStrength=v;try{if(bass!=null){bass.setStrength((short)v);bass.setEnabled(v>0);}}catch(Exception ignored){}getSharedPreferences("audio",0).edit().putInt("bass",v).apply();}
    void setVirtual(int v){virtualStrength=v;try{if(virtualizer!=null){virtualizer.setStrength((short)v);virtualizer.setEnabled(v>0);}}catch(Exception ignored){}getSharedPreferences("audio",0).edit().putInt("virtual",v).apply();}
    void setVolume(int v){volume=v;if(player!=null&&ready)player.setVolume(v/100f,v/100f);getSharedPreferences("audio",0).edit().putInt("volume",v).apply();}
    void setSpeed(float v){speed=v;getSharedPreferences("audio",0).edit().putFloat("speed",v).apply();if(isPlaying())applySpeed();}
    void applySpeed(){if(player!=null&&ready)try{player.setPlaybackParams(new PlaybackParams().allowDefaults().setSpeed(speed).setPitch(1f));}catch(Exception ignored){}}
    void readDescription(Track t){if(t==null)return;new Thread(()->{MediaExtractor e=new MediaExtractor();String desc="";try{e.setDataSource(this,t.uri,null);for(int i=0;i<e.getTrackCount();i++){MediaFormat f=e.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){String type=mime.substring(6).replace("mpeg","MP3").replace("mp4a-latm","AAC").toUpperCase(Locale.ROOT);desc=type+(f.containsKey(MediaFormat.KEY_SAMPLE_RATE)?" · "+(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)/1000f)+" kHz":"");break;}}}catch(Exception ignored){}finally{e.release();}String result=desc;handler.post(()->{if(current()==t)audioDescription=result;});}).start();}
    
    void attachEq(MediaPlayer mp){try{equalizer=new android.media.audiofx.Equalizer(0,mp.getAudioSessionId());android.content.SharedPreferences a=getSharedPreferences("audio",0);eqEnabled=a.getBoolean("enabled",false);short[] r=equalizer.getBandLevelRange();for(short i=0;i<equalizer.getNumberOfBands();i++)equalizer.setBandLevel(i,(short)Math.max(r[0],Math.min(r[1],a.getInt("band"+i,0))));equalizer.setEnabled(eqEnabled);}catch(Exception e){if(equalizer!=null)try{equalizer.release();}catch(Exception ignored){}equalizer=null;}}
    void saveEq(){if(equalizer==null)return;try{android.content.SharedPreferences.Editor e=getSharedPreferences("audio",0).edit().putBoolean("enabled",equalizer.getEnabled());for(short i=0;i<equalizer.getNumberOfBands();i++)e.putInt("band"+i,equalizer.getBandLevel(i));e.apply();}catch(Exception ignored){}}
    void releasePlayer(){ready=false;if(bass!=null){try{bass.release();}catch(Exception ignored){}bass=null;}if(virtualizer!=null){try{virtualizer.release();}catch(Exception ignored){}virtualizer=null;}if(equalizer!=null){try{equalizer.release();}catch(Exception ignored){}equalizer=null;}if(player!=null){player.release();player=null;}}
    void stopPlayback(){releasePlayer();queue.clear();index=-1;getSharedPreferences("session",0).edit().clear().apply();playWhenReady=false;audio.abandonAudioFocusRequest(focus);publish();stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;stopSelf();}
    void publish(){
        Track t=current(); int state=isPlaying()?PlaybackState.STATE_PLAYING:playWhenReady&&!ready?PlaybackState.STATE_BUFFERING:t==null?PlaybackState.STATE_NONE:PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP).setState(state,position(),isPlaying()?speed:0).build());
        if(t!=null){session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t.title).putString(MediaMetadata.METADATA_KEY_ARTIST,t.artist).putString(MediaMetadata.METADATA_KEY_ALBUM,t.album).putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build());
            Notification n=notification(t);if(isPlaying()||playWhenReady&&!ready){startForeground(NOTICE,n);foreground=true;}else if(foreground){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;getSystemService(NotificationManager.class).notify(NOTICE,n);}else if(ready)getSystemService(NotificationManager.class).notify(NOTICE,n);
        }else{getSystemService(NotificationManager.class).cancel(NOTICE);session.setMetadata(null);}
        if(listener!=null)listener.run();
    }
    PendingIntent action(String a,int r){return PendingIntent.getService(this,r,new Intent(this,PlayerService.class).setAction(a),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    Notification notification(Track t){return new Notification.Builder(this,"playback").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(t.title).setContentText(t.artist).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,"Назад",action(PREV,1)).build()).addAction(new Notification.Action.Builder(isPlaying()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,isPlaying()?"Пауза":"Играть",action(TOGGLE,2)).build()).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,"Вперёд",action(NEXT,3)).build()).setDeleteIntent(action(STOP,4)).setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();}
    @Override public void onDestroy(){savePosition();handler.removeCallbacksAndMessages(null);listener=null;unregisterReceiver(noisy);releasePlayer();audio.abandonAudioFocusRequest(focus);session.release();super.onDestroy();}
}
