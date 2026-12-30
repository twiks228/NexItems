package dev.nexitems;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

public final class Pack {
    private static ZipEntry entry(String path){
        var e=new ZipEntry(path);
        e.setTimeLocal(java.time.LocalDateTime.of(2020,1,1,0,0));
        return e;
    }
    private static void write(ZipOutputStream zip, String path, String content) throws IOException {
        zip.putNextEntry(entry(path));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    public static void build(Path folder, int format, List<String> ids) throws IOException {
        if (format < 46 || format > 1000) throw new IOException("Invalid pack-format");
        Path tmp = Files.createTempFile(folder, "pack-", ".tmp");
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
                String range = format >= 65 ? ",\"min_format\":["+format+",0],\"max_format\":["+format+",0]" : "";
                write(zip,"pack.mcmeta","{\"pack\":{\"description\":\"NexItems | Relics\",\"pack_format\":"+format+range+"}}");
                String root = "assets/nexitems/";
                var providers=new java.util.ArrayList<String>();
                int glyph=0xe510;
                for(String symbol:List.of("tide","ember","gale","dusk")){
                    if(ids.contains(symbol))providers.add("{\"type\":\"bitmap\",\"file\":\"nexitems:item/"+symbol+".png\",\"height\":9,\"ascent\":8,\"chars\":[\""+(char)glyph+"\"]}");
                    glyph++;
                }
                write(zip,"assets/minecraft/font/default.json","{\"providers\":["+String.join(",",providers)+"]}");
                for (String id : ids) {
                    if (!id.matches("[a-z0-9_]{1,48}")) throw new IOException("Invalid ID");
                    Path armor=folder.resolve("equipment/"+id+".png");
                    if(Files.isRegularFile(armor)){
                        var layer=ImageIO.read(armor.toFile());
                        if(layer==null||layer.getWidth()!=64||layer.getHeight()!=32)throw new IOException("64x32 equipment required: "+id);
                        write(zip,root+"equipment/"+id+".json","{\"layers\":{\"humanoid\":[{\"texture\":\"nexitems:"+id+"\"}]}}");
                        zip.putNextEntry(entry(root+"textures/entity/equipment/humanoid/"+id+".png"));
                        ImageIO.write(layer,"png",zip);
                        zip.closeEntry();
                    }
                    Path png = folder.resolve("textures/"+id+".png");
                    if (Files.size(png)>4194304) throw new IOException("Oversized PNG: "+id);
                    var image = ImageIO.read(png.toFile());
                    if (image==null || image.getWidth()!=image.getHeight() || image.getWidth()>1024)
                        throw new IOException("Expected square texture: "+id);
                    write(zip, root+"items/"+id+".json",
                        "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"nexitems:item/"+id+"\"}}");
                    Path custom=folder.resolve("models/"+id+".json");
                    String model="{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"nexitems:item/"+id+"\"}}";
                    if(Files.isRegularFile(custom)){
                        if(Files.size(custom)>2097152)throw new IOException("Model too large: "+id);
                        model=Files.readString(custom);
                        try {
                            var json=com.google.gson.JsonParser.parseString(model).getAsJsonObject();
                            if(!json.has("parent")&&!json.has("elements"))throw new IllegalArgumentException();
                        } catch(RuntimeException invalid){throw new IOException("Invalid Java item model: "+id,invalid);}
                    }
                    write(zip, root+"models/item/"+id+".json",model);
                    zip.putNextEntry(entry(root+"textures/item/"+id+".png"));
                    ImageIO.write(image,"png",zip);
                    zip.closeEntry();
                }
            }
            Files.move(tmp,folder.resolve("NexItems-"+format+".zip"),StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }

    public static void main(String[] args) throws IOException {
        build(Path.of(args[0]),Integer.parseInt(args[1]),Arrays.asList(args).subList(2,args.length));
    }
}
