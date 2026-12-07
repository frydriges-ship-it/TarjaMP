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
    MediaPlayer player; android.media.audiofx.Equalizer equalizer; boolean eqEnabled; MediaSession session; AudioManager audio; AudioFocusRequest focus;
    int index=-1; boolean ready=false, playWhenReady=false, foreground=false, resumeOnFocus=false, shuffle=false, repeat=false;
    Runnable listener; String error="";
    class LocalBinder extends Binder { PlayerService service(){ return PlayerService.this; } }
    @Override public IBinder onBind(Intent i){return binder;}
    @Override public void onCreate(){
        super.onCreate(); audio=getSystemService(AudioManager.class);
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{
            if(change==AudioManager.AUDIOFOCUS_GAIN){ if(player!=null&&ready)player.setVolume(1,1); if(resumeOnFocus){resumeOnFocus=false; resume();} }
            else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){if(player!=null&&ready)player.setVolume(.2f,.2f);}
            else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){resumeOnFocus=isPlaying();pauseInternal(false);}
            else if(change==AudioManager.AUDIOFOCUS_LOSS){resumeOnFocus=false;pauseInternal(true);}
        }).build();
        session=new MediaSession(this,"TarjaMP"); session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();} @Override public void onPause(){pause();} @Override public void onSkipToNext(){next();} @Override public void onSkipToPrevious(){previous();} @Override public void onSeekTo(long p){seek((int)p);} @Override public void onStop(){stopPlayback();}
        }); session.setActive(true);
        NotificationChannel ch=new NotificationChannel("playback","Воспроизведение",NotificationManager.IMPORTANCE_LOW); getSystemService(NotificationManager.class).createNotificationChannel(ch);
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,filter);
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
    void setQueue(List<Track> list,int selected){queue.clear();queue.addAll(list);open(selected);}
    void open(int i){
        if(i<0||i>=queue.size())return; releasePlayer(); index=i; ready=false; error=""; playWhenReady=true;
        MediaPlayer p=new MediaPlayer();player=p;
        try{
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());p.setDataSource(this,current().uri);
            p.setOnPreparedListener(mp->{if(player!=mp)return;ready=true;attachEq(mp);if(playWhenReady)resume();else publish();});
            p.setOnCompletionListener(mp->{if(player!=mp)return;if(repeat)open(index);else if(shuffle||index+1<queue.size())next();else{playWhenReady=false;audio.abandonAudioFocusRequest(focus);publish();}});
            p.setOnErrorListener((mp,w,e)->{if(player==mp){error="Не удалось воспроизвести файл";playWhenReady=false;releasePlayer();publish();}return true;});
            p.prepareAsync(); publish();
        }catch(Exception e){error="Не удалось открыть аудиофайл";playWhenReady=false;releasePlayer();publish();}
    }
    void toggle(){if(isPlaying()||playWhenReady&&!ready)pause();else resume();}
    void resume(){if(current()==null)return;if(player==null){open(index);return;}playWhenReady=true;if(!ready){publish();return;}if(!foreground){startForeground(NOTICE,notification(current()));foreground=true;}if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){error="Аудиофокус недоступен";playWhenReady=false;publish();return;}error="";player.start();publish();}
    void pause(){resumeOnFocus=false;pauseInternal(true);}
    void pauseInternal(boolean abandon){playWhenReady=false;if(isPlaying())player.pause();if(abandon)audio.abandonAudioFocusRequest(focus);publish();}
    void seek(int p){if(ready&&player!=null){player.seekTo(Math.max(0,Math.min(p,duration())));publish();}}
    void next(){if(queue.isEmpty())return;int n=(index+1)%queue.size();if(shuffle&&queue.size()>1){n=new Random().nextInt(queue.size()-1);if(n>=index)n++;}open(n);}
    void previous(){if(position()>3000){seek(0);return;}if(!queue.isEmpty())open((index-1+queue.size())%queue.size());}
    void attachEq(MediaPlayer mp){try{equalizer=new android.media.audiofx.Equalizer(0,mp.getAudioSessionId());android.content.SharedPreferences a=getSharedPreferences("audio",0);eqEnabled=a.getBoolean("enabled",false);short[] r=equalizer.getBandLevelRange();for(short i=0;i<equalizer.getNumberOfBands();i++)equalizer.setBandLevel(i,(short)Math.max(r[0],Math.min(r[1],a.getInt("band"+i,0))));equalizer.setEnabled(eqEnabled);}catch(Exception e){if(equalizer!=null)try{equalizer.release();}catch(Exception ignored){}equalizer=null;}}
    void saveEq(){if(equalizer==null)return;try{android.content.SharedPreferences.Editor e=getSharedPreferences("audio",0).edit().putBoolean("enabled",equalizer.getEnabled());for(short i=0;i<equalizer.getNumberOfBands();i++)e.putInt("band"+i,equalizer.getBandLevel(i));e.apply();}catch(Exception ignored){}}
    void releasePlayer(){ready=false;if(equalizer!=null){try{equalizer.release();}catch(Exception ignored){}equalizer=null;}if(player!=null){player.release();player=null;}}
    void stopPlayback(){releasePlayer();queue.clear();index=-1;playWhenReady=false;audio.abandonAudioFocusRequest(focus);publish();stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;stopSelf();}
    void publish(){
        Track t=current(); int state=isPlaying()?PlaybackState.STATE_PLAYING:playWhenReady&&!ready?PlaybackState.STATE_BUFFERING:t==null?PlaybackState.STATE_NONE:PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP).setState(state,position(),isPlaying()?1:0).build());
        if(t!=null){session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t.title).putString(MediaMetadata.METADATA_KEY_ARTIST,t.artist).putString(MediaMetadata.METADATA_KEY_ALBUM,t.album).putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build());
            Notification n=notification(t);if(isPlaying()||playWhenReady&&!ready){startForeground(NOTICE,n);foreground=true;}else if(foreground){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;getSystemService(NotificationManager.class).notify(NOTICE,n);}else getSystemService(NotificationManager.class).notify(NOTICE,n);
        }else{getSystemService(NotificationManager.class).cancel(NOTICE);session.setMetadata(null);}
        if(listener!=null)listener.run();
    }
    PendingIntent action(String a,int r){return PendingIntent.getService(this,r,new Intent(this,PlayerService.class).setAction(a),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    Notification notification(Track t){return new Notification.Builder(this,"playback").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(t.title).setContentText(t.artist).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,"Назад",action(PREV,1)).build()).addAction(new Notification.Action.Builder(isPlaying()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,isPlaying()?"Пауза":"Играть",action(TOGGLE,2)).build()).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,"Вперёд",action(NEXT,3)).build()).setDeleteIntent(action(STOP,4)).setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();}
    @Override public void onDestroy(){listener=null;unregisterReceiver(noisy);releasePlayer();audio.abandonAudioFocusRequest(focus);session.release();super.onDestroy();}
}
