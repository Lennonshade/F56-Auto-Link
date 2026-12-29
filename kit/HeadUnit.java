package uk.mirrorlab.autolink;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/** Phone-only diagnostic. Reuse the screen-size response, without a new request
 * to the car. Never retain the capability map or record a vehicle identifier. */
public final class HeadUnit {
 private static final Map<Object,String> entries=new WeakHashMap<>();
 private static String field(Map<?,?> m,String k){
   Object o=m.get(k);return o instanceof String?((String)o).trim().toUpperCase(Locale.ROOT):"";
 }
 static String summary(Map<?,?> caps){
   String v=field(caps,"hmi.version"),t=field(caps,"hmi.type");
   String w=field(caps,"hmi.display-width"),h=field(caps,"hmi.display-height");
   String unit="Family unconfirmed";
   if(v.matches("ENTRYEVO([_ .-].*)?"))unit="EntryEvo (EntryNav2)";
   else if(v.matches("NBT[ _-]?EVO([_ .-].*)?"))unit="NBT Evo";
   String display=t.matches("(MINI|BMW) ID[456789]")?t:"";
   if(w.matches("[1-9][0-9]{2,3}")&&h.matches("[1-9][0-9]{2,3}"))
     display+=(display.isEmpty()?"":"  ·  ")+w+" × "+h;
   return unit+(display.isEmpty()?"":"\n"+display);
 }
 public static synchronized void read(Object car,Map<?,?> caps){
   try{if(car!=null&&caps!=null)entries.put(car,summary(caps));}catch(RuntimeException ignored){}
 }
 static synchronized String forApp(Object car){
   String result=entries.get(car);
   return result==null?"Family unconfirmed":result;
 }
}
