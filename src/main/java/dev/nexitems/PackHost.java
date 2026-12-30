package dev.nexitems;

import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

final class PackHost {
    record Bundle(byte[] bytes,byte[] hash,String tag){}
    private volatile Bundle bundle;
    private HttpServer server;
    private ThreadPoolExecutor pool;
    private String url;
    private boolean auto;
    static Bundle read(Path path) throws Exception {
        if(Files.size(path)>64L*1024*1024)throw new IOException("Pack larger than 64 MiB");
        byte[] bytes=Files.readAllBytes(path);
        byte[] hash=MessageDigest.getInstance("SHA-1").digest(bytes);
        return new Bundle(bytes,hash,HexFormat.of().formatHex(hash));
    }
    void configure(YamlConfiguration cfg) throws IOException {
        close();
        url=cfg.getString("http.public-url","").trim();
        auto=cfg.getBoolean("http.send-on-join");
        if(!cfg.getBoolean("http.enabled"))return;
        var address=new InetSocketAddress(cfg.getString("http.bind","127.0.0.1"),cfg.getInt("http.port",8163));
        server=HttpServer.create(address,8);
        pool=new ThreadPoolExecutor(1,3,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),new ThreadPoolExecutor.AbortPolicy());
        server.setExecutor(pool);
        String network=cfg.getString("http.allowed-ip-prefix","");
        server.createContext("/",exchange->{
            try(exchange){
                if(!network.isEmpty()&&!exchange.getRemoteAddress().getAddress().getHostAddress().startsWith(network)){exchange.sendResponseHeaders(403,-1);return;}
                Bundle current=bundle;
                if(!exchange.getRequestURI().getPath().equals("/nexitems.zip")||current==null){
                    exchange.sendResponseHeaders(404,-1);return;
                }
                boolean head=exchange.getRequestMethod().equals("HEAD");
                if(!head&&!exchange.getRequestMethod().equals("GET")){exchange.sendResponseHeaders(405,-1);return;}
                exchange.getResponseHeaders().set("Content-Type","application/zip");
                exchange.getResponseHeaders().set("Content-Length",Integer.toString(current.bytes.length));
                exchange.sendResponseHeaders(200,head?-1:current.bytes.length);
                if(!head)exchange.getResponseBody().write(current.bytes);
            }
        });
        server.start();
    }
    void publish(Bundle next){bundle=next;}
    boolean send(Player p,boolean join){
        if(bundle==null||url==null||url.isEmpty()||join&&!auto)return false;
        URI uri=URI.create(url);
        if(uri.getHost()==null||!Set.of("http","https").contains(uri.getScheme()))return false;
        if(Set.of("localhost","127.0.0.1","::1","[::1]").contains(uri.getHost())
            && (p.getAddress()==null||!p.getAddress().getAddress().isLoopbackAddress()))return false;
        p.addResourcePack(NexItems.PACK_ID,url,bundle.hash,p.getLocale().startsWith("ru")?"NexItems • текстуры предметов и мебели":"NexItems • item and furniture textures",false);
        return true;
    }
    void close(){
        if(server!=null)server.stop(0);
        if(pool!=null)pool.shutdownNow();
        server=null;pool=null;
    }
}

