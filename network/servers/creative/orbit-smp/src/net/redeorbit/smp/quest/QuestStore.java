package net.redeorbit.smp.quest;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

/** SQLite persistence for assignments, objective progress, pending rewards, and history. */
final class QuestStore implements AutoCloseable {
    record Progress(String id,String name,String description,String category,String icon,long rewardCents,long rewardEthers,
                    boolean complete,int claimState,List<ObjectiveProgress> objectives) {}
    record ObjectiveProgress(String id,QuestCatalog.Type type,String target,long goal,long progress) {}
    private final ExecutorService db=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"OrbitQuests-SQLite");t.setDaemon(true);return t;});
    private final Connection connection;
    QuestStore(File file)throws SQLException{
        file.getParentFile().mkdirs();try{Class.forName("org.sqlite.JDBC");}catch(ClassNotFoundException e){throw new SQLException("SQLite JDBC ausente",e);}
        connection=DriverManager.getConnection("jdbc:sqlite:"+file.getAbsolutePath());try(Statement s=connection.createStatement()){
            s.execute("PRAGMA journal_mode=WAL");s.execute("PRAGMA foreign_keys=ON");s.execute("PRAGMA busy_timeout=5000");
            s.execute("CREATE TABLE IF NOT EXISTS quest_assignments(id TEXT PRIMARY KEY,account_id TEXT NOT NULL,period TEXT NOT NULL,period_key TEXT NOT NULL,mission_id TEXT NOT NULL,name TEXT NOT NULL,description TEXT NOT NULL,category TEXT NOT NULL,icon TEXT NOT NULL,reward INTEGER NOT NULL,logic TEXT NOT NULL,claim_state INTEGER NOT NULL DEFAULT 0,complete INTEGER NOT NULL DEFAULT 0,assigned_at INTEGER NOT NULL,completed_at INTEGER NOT NULL DEFAULT 0,claimed_at INTEGER NOT NULL DEFAULT 0,UNIQUE(account_id,period,period_key,mission_id))");
            boolean hasEthers=false;try(ResultSet r=s.executeQuery("PRAGMA table_info(quest_assignments)")){while(r.next())if(r.getString("name").equalsIgnoreCase("reward_ethers"))hasEthers=true;}if(!hasEthers)s.executeUpdate("ALTER TABLE quest_assignments ADD COLUMN reward_ethers INTEGER NOT NULL DEFAULT 0");
            s.execute("CREATE INDEX IF NOT EXISTS quest_player_period ON quest_assignments(account_id,period,period_key)");
            s.execute("CREATE TABLE IF NOT EXISTS quest_objectives(assignment_id TEXT NOT NULL,idx INTEGER NOT NULL,objective_id TEXT NOT NULL,type TEXT NOT NULL,target TEXT NOT NULL,goal INTEGER NOT NULL,progress INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(assignment_id,idx),FOREIGN KEY(assignment_id) REFERENCES quest_assignments(id) ON DELETE CASCADE)");
            s.execute("CREATE TABLE IF NOT EXISTS quest_objective_events(assignment_id TEXT NOT NULL,idx INTEGER NOT NULL,event_key TEXT NOT NULL,PRIMARY KEY(assignment_id,idx,event_key),FOREIGN KEY(assignment_id,idx) REFERENCES quest_objectives(assignment_id,idx) ON DELETE CASCADE)");
            s.execute("CREATE TABLE IF NOT EXISTS quest_player_history(account_id TEXT NOT NULL,period TEXT NOT NULL,mission_id TEXT NOT NULL,completed_at INTEGER NOT NULL,claimed_at INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(account_id,period,mission_id,completed_at))");
            s.execute("CREATE TABLE IF NOT EXISTS quest_placed_blocks(location TEXT PRIMARY KEY,placed_at INTEGER NOT NULL)");
        }
    }
    CompletableFuture<List<Progress>> assignments(UUID player,QuestCatalog.Period period,String key,int count,List<QuestCatalog.Definition> candidates){return submit(()->{
        String account=player.toString();List<Progress> rows=readAssignments(account,period,key);
        if(rows.isEmpty()){
            connection.setAutoCommit(false);try{
                Set<String> recent=new HashSet<>();try(PreparedStatement p=connection.prepareStatement("SELECT mission_id FROM quest_assignments WHERE account_id=? AND period=? ORDER BY assigned_at DESC LIMIT ?")){p.setString(1,account);p.setString(2,period.name());p.setInt(3,Math.max(8,count*3));try(ResultSet r=p.executeQuery()){while(r.next())recent.add(r.getString(1));}}
                List<QuestCatalog.Definition> pool=new ArrayList<>(candidates.stream().filter(QuestCatalog.Definition::enabled).toList());if(pool.isEmpty())throw new SQLException("Nenhuma missão ativa para "+period);
                long seed=Objects.hash(account,period.name(),key);Random random=new Random(seed);int n=Math.min(count,pool.size());
                for(int i=0;i<n;i++){List<QuestCatalog.Definition> preferred=pool.stream().filter(d->!recent.contains(d.id())).toList();List<QuestCatalog.Definition> source=preferred.isEmpty()?pool:preferred;QuestCatalog.Definition d=weighted(source,random);insertAssignment(account,key,d);pool.remove(d);recent.add(d.id());}
                connection.commit();
            }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
            rows=readAssignments(account,period,key);
        }
        return rows;
    });}
    private QuestCatalog.Definition weighted(List<QuestCatalog.Definition> pool,Random random){long total=pool.stream().mapToLong(QuestCatalog.Definition::weight).sum();long pick=(long)(random.nextDouble()*total);for(var d:pool){pick-=d.weight();if(pick<0)return d;}return pool.get(pool.size()-1);}
    private void insertAssignment(String account,String key,QuestCatalog.Definition d)throws SQLException{
        String id=UUID.nameUUIDFromBytes((account+"|"+d.period()+"|"+key+"|"+d.id()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO quest_assignments(id,account_id,period,period_key,mission_id,name,description,category,icon,reward,reward_ethers,logic,assigned_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)")){int i=1;p.setString(i++,id);p.setString(i++,account);p.setString(i++,d.period().name());p.setString(i++,key);p.setString(i++,d.id());p.setString(i++,d.name());p.setString(i++,d.description());p.setString(i++,d.category());p.setString(i++,d.icon().name());p.setLong(i++,d.rewardCents());p.setLong(i++,d.rewardEthers());p.setString(i++,d.logic());p.setLong(i,System.currentTimeMillis());p.executeUpdate();}
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO quest_objectives(assignment_id,idx,objective_id,type,target,goal) VALUES(?,?,?,?,?,?)")){int idx=0;for(var o:d.objectives()){p.setString(1,id);p.setInt(2,idx++);p.setString(3,o.id());p.setString(4,o.type().name());p.setString(5,o.target());p.setLong(6,o.amount());p.addBatch();}p.executeBatch();}
    }
    CompletableFuture<List<Progress>> pending(UUID player){return submit(()->readAssignments(player.toString(),null,null).stream().filter(p->p.complete()&&p.claimState()<2).toList());}
    CompletableFuture<List<Progress>> history(UUID player,int limit){return submit(()->{List<Progress> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,account_id,period,period_key FROM quest_assignments WHERE account_id=? AND complete=1 ORDER BY completed_at DESC LIMIT ?")){p.setString(1,player.toString());p.setInt(2,Math.clamp(limit,1,100));try(ResultSet r=p.executeQuery()){while(r.next()){Progress progress=readOne(r.getString(1));if(progress!=null)out.add(progress);}}}return List.copyOf(out);});}
    CompletableFuture<List<String>> progress(UUID player,QuestCatalog.Period period,String key,QuestCatalog.Type type,String actual,long delta,String eventKey){return submit(()->{
        if(delta<=0)return List.of();List<String> completed=new ArrayList<>();connection.setAutoCommit(false);try{
            try(PreparedStatement q=connection.prepareStatement("SELECT a.id,a.logic,a.complete,o.idx,o.target,o.goal,o.progress FROM quest_assignments a JOIN quest_objectives o ON o.assignment_id=a.id WHERE a.account_id=? AND a.period=? AND a.period_key=? AND a.claim_state=0 AND o.type=? AND o.progress<o.goal")){
                q.setString(1,player.toString());q.setString(2,period.name());q.setString(3,key);q.setString(4,type.name());try(ResultSet r=q.executeQuery()){
                    while(r.next()){String assignment=r.getString(1),logic=r.getString(2),target=r.getString(5);int idx=r.getInt(4);if(!matches(target,actual))continue;
                        if((target.equals("UNIQUE")||target.equals("COUNT")||target.equals("CAVE")||target.equals("FOREST")||target.equals("PLAINS")||target.equals("DESERT"))&&eventKey!=null){try(PreparedStatement ins=connection.prepareStatement("INSERT OR IGNORE INTO quest_objective_events(assignment_id,idx,event_key) VALUES(?,?,?)")){ins.setString(1,assignment);ins.setInt(2,idx);ins.setString(3,eventKey);if(ins.executeUpdate()==0)continue;}}
                        try(PreparedStatement up=connection.prepareStatement("UPDATE quest_objectives SET progress=MIN(goal,progress+?) WHERE assignment_id=? AND idx=?")){up.setLong(1,delta);up.setString(2,assignment);up.setInt(3,idx);up.executeUpdate();}if(updateCompletion(assignment,logic))completed.add(assignment);
                    }
                }
            }
            connection.commit();return List.copyOf(completed);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    CompletableFuture<Void> markPlaced(String location){return submit(()->{try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO quest_placed_blocks(location,placed_at) VALUES(?,?)")){p.setString(1,location);p.setLong(2,System.currentTimeMillis());p.executeUpdate();}return null;});}
    CompletableFuture<Boolean> wasPlaced(String location){return submit(()->{try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM quest_placed_blocks WHERE location=?")){p.setString(1,location);try(ResultSet r=p.executeQuery()){return r.next();}}});}
    CompletableFuture<Void> removePlaced(String location){return submit(()->{try(PreparedStatement p=connection.prepareStatement("DELETE FROM quest_placed_blocks WHERE location=?")){p.setString(1,location);p.executeUpdate();}return null;});}
    private boolean matches(String expected,String actual){if(expected.equals("ANY")||expected.equals("UNIQUE"))return true;if(expected.equals("MIN_10000"))return expected.equals(actual);if(expected.equals("ANY_FISH"))return Set.of("COD","SALMON","TROPICAL_FISH","PUFFERFISH").contains(actual);if(expected.equals("ANY_CROP"))return Set.of("WHEAT","CARROTS","POTATOES","BEETROOTS","PUMPKIN","MELON","SUGAR_CANE","SWEET_BERRY_BUSH","NETHER_WART").contains(actual);if(expected.equals("FLOWER"))return Set.of("POPPY","DANDELION","BLUE_ORCHID","ALLIUM","AZURE_BLUET","RED_TULIP","ORANGE_TULIP","WHITE_TULIP","PINK_TULIP","OXEYE_DAISY","CORNFLOWER","LILY_OF_THE_VALLEY","SUNFLOWER","LILAC","ROSE_BUSH","PEONY","TORCHFLOWER","PITCHER_PLANT").contains(actual);if(expected.equals("HOSTILE"))return HOSTILE.contains(actual);if(expected.equals("NETHER_HOSTILE"))return NETHER_HOSTILE.contains(actual);if(expected.equals("FOREST"))return actual.contains("FOREST")||actual.equals("BIRCH_FOREST")||actual.equals("DARK_FOREST");if(expected.equals("DESERT"))return actual.equals("DESERT");if(expected.equals("PLAINS"))return actual.contains("PLAINS");if(expected.equals("CAVE"))return Set.of("DRIPSTONE_CAVES","LUSH_CAVES","DEEP_DARK").contains(actual);return expected.equals(actual);}
    private static final Set<String> HOSTILE=Set.of("ZOMBIE","SKELETON","SPIDER","CREEPER","SLIME","DROWNED","PHANTOM","ENDERMAN","WITCH","BLAZE","GHAST","MAGMA_CUBE","PIGLIN_BRUTE","HOGLIN","ZOMBIFIED_PIGLIN","WITHER_SKELETON","VINDICATOR","PILLAGER","RAVAGER","GUARDIAN","ELDER_GUARDIAN","SHULKER","SILVERFISH","CAVE_SPIDER","STRAY","HUSK","BOGGED","BREEZE");
    private static final Set<String> NETHER_HOSTILE=Set.of("BLAZE","GHAST","MAGMA_CUBE","PIGLIN_BRUTE","HOGLIN","ZOMBIFIED_PIGLIN","WITHER_SKELETON");
    private boolean updateCompletion(String id,String logic)throws SQLException{int total=0,done=0;try(PreparedStatement p=connection.prepareStatement("SELECT COUNT(*),SUM(CASE WHEN progress>=goal THEN 1 ELSE 0 END) FROM quest_objectives WHERE assignment_id=?")){p.setString(1,id);try(ResultSet r=p.executeQuery()){r.next();total=r.getInt(1);done=r.getInt(2);}}boolean complete=logic.equals("OR")?done>0:total>0&&done==total;if(!complete)return false;try(PreparedStatement p=connection.prepareStatement("UPDATE quest_assignments SET complete=1,completed_at=? WHERE id=? AND complete=0")){p.setLong(1,System.currentTimeMillis());p.setString(2,id);return p.executeUpdate()>0;}}
    CompletableFuture<Progress> beginClaim(String assignment,UUID owner){return submit(()->{connection.setAutoCommit(false);try{try(PreparedStatement p=connection.prepareStatement("UPDATE quest_assignments SET claim_state=1 WHERE id=? AND account_id=? AND complete=1 AND claim_state<2")){p.setString(1,assignment);p.setString(2,owner.toString());if(p.executeUpdate()==0){connection.rollback();return null;}}Progress row=readOne(assignment);connection.commit();return row;}catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}});}
    CompletableFuture<Void> finishClaim(String assignment){return submit(()->{connection.setAutoCommit(false);try(PreparedStatement p=connection.prepareStatement("UPDATE quest_assignments SET claim_state=2,claimed_at=? WHERE id=? AND claim_state<2")){p.setLong(1,System.currentTimeMillis());p.setString(2,assignment);p.executeUpdate();}connection.commit();return null;});}
    private List<Progress> readAssignments(String account,QuestCatalog.Period period,String key)throws SQLException{String sql="SELECT id FROM quest_assignments WHERE account_id=?"+(period==null?" AND complete=1 AND claim_state<2":" AND period=? AND period_key=?")+" ORDER BY assigned_at";List<Progress> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement(sql)){p.setString(1,account);if(period!=null){p.setString(2,period.name());p.setString(3,key);}try(ResultSet r=p.executeQuery()){while(r.next()){Progress item=readOne(r.getString(1));if(item!=null)out.add(item);}}}return List.copyOf(out);}
    private Progress readOne(String id)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT name,description,category,icon,reward,reward_ethers,logic,complete,claim_state FROM quest_assignments WHERE id=?")){p.setString(1,id);try(ResultSet r=p.executeQuery()){if(!r.next())return null;List<ObjectiveProgress> objectives=new ArrayList<>();try(PreparedStatement q=connection.prepareStatement("SELECT objective_id,type,target,goal,progress FROM quest_objectives WHERE assignment_id=? ORDER BY idx")){q.setString(1,id);try(ResultSet o=q.executeQuery()){while(o.next())objectives.add(new ObjectiveProgress(o.getString(1),QuestCatalog.Type.valueOf(o.getString(2)),o.getString(3),o.getLong(4),o.getLong(5)));}}return new Progress(id,r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getLong(5),r.getLong(6),r.getInt(8)==1,r.getInt(9),List.copyOf(objectives));}}}
    private <T>CompletableFuture<T> submit(SqlTask<T> task){return CompletableFuture.supplyAsync(()->{try{return task.run();}catch(Exception e){throw new CompletionException(e);}},db);}
    @FunctionalInterface private interface SqlTask<T>{T run()throws Exception;}
    @Override public void close(){db.shutdown();try{if(!db.awaitTermination(3,TimeUnit.SECONDS))db.shutdownNow();}catch(InterruptedException e){Thread.currentThread().interrupt();db.shutdownNow();}try{connection.close();}catch(SQLException ignored){}}
}
