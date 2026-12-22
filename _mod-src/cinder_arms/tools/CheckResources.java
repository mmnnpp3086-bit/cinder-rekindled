import com.google.gson.*;import java.nio.file.*;import java.util.*;
/** Checks all JSON files and that every sound file is present and used. From _mod-src/cinder_arms: java -cp gson.jar tools/CheckResources.java */
public class CheckResources{public static void main(String[] a)throws Exception{Path r=Path.of("src/main/resources");
try(var s=Files.walk(r)){for(Path p:(Iterable<Path>)s.filter(x->x.toString().endsWith(".json")||x.toString().endsWith(".mcmeta"))::iterator){try{var rd=new com.google.gson.stream.JsonReader(Files.newBufferedReader(p));new Gson().getAdapter(JsonElement.class).fromJson(Files.readString(p));}catch(Exception e){System.out.println("BAD "+p+" "+e.getMessage());}}}
Path as=r.resolve("assets/cinder_arms");JsonObject o=JsonParser.parseString(Files.readString(as.resolve("sounds.json"))).getAsJsonObject();Set<String> used=new HashSet<>();
for(var e:o.entrySet())for(var x:e.getValue().getAsJsonObject().getAsJsonArray("sounds")){String n=x.isJsonObject()?x.getAsJsonObject().get("name").getAsString():x.getAsString();if(n.startsWith("cinder_arms:")){used.add(n.substring(12));if(!Files.exists(as.resolve("sounds/"+n.substring(12)+".ogg")))System.out.println("NOFILE "+n);}}
try(var s=Files.walk(as.resolve("sounds"))){s.filter(x->x.toString().endsWith(".ogg")).forEach(p->{String n=as.resolve("sounds").relativize(p).toString().replace('\\','/').replace(".ogg","");if(!used.contains(n))System.out.println("UNUSED "+n);});}
System.out.println("events "+o.size());}}
