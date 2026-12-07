package com.tarjamp.music;
import android.net.Uri;
final class Track {
    final long id, duration, albumId; final String title, artist, album; final Uri uri;
    Track(long id, long duration, long albumId, String title, String artist, String album, Uri uri) {
        this.id=id; this.duration=duration; this.albumId=albumId; this.title=title; this.artist=artist; this.album=album; this.uri=uri;
    }
}
