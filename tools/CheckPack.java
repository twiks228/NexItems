package dev.nexitems;
import org.bukkit.configuration.file.YamlConfiguration;
import java.nio.file.*;
import java.util.*;
import java.net.*;
import java.net.http.*;
import java.util.zip.*;

public class CheckPack {
    public static void main(String[] args) throws Exception {
        Path directory=Path.of(args[0]);
        var config=new YamlConfiguration();
        config.load(directory.resolve("config.yml").toFile());
        var ids=List.copyOf(config.getConfigurationSection("items").getKeys(false));
        int port;
        try(var socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=socket.getLocalPort();}
        config.set("http.port",port);
        var host=new PackHost();
        try {
            host.configure(config);
            var client=HttpClient.newHttpClient();
            String url="http://127.0.0.1:"+port;
            for(int version:List.of(46,104)){
                Pack.build(directory,version,ids);
                var path=directory.resolve("NexItems-"+version+".zip");
                var pack=PackHost.read(path);
                host.publish(pack);
                try(var zip=new ZipFile(path.toFile())){
                    for(var entry:Collections.list(zip.entries())){
                        try(var input=zip.getInputStream(entry)){
                            if(entry.getName().endsWith(".png")){
                                if(javax.imageio.ImageIO.read(input)==null)throw new AssertionError(entry);
                            }else com.google.gson.JsonParser.parseString(new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                        }
                    }
                    if(zip.size()!=ids.size()*3+4)throw new AssertionError(zip.size());
                }
                var response=client.send(HttpRequest.newBuilder(URI.create(url+"/nexitems.zip")).build(),HttpResponse.BodyHandlers.ofByteArray());
                if(response.statusCode()!=200||!Arrays.equals(response.body(),pack.bytes()))throw new AssertionError();
                System.out.println("OK "+version+" "+ids.size()+" models, SHA-1 "+pack.tag());
            }
            if(client.send(HttpRequest.newBuilder(URI.create(url+"/config.yml")).build(),HttpResponse.BodyHandlers.discarding()).statusCode()!=404)throw new AssertionError();
        }finally{host.close();}
    }
}
