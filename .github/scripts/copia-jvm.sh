#!/usr/bin/env bash
# Copias de seguridad y mapas: restaurar con datos dañados y reemplazar archivos en una memoria donde renameTo no pisa al anterior.
# Después de assembleDebug. CLASES, SDK_JAR y CX_JSON sirven para correrlo sin Gradle.
set -eu
root=$(cd "${1:-.}" && pwd)
classes=${CLASES:-$root/app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes}
sdk=${SDK_JAR:-${ANDROID_HOME:-$HOME/android-sdk}/platforms/android-35/android.jar}
test -f "$sdk" && test -d "$classes" || exit 1
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
if [ -n "${CX_JSON:-}" ]; then cp "$CX_JSON" json.jar; else
 curl -fsSL https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar -o json.jar
fi
echo 'dfb7bae2f404cfe0b72b4d23944698cb716b7665171812a0a4d0f5926c0fac79  json.jar'|sha256sum -c -
cat > Context.java <<'JAVA'
package android.content;
public class Context {
 public SharedPreferences prefs;
 public java.io.File getFilesDir(){return new java.io.File(".");}
 public SharedPreferences getSharedPreferences(String name,int mode){return prefs;}
}
JAVA
cat > Base64.java <<'JAVA'
package android.util;
public class Base64 { public static byte[] decode(String s,int flags){return java.util.Base64.getDecoder().decode(s);} }
JAVA
cat > Restore.java <<'JAVA'
package com.stradaos.launcher;
import java.util.*;
import java.nio.file.*;
import android.content.*;
class Guard {static void log(String s){System.out.println("  log: "+s);}}
public class Restore {
 static Map<String,Object> store=new HashMap<>();
 static Object mock(Class<?> type){
  Map<String,Object> changes=new HashMap<>();
  return java.lang.reflect.Proxy.newProxyInstance(Restore.class.getClassLoader(),new Class[]{type},(proxy,m,args)->{
   String a=m.getName();
   if(a.equals("edit"))return mock(SharedPreferences.Editor.class);
   if(a.equals("getAll"))return new HashMap<>(store);
   if(a.startsWith("get"))return store.getOrDefault(args[0],args[1]);
   if(a.startsWith("put"))changes.put((String)args[0],args[1]);
   if(a.equals("remove"))changes.put((String)args[0],null);
   if(a.equals("commit")){changes.forEach((k,v)->{if(v==null)store.remove(k);else store.put(k,v);});if(rejectCommit){rejectCommit=false;return false;}return true;}
   return proxy;
  });
 }
 static boolean rejectCommit;
 static int failed;
 static void check(String name,String body,boolean valid){
  Context c=new Context();c.prefs=(SharedPreferences)mock(SharedPreferences.class);
  store.clear();store.put("lang","es");store.put("backup_auto",true);
  String msg=Backup.apply(c,"{\"app\":\"StradaOS\",\"format\":1,"+body+"}");
  boolean ok=valid ? msg==null&&"en".equals(store.get("lang")) : msg!=null&&"es".equals(store.get("lang"))&&store.size()==2;
  if(!ok)failed++;
  System.out.println((ok?"PASS ":"FAIL ")+name+" => "+msg+" "+store);
 }
 /** Restaura y compara lo que queda (sin contar setup_done). */
 static void result(String name,String body,Map<String,Object> want){
  Context c=new Context();c.prefs=(SharedPreferences)mock(SharedPreferences.class);
  store.clear();store.put("lang","es");store.put("backup_auto",true);store.put("size",3);store.put("only_here","x");
  String msg=Backup.apply(c,"{\"app\":\"StradaOS\",\"format\":1,"+body+"}");
  Map<String,Object> got=new TreeMap<>(store);got.remove("setup_done");got.remove("backup_auto");
  ok(name+" => "+msg+" "+got,msg==null&&got.equals(new TreeMap<>(want)));
 }
 static void ok(String name,boolean ok){if(!ok)failed++;System.out.println((ok?"PASS ":"FAIL ")+name);}
 static final String LANG="\"lang\":{\"t\":\"s\",\"v\":\"en\"}";

 /** Memoria USB donde renameTo falla si el destino ya existe; «broken»: además, ese archivo no se puede mover a dest. */
 static class Usb extends java.io.File {
  final boolean broken;
  Usb(String p,boolean broken){super(p);this.broken=broken;}
  public boolean renameTo(java.io.File to){return !to.exists()&&!broken&&super.renameTo(to);}
 }
 static String text(String p)throws Exception{return Files.exists(Paths.get(p))?Files.readString(Paths.get(p)):null;}
 static void files()throws Exception{
  Files.createDirectory(Paths.get("usb"));
  String d="usb/copia.json",n=d+".tmp",o=d+ReplaceFile.ASIDE,mine=d+".old";
  Files.writeString(Paths.get(d),"vieja");Files.writeString(Paths.get(n),"nueva");
  ok("normal storage replaces at once",ReplaceFile.replace(new java.io.File(n),new java.io.File(d))&&"nueva".equals(text(d))&&text(n)==null&&text(o)==null);
  Files.writeString(Paths.get(d),"vieja");Files.writeString(Paths.get(n),"nueva");
  ok("storage that never overwrites",ReplaceFile.replace(new Usb(n,false),new Usb(d,false))&&"nueva".equals(text(d))&&text(n)==null&&text(o)==null);
  Files.writeString(Paths.get(d),"vieja");Files.writeString(Paths.get(n),"nueva");Files.writeString(Paths.get(o),"sobra");
  ok("leftover set-aside file does not block it",ReplaceFile.replace(new Usb(n,false),new Usb(d,false))&&"nueva".equals(text(d))&&text(o)==null);
  Files.writeString(Paths.get(d),"vieja");Files.writeString(Paths.get(n),"nueva");
  ok("second attempt fails: the old one comes back",!ReplaceFile.replace(new Usb(n,true),new Usb(d,false))&&"vieja".equals(text(d))&&"nueva".equals(text(n))&&text(o)==null);
  ok("the old one cannot be moved: nothing changes",!ReplaceFile.replace(new Usb(n,false),new Usb(d,true))&&"vieja".equals(text(d))&&"nueva".equals(text(n))&&text(o)==null);
  Files.delete(Paths.get(d));Files.writeString(Paths.get(o),"apartada");
  ok("power cut halfway: the set-aside one is recovered",!ReplaceFile.replace(new Usb(n,true),new Usb(d,false))&&"apartada".equals(text(d))&&text(o)==null);
  Files.delete(Paths.get(d));Files.writeString(Paths.get(o),"apartada");Files.writeString(Paths.get("usb/otra.json"+ReplaceFile.ASIDE),"ajena");
  ReplaceFile.recover(new java.io.File("usb"),"copia",".json");
  ok("looking for backups recovers it too, and only backups","apartada".equals(text(d))&&text(o)==null&&text("usb/otra.json")==null);
  Files.writeString(Paths.get(o),"mas vieja");ReplaceFile.recover(new java.io.File("usb"),"copia",".json");
  ok("recovery never overwrites","apartada".equals(text(d)));Files.delete(Paths.get(o));
  Files.writeString(Paths.get("usb/m.map"+ReplaceFile.ASIDE),"no es un mapa");
  try{OfflineMap.open(new java.io.File("usb/m.map"));}catch(java.io.IOException expected){}
  ok("opening the map recovers it","no es un mapa".equals(text("usb/m.map")));
  Files.writeString(Paths.get(mine),"del usuario");
  ok("a .old file of the user is left alone",ReplaceFile.replace(new Usb(n,false),new Usb(d,false))&&"nueva".equals(text(d))&&"del usuario".equals(text(mine)));
  Files.writeString(Paths.get(n),"nueva");
  Files.delete(Paths.get(d));
  ok("no previous file",ReplaceFile.replace(new Usb(n,false),new Usb(d,false))&&"nueva".equals(text(d)));
 }
 public static void main(String[] args)throws Exception{
  String good="\"prefs\":{"+LANG+"}";
  files();
  check("valid restore",good,true);
  Map<String,Object> en=new HashMap<>();en.put("lang","en");en.put("size",3);
  result("wrong type is skipped, the rest is restored","\"prefs\":{"+LANG+",\"size\":{\"t\":\"s\",\"v\":\"big\"}}",en);
  result("value that is not a number","\"prefs\":{"+LANG+",\"size\":{\"t\":\"i\",\"v\":\"abc\"}}",en);
  result("no value at all","\"prefs\":{"+LANG+",\"size\":{\"t\":\"i\"}}",en);
  Map<String,Object> plain=new HashMap<>();plain.put("lang","en");
  result("entry that is not an object","\"prefs\":{"+LANG+",\"y\":1}",plain);
  result("unknown type","\"prefs\":{"+LANG+",\"y\":{\"t\":\"zz\",\"v\":1}}",plain);
  result("not a finite number","\"prefs\":{"+LANG+",\"y\":{\"t\":\"f\",\"v\":\"NaN\"}}",plain);
  result("licence record of another type","\"prefs\":{"+LANG+",\"lic_records\":{\"t\":\"b\",\"v\":true}}",plain);
  Map<String,Object> es=new HashMap<>();es.put("lang","es");es.put("size",5);
  result("wrong language type keeps the current one","\"prefs\":{\"lang\":{\"t\":\"b\",\"v\":true},\"size\":{\"t\":\"i\",\"v\":5}}",es);
  check("nothing usable is still rejected","\"prefs\":{\"x\":1}",false);
  check("invalid photo encoding",good+",\"photo\":\"***\"",false);
  Files.createDirectory(Paths.get("car_custom.png"));
  check("photo write fails",good+",\"photo\":\"YWJj\"",false);
  Files.delete(Paths.get("car_custom.png"));
  Files.writeString(Paths.get("iconos"),"no es carpeta");
  check("icon write fails",good+",\"icons\":{\"new.png\":\"YWJj\"}",false);
  Files.delete(Paths.get("iconos"));
  Path old=Paths.get("iconos","old.png");Files.createDirectories(old.getParent());Files.writeString(old,"keep");
  check("no usable icon keeps the current ones",good+",\"icons\":{\"../x.png\":\"YWJj\",\"b.png\":\"***\",\"c.png\":7,\""+"a".repeat(260)+".png\":\"YWJj\"}",true);
  ok("current icon still there",Files.exists(old));
  // 130 letras de dos bytes: 134 caracteres, 264 bytes
  check("icon name too long in bytes is skipped",good+",\"icons\":{\""+"ñ".repeat(130)+".png\":\"YWJj\",\"old.png\":\"a2VlcA==\"}",true);
  ok("the other icon is restored",Files.readString(old).equals("keep")&&Files.list(old.getParent()).count()==1);
  ok("name limits",AppIcons.validName("ñ".repeat(125)+".png")&&!AppIcons.validName("ñ".repeat(126)+".png")&&!AppIcons.validName("a/b.png"));
  Path photo=Paths.get("car_custom.png");Files.writeString(photo,"original");
  String assets=good+",\"icons\":{\"../bad.png\":\"YWJj\",\"new.png\":\"YWJj\"},\"photo\":\"YWJj\"";
  rejectCommit=true;
  check("commit failure",assets,false);
  ok("rollback",Files.exists(old)&&Files.readString(photo).equals("original")&&!Files.exists(Paths.get("iconos/new.png")));
  check("bad icon name is skipped, the good one is restored",assets,true);
  ok("asset swap",!Files.exists(old)&&Files.readString(photo).equals("abc")&&Files.readString(Paths.get("iconos/new.png")).equals("abc")&&!Files.exists(Paths.get("bad.png")));
  check("old format without images",good,true);
  ok("legacy restore keeps icons",Files.exists(Paths.get("iconos/new.png")));
  ok("no staging folder left",Files.list(Paths.get(".")).noneMatch(path->path.getFileName().toString().startsWith(".restore-")));
  if(failed>0)throw new AssertionError(failed+" checks failed");
 }
}
JAVA
javac -cp "$classes:json.jar:$sdk" -d . *.java
java -cp ".:$classes:json.jar:$sdk" com.stradaos.launcher.Restore
