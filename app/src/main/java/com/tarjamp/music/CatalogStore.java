package com.tarjamp.music;
import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import org.json.*;
final class CatalogStore {
    static AtomicFile file(Context c){return new AtomicFile(new File(c.getFilesDir(),"music-catalog-v1.json"));}
    static List<Track> load(Context c,String root,String uri){ArrayList<Track> result=new ArrayList<>();try{JSONObject db=new JSONObject(new String(file(c).readFully(),java.nio.charset.StandardCharsets.UTF_8));if(!root.equals(db.optString("root"))||!uri.equals(db.optString("uri")))return result;JSONArray a=db.getJSONArray("tracks");for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);result.add(new Track(j.getLong("id"),j.getLong("duration"),j.getLong("albumId"),j.getString("title"),j.getString("artist"),j.getString("album"),Uri.parse(j.getString("uri")),j.getString("folder")));}}catch(Exception e){result.clear();}return result;}
    static void save(Context c,String root,String uri,List<Track> tracks){AtomicFile f=file(c);FileOutputStream stream=null;try{JSONObject db=new JSONObject();db.put("root",root);db.put("uri",uri);JSONArray a=new JSONArray();for(Track t:tracks){JSONObject j=new JSONObject();j.put("id",t.id);j.put("duration",t.duration);j.put("albumId",t.albumId);j.put("title",t.title);j.put("artist",t.artist);j.put("album",t.album);j.put("uri",t.uri.toString());j.put("folder",t.folder);a.put(j);}db.put("tracks",a);stream=f.startWrite();stream.write(db.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));f.finishWrite(stream);}catch(Exception e){if(stream!=null)f.failWrite(stream);}}
}