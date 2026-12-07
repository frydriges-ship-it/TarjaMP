package com.tarjamp.music;

import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import java.util.*;

final class LibraryScanner {
    interface Progress {void update(int folders,List<Track> tracks);}
    static final class Result {final ArrayList<Track> tracks=new ArrayList<>();String message="";}
    static final class Directory {final String id,path;Directory(String i,String p){id=i;path=p;}}
    static final Set<String> EXT=new HashSet<>(Arrays.asList("mp3","flac","wav","wave","m4a","m4b","aac","ogg","oga","opus","wma","aiff","aif","alac","ape","wv","mp2","mpa","amr","ac3","eac3","dsf","dff","au","caf","mka","3ga","3gp","mid","midi"));
    static String normalize(String s){if(s==null)return "";s=s.replace('\\','/');while(s.length()>1&&s.endsWith("/"))s=s.substring(0,s.length()-1);if(s.equals("/sdcard")||s.startsWith("/sdcard/"))s="/storage/emulated/0"+s.substring(7);if(s.equals("/storage/self/primary")||s.startsWith("/storage/self/primary/"))s="/storage/emulated/0"+s.substring(21);if(s.startsWith("/mnt/media_rw/"))s="/storage/"+s.substring(14);return s;}
    static String rootPath(Context c,Uri tree,String id){if("com.android.externalstorage.documents".equals(tree.getAuthority())){String[] a=id.split(":",2);if(a.length==2){String volume=a[0].equalsIgnoreCase("primary")?Environment.getExternalStorageDirectory().getAbsolutePath():"/storage/"+a[0];return normalize(volume+(a[1].isEmpty()?"":"/"+a[1]));}}
        Uri doc=DocumentsContract.buildDocumentUriUsingTree(tree,id);String name="Музыка";try(Cursor cur=c.getContentResolver().query(doc,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){if(cur!=null&&cur.moveToFirst()&&cur.getString(0)!=null)name=cur.getString(0);}catch(Exception ignored){}return "/"+name.replace('/','_');
    }
    static boolean inside(String path,String root){String p=normalize(path).toLowerCase(Locale.ROOT),r=normalize(root).toLowerCase(Locale.ROOT);return r.isEmpty()||p.equals(r)||p.startsWith(r+"/");}
    static String safe(String a,String b){return a==null||a.trim().isEmpty()||a.equals("<unknown>")?b:a;}
    static String parent(String p){int i=p.lastIndexOf('/');return i>0?p.substring(0,i):"";}
    static String name(String p){int i=p.lastIndexOf('/');return i>=0?p.substring(i+1):p;}
    static String strip(String n){int i=n.lastIndexOf('.');return i>0?n.substring(0,i):n;}
    static boolean audio(String n,String mime){if(mime!=null&&mime.startsWith("audio/"))return true;int i=n.lastIndexOf('.');return i>=0&&EXT.contains(n.substring(i+1).toLowerCase(Locale.ROOT));}
    static String key(String p){return normalize(p).toLowerCase(Locale.ROOT);}
    static String column(Cursor c,String n){int i=c.getColumnIndex(n);return i>=0&&!c.isNull(i)?c.getString(i):null;}
    static long number(Cursor c,String n,long fallback){int i=c.getColumnIndex(n);return i>=0&&!c.isNull(i)?c.getLong(i):fallback;}
    static long stableId(String s){long h=0xcbf29ce484222325L;for(int i=0;i<s.length();i++){h^=s.charAt(i);h*=0x100000001b3L;}return -3-(h&0x3fffffffffffffffL);}
    static Result scan(Context c,String root,String uri,boolean indexed,Progress progress){
        Result r=new Result();HashMap<String,Track> index=new HashMap<>();
        if(indexed){try{readIndex(c,root,index);}catch(Exception e){if(uri.isEmpty())r.message="Не удалось прочитать системную медиатеку. Выбери папку напрямую.";}}
        if(Thread.currentThread().isInterrupted())return r;
        if(!index.isEmpty())progress.update(0,new ArrayList<>(index.values()));
        if(!uri.isEmpty()){try{walk(c,Uri.parse(uri),root,index,r,progress);}catch(SecurityException e){r.message="Доступ к папке утрачен. Выбери её заново.";}catch(Exception e){r.message="Не удалось полностью прочитать папку. Проверь доступ.";}
            if(r.tracks.isEmpty()&&!index.isEmpty()){r.tracks.addAll(index.values());r.message="Показана системная медиатека.";}else if(!index.isEmpty()){Set<Long> ids=new HashSet<>();for(Track t:r.tracks)ids.add(t.id);for(Track t:index.values())if(ids.add(t.id))r.tracks.add(t);}
        }else{r.tracks.addAll(index.values());if(r.tracks.isEmpty()&&r.message.isEmpty()&&!root.isEmpty())r.message="Выбранная папка не найдена в индексе. Выбери её заново для прямого сканирования.";}
        r.tracks.sort(Comparator.comparing(t->t.title,String.CASE_INSENSITIVE_ORDER));return r;
    }
    static void readIndex(Context c,String root,Map<String,Track> out){
        Set<String> volumes=Build.VERSION.SDK_INT>=29?MediaStore.getExternalVolumeNames(c):Collections.singleton("external");
        if(volumes.isEmpty())volumes=Collections.singleton("external");
        for(String volume:volumes){if(Thread.currentThread().isInterrupted())return;Uri base=MediaStore.Audio.Media.getContentUri(volume);String[] common={"_id","duration","album_id","title","artist","album","_display_name","_data"};String[] modern={"_id","duration","album_id","title","artist","album","_display_name","_data","relative_path"};Cursor cursor=null;
            try{cursor=c.getContentResolver().query(base,Build.VERSION.SDK_INT>=29?modern:common,null,null,null);}catch(Exception e){String[] fallback=Build.VERSION.SDK_INT>=29?new String[]{"_id","duration","album_id","title","artist","album","_display_name","relative_path"}:new String[]{"_id","duration","album_id","title","artist","album","_display_name"};cursor=c.getContentResolver().query(base,fallback,null,null,null);}
            try(Cursor cur=cursor){if(cur==null)continue;while(cur.moveToNext()&&!Thread.currentThread().isInterrupted()){long id=number(cur,"_id",-1);if(id<0)continue;String file=column(cur,"_display_name"),path=normalize(column(cur,"_data"));if(path.isEmpty()){String relative=column(cur,"relative_path");String prefix=volume.equals("external_primary")||volume.equals("external")?Environment.getExternalStorageDirectory().getAbsolutePath():"/storage/"+volume;path=normalize(prefix+"/"+(relative==null?"":relative)+safe(file,"audio-"+id));}String folder=parent(path);if(!inside(folder,root))continue;
                Uri item=ContentUris.withAppendedId(base,id);long stable=volume.equals("external_primary")||volume.equals("external")?id:stableId(item.toString());Track t=new Track(stable,number(cur,"duration",0),number(cur,"album_id",0),safe(column(cur,"title"),strip(name(path))),safe(column(cur,"artist"),"Неизвестный артист"),safe(column(cur,"album"),name(folder)),item,folder);out.put(key(path),t);}}
        }
    }
    static void walk(Context c,Uri tree,String root,Map<String,Track> index,Result r,Progress progress){
        ContentResolver resolver=c.getContentResolver();String rootId=DocumentsContract.getTreeDocumentId(tree);ArrayDeque<Directory> todo=new ArrayDeque<>();todo.add(new Directory(rootId,root));Set<String> visited=new HashSet<>();int folders=0;long last=0;
        String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};
        while(!todo.isEmpty()&&!Thread.currentThread().isInterrupted()){Directory dir=todo.removeFirst();if(!visited.add(dir.id))continue;folders++;Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir.id);
            try(Cursor cur=resolver.query(children,cols,null,null,null)){if(cur==null)continue;while(cur.moveToNext()&&!Thread.currentThread().isInterrupted()){
                String id=cur.getString(0),n=cur.getString(1),mime=cur.getString(2);if(id==null||n==null)continue;n=n.replace('/','_');
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)){todo.addLast(new Directory(id,normalize(dir.path+"/"+n)));continue;}if(!audio(n,mime))continue;
                Uri item=DocumentsContract.buildDocumentUriUsingTree(tree,id);String full=normalize(dir.path+"/"+n);Track old=index.get(key(full));if(old!=null){r.tracks.add(new Track(old.id,old.duration,old.albumId,old.title,old.artist,old.album,old.uri,dir.path));}else{r.tracks.add(metadata(c,item,dir.path,n));}
                long now=SystemClock.elapsedRealtime();if(now-last>800){last=now;progress.update(folders,r.tracks);}
            }}catch(SecurityException e){throw e;}catch(Exception e){r.message="Некоторые папки не удалось прочитать.";}
            long now=SystemClock.elapsedRealtime();if(now-last>800){last=now;progress.update(folders,r.tracks);}
        }progress.update(folders,r.tracks);
    }
    static Track metadata(Context c,Uri uri,String dir,String n){String title=strip(n),artist="Неизвестный артист",album=name(dir);long duration=0;MediaMetadataRetriever m=new MediaMetadataRetriever();try{m.setDataSource(c,uri);title=safe(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),title);artist=safe(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),artist);album=safe(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),album);String d=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);if(d!=null)duration=Long.parseLong(d);}catch(Exception ignored){}finally{try{m.release();}catch(Exception ignored){}}return new Track(stableId(uri.toString()),duration,0,title,artist,album,uri,dir);}
}