package com.falso.bt;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Parcel;

/** Solo regresión: «am broadcast -n PAQUETE/com.falso.bt.Mando --ei fuente 10 | --es titulo X | --ei conecta 0». */
public class Mando extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (i.hasExtra("fuente")) app.ToolkitService.pon(i.getIntExtra("fuente", 0));
        if (i.hasExtra("titulo")) {
            App.titulo = i.getStringExtra("titulo");
            String p = c.getPackageName();
            if (p.equals("com.nforetek.bt")) App.avisa("com.nforetek.bt.aidl.INfCallbackAvrcp", 13, new App.Llena() { public void en(Parcel d) { d.writeLong(1); } });
            else if (p.equals("com.goodocom.gocsdkfinal")) com.goodocom.gocsdkfinal.btMusic.BtMusicService.cancion();
            else if (p.equals("com.car.service")) { app.RemoteService.todos("bt.id3Title", App.titulo); app.RemoteService.todos("bt.id3Artist", App.artista); }
            else if (p.equals("android.microntek.mtcser")) c.sendBroadcast(new Intent("com.microntek.bt.report").putExtra("music_info", App.titulo + "\n" + App.artista + "\n "));
        }
        if (i.hasExtra("conecta")) {
            final int on = i.getIntExtra("conecta", 0);
            String p = c.getPackageName();
            if (p.equals("com.nforetek.bt")) App.avisa("com.nforetek.bt.aidl.INfCallbackAvrcp", 2, new App.Llena() { public void en(Parcel d) {
                d.writeString("00:11:22:33:44:55"); d.writeInt(120); d.writeInt(on == 1 ? 140 : 110); } });
            else if (p.equals("com.goodocom.gocsdkfinal")) App.avisa("com.soling.autosdk.bt.music.IBTMusicListener", 5, new App.Llena() { public void en(Parcel d) { d.writeInt(on); } });
            else if (p.equals("com.car.service")) app.RemoteService.todos("bt.a2dpState", on == 1 ? 2 : 0);
            else if (p.equals("android.microntek.mtcser")) c.sendBroadcast(new Intent("com.microntek.bt.report").putExtra("connect_state", on).putExtra("connect_avstate", on).putExtra("phone_number", ""));
        }
    }
}
