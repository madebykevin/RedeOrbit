package net.redeorbit.admin;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class ResourcePackDelivery {
    private static final UUID PACK_ID=UUID.fromString("ec9a9bfd-96b8-4bcc-812d-69e3c183c2b9");
    /** Endereço público do HTTP deste backend; montado em start() com resource-pack-http-host e resource-pack-http-port. */
    private String baseUrl="http://26.28.234.184:25566";
    private static final String PACK_PROMPT="Aceite o pacote de recursos da Rede Orbit para ver a identidade visual. Recusar desconecta.";
    private static final UUID CLOUD_PACK_ID=UUID.fromString("3c8d5f65-761b-4ceb-9e12-862ae051c5a3");
    private static final List<String> DRAGON_PACKS=List.of("Igneo","Toxico","Glacial","Sombrio","Tempestuoso");
    private static final Component PROMPT=Component.text(
        "Aceite o pacote de recursos da Rede Orbit para ver a identidade visual. Recusar desconecta.",
        NamedTextColor.LIGHT_PURPLE
    );
    private final JavaPlugin plugin;
    private final Path packFile;
    private final Path cloudPackFile;
    private final Map<String,Path> dragonPackFiles;
    private HttpServer httpServer;
    private ExecutorService executor;
    private String sha1;
    private byte[] cloudSha1;
    private final Set<UUID> cloudPackActive=new HashSet<>();

    ResourcePackDelivery(JavaPlugin plugin){
        this.plugin=plugin;
        this.packFile=plugin.getDataFolder().getAbsoluteFile().toPath().getParent().getParent().resolve("resource-pack/RedeOrbit-Tags.zip");
        this.cloudPackFile=plugin.getDataFolder().getAbsoluteFile().toPath().getParent().getParent().resolve("resource-pack/Orbit-Cloudless.zip");
        Path resourcePacks=plugin.getDataFolder().getAbsoluteFile().toPath().getParent().getParent().resolve("resource-pack");
        java.util.Map<String,Path> dragonFiles=new java.util.LinkedHashMap<>();
        for(String name:DRAGON_PACKS)dragonFiles.put("/Orbit-Dragon-"+name+".zip",resourcePacks.resolve("Orbit-Dragon-"+name+".zip"));
        this.dragonPackFiles=java.util.Map.copyOf(dragonFiles);
    }

    void start(){
        try{
            int port=plugin.getConfig().getInt("resource-pack-http-port",25566);
            baseUrl="http://"+plugin.getConfig().getString("resource-pack-http-host","26.28.234.184")+":"+port;
            if(port<=0){plugin.getLogger().info("Servidor HTTP do pacote de recursos desativado pela configuracao.");return;}
            if(!Files.isRegularFile(packFile))throw new IOException("Arquivo não encontrado: "+packFile);
            sha1=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(packFile)));
            if(Files.isRegularFile(cloudPackFile))cloudSha1=MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(cloudPackFile));
            httpServer=HttpServer.create(new InetSocketAddress("0.0.0.0",port),0);
            httpServer.createContext("/RedeOrbit-Tags.zip",this::servePack);
            httpServer.createContext("/Orbit-Cloudless.zip",this::serveCloudPack);
            for(var entry:dragonPackFiles.entrySet()){
                String route=entry.getKey();Path file=entry.getValue();
                httpServer.createContext(route,exchange->serveFile(exchange,route,file));
                if(Files.isRegularFile(file))plugin.getLogger().info("Pacote de dragão disponível: "+baseUrl+route);
                else plugin.getLogger().warning("Pacote de dragão ausente; rota retornará 404: "+file);
            }
            executor=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"Orbit-ResourcePack-HTTP");t.setDaemon(true);return t;});
            httpServer.setExecutor(executor);
            httpServer.start();
            plugin.getLogger().info("Resource pack disponível em "+baseUrl+"/RedeOrbit-Tags.zip"+" (SHA-1 "+sha1+")");
        }catch(Exception ex){
            stop();
            plugin.getLogger().log(java.util.logging.Level.SEVERE,"Não foi possível iniciar o servidor HTTP do resource pack na porta configurada",ex);
        }
    }

    private void servePack(HttpExchange exchange)throws IOException{
        serveFile(exchange,"/RedeOrbit-Tags.zip",packFile);
    }

    private void serveCloudPack(HttpExchange exchange)throws IOException{
        serveFile(exchange,"/Orbit-Cloudless.zip",cloudPackFile);
    }

    private void serveFile(HttpExchange exchange,String route,Path file)throws IOException{
        if(!exchange.getRequestURI().getPath().equals(route)||!Files.isRegularFile(file)){
            exchange.sendResponseHeaders(404,-1);exchange.close();return;
        }
        String method=exchange.getRequestMethod();
        if(!method.equals("GET")&&!method.equals("HEAD")){
            exchange.getResponseHeaders().set("Allow","GET, HEAD");
            exchange.sendResponseHeaders(405,-1);exchange.close();return;
        }
        long size=Files.size(file);
        exchange.getResponseHeaders().set("Content-Type","application/zip");
        exchange.getResponseHeaders().set("Content-Length",Long.toString(size));
        exchange.getResponseHeaders().set("Cache-Control","no-cache");
        exchange.sendResponseHeaders(200,method.equals("HEAD")?-1:size);
        if(method.equals("GET"))try(InputStream input=Files.newInputStream(file);OutputStream output=exchange.getResponseBody()){input.transferTo(output);}
        else exchange.close();
    }

    void setClouds(Player player,boolean enabled){
        if(enabled){if(cloudPackActive.remove(player.getUniqueId()))player.removeResourcePack(CLOUD_PACK_ID);return;}
        if(cloudPackActive.contains(player.getUniqueId()))return;
        if(cloudSha1==null){plugin.getLogger().warning("Pacote Orbit-Cloudless.zip ausente; nuvens não podem ser ocultadas por mundo.");return;}
        try{player.addResourcePack(CLOUD_PACK_ID,baseUrl+"/Orbit-Cloudless.zip",cloudSha1,"Ocultar nuvens neste mundo",false);cloudPackActive.add(player.getUniqueId());}
        catch(IllegalArgumentException ex){plugin.getLogger().warning("Falha ao enviar pacote de nuvens para "+player.getName()+": "+ex.getMessage());}
    }

    void playerQuit(Player player){cloudPackActive.remove(player.getUniqueId());}

    void send(Player player){
        if(sha1==null){player.sendMessage(Component.text("Pacote indisponível. Avise a equipe.",NamedTextColor.RED));return;}
        try{player.addResourcePack(PACK_ID,baseUrl+"/RedeOrbit-Tags.zip",HexFormat.of().parseHex(sha1),PACK_PROMPT,true);}
        catch(IllegalArgumentException ex){plugin.getLogger().log(java.util.logging.Level.WARNING,"Falha ao enviar resource pack para "+player.getName(),ex);player.sendMessage(Component.text("Não foi possível solicitar o pacote. Tente novamente em instantes.",NamedTextColor.RED));}
    }

    void stop(){
        if(httpServer!=null){httpServer.stop(0);httpServer=null;}
        if(executor!=null){executor.shutdownNow();executor=null;}
    }
}
