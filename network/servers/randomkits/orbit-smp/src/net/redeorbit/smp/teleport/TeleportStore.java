package net.redeorbit.smp.teleport;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

final class TeleportStore implements AutoCloseable {
    record Home(String name,String world,double x,double y,double z,float yaw,float pitch){}
    private final ExecutorService db=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"OrbitSMP-Teleport-SQLite");t.setDaemon(true);return t;});
    private final Connection connection;
    TeleportStore(File file)throws SQLException{
        file.getParentFile().mkdirs();try{Class.forName("org.sqlite.JDBC");}catch(ClassNotFoundException e){throw new SQLException("SQLite JDBC ausente",e);}
        connection=DriverManager.getConnection("jdbc:sqlite:"+file.getAbsolutePath());
        try(Statement s=connection.createStatement()){
            s.execute("PRAGMA journal_mode=WAL");s.execute("PRAGMA foreign_keys=ON");s.execute("PRAGMA busy_timeout=5000");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS schema_version (module TEXT PRIMARY KEY, version INTEGER NOT NULL)");
            s.executeUpdate("INSERT OR IGNORE INTO schema_version(module,version) VALUES('teleport',1)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS homes(account_id TEXT NOT NULL, name TEXT NOT NULL, world TEXT NOT NULL, x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, yaw REAL NOT NULL, pitch REAL NOT NULL, updated_at INTEGER NOT NULL, PRIMARY KEY(account_id,name))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS preferences(account_id TEXT PRIMARY KEY, tpa_auto INTEGER NOT NULL DEFAULT 0)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS cooldowns(account_id TEXT NOT NULL, command TEXT NOT NULL, expires_at INTEGER NOT NULL, PRIMARY KEY(account_id,command))");
        }
        try(PreparedStatement p=connection.prepareStatement("SELECT version FROM schema_version WHERE module='teleport'");ResultSet r=p.executeQuery()){
            if(!r.next()||r.getInt(1)>1)throw new SQLException("Versão do banco de teletransportes não suportada");
        }
    }
    CompletableFuture<Integer> setHome(UUID id,Home home,int limit){return submit(()->{
        connection.setAutoCommit(false);try{
            boolean exists;try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM homes WHERE account_id=? AND name=?")){p.setString(1,id.toString());p.setString(2,home.name().toLowerCase(Locale.ROOT));try(ResultSet r=p.executeQuery()){exists=r.next();}}
            if(!exists){try(PreparedStatement p=connection.prepareStatement("SELECT COUNT(*) FROM homes WHERE account_id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){if(r.next()&&r.getInt(1)>=limit){connection.rollback();return 0;}}}}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO homes(account_id,name,world,x,y,z,yaw,pitch,updated_at) VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(account_id,name) DO UPDATE SET world=excluded.world,x=excluded.x,y=excluded.y,z=excluded.z,yaw=excluded.yaw,pitch=excluded.pitch,updated_at=excluded.updated_at")){
                p.setString(1,id.toString());p.setString(2,home.name().toLowerCase(Locale.ROOT));p.setString(3,home.world());p.setDouble(4,home.x());p.setDouble(5,home.y());p.setDouble(6,home.z());p.setFloat(7,home.yaw());p.setFloat(8,home.pitch());p.setLong(9,System.currentTimeMillis());p.executeUpdate();}
            connection.commit();return 1;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    CompletableFuture<Optional<Home>> home(UUID id,String name){return submit(()->{try(PreparedStatement p=connection.prepareStatement("SELECT name,world,x,y,z,yaw,pitch FROM homes WHERE account_id=? AND name=?")){p.setString(1,id.toString());p.setString(2,name.toLowerCase(Locale.ROOT));try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(new Home(r.getString(1),r.getString(2),r.getDouble(3),r.getDouble(4),r.getDouble(5),r.getFloat(6),r.getFloat(7))):Optional.empty();}}});}
    CompletableFuture<List<String>> homes(UUID id){return submit(()->{List<String> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT name FROM homes WHERE account_id=? ORDER BY name")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1));}}return out;});}
    CompletableFuture<Boolean> deleteHome(UUID id,String name){return submit(()->{try(PreparedStatement p=connection.prepareStatement("DELETE FROM homes WHERE account_id=? AND name=?")){p.setString(1,id.toString());p.setString(2,name.toLowerCase(Locale.ROOT));return p.executeUpdate()>0;}});}
    CompletableFuture<Boolean> tpaAuto(UUID id){return submit(()->{try(PreparedStatement p=connection.prepareStatement("SELECT tpa_auto FROM preferences WHERE account_id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){return r.next()&&r.getInt(1)!=0;}}});}
    CompletableFuture<Boolean> toggleTpaAuto(UUID id){return submit(()->{connection.setAutoCommit(false);try{boolean next;try(PreparedStatement p=connection.prepareStatement("SELECT tpa_auto FROM preferences WHERE account_id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){next=!(r.next()&&r.getInt(1)!=0);}}
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO preferences(account_id,tpa_auto) VALUES(?,?) ON CONFLICT(account_id) DO UPDATE SET tpa_auto=excluded.tpa_auto")){p.setString(1,id.toString());p.setInt(2,next?1:0);p.executeUpdate();}connection.commit();return next;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}});}
    CompletableFuture<Long> reserveCooldown(UUID id,String command,int seconds){final int cooldownSeconds=Math.max(0,seconds);return submit(()->{connection.setAutoCommit(false);try{long now=System.currentTimeMillis(),expiry=now;try(PreparedStatement p=connection.prepareStatement("SELECT expires_at FROM cooldowns WHERE account_id=? AND command=?")){p.setString(1,id.toString());p.setString(2,command);try(ResultSet r=p.executeQuery()){if(r.next())expiry=r.getLong(1);}}
        if(expiry>now){connection.rollback();return (expiry-now+999)/1000;}
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO cooldowns(account_id,command,expires_at) VALUES(?,?,?) ON CONFLICT(account_id,command) DO UPDATE SET expires_at=excluded.expires_at")){p.setString(1,id.toString());p.setString(2,command);p.setLong(3,now+cooldownSeconds*1000L);p.executeUpdate();}connection.commit();return 0L;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}});}
    private <T>CompletableFuture<T> submit(SqlTask<T> task){return CompletableFuture.supplyAsync(()->{try{return task.run();}catch(Exception e){throw new CompletionException(e);}},db);}
    @FunctionalInterface private interface SqlTask<T>{T run()throws Exception;}
    @Override public void close(){db.shutdown();try{if(!db.awaitTermination(3,TimeUnit.SECONDS))db.shutdownNow();}catch(InterruptedException e){Thread.currentThread().interrupt();db.shutdownNow();}try{connection.close();}catch(SQLException ignored){}}
}
