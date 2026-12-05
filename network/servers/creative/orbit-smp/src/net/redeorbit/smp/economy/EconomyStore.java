package net.redeorbit.smp.economy;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

public final class EconomyStore implements EconomyService, AutoCloseable {
    private final ExecutorService db = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OrbitSMP-SQLite"); t.setDaemon(true); return t;
    });
    private final Connection connection;
    private final long startingBalance;

    public EconomyStore(File file, long startingBalance) throws SQLException {
        this.startingBalance = startingBalance;
        file.getParentFile().mkdirs();
        try { Class.forName("org.sqlite.JDBC"); }
        catch (ClassNotFoundException e) { throw new SQLException("SQLite JDBC ausente", e); }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=5000");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS schema_version (module TEXT PRIMARY KEY, version INTEGER NOT NULL)");
            s.executeUpdate("INSERT OR IGNORE INTO schema_version(module,version) VALUES('economy',2)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS accounts (id TEXT PRIMARY KEY, last_name TEXT NOT NULL, balance INTEGER NOT NULL, total_received INTEGER NOT NULL DEFAULT 0, total_spent INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, operation_id TEXT NOT NULL, account_id TEXT NOT NULL, delta INTEGER NOT NULL, type TEXT NOT NULL, other_name TEXT NOT NULL, created_at INTEGER NOT NULL, FOREIGN KEY(account_id) REFERENCES accounts(id))");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS transactions_account_time ON transactions(account_id, created_at DESC)");
        }
        try(PreparedStatement p=connection.prepareStatement("SELECT version FROM schema_version WHERE module='economy'");ResultSet r=p.executeQuery()){
            if(!r.next()||r.getInt(1)>2)throw new SQLException("Versão do banco de economia não suportada");
            int version=r.getInt(1);
            try(Statement s=connection.createStatement()){
                s.executeUpdate("CREATE TABLE IF NOT EXISTS market_orders(id TEXT PRIMARY KEY, account_id TEXT NOT NULL, kind TEXT NOT NULL, total INTEGER NOT NULL, status INTEGER NOT NULL, created_at INTEGER NOT NULL, FOREIGN KEY(account_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS market_order_items(order_id TEXT NOT NULL, material TEXT NOT NULL, amount INTEGER NOT NULL, PRIMARY KEY(order_id,material), FOREIGN KEY(order_id) REFERENCES market_orders(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS market_stock(product_id TEXT PRIMARY KEY, amount INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS auctions(id TEXT PRIMARY KEY,seller_id TEXT NOT NULL,seller_name TEXT NOT NULL,material TEXT NOT NULL,item_name TEXT NOT NULL,item_data BLOB NOT NULL,price INTEGER NOT NULL,expires_at INTEGER NOT NULL,status INTEGER NOT NULL,created_at INTEGER NOT NULL,FOREIGN KEY(seller_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS auctions_active ON auctions(status,expires_at,price)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS smp_mail(id TEXT PRIMARY KEY,account_id TEXT NOT NULL,reason TEXT NOT NULL,item_data BLOB NOT NULL,status INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL,FOREIGN KEY(account_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clans(id TEXT PRIMARY KEY,name TEXT NOT NULL COLLATE NOCASE UNIQUE,tag TEXT NOT NULL COLLATE NOCASE UNIQUE,leader_id TEXT NOT NULL,description TEXT NOT NULL DEFAULT '',bank INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_activity(id INTEGER PRIMARY KEY AUTOINCREMENT,clan_id TEXT NOT NULL,type TEXT NOT NULL,actor_name TEXT NOT NULL,target_name TEXT NOT NULL,detail TEXT NOT NULL,created_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS clan_activity_by_date ON clan_activity(clan_id,created_at)");
                ensureColumn(s,"clans","color","TEXT NOT NULL DEFAULT '#AA00AA'");
                ensureColumn(s,"clans","banner_data","BLOB");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_members(player_id TEXT PRIMARY KEY,clan_id TEXT NOT NULL,player_name TEXT NOT NULL,role TEXT NOT NULL,joined_at INTEGER NOT NULL,FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS clan_members_by_clan ON clan_members(clan_id,role)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_invites(target_id TEXT PRIMARY KEY,target_name TEXT NOT NULL,clan_id TEXT NOT NULL,inviter_name TEXT NOT NULL,expires_at INTEGER NOT NULL,FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_homes(clan_id TEXT PRIMARY KEY,world TEXT NOT NULL,x REAL NOT NULL,y REAL NOT NULL,z REAL NOT NULL,yaw REAL NOT NULL,pitch REAL NOT NULL,FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_transfers(clan_id TEXT PRIMARY KEY,target_id TEXT NOT NULL,leader_name TEXT NOT NULL,expires_at INTEGER NOT NULL,FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_relations(clan_a TEXT NOT NULL,clan_b TEXT NOT NULL,relation TEXT NOT NULL,status TEXT NOT NULL,requested_by TEXT NOT NULL,expires_at INTEGER NOT NULL,updated_at INTEGER NOT NULL,PRIMARY KEY(clan_a,clan_b),FOREIGN KEY(clan_a) REFERENCES clans(id) ON DELETE CASCADE,FOREIGN KEY(clan_b) REFERENCES clans(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS clan_role_permissions(clan_id TEXT NOT NULL,role TEXT NOT NULL,permission TEXT NOT NULL,allowed INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(clan_id,role,permission),FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS smp_player_stats(account_id TEXT PRIMARY KEY,player_name TEXT NOT NULL,souls INTEGER NOT NULL DEFAULT 0,kills INTEGER NOT NULL DEFAULT 0,deaths INTEGER NOT NULL DEFAULT 0,streak INTEGER NOT NULL DEFAULT 0,best_streak INTEGER NOT NULL DEFAULT 0,playtime_ms INTEGER NOT NULL DEFAULT 0)");
                boolean hasPlaytime=false;try(ResultSet columns=s.executeQuery("PRAGMA table_info(smp_player_stats)")){while(columns.next())if(columns.getString("name").equalsIgnoreCase("playtime_ms"))hasPlaytime=true;}if(!hasPlaytime)s.executeUpdate("ALTER TABLE smp_player_stats ADD COLUMN playtime_ms INTEGER NOT NULL DEFAULT 0");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS smp_play_sessions(account_id TEXT PRIMARY KEY,player_name TEXT NOT NULL,started_at INTEGER NOT NULL,FOREIGN KEY(account_id) REFERENCES smp_player_stats(account_id) ON DELETE CASCADE)");
                long recoveredAt=System.currentTimeMillis();s.executeUpdate("UPDATE smp_player_stats SET playtime_ms=playtime_ms+MAX(0,"+recoveredAt+"-COALESCE((SELECT started_at FROM smp_play_sessions WHERE smp_play_sessions.account_id=smp_player_stats.account_id),"+recoveredAt+")) WHERE account_id IN (SELECT account_id FROM smp_play_sessions)");s.executeUpdate("DELETE FROM smp_play_sessions");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS smp_death_events(id TEXT PRIMARY KEY,created_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS soul_kill_pairs(player_a TEXT NOT NULL,player_b TEXT NOT NULL,last_awarded INTEGER NOT NULL,PRIMARY KEY(player_a,player_b))");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS smp_player_stats_souls ON smp_player_stats(souls DESC)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS kit_cooldowns(account_id TEXT NOT NULL,kit_id TEXT NOT NULL,last_claimed INTEGER NOT NULL,PRIMARY KEY(account_id,kit_id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS kit_orders(id TEXT PRIMARY KEY,account_id TEXT NOT NULL,kit_id TEXT NOT NULL,created_at INTEGER NOT NULL,status INTEGER NOT NULL DEFAULT 0)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS kit_order_items(order_id TEXT NOT NULL,item_index INTEGER NOT NULL,item_data BLOB NOT NULL,PRIMARY KEY(order_id,item_index),FOREIGN KEY(order_id) REFERENCES kit_orders(id) ON DELETE CASCADE)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS smp_trade_commits(id TEXT PRIMARY KEY,created_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS smp_daily_claims(account_id TEXT NOT NULL,reward_key TEXT NOT NULL,last_claimed INTEGER NOT NULL,PRIMARY KEY(account_id,reward_key),FOREIGN KEY(account_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS quest_reward_claims(claim_id TEXT PRIMARY KEY,account_id TEXT NOT NULL,amount INTEGER NOT NULL,granted_at INTEGER NOT NULL,FOREIGN KEY(account_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS bounty_targets(target_id TEXT PRIMARY KEY,target_name TEXT NOT NULL,total_cents INTEGER NOT NULL DEFAULT 0,status INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL,updated_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS bounty_active_rank ON bounty_targets(status,total_cents DESC,updated_at DESC)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS bounty_contributions(id TEXT PRIMARY KEY,target_id TEXT NOT NULL,target_name TEXT NOT NULL,sponsor_id TEXT NOT NULL,sponsor_name TEXT NOT NULL,amount INTEGER NOT NULL,status INTEGER NOT NULL DEFAULT 0,source TEXT NOT NULL,created_at INTEGER NOT NULL,FOREIGN KEY(sponsor_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS bounty_contrib_owner ON bounty_contributions(sponsor_id,created_at DESC)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS bounty_contrib_target ON bounty_contributions(target_id,status,created_at DESC)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS bounty_claims(id TEXT PRIMARY KEY,target_id TEXT NOT NULL,target_name TEXT NOT NULL,hunter_id TEXT NOT NULL,hunter_name TEXT NOT NULL,amount INTEGER NOT NULL,status INTEGER NOT NULL,reason TEXT NOT NULL,created_at INTEGER NOT NULL,FOREIGN KEY(hunter_id) REFERENCES accounts(id))");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS bounty_claims_hunter ON bounty_claims(hunter_id,status,created_at DESC)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS bounty_pair_payouts(hunter_id TEXT NOT NULL,target_id TEXT NOT NULL,last_paid INTEGER NOT NULL,PRIMARY KEY(hunter_id,target_id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS bounty_sightings(id TEXT PRIMARY KEY,target_id TEXT NOT NULL,target_name TEXT NOT NULL,world TEXT NOT NULL,dimension TEXT NOT NULL,x INTEGER NOT NULL,z INTEGER NOT NULL,seen_at INTEGER NOT NULL,published_at INTEGER NOT NULL,expires_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS bounty_sightings_public ON bounty_sightings(published_at,expires_at DESC)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS bounty_audit(id INTEGER PRIMARY KEY AUTOINCREMENT,actor_id TEXT NOT NULL,actor_name TEXT NOT NULL,action TEXT NOT NULL,target_id TEXT NOT NULL,detail TEXT NOT NULL,created_at INTEGER NOT NULL)");
                if(version<2)s.executeUpdate("UPDATE schema_version SET version=2 WHERE module='economy'");
            }
        }
        seedClanRolePermissions();
    }

    private static final List<String> CLAN_ROLES=List.of("LEADER","COLEADER","OFFICER","MEMBER");
    private static final List<String> CLAN_PERMISSIONS=List.of("invite","kick","manage_roles","declare_ally","declare_enemy");
    private void seedClanRolePermissions()throws SQLException{List<String> ids=new ArrayList<>();try(Statement s=connection.createStatement();ResultSet r=s.executeQuery("SELECT id FROM clans")){while(r.next())ids.add(r.getString(1));}for(String id:ids)seedClanRolePermissions(UUID.fromString(id));}
    private void seedClanRolePermissions(UUID clan)throws SQLException{try(PreparedStatement p=connection.prepareStatement("INSERT OR IGNORE INTO clan_role_permissions(clan_id,role,permission,allowed) VALUES(?,?,?,?)")){for(String role:CLAN_ROLES)for(String permission:CLAN_PERMISSIONS){p.setString(1,clan.toString());p.setString(2,role);p.setString(3,permission);p.setInt(4,role.equals("LEADER")?1:0);p.addBatch();}p.executeBatch();}}
    private boolean clanPermission(ClanMember member,String permission)throws SQLException{if(member==null||!CLAN_PERMISSIONS.contains(permission))return false;try(PreparedStatement p=connection.prepareStatement("SELECT allowed FROM clan_role_permissions WHERE clan_id=? AND role=? AND permission=?")){p.setString(1,member.clanId().toString());p.setString(2,member.role());p.setString(3,permission);try(ResultSet r=p.executeQuery()){return r.next()&&r.getInt(1)==1;}}}

    private void ensureColumn(Statement statement,String table,String column,String definition)throws SQLException{boolean exists=false;try(ResultSet r=statement.executeQuery("PRAGMA table_info("+table+")")){while(r.next())if(column.equalsIgnoreCase(r.getString("name"))){exists=true;break;}}if(!exists)statement.executeUpdate("ALTER TABLE "+table+" ADD COLUMN "+column+" "+definition);}

    @Override public CompletableFuture<Long> balance(UUID id, String name) {
        return submit(() -> { ensureAccount(id, name); try (PreparedStatement p = connection.prepareStatement("SELECT balance FROM accounts WHERE id=?")) { p.setString(1,id.toString()); try (ResultSet r=p.executeQuery()) { return r.getLong(1); } } });
    }

    @Override public CompletableFuture<Boolean> transfer(UUID from, String fromName, UUID to, String toName, long cents) {
        return submit(() -> {
            if(cents<=0) throw new IllegalArgumentException("Valor de transferência deve ser positivo");
            if(from.equals(to)) throw new IllegalArgumentException("Não é possível transferir para a própria conta");
            connection.setAutoCommit(false);
            try {
                ensureAccount(from, fromName); ensureAccount(to, toName);
                long balance, senderSpent, recipientBalance, recipientReceived;
                try (PreparedStatement p=connection.prepareStatement("SELECT balance,total_spent FROM accounts WHERE id=?")) { p.setString(1,from.toString()); try(ResultSet r=p.executeQuery()){ balance=r.getLong(1);senderSpent=r.getLong(2); } }
                try (PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")) { p.setString(1,to.toString()); try(ResultSet r=p.executeQuery()){ recipientBalance=r.getLong(1);recipientReceived=r.getLong(2); } }
                if (balance < cents) { connection.rollback(); return false; }
                Math.addExact(recipientBalance,cents);Math.addExact(senderSpent,cents);Math.addExact(recipientReceived,cents);
                long now=System.currentTimeMillis(); String op=UUID.randomUUID().toString();
                try (PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance-?, total_spent=total_spent+? WHERE id=? AND balance>=?")) { p.setLong(1,cents); p.setLong(2,cents); p.setString(3,from.toString()); p.setLong(4,cents); if(p.executeUpdate()!=1) { connection.rollback(); return false; } }
                try (PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance+?, total_received=total_received+? WHERE id=?")) { p.setLong(1,cents); p.setLong(2,cents); p.setString(3,to.toString()); p.executeUpdate(); }
                addEntry(op,from,-cents,"TRANSFERÊNCIA",toName,now); addEntry(op,to,cents,"TRANSFERÊNCIA",fromName,now);
                connection.commit(); return true;
            } catch (Exception e) { connection.rollback(); throw e; }
            finally { connection.setAutoCommit(true); }
        });
    }

    @Override public CompletableFuture<Mutation> adjust(UUID id,String name,long delta,String reason) {
        return submit(() -> applyDelta(id,name,delta,reason));
    }

    @Override public CompletableFuture<Mutation> grantQuestRewardOnce(UUID id,String name,String claimId,long cents) {
        return submit(() -> {
            if(cents<0||claimId==null||claimId.isBlank())throw new IllegalArgumentException("Recompensa de missão inválida");
            connection.setAutoCommit(false);
            try {
                ensureAccount(id,name);
                try(PreparedStatement q=connection.prepareStatement("SELECT balance FROM accounts WHERE id=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){r.next();long balance=r.getLong(1);try(PreparedStatement exists=connection.prepareStatement("SELECT 1 FROM quest_reward_claims WHERE claim_id=?")){exists.setString(1,claimId);try(ResultSet e=exists.executeQuery()){if(e.next()){connection.commit();return new Mutation(false,balance);}}}}}
                long balance;try(PreparedStatement q=connection.prepareStatement("SELECT balance FROM accounts WHERE id=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){r.next();balance=r.getLong(1);}}
                long updated=Math.addExact(balance,cents);
                try(PreparedStatement q=connection.prepareStatement("UPDATE accounts SET balance=?,total_received=total_received+? WHERE id=?")){q.setLong(1,updated);q.setLong(2,cents);q.setString(3,id.toString());q.executeUpdate();}
                try(PreparedStatement q=connection.prepareStatement("INSERT INTO quest_reward_claims(claim_id,account_id,amount,granted_at) VALUES(?,?,?,?)")){q.setString(1,claimId);q.setString(2,id.toString());q.setLong(3,cents);q.setLong(4,System.currentTimeMillis());q.executeUpdate();}
                if(cents>0)addEntry(claimId,id,cents,"RECOMPENSA_MISSAO","OrbitQuests",System.currentTimeMillis());
                connection.commit();return new Mutation(true,updated);
            }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
        });
    }

    @Override public CompletableFuture<Long> setBalance(UUID id,String name,long cents,String reason) {
        return submit(() -> {
            if(cents<0) throw new IllegalArgumentException("Saldo não pode ser negativo");
            ensureAccount(id,name); long current;
            try(PreparedStatement p=connection.prepareStatement("SELECT balance FROM accounts WHERE id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){current=r.getLong(1);}}
            long delta=Math.subtractExact(cents,current);
            Mutation result=applyDelta(id,name,delta,reason);
            if(!result.applied()) throw new IllegalStateException("Ajuste de saldo recusado");
            return result.balance();
        });
    }

    private Mutation applyDelta(UUID id,String name,long delta,String reason) throws Exception {
        connection.setAutoCommit(false);
        try {
            ensureAccount(id,name); long current,receivedTotal,spentTotal;
            try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received,total_spent FROM accounts WHERE id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){current=r.getLong(1);receivedTotal=r.getLong(2);spentTotal=r.getLong(3);}}
            long updated=Math.addExact(current,delta);
            if(updated<0){connection.rollback();return new Mutation(false,current);}
            long received=delta>0?delta:0,spent=delta<0?Math.negateExact(delta):0;
            Math.addExact(receivedTotal,received);Math.addExact(spentTotal,spent);
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=?,total_received=total_received+?,total_spent=total_spent+? WHERE id=?")){p.setLong(1,updated);p.setLong(2,received);p.setLong(3,spent);p.setString(4,id.toString());p.executeUpdate();}
            if(delta!=0)addEntry(UUID.randomUUID().toString(),id,delta,"AJUSTE_ADMIN",reason,System.currentTimeMillis());
            connection.commit();return new Mutation(true,updated);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    }

    @Override public CompletableFuture<List<Entry>> history(UUID id, int limit) {
        return submit(() -> { List<Entry> out=new ArrayList<>(); try(PreparedStatement p=connection.prepareStatement("SELECT delta,type,other_name,created_at FROM transactions WHERE account_id=? ORDER BY id DESC LIMIT ?")){ p.setString(1,id.toString()); p.setInt(2,Math.max(1,Math.min(50,limit))); try(ResultSet r=p.executeQuery()){ while(r.next()) out.add(new Entry(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4))); } } return out; });
    }

    @Override public CompletableFuture<List<Entry>> activitiesSince(UUID id,long since){return submit(()->{List<Entry> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT delta,type,other_name,created_at FROM transactions WHERE account_id=? AND created_at>=? ORDER BY created_at,id")){p.setString(1,id.toString());p.setLong(2,since);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Entry(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4)));}}return out;});}

    @Override public CompletableFuture<List<Rank>> top(int limit,int offset) {
        return submit(() -> { List<Rank> out=new ArrayList<>(); try(PreparedStatement p=connection.prepareStatement("SELECT last_name,balance FROM accounts ORDER BY balance DESC, last_name COLLATE NOCASE LIMIT ? OFFSET ?")){ p.setInt(1,Math.max(1,Math.min(50,limit))); p.setInt(2,Math.max(0,offset)); try(ResultSet r=p.executeQuery()){ while(r.next()) out.add(new Rank(r.getString(1),r.getLong(2))); } } return out; });
    }

    @Override public CompletableFuture<Void> registerMarketStock(String productId,int initialStock){return submit(()->{
        if(initialStock < -1)throw new IllegalArgumentException("Estoque deve ser -1 (ilimitado) ou zero e maior");
        try(PreparedStatement p=connection.prepareStatement("INSERT OR IGNORE INTO market_stock(product_id,amount) VALUES(?,?)")){p.setString(1,productId);p.setInt(2,initialStock);p.executeUpdate();}return null;
    });}

    @Override public CompletableFuture<Boolean> setMarketStock(String productId,int stock){return submit(()->{
        if(stock < -1) return false;
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO market_stock(product_id,amount) VALUES(?,?) ON CONFLICT(product_id) DO UPDATE SET amount=excluded.amount")){p.setString(1,productId);p.setInt(2,stock);p.executeUpdate();return true;}
    });}

    @Override public CompletableFuture<PurchaseResult> beginMarketPurchase(UUID id,String name,String productId,String material,int amount,long total){
        return submit(()->{
            if(amount<=0||total<=0)throw new IllegalArgumentException("Compra deve ter quantidade e preço positivos");
            connection.setAutoCommit(false);
            try{
                ensureAccount(id,name);
                long balance,spent;
                try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_spent FROM accounts WHERE id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){balance=r.getLong(1);spent=r.getLong(2);}}
                if(balance<total){connection.rollback();return new PurchaseResult(null,"insufficient_funds");}
                Math.addExact(spent,total);
                int stock;
                try(PreparedStatement p=connection.prepareStatement("SELECT amount FROM market_stock WHERE product_id=?")){p.setString(1,productId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Estoque do produto não foi inicializado");stock=r.getInt(1);}}
                if(stock!=-1&&stock<amount){connection.rollback();return new PurchaseResult(null,"out_of_stock");}
                if(stock!=-1){try(PreparedStatement p=connection.prepareStatement("UPDATE market_stock SET amount=amount-? WHERE product_id=? AND amount>=?")){p.setInt(1,amount);p.setString(2,productId);p.setInt(3,amount);if(p.executeUpdate()!=1){connection.rollback();return new PurchaseResult(null,"out_of_stock");}}}
                try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance-?,total_spent=total_spent+? WHERE id=? AND balance>=?")){p.setLong(1,total);p.setLong(2,total);p.setString(3,id.toString());p.setLong(4,total);if(p.executeUpdate()!=1){connection.rollback();return new PurchaseResult(null,"insufficient_funds");}}
                UUID order=UUID.randomUUID();long now=System.currentTimeMillis();
                try(PreparedStatement p=connection.prepareStatement("INSERT INTO market_orders(id,account_id,kind,total,status,created_at) VALUES(?,?,'PURCHASE',?,0,?)")){p.setString(1,order.toString());p.setString(2,id.toString());p.setLong(3,total);p.setLong(4,now);p.executeUpdate();}
                try(PreparedStatement p=connection.prepareStatement("INSERT INTO market_order_items(order_id,material,amount) VALUES(?,?,?)")){p.setString(1,order.toString());p.setString(2,material);p.setInt(3,amount);p.executeUpdate();}
                addEntry(order.toString(),id,-total,"COMPRA_MERCADO",productId,now);connection.commit();return new PurchaseResult(order,null);
            }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
        });
    }

    @Override public CompletableFuture<UUID> beginMarketSale(UUID id,String name,long total,List<ItemLine> items){
        return submit(()->{
            if(total<=0||items.isEmpty()||items.stream().anyMatch(i->i.amount()<=0))throw new IllegalArgumentException("Venda inválida");
            connection.setAutoCommit(false);try{
                ensureAccount(id,name);UUID order=UUID.randomUUID();long now=System.currentTimeMillis();
                try(PreparedStatement p=connection.prepareStatement("INSERT INTO market_orders(id,account_id,kind,total,status,created_at) VALUES(?,?,'SALE',?,0,?)")){p.setString(1,order.toString());p.setString(2,id.toString());p.setLong(3,total);p.setLong(4,now);p.executeUpdate();}
                try(PreparedStatement p=connection.prepareStatement("INSERT INTO market_order_items(order_id,material,amount) VALUES(?,?,?)")){for(ItemLine item:items){p.setString(1,order.toString());p.setString(2,item.material());p.setInt(3,item.amount());p.addBatch();}p.executeBatch();}
                connection.commit();return order;
            }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
        });
    }

    @Override public CompletableFuture<Boolean> markMarketSaleRemoving(UUID orderId){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("UPDATE market_orders SET status=1 WHERE id=? AND kind='SALE' AND status IN (0,1)")){p.setString(1,orderId.toString());return p.executeUpdate()==1;}
    });}

    @Override public CompletableFuture<Boolean> completeMarketSale(UUID orderId){return submit(()->{
        connection.setAutoCommit(false);try{
            UUID accountId;long total;int status;String name;
            try(PreparedStatement p=connection.prepareStatement("SELECT o.account_id,o.total,o.status,a.last_name FROM market_orders o JOIN accounts a ON a.id=o.account_id WHERE o.id=? AND o.kind='SALE'")){p.setString(1,orderId.toString());try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return false;}accountId=UUID.fromString(r.getString(1));total=r.getLong(2);status=r.getInt(3);name=r.getString(4);}}
            if(status==2){connection.rollback();return true;}if(status!=1){connection.rollback();return false;}
            long balance,received;try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")){p.setString(1,accountId.toString());try(ResultSet r=p.executeQuery()){balance=r.getLong(1);received=r.getLong(2);}}
            Math.addExact(balance,total);Math.addExact(received,total);
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance+?,total_received=total_received+? WHERE id=?")){p.setLong(1,total);p.setLong(2,total);p.setString(3,accountId.toString());p.executeUpdate();}
            addEntry(orderId.toString(),accountId,total,"VENDA_MERCADO","Mercado",System.currentTimeMillis());
            try(PreparedStatement p=connection.prepareStatement("UPDATE market_orders SET status=2 WHERE id=? AND status=1")){p.setString(1,orderId.toString());p.executeUpdate();}
            connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<Boolean> completeMarketPurchase(UUID orderId){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("UPDATE market_orders SET status=2 WHERE id=? AND kind='PURCHASE' AND status=0")){p.setString(1,orderId.toString());int changed=p.executeUpdate();if(changed==1)return true;}
        try(PreparedStatement p=connection.prepareStatement("SELECT status FROM market_orders WHERE id=? AND kind='PURCHASE'")){p.setString(1,orderId.toString());try(ResultSet r=p.executeQuery()){return r.next()&&r.getInt(1)==2;}}
    });}

    @Override public CompletableFuture<Boolean> cancelPendingMarketSale(UUID orderId){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("UPDATE market_orders SET status=3 WHERE id=? AND kind='SALE' AND status=0")){p.setString(1,orderId.toString());return p.executeUpdate()==1;}
    });}

    @Override public CompletableFuture<List<MarketOrder>> pendingMarketOrders(UUID accountId){return submit(()->{
        List<MarketOrder> orders=new ArrayList<>();
        try(PreparedStatement p=connection.prepareStatement("SELECT id,kind,total,status FROM market_orders WHERE account_id=? AND status IN (0,1) ORDER BY created_at")){p.setString(1,accountId.toString());try(ResultSet r=p.executeQuery()){while(r.next()){UUID id=UUID.fromString(r.getString(1));orders.add(new MarketOrder(id,accountId,r.getString(2),r.getLong(3),r.getInt(4),readItems(id)));}}}
        return orders;
    });}

    @Override public CompletableFuture<Boolean> marketOrderPending(UUID orderId){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("SELECT status FROM market_orders WHERE id=?")){p.setString(1,orderId.toString());try(ResultSet r=p.executeQuery()){return r.next()&&(r.getInt(1)==0||r.getInt(1)==1);}}
    });}

    @Override public CompletableFuture<UUID> createAuction(UUID sellerId,String sellerName,String material,String itemName,byte[] itemData,long price,long expiresAt){return submit(()->{
        if(price<=0||expiresAt<=System.currentTimeMillis()||itemData==null||itemData.length==0)throw new IllegalArgumentException("Anúncio inválido");
        ensureAccount(sellerId,sellerName);UUID id=UUID.randomUUID();
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO auctions(id,seller_id,seller_name,material,item_name,item_data,price,expires_at,status,created_at) VALUES(?,?,?,?,?,?,?, ?,0,?)")){
            p.setString(1,id.toString());p.setString(2,sellerId.toString());p.setString(3,sellerName);p.setString(4,material);p.setString(5,itemName);p.setBytes(6,itemData);p.setLong(7,price);p.setLong(8,expiresAt);p.setLong(9,System.currentTimeMillis());p.executeUpdate();
        }return id;
    });}

    @Override public CompletableFuture<Boolean> activateAuction(UUID id){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("UPDATE auctions SET status=1 WHERE id=? AND status=0 AND expires_at>?")){p.setString(1,id.toString());p.setLong(2,System.currentTimeMillis());return p.executeUpdate()==1;}
    });}

    @Override public CompletableFuture<Boolean> abortPendingAuction(UUID seller,UUID id){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("UPDATE auctions SET status=3 WHERE id=? AND seller_id=? AND status=0")){p.setString(1,id.toString());p.setString(2,seller.toString());return p.executeUpdate()==1;}
    });}

    @Override public CompletableFuture<List<Auction>> pendingAuctions(UUID seller){return submit(()->{
        List<Auction> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,seller_id,seller_name,material,item_name,item_data,price,expires_at FROM auctions WHERE seller_id=? AND status=0")){p.setString(1,seller.toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(readAuction(r));}}return out;
    });}

    @Override public CompletableFuture<Boolean> cancelAuction(UUID sellerId,UUID id){return submit(()->{
        connection.setAutoCommit(false);try{
            Auction a=readAuction(id);if(a==null||!a.sellerId().equals(sellerId)){connection.rollback();return false;}
            try(PreparedStatement p=connection.prepareStatement("UPDATE auctions SET status=3 WHERE id=? AND seller_id=? AND status=1")){p.setString(1,id.toString());p.setString(2,sellerId.toString());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            insertMail(sellerId,"LEILAO_CANCELADO",a.itemData());connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<Boolean> buyAuction(UUID buyerId,String buyerName,UUID auctionId,long taxBasisPoints){return submit(()->{
        if(taxBasisPoints<0||taxBasisPoints>10000)throw new IllegalArgumentException("Taxa inválida");
        connection.setAutoCommit(false);try{
            ensureAccount(buyerId,buyerName);Auction a=readAuction(auctionId);
            if(a==null||a.expiresAt()<=System.currentTimeMillis()||a.sellerId().equals(buyerId)){connection.rollback();return false;}
            try(PreparedStatement p=connection.prepareStatement("UPDATE auctions SET status=2 WHERE id=? AND status=1 AND expires_at>?")){p.setString(1,auctionId.toString());p.setLong(2,System.currentTimeMillis());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            long total=a.price(),fee=Math.multiplyExact(total,taxBasisPoints)/10000,paid=Math.subtractExact(total,fee);
            long buyerBalance,buyerSpent,sellerBalance,sellerReceived;
            try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_spent FROM accounts WHERE id=?")){p.setString(1,buyerId.toString());try(ResultSet r=p.executeQuery()){buyerBalance=r.getLong(1);buyerSpent=r.getLong(2);}}
            if(buyerBalance<total){connection.rollback();return false;}
            try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")){p.setString(1,a.sellerId().toString());try(ResultSet r=p.executeQuery()){sellerBalance=r.getLong(1);sellerReceived=r.getLong(2);}}
            Math.addExact(sellerBalance,paid);Math.addExact(sellerReceived,paid);Math.addExact(buyerSpent,total);
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance-?,total_spent=total_spent+? WHERE id=? AND balance>=?")){p.setLong(1,total);p.setLong(2,total);p.setString(3,buyerId.toString());p.setLong(4,total);if(p.executeUpdate()!=1){connection.rollback();return false;}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance+?,total_received=total_received+? WHERE id=?")){p.setLong(1,paid);p.setLong(2,paid);p.setString(3,a.sellerId().toString());p.executeUpdate();}
            insertMail(buyerId,"LEILAO_COMPRA",a.itemData());String op=auctionId.toString();long now=System.currentTimeMillis();
            addEntry(op,buyerId,-total,"COMPRA_LEILAO",a.itemName(),now);if(paid>0)addEntry(op,a.sellerId(),paid,"VENDA_LEILAO",buyerName,now);
            connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<Boolean> buyAuctionFromClan(UUID buyerId,String buyerName,UUID auctionId,long taxBasisPoints){return submit(()->{
        if(taxBasisPoints<0||taxBasisPoints>10000)throw new IllegalArgumentException("Taxa inválida");
        connection.setAutoCommit(false);try{
            ensureAccount(buyerId,buyerName);ClanMember clan=clanRow(buyerId);if(clan==null||rank(clan.role())<rank("COLEADER")){connection.rollback();return false;}
            Auction a=readAuction(auctionId);if(a==null||a.expiresAt()<=System.currentTimeMillis()||a.sellerId().equals(buyerId)){connection.rollback();return false;}
            long total=a.price(),fee=Math.multiplyExact(total,taxBasisPoints)/10000,paid=Math.subtractExact(total,fee);
            try(PreparedStatement p=connection.prepareStatement("UPDATE auctions SET status=2 WHERE id=? AND status=1 AND expires_at>?")){p.setString(1,auctionId.toString());p.setLong(2,System.currentTimeMillis());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            long sellerBalance,sellerReceived;try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")){p.setString(1,a.sellerId().toString());try(ResultSet r=p.executeQuery()){sellerBalance=r.getLong(1);sellerReceived=r.getLong(2);}}
            if(clan.bankCents()<total){connection.rollback();return false;}Math.addExact(sellerBalance,paid);Math.addExact(sellerReceived,paid);
            try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET bank=bank-? WHERE id=? AND bank>=?")){p.setLong(1,total);p.setString(2,clan.clanId().toString());p.setLong(3,total);if(p.executeUpdate()!=1){connection.rollback();return false;}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance+?,total_received=total_received+? WHERE id=?")){p.setLong(1,paid);p.setLong(2,paid);p.setString(3,a.sellerId().toString());p.executeUpdate();}
            insertMail(buyerId,"LEILAO_COMPRA",a.itemData());String op=auctionId.toString();long now=System.currentTimeMillis();addEntry(op,buyerId,-total,"COMPRA_LEILAO_CLA",clan.clanId()+"|"+a.itemName(),now);if(paid>0)addEntry(op,a.sellerId(),paid,"VENDA_LEILAO",buyerName,now);
            connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<List<Auction>> auctions(int limit,int offset,String search){return submit(()->{
        List<Auction> out=new ArrayList<>();String q="SELECT id,seller_id,seller_name,material,item_name,item_data,price,expires_at FROM auctions WHERE status=1 AND expires_at>? AND (?='' OR item_name LIKE ? OR material LIKE ?) ORDER BY price,created_at LIMIT ? OFFSET ?";
        try(PreparedStatement p=connection.prepareStatement(q)){String term=search==null?"":search.trim();p.setLong(1,System.currentTimeMillis());p.setString(2,term);p.setString(3,"%"+term+"%");p.setString(4,"%"+term+"%");p.setInt(5,Math.max(1,Math.min(45,limit)));p.setInt(6,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())out.add(readAuction(r));}}return out;
    });}

    @Override public CompletableFuture<List<Auction>> playerAuctions(UUID sellerId){return submit(()->{
        List<Auction> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,seller_id,seller_name,material,item_name,item_data,price,expires_at FROM auctions WHERE seller_id=? AND status=1 ORDER BY created_at")){p.setString(1,sellerId.toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(readAuction(r));}}return out;
    });}

    @Override public CompletableFuture<Integer> expireAuctions(long now){return submit(()->{
        connection.setAutoCommit(false);try{List<Auction> expired=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,seller_id,seller_name,material,item_name,item_data,price,expires_at FROM auctions WHERE status=1 AND expires_at<=?")){p.setLong(1,now);try(ResultSet r=p.executeQuery()){while(r.next())expired.add(readAuction(r));}}
            for(Auction a:expired){try(PreparedStatement p=connection.prepareStatement("UPDATE auctions SET status=3 WHERE id=? AND status=1")){p.setString(1,a.id().toString());if(p.executeUpdate()==1)insertMail(a.sellerId(),"LEILAO_EXPIRADO",a.itemData());}}
            connection.commit();return expired.size();
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<List<Mail>> pendingMail(UUID accountId){return submit(()->{
        List<Mail> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,account_id,reason,item_data FROM smp_mail WHERE account_id=? AND status=0 ORDER BY created_at")){p.setString(1,accountId.toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Mail(UUID.fromString(r.getString(1)),accountId,r.getString(3),r.getBytes(4)));}}return out;
    });}

    @Override public CompletableFuture<Boolean> completeMail(UUID id){return submit(()->{
        try(PreparedStatement p=connection.prepareStatement("UPDATE smp_mail SET status=1 WHERE id=? AND status=0")){p.setString(1,id.toString());return p.executeUpdate()==1;}
    });}

    @Override public CompletableFuture<Boolean> auctionPending(UUID id){return submit(()->{Auction a=readAuction(id);return a!=null;});}

    @Override public CompletableFuture<String> createClan(UUID leader,String leaderName,String name,String tag){return submit(()->{
        if(name==null||name.length()<3||name.length()>20||tag==null||tag.length()<2||tag.length()>6) return "invalid";
        connection.setAutoCommit(false);try{if(clanRow(leader)!=null){connection.rollback();return "already_member";}UUID id=UUID.randomUUID();long now=System.currentTimeMillis();
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO clans(id,name,tag,leader_id,created_at) VALUES(?,?,?,?,?)")){p.setString(1,id.toString());p.setString(2,name);p.setString(3,tag);p.setString(4,leader.toString());p.setLong(5,now);p.executeUpdate();}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_members(player_id,clan_id,player_name,role,joined_at) VALUES(?,?,?,'LEADER',?)")){p.setString(1,leader.toString());p.setString(2,id.toString());p.setString(3,leaderName);p.setLong(4,now);p.executeUpdate();}
            seedClanRolePermissions(id);
            logClanActivity(id,"CLAN_CREATED",leaderName,name,"",now);
            connection.commit();return null;
        }catch(SQLException e){connection.rollback();if(String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT).contains("unique"))return "taken";throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<ClanMember> clanOf(UUID id){return submit(()->clanRow(id));}
    @Override public CompletableFuture<ClanDetails> clanDetails(UUID player){return submit(()->{try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.tag,c.leader_id,c.description,c.bank,c.color,c.banner_data,c.created_at,(SELECT COUNT(*) FROM clan_members m WHERE m.clan_id=c.id) FROM clans c JOIN clan_members mine ON mine.clan_id=c.id WHERE mine.player_id=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){return r.next()?new ClanDetails(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(10),r.getString(7),r.getBytes(8),r.getLong(9)):null;}}});}
    @Override public CompletableFuture<Clan> clanByName(String name){return submit(()->{try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.tag,c.leader_id,c.description,c.bank,(SELECT COUNT(*) FROM clan_members m WHERE m.clan_id=c.id) FROM clans c WHERE c.name=? COLLATE NOCASE OR c.tag=? COLLATE NOCASE")){p.setString(1,name);p.setString(2,name);try(ResultSet r=p.executeQuery()){return r.next()?new Clan(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(7)):null;}}});}
    @Override public CompletableFuture<List<String>> clanMembers(UUID clan){return submit(()->{List<String> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_name,role FROM clan_members WHERE clan_id=? ORDER BY CASE role WHEN 'LEADER' THEN 0 WHEN 'COLEADER' THEN 1 WHEN 'OFFICER' THEN 2 ELSE 3 END,player_name COLLATE NOCASE")){p.setString(1,clan.toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1)+"|"+r.getString(2));}}return out;});}
    @Override public CompletableFuture<List<ClanRosterMember>> clanRoster(UUID clan){return submit(()->{List<ClanRosterMember> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_id,player_name,role,joined_at FROM clan_members WHERE clan_id=? ORDER BY CASE role WHEN 'LEADER' THEN 0 WHEN 'COLEADER' THEN 1 WHEN 'OFFICER' THEN 2 ELSE 3 END,player_name COLLATE NOCASE")){p.setString(1,clan.toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(new ClanRosterMember(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getLong(4)));}}return out;});}
    @Override public CompletableFuture<List<ClanPendingInvite>> clanPendingInvites(UUID actor){return submit(()->{ClanMember member=clanRow(actor);if(!clanPermission(member,"invite"))return List.of();List<ClanPendingInvite> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT target_id,target_name,inviter_name,expires_at FROM clan_invites WHERE clan_id=? AND expires_at>? ORDER BY expires_at")){p.setString(1,member.clanId().toString());p.setLong(2,System.currentTimeMillis());try(ResultSet r=p.executeQuery()){while(r.next())out.add(new ClanPendingInvite(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getLong(4)));}}return out;});}
    @Override public CompletableFuture<Boolean> cancelClanInvite(UUID actor,UUID target){return submit(()->{ClanMember member=clanRow(actor);if(!clanPermission(member,"invite"))return false;try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_invites WHERE target_id=? AND clan_id=? AND expires_at>?")){p.setString(1,target.toString());p.setString(2,member.clanId().toString());p.setLong(3,System.currentTimeMillis());return p.executeUpdate()==1;}});}
    @Override public CompletableFuture<Boolean> inviteToClan(UUID inviter,String inviterName,UUID target,String targetName,long expiresAt){return submit(()->{
        connection.setAutoCommit(false);try{ClanMember actor=clanRow(inviter);if(!clanPermission(actor,"invite")||clanRow(target)!=null||inviter.equals(target)||expiresAt<=System.currentTimeMillis()){connection.rollback();return false;}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_invites(target_id,target_name,clan_id,inviter_name,expires_at) VALUES(?,?,?,?,?) ON CONFLICT(target_id) DO UPDATE SET target_name=excluded.target_name,clan_id=excluded.clan_id,inviter_name=excluded.inviter_name,expires_at=excluded.expires_at")){p.setString(1,target.toString());p.setString(2,targetName);p.setString(3,actor.clanId().toString());p.setString(4,inviterName);p.setLong(5,expiresAt);p.executeUpdate();}connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<Boolean> acceptClanInvite(UUID target,String clanName){return submit(()->{
        connection.setAutoCommit(false);try{if(clanRow(target)!=null){connection.rollback();return false;}ClanInvite invite=inviteRow(target);if(invite==null||invite.expiresAt()<=System.currentTimeMillis()||!invite.clanName().equalsIgnoreCase(clanName)){connection.rollback();return false;}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_members(player_id,clan_id,player_name,role,joined_at) SELECT ?,id,?,'MEMBER',? FROM clans WHERE id=?")){p.setString(1,target.toString());p.setString(2,invite.targetName());p.setLong(3,System.currentTimeMillis());p.setString(4,invite.clanId().toString());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_invites WHERE target_id=?")){p.setString(1,target.toString());p.executeUpdate();}logClanActivity(invite.clanId(),"MEMBER_JOINED",invite.inviter(),invite.targetName(),"",System.currentTimeMillis());connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<Boolean> declineClanInvite(UUID target){return submit(()->{try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_invites WHERE target_id=?")){p.setString(1,target.toString());return p.executeUpdate()==1;}});}
    @Override public CompletableFuture<ClanInvite> clanInvite(UUID target){return submit(()->inviteRow(target));}
    @Override public CompletableFuture<Boolean> leaveClan(UUID player){return submit(()->{ClanMember m=clanRow(player);if(m==null||m.role().equals("LEADER"))return false;String name=clanMemberName(player);try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_members WHERE player_id=?")){p.setString(1,player.toString());if(p.executeUpdate()!=1)return false;}logClanActivity(m.clanId(),"MEMBER_LEFT",name,name,"",System.currentTimeMillis());return true;});}
    @Override public CompletableFuture<Boolean> kickClanMember(UUID actor,UUID target){return submit(()->{
        ClanMember a=clanRow(actor),t=clanRow(target);if(!clanPermission(a,"kick")||t==null||!a.clanId().equals(t.clanId())||t.role().equals("LEADER")||rank(a.role())<=rank(t.role()))return false;
        String actorName=clanMemberName(actor),targetName=clanMemberName(target);try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_members WHERE player_id=? AND clan_id=? AND role<>'LEADER'")){p.setString(1,target.toString());p.setString(2,a.clanId().toString());if(p.executeUpdate()!=1)return false;}logClanActivity(a.clanId(),"MEMBER_KICKED",actorName,targetName,"",System.currentTimeMillis());return true;
    });}
    @Override public CompletableFuture<Boolean> setClanRole(UUID actor,UUID target,String role){return submit(()->{
        String normalized=role.toUpperCase(Locale.ROOT);if(!Set.of("COLEADER","OFFICER","MEMBER").contains(normalized))return false;ClanMember a=clanRow(actor),t=clanRow(target);
        if(!clanPermission(a,"manage_roles")||t==null||!a.clanId().equals(t.clanId())||actor.equals(target)||t.role().equals("LEADER")||rank(a.role())<=rank(t.role())||rank(normalized)>rank(a.role()))return false;
        String actorName=clanMemberName(actor),targetName=clanMemberName(target);try(PreparedStatement p=connection.prepareStatement("UPDATE clan_members SET role=? WHERE player_id=? AND clan_id=? AND role<>'LEADER'")){p.setString(1,normalized);p.setString(2,target.toString());p.setString(3,a.clanId().toString());if(p.executeUpdate()!=1)return false;}logClanActivity(a.clanId(),"ROLE_CHANGED",actorName,targetName,t.role()+" -> "+normalized,System.currentTimeMillis());return true;
    });}
    @Override public CompletableFuture<List<ClanRolePermission>> clanRolePermissions(UUID actor){return submit(()->{ClanMember member=clanRow(actor);if(member==null||!member.role().equals("LEADER"))return List.of();List<ClanRolePermission> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT role,permission,allowed FROM clan_role_permissions WHERE clan_id=? ORDER BY CASE role WHEN 'LEADER' THEN 0 WHEN 'COLEADER' THEN 1 WHEN 'OFFICER' THEN 2 ELSE 3 END,permission")){p.setString(1,member.clanId().toString());try(ResultSet r=p.executeQuery()){while(r.next())out.add(new ClanRolePermission(r.getString(1),r.getString(2),r.getInt(3)==1));}}return List.copyOf(out);});}
    @Override public CompletableFuture<Boolean> setClanRolePermission(UUID actor,String role,String permission,boolean allowed){return submit(()->{String normalized=role==null?"":role.toUpperCase(Locale.ROOT);if(!CLAN_ROLES.contains(normalized)||normalized.equals("LEADER")||!CLAN_PERMISSIONS.contains(permission))return false;ClanMember member=clanRow(actor);if(member==null||!member.role().equals("LEADER"))return false;try(PreparedStatement p=connection.prepareStatement("UPDATE clan_role_permissions SET allowed=? WHERE clan_id=? AND role=? AND permission=?")){p.setInt(1,allowed?1:0);p.setString(2,member.clanId().toString());p.setString(3,normalized);p.setString(4,permission);return p.executeUpdate()==1;}});}
    @Override public CompletableFuture<Boolean> setClanColor(UUID actor,String hexColor){return submit(()->{if(hexColor==null||!hexColor.matches("#[0-9A-Fa-f]{6}"))return false;ClanMember member=clanRow(actor);if(member==null||rank(member.role())<rank("COLEADER"))return false;try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET color=? WHERE id=?")){p.setString(1,hexColor.toUpperCase(Locale.ROOT));p.setString(2,member.clanId().toString());return p.executeUpdate()==1;}});}
    @Override public CompletableFuture<Boolean> setClanBanner(UUID actor,byte[] bannerData){return submit(()->{if(bannerData!=null&&(bannerData.length==0||bannerData.length>131072))return false;ClanMember member=clanRow(actor);if(member==null||rank(member.role())<rank("COLEADER"))return false;try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET banner_data=? WHERE id=?")){p.setBytes(1,bannerData);p.setString(2,member.clanId().toString());return p.executeUpdate()==1;}});}
    @Override public CompletableFuture<Boolean> disbandClan(UUID actor){return submit(()->{
        ClanMember m=clanRow(actor);if(m==null||!m.role().equals("LEADER"))return false;connection.setAutoCommit(false);try{try(PreparedStatement p=connection.prepareStatement("DELETE FROM clans WHERE id=? AND leader_id=? AND bank=0")){p.setString(1,m.clanId().toString());p.setString(2,actor.toString());if(p.executeUpdate()!=1){connection.rollback();return false;}}connection.commit();return true;}catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<Boolean> proposeClanLeadership(UUID actor,UUID target,long expiresAt){return submit(()->{
        ClanMember leader=clanRow(actor),member=clanRow(target);if(leader==null||member==null||!leader.role().equals("LEADER")||!leader.clanId().equals(member.clanId())||actor.equals(target)||expiresAt<=System.currentTimeMillis())return false;
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_transfers(clan_id,target_id,leader_name,expires_at) VALUES(?,?,?,?) ON CONFLICT(clan_id) DO UPDATE SET target_id=excluded.target_id,leader_name=excluded.leader_name,expires_at=excluded.expires_at")){p.setString(1,leader.clanId().toString());p.setString(2,target.toString());p.setString(3,leader.clanName());p.setLong(4,expiresAt);p.executeUpdate();return true;}
    });}
    @Override public CompletableFuture<Boolean> acceptClanLeadership(UUID target){return submit(()->{
        connection.setAutoCommit(false);try{ClanTransfer transfer=transferRow(target);if(transfer==null||transfer.expiresAt()<=System.currentTimeMillis()){connection.rollback();return false;}ClanMember next=clanRow(target);if(next==null||!next.clanId().equals(transfer.clanId())){connection.rollback();return false;}
            UUID oldLeader;try(PreparedStatement p=connection.prepareStatement("SELECT leader_id FROM clans WHERE id=?")){p.setString(1,transfer.clanId().toString());try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return false;}oldLeader=UUID.fromString(r.getString(1));}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET leader_id=? WHERE id=? AND leader_id=?")){p.setString(1,target.toString());p.setString(2,transfer.clanId().toString());p.setString(3,oldLeader.toString());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE clan_members SET role='COLEADER' WHERE player_id=? AND clan_id=? AND role='LEADER'")){p.setString(1,oldLeader.toString());p.setString(2,transfer.clanId().toString());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE clan_members SET role='LEADER' WHERE player_id=? AND clan_id=?")){p.setString(1,target.toString());p.setString(2,transfer.clanId().toString());if(p.executeUpdate()!=1){connection.rollback();return false;}}
            String oldName=clanMemberName(oldLeader),newName=clanMemberName(target);long changedAt=System.currentTimeMillis();logClanActivity(transfer.clanId(),"ROLE_CHANGED",newName,oldName,"LEADER -> COLEADER",changedAt);logClanActivity(transfer.clanId(),"ROLE_CHANGED",oldName,newName,"MEMBER -> LEADER",changedAt);
            try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_transfers WHERE clan_id=?")){p.setString(1,transfer.clanId().toString());p.executeUpdate();}connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<ClanTransfer> clanLeadershipTransfer(UUID target){return submit(()->transferRow(target));}
    @Override public CompletableFuture<Boolean> setClanDescription(UUID actor,String description){return submit(()->{
        ClanMember m=clanRow(actor);if(m==null||rank(m.role())<rank("COLEADER")||description.length()>120)return false;try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET description=? WHERE id=?")){p.setString(1,description);p.setString(2,m.clanId().toString());return p.executeUpdate()==1;}
    });}
    @Override public CompletableFuture<Boolean> setClanTag(UUID actor,String tag){return submit(()->{
        if(tag.length()<2||tag.length()>6)return false;ClanMember m=clanRow(actor);if(m==null||rank(m.role())<rank("COLEADER"))return false;try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET tag=? WHERE id=?")){p.setString(1,tag);p.setString(2,m.clanId().toString());return p.executeUpdate()==1;}catch(SQLException e){if(String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT).contains("unique"))return false;throw e;}
    });}
    @Override public CompletableFuture<Boolean> depositClanBank(UUID player,String name,long cents){return submit(()->bankMove(player,name,cents,true));}
    @Override public CompletableFuture<Boolean> withdrawClanBank(UUID player,String name,long cents){return submit(()->bankMove(player,name,cents,false));}
    @Override public CompletableFuture<ClanBankHistoryPage> clanBankHistory(UUID player,int offset,int limit){return submit(()->{
        ClanMember member=clanRow(player);if(member==null)return new ClanBankHistoryPage(List.of(),false);
        int safeLimit=Math.max(1,Math.min(28,limit)),safeOffset=Math.max(0,offset);List<ClanBankEntry> entries=new ArrayList<>();
        String clanPrefix=member.clanId()+"|";
        try(PreparedStatement p=connection.prepareStatement("SELECT COALESCE(a.last_name,'Jogador removido'),t.type,t.delta,t.created_at,t.other_name FROM transactions t LEFT JOIN accounts a ON a.id=t.account_id WHERE (t.type IN ('DEPOSITO_CLA','SAQUE_CLA') AND t.other_name=?) OR (t.type='COMPRA_LEILAO_CLA' AND substr(t.other_name,1,?)=?) ORDER BY t.created_at DESC,t.id DESC LIMIT ? OFFSET ?")){
            p.setString(1,member.clanName());p.setInt(2,clanPrefix.length());p.setString(3,clanPrefix);p.setInt(4,safeLimit+1);p.setInt(5,safeOffset);try(ResultSet r=p.executeQuery()){while(r.next()){String type=r.getString(2),raw=r.getString(5),description=type.equals("COMPRA_LEILAO_CLA")&&raw!=null&&raw.startsWith(clanPrefix)?raw.substring(clanPrefix.length()):"";entries.add(new ClanBankEntry(r.getString(1),type,r.getLong(3),r.getLong(4),description));}}
        }
        boolean hasNext=entries.size()>safeLimit;if(hasNext)entries.remove(entries.size()-1);return new ClanBankHistoryPage(List.copyOf(entries),hasNext);
    });}
    @Override public CompletableFuture<List<ClanActivity>> clanActivities(UUID player,long since,int limit){return submit(()->{ClanMember member=clanRow(player);if(member==null)return List.of();List<ClanActivity> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT type,actor_name,target_name,detail,created_at FROM clan_activity WHERE clan_id=? AND created_at>=? ORDER BY created_at,id LIMIT ?")){p.setString(1,member.clanId().toString());p.setLong(2,since);p.setInt(3,Math.max(1,Math.min(100,limit)));try(ResultSet r=p.executeQuery()){while(r.next())out.add(new ClanActivity(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getLong(5)));}}return out;});}
    private boolean bankMove(UUID player,String name,long cents,boolean deposit)throws Exception{
        if(cents<=0)return false;connection.setAutoCommit(false);try{ClanMember m=clanRow(player);if(m==null||(!deposit&&rank(m.role())<rank("COLEADER"))){connection.rollback();return false;}ensureAccount(player,name);long balance,bank,received,spent;
            try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received,total_spent FROM accounts WHERE id=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){balance=r.getLong(1);received=r.getLong(2);spent=r.getLong(3);}}
            try(PreparedStatement p=connection.prepareStatement("SELECT bank FROM clans WHERE id=?")){p.setString(1,m.clanId().toString());try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return false;}bank=r.getLong(1);}}
            if(deposit){if(balance<cents){connection.rollback();return false;}Math.addExact(bank,cents);Math.addExact(spent,cents);try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance-?,total_spent=total_spent+? WHERE id=? AND balance>=?")){p.setLong(1,cents);p.setLong(2,cents);p.setString(3,player.toString());p.setLong(4,cents);if(p.executeUpdate()!=1){connection.rollback();return false;}}try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET bank=bank+? WHERE id=?")){p.setLong(1,cents);p.setString(2,m.clanId().toString());p.executeUpdate();}addEntry(UUID.randomUUID().toString(),player,-cents,"DEPOSITO_CLA",m.clanName(),System.currentTimeMillis());}
            else {if(bank<cents){connection.rollback();return false;}Math.addExact(balance,cents);Math.addExact(received,cents);try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET bank=bank-? WHERE id=? AND bank>=?")){p.setLong(1,cents);p.setString(2,m.clanId().toString());p.setLong(3,cents);if(p.executeUpdate()!=1){connection.rollback();return false;}}try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance+?,total_received=total_received+? WHERE id=?")){p.setLong(1,cents);p.setLong(2,cents);p.setString(3,player.toString());p.executeUpdate();}addEntry(UUID.randomUUID().toString(),player,cents,"SAQUE_CLA",m.clanName(),System.currentTimeMillis());}
            connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    }
    @Override public CompletableFuture<Boolean> setClanHome(UUID actor,ClanHome home){return submit(()->{
        ClanMember m=clanRow(actor);if(m==null||rank(m.role())<rank("COLEADER"))return false;try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_homes(clan_id,world,x,y,z,yaw,pitch) VALUES(?,?,?,?,?,?,?) ON CONFLICT(clan_id) DO UPDATE SET world=excluded.world,x=excluded.x,y=excluded.y,z=excluded.z,yaw=excluded.yaw,pitch=excluded.pitch")){p.setString(1,m.clanId().toString());p.setString(2,home.world());p.setDouble(3,home.x());p.setDouble(4,home.y());p.setDouble(5,home.z());p.setDouble(6,home.yaw());p.setDouble(7,home.pitch());p.executeUpdate();return true;}
    });}
    @Override public CompletableFuture<ClanHome> clanHome(UUID player){return submit(()->{ClanMember m=clanRow(player);if(m==null)return null;try(PreparedStatement p=connection.prepareStatement("SELECT world,x,y,z,yaw,pitch FROM clan_homes WHERE clan_id=?")){p.setString(1,m.clanId().toString());try(ResultSet r=p.executeQuery()){return r.next()?new ClanHome(r.getString(1),r.getDouble(2),r.getDouble(3),r.getDouble(4),(float)r.getDouble(5),(float)r.getDouble(6)):null;}}});}
    @Override public CompletableFuture<Boolean> deleteClanHome(UUID actor){return submit(()->{ClanMember m=clanRow(actor);if(m==null||rank(m.role())<rank("COLEADER"))return false;try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_homes WHERE clan_id=?")){p.setString(1,m.clanId().toString());return p.executeUpdate()==1;}});}
    @Override public CompletableFuture<List<Clan>> clanTop(int limit){return submit(()->{List<Clan> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.tag,c.leader_id,c.description,c.bank,COUNT(m.player_id) AS members FROM clans c LEFT JOIN clan_members m ON m.clan_id=c.id GROUP BY c.id ORDER BY members DESC,c.name LIMIT ?")){p.setInt(1,Math.max(1,Math.min(20,limit)));try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Clan(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(7)));}}return out;});}
    @Override public CompletableFuture<List<Clan>> topClans(int limit,int offset){return submit(()->{List<Clan> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.tag,c.leader_id,c.description,c.bank,COUNT(m.player_id) AS members FROM clans c LEFT JOIN clan_members m ON m.clan_id=c.id GROUP BY c.id ORDER BY members DESC,c.name COLLATE NOCASE LIMIT ? OFFSET ?")){p.setInt(1,Math.max(1,Math.min(50,limit)));p.setInt(2,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Clan(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(7)));}}return out;});}

    @Override public CompletableFuture<String> requestClanAlliance(UUID actor,String targetName,long expiresAt){return submit(()->{
        if(expiresAt<=System.currentTimeMillis())return "expired";connection.setAutoCommit(false);try{ClanMember source=clanRow(actor);Clan target=findClan(targetName);if(!clanPermission(source,"declare_ally")){connection.rollback();return "no_permission";}if(target==null){connection.rollback();return "not_found";}if(source.clanId().equals(target.id())){connection.rollback();return "same_clan";}
            String[] pair=clanPair(source.clanId(),target.id());try(PreparedStatement p=connection.prepareStatement("SELECT relation,status,requested_by,expires_at FROM clan_relations WHERE clan_a=? AND clan_b=?")){p.setString(1,pair[0]);p.setString(2,pair[1]);try(ResultSet r=p.executeQuery()){if(r.next()){String relation=r.getString(1),status=r.getString(2),requester=r.getString(3);long expires=r.getLong(4);if(status.equals("ACTIVE")){connection.rollback();return relation.equals("ALLY")?"already_allied":"already_enemy";}if(expires>System.currentTimeMillis()){connection.rollback();return requester.equals(source.clanId().toString())?"already_pending":"incoming_pending";}try(PreparedStatement d=connection.prepareStatement("DELETE FROM clan_relations WHERE clan_a=? AND clan_b=?")){d.setString(1,pair[0]);d.setString(2,pair[1]);d.executeUpdate();}}}}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_relations(clan_a,clan_b,relation,status,requested_by,expires_at,updated_at) VALUES(?,?,'ALLY','PENDING',?,?,?)")){p.setString(1,pair[0]);p.setString(2,pair[1]);p.setString(3,source.clanId().toString());p.setLong(4,expiresAt);p.setLong(5,System.currentTimeMillis());p.executeUpdate();}connection.commit();return "sent";
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<Boolean> respondClanAlliance(UUID actor,String targetName,boolean accept){return submit(()->{
        connection.setAutoCommit(false);try{ClanMember source=clanRow(actor);Clan target=findClan(targetName);if(!clanPermission(source,"declare_ally")||target==null||source.clanId().equals(target.id())){connection.rollback();return false;}String[] pair=clanPair(source.clanId(),target.id());boolean valid=false;try(PreparedStatement p=connection.prepareStatement("SELECT requested_by,expires_at,status,relation FROM clan_relations WHERE clan_a=? AND clan_b=?")){p.setString(1,pair[0]);p.setString(2,pair[1]);try(ResultSet r=p.executeQuery()){valid=r.next()&&r.getString(1).equals(target.id().toString())&&r.getLong(2)>System.currentTimeMillis()&&r.getString(3).equals("PENDING")&&r.getString(4).equals("ALLY");}}if(!valid){connection.rollback();return false;}
            if(accept){try(PreparedStatement p=connection.prepareStatement("UPDATE clan_relations SET status='ACTIVE',expires_at=0,updated_at=? WHERE clan_a=? AND clan_b=? AND status='PENDING'")){p.setLong(1,System.currentTimeMillis());p.setString(2,pair[0]);p.setString(3,pair[1]);if(p.executeUpdate()!=1){connection.rollback();return false;}}}else try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_relations WHERE clan_a=? AND clan_b=? AND status='PENDING'")){p.setString(1,pair[0]);p.setString(2,pair[1]);if(p.executeUpdate()!=1){connection.rollback();return false;}}
            if(accept){long now=System.currentTimeMillis();String actorName=clanMemberName(actor),other=target.name()+" ["+target.tag()+"]";logClanActivity(source.clanId(),"ALLY_ADDED",actorName,other,"",now);logClanActivity(target.id(),"ALLY_ADDED",actorName,source.clanName()+" ["+source.tag()+"]","",now);}
            connection.commit();return true;
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<Boolean> cancelClanAlliance(UUID actor,String targetName){return submit(()->{
        ClanMember source=clanRow(actor);Clan target=findClan(targetName);if(!clanPermission(source,"declare_ally")||target==null||source.clanId().equals(target.id()))return false;String[] pair=clanPair(source.clanId(),target.id());try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_relations WHERE clan_a=? AND clan_b=? AND relation='ALLY' AND status='PENDING' AND requested_by=?")){p.setString(1,pair[0]);p.setString(2,pair[1]);p.setString(3,source.clanId().toString());return p.executeUpdate()==1;}
    });}
    @Override public CompletableFuture<Boolean> setClanEnemy(UUID actor,String targetName){return submit(()->{
        ClanMember source=clanRow(actor);Clan target=findClan(targetName);if(!clanPermission(source,"declare_enemy")||target==null||source.clanId().equals(target.id()))return false;String[] pair=clanPair(source.clanId(),target.id());try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_relations(clan_a,clan_b,relation,status,requested_by,expires_at,updated_at) VALUES(?,?,'ENEMY','ACTIVE',?,0,?) ON CONFLICT(clan_a,clan_b) DO UPDATE SET relation='ENEMY',status='ACTIVE',requested_by=excluded.requested_by,expires_at=0,updated_at=excluded.updated_at")){p.setString(1,pair[0]);p.setString(2,pair[1]);p.setString(3,source.clanId().toString());p.setLong(4,System.currentTimeMillis());p.executeUpdate();return true;}
    });}
    @Override public CompletableFuture<Boolean> removeClanRelation(UUID actor,String targetName,String relation){return submit(()->{
        ClanMember source=clanRow(actor);Clan target=findClan(targetName);String normalized=relation.toUpperCase(Locale.ROOT);String required=normalized.equals("ALLY")?"declare_ally":"declare_enemy";if(!clanPermission(source,required)||target==null||source.clanId().equals(target.id())||!Set.of("ALLY","ENEMY").contains(normalized))return false;String[] pair=clanPair(source.clanId(),target.id());try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_relations WHERE clan_a=? AND clan_b=? AND relation=? AND status='ACTIVE'")){p.setString(1,pair[0]);p.setString(2,pair[1]);p.setString(3,normalized);return p.executeUpdate()==1;}
    });}
    @Override public CompletableFuture<List<ClanRelation>> clanRelations(UUID actor,String relation){return submit(()->{
        ClanMember source=clanRow(actor);if(source==null)return List.of();String normalized=relation.toUpperCase(Locale.ROOT);if(!Set.of("ALLY","ENEMY").contains(normalized))return List.of();List<ClanRelation> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.tag,r.relation,r.status,r.requested_by,r.expires_at FROM clan_relations r JOIN clans c ON c.id=CASE WHEN r.clan_a=? THEN r.clan_b ELSE r.clan_a END WHERE (r.clan_a=? OR r.clan_b=?) AND r.relation=? AND (r.status='ACTIVE' OR r.expires_at>?) ORDER BY c.name COLLATE NOCASE")){p.setString(1,source.clanId().toString());p.setString(2,source.clanId().toString());p.setString(3,source.clanId().toString());p.setString(4,normalized);p.setLong(5,System.currentTimeMillis());try(ResultSet r=p.executeQuery()){while(r.next())out.add(new ClanRelation(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getString(4),r.getString(5),!r.getString(6).equals(source.clanId().toString()),r.getLong(7)));}}return out;
    });}

    private Clan findClan(String name)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT id,name,tag,leader_id,description,bank,(SELECT COUNT(*) FROM clan_members m WHERE m.clan_id=clans.id) FROM clans WHERE name=? COLLATE NOCASE OR tag=? COLLATE NOCASE")){p.setString(1,name);p.setString(2,name);try(ResultSet r=p.executeQuery()){return r.next()?new Clan(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(7)):null;}}}
    private String[] clanPair(UUID a,UUID b){String left=a.toString(),right=b.toString();return left.compareTo(right)<0?new String[]{left,right}:new String[]{right,left};}

    private ClanMember clanRow(UUID player)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.tag,c.leader_id,c.description,c.bank,m.role FROM clan_members m JOIN clans c ON c.id=m.clan_id WHERE m.player_id=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){return r.next()?new ClanMember(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getString(7)):null;}}}
    private String clanMemberName(UUID player)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT player_name FROM clan_members WHERE player_id=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){return r.next()?r.getString(1):"Jogador";}}}
    private void logClanActivity(UUID clan,String type,String actor,String target,String detail,long at)throws SQLException{try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_activity(clan_id,type,actor_name,target_name,detail,created_at) VALUES(?,?,?,?,?,?)")){p.setString(1,clan.toString());p.setString(2,type);p.setString(3,Objects.requireNonNullElse(actor,"Jogador"));p.setString(4,Objects.requireNonNullElse(target,""));p.setString(5,Objects.requireNonNullElse(detail,""));p.setLong(6,at);p.executeUpdate();}}
    private ClanInvite inviteRow(UUID player)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT i.clan_id,c.name,i.inviter_name,i.expires_at,i.target_name FROM clan_invites i JOIN clans c ON c.id=i.clan_id WHERE i.target_id=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){return r.next()?new ClanInvite(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getLong(4),r.getString(5)):null;}}}
    private ClanTransfer transferRow(UUID target)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT t.clan_id,c.name,t.leader_name,t.expires_at FROM clan_transfers t JOIN clans c ON c.id=t.clan_id WHERE t.target_id=?")){p.setString(1,target.toString());try(ResultSet r=p.executeQuery()){return r.next()?new ClanTransfer(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getLong(4)):null;}}}
    private static int rank(String role){return switch(role){case "LEADER"->4;case "COLEADER"->3;case "OFFICER"->2;default->1;};}

    @Override public CompletableFuture<DeathResult> recordDeath(UUID deathId,UUID victim,String victimName,UUID killer,String killerName,long soulReward,long cooldown){return submit(()->{
        if(deathId==null||victim==null||soulReward<0||cooldown<0)throw new IllegalArgumentException("Registro de morte inválido");final UUID killerId=victim.equals(killer)?null:killer;
        connection.setAutoCommit(false);try{ensureStats(victim,victimName);if(killerId!=null)ensureStats(killerId,killerName);
            try(PreparedStatement p=connection.prepareStatement("INSERT OR IGNORE INTO smp_death_events(id,created_at) VALUES(?,?)")){p.setString(1,deathId.toString());p.setLong(2,System.currentTimeMillis());if(p.executeUpdate()!=1){connection.rollback();return new DeathResult(false,false,killerId==null?null:readSoulStats(killerId),readSoulStats(victim));}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE smp_player_stats SET deaths=deaths+1,streak=0 WHERE account_id=?")){p.setString(1,victim.toString());p.executeUpdate();}
            boolean awarded=false;if(killerId!=null){String a=killerId.toString().compareTo(victim.toString())<0?killerId.toString():victim.toString();String b=killerId.toString().compareTo(victim.toString())<0?victim.toString():killerId.toString();long last=0;
                try(PreparedStatement p=connection.prepareStatement("SELECT last_awarded FROM soul_kill_pairs WHERE player_a=? AND player_b=?")){p.setString(1,a);p.setString(2,b);try(ResultSet r=p.executeQuery()){if(r.next())last=r.getLong(1);}}
                long now=System.currentTimeMillis();awarded=last==0||now-last>=cooldown;
                if(awarded)try(PreparedStatement p=connection.prepareStatement("INSERT INTO soul_kill_pairs(player_a,player_b,last_awarded) VALUES(?,?,?) ON CONFLICT(player_a,player_b) DO UPDATE SET last_awarded=excluded.last_awarded")){p.setString(1,a);p.setString(2,b);p.setLong(3,now);p.executeUpdate();}
                long souls=readSoulStats(killerId).souls();Math.addExact(souls,awarded?soulReward:0);
                try(PreparedStatement p=connection.prepareStatement("UPDATE smp_player_stats SET souls=souls+?,kills=kills+1,streak=streak+1,best_streak=MAX(best_streak,streak+1) WHERE account_id=?")){p.setLong(1,awarded?soulReward:0);p.setString(2,killerId.toString());p.executeUpdate();}
            }
            connection.commit();return new DeathResult(true,awarded,killerId==null?null:readSoulStats(killerId),readSoulStats(victim));
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<SoulStats> awardEntitySouls(UUID accountId,String playerName,long amount){return submit(()->{if(accountId==null||amount<0)throw new IllegalArgumentException("Recompensa de almas inválida");ensureStats(accountId,playerName);try(PreparedStatement p=connection.prepareStatement("UPDATE smp_player_stats SET souls=souls+? WHERE account_id=?")){p.setLong(1,amount);p.setString(2,accountId.toString());p.executeUpdate();}return readSoulStats(accountId);});}
    @Override public CompletableFuture<SoulStats> soulStats(UUID id,String name){return submit(()->{ensureStats(id,name);return readSoulStats(id);});}
    @Override public CompletableFuture<List<SoulRank>> topSouls(int limit,int offset){return submit(()->{List<SoulRank> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_name,souls,kills FROM smp_player_stats ORDER BY souls DESC,kills DESC,player_name COLLATE NOCASE LIMIT ? OFFSET ?")){p.setInt(1,Math.max(1,Math.min(50,limit)));p.setInt(2,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new SoulRank(r.getString(1),r.getLong(2),r.getLong(3)));}}return rows;});}
    @Override public CompletableFuture<List<Rank>> topStreaks(int limit,int offset){return submit(()->{List<Rank> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_name,best_streak FROM smp_player_stats WHERE best_streak>0 ORDER BY best_streak DESC,kills DESC,player_name COLLATE NOCASE LIMIT ? OFFSET ?")){p.setInt(1,Math.max(1,Math.min(50,limit)));p.setInt(2,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new Rank(r.getString(1),r.getLong(2)));}}return rows;});}
    @Override public CompletableFuture<List<PlaytimeRank>> topPlaytime(int limit,int offset){return submit(()->{List<PlaytimeRank> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_name,playtime_ms+CASE WHEN EXISTS(SELECT 1 FROM smp_play_sessions s WHERE s.account_id=smp_player_stats.account_id) THEN MAX(0,?- (SELECT started_at FROM smp_play_sessions s WHERE s.account_id=smp_player_stats.account_id)) ELSE 0 END AS total_ms FROM smp_player_stats ORDER BY total_ms DESC,player_name COLLATE NOCASE LIMIT ? OFFSET ?")){p.setLong(1,System.currentTimeMillis());p.setInt(2,Math.max(1,Math.min(50,limit)));p.setInt(3,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new PlaytimeRank(r.getString(1),r.getLong(2)));}}return rows;});}
    @Override public CompletableFuture<List<ClanRank>> topClanSouls(int limit,int offset){return submit(()->{List<ClanRank> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.name,c.tag,COALESCE(SUM(s.souls),0),COUNT(m.player_id) FROM clans c LEFT JOIN clan_members m ON m.clan_id=c.id LEFT JOIN smp_player_stats s ON s.account_id=m.player_id GROUP BY c.id ORDER BY COALESCE(SUM(s.souls),0) DESC,COUNT(m.player_id) DESC,c.name COLLATE NOCASE LIMIT ? OFFSET ?")){p.setInt(1,Math.max(1,Math.min(50,limit)));p.setInt(2,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new ClanRank(r.getString(1),r.getString(2),r.getLong(3),r.getInt(4)));}}return rows;});}
    @Override public CompletableFuture<Void> startPlaySession(UUID accountId,String playerName,long now){return submit(()->{ensureStats(accountId,playerName);try(PreparedStatement p=connection.prepareStatement("INSERT INTO smp_play_sessions(account_id,player_name,started_at) VALUES(?,?,?) ON CONFLICT(account_id) DO UPDATE SET player_name=excluded.player_name")){p.setString(1,accountId.toString());p.setString(2,playerName);p.setLong(3,now);p.executeUpdate();}return null;});}
    @Override public CompletableFuture<Boolean> endPlaySession(UUID accountId,long now){return submit(()->{connection.setAutoCommit(false);try{long started;try(PreparedStatement p=connection.prepareStatement("SELECT started_at FROM smp_play_sessions WHERE account_id=?")){p.setString(1,accountId.toString());try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return false;}started=r.getLong(1);}}long elapsed=Math.max(0,now-started);try(PreparedStatement p=connection.prepareStatement("UPDATE smp_player_stats SET playtime_ms=playtime_ms+? WHERE account_id=?")){p.setLong(1,elapsed);p.setString(2,accountId.toString());p.executeUpdate();}try(PreparedStatement p=connection.prepareStatement("DELETE FROM smp_play_sessions WHERE account_id=?")){p.setString(1,accountId.toString());p.executeUpdate();}connection.commit();return true;}catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}});}

    private void ensureStats(UUID id,String name)throws SQLException{try(PreparedStatement p=connection.prepareStatement("INSERT INTO smp_player_stats(account_id,player_name) VALUES(?,?) ON CONFLICT(account_id) DO UPDATE SET player_name=excluded.player_name")){p.setString(1,id.toString());p.setString(2,name);p.executeUpdate();}}
    private SoulStats readSoulStats(UUID id)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT souls,kills,deaths,streak,best_streak FROM smp_player_stats WHERE account_id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){return r.next()?new SoulStats(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5)):new SoulStats(0,0,0,0,0);}}}

    @Override public CompletableFuture<PurchaseResult> beginKitClaim(UUID account,String kit,long cooldown,List<byte[]> items){return submit(()->{
        if(cooldown<0||items==null||items.isEmpty()||items.stream().anyMatch(b->b==null||b.length==0))throw new IllegalArgumentException("Kit inválido");connection.setAutoCommit(false);try{long now=System.currentTimeMillis(),last=0;try(PreparedStatement p=connection.prepareStatement("SELECT last_claimed FROM kit_cooldowns WHERE account_id=? AND kit_id=?")){p.setString(1,account.toString());p.setString(2,kit);try(ResultSet r=p.executeQuery()){if(r.next())last=r.getLong(1);}}
            if(last>0&&now-last<cooldown){connection.rollback();return new PurchaseResult(null,"cooldown:"+(cooldown-(now-last)));}
            try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM kit_orders WHERE account_id=? AND kit_id=? AND status=0 LIMIT 1")){p.setString(1,account.toString());p.setString(2,kit);try(ResultSet r=p.executeQuery()){if(r.next()){connection.rollback();return new PurchaseResult(null,"pending");}}}
            UUID id=UUID.randomUUID();try(PreparedStatement p=connection.prepareStatement("INSERT INTO kit_orders(id,account_id,kit_id,created_at,status) VALUES(?,?,?, ?,0)")){p.setString(1,id.toString());p.setString(2,account.toString());p.setString(3,kit);p.setLong(4,now);p.executeUpdate();}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO kit_order_items(order_id,item_index,item_data) VALUES(?,?,?)")){for(int i=0;i<items.size();i++){p.setString(1,id.toString());p.setInt(2,i);p.setBytes(3,items.get(i));p.addBatch();}p.executeBatch();}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO kit_cooldowns(account_id,kit_id,last_claimed) VALUES(?,?,?) ON CONFLICT(account_id,kit_id) DO UPDATE SET last_claimed=excluded.last_claimed")){p.setString(1,account.toString());p.setString(2,kit);p.setLong(3,now);p.executeUpdate();}
            connection.commit();return new PurchaseResult(id,null);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}
    @Override public CompletableFuture<Long> kitCooldownRemaining(UUID account,String kit,long cooldown){return submit(()->{if(account==null||kit==null||cooldown<0)throw new IllegalArgumentException("Consulta de espera inválida");long last=0;try(PreparedStatement p=connection.prepareStatement("SELECT last_claimed FROM kit_cooldowns WHERE account_id=? AND kit_id=?")){p.setString(1,account.toString());p.setString(2,kit);try(ResultSet r=p.executeQuery()){if(r.next())last=r.getLong(1);}}return last==0?0L:Math.max(0L,cooldown-(System.currentTimeMillis()-last));});}
    @Override public CompletableFuture<Integer> migrateLegacyKitCooldowns(){return submit(()->{try(PreparedStatement p=connection.prepareStatement("INSERT OR IGNORE INTO kit_cooldowns(account_id,kit_id,last_claimed) SELECT account_id,'smp:'||kit_id,last_claimed FROM kit_cooldowns WHERE instr(kit_id,':')=0")){return p.executeUpdate();}});}
    @Override public CompletableFuture<List<KitOrder>> pendingKitOrders(UUID account){return submit(()->{List<KitOrder> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,kit_id,created_at FROM kit_orders WHERE account_id=? AND status=0 ORDER BY created_at")){p.setString(1,account.toString());try(ResultSet r=p.executeQuery()){while(r.next()){UUID id=UUID.fromString(r.getString(1));List<byte[]> data=new ArrayList<>();try(PreparedStatement q=connection.prepareStatement("SELECT item_data FROM kit_order_items WHERE order_id=? ORDER BY item_index")){q.setString(1,id.toString());try(ResultSet items=q.executeQuery()){while(items.next())data.add(items.getBytes(1));}}out.add(new KitOrder(id,account,r.getString(2),r.getLong(3),data));}}}return out;});}
    @Override public CompletableFuture<Boolean> completeKitOrder(UUID id){return submit(()->{try(PreparedStatement p=connection.prepareStatement("UPDATE kit_orders SET status=1 WHERE id=? AND status=0")){p.setString(1,id.toString());if(p.executeUpdate()==1)return true;}try(PreparedStatement p=connection.prepareStatement("SELECT status FROM kit_orders WHERE id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){return r.next()&&r.getInt(1)==1;}}});}
    @Override public CompletableFuture<Boolean> kitOrderPending(UUID id){return submit(()->{try(PreparedStatement p=connection.prepareStatement("SELECT status FROM kit_orders WHERE id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){return r.next()&&r.getInt(1)==0;}}});}

    @Override public CompletableFuture<TradeSettlement> settlePlayerTrade(UUID tradeId,UUID playerA,String nameA,UUID playerB,String nameB,long aPays,long bPays,List<byte[]> itemsToA,List<byte[]> itemsToB){return submit(()->{
        if(tradeId==null||playerA==null||playerB==null||playerA.equals(playerB)||aPays<0||bPays<0||itemsToA==null||itemsToB==null||itemsToA.stream().anyMatch(x->x==null||x.length==0)||itemsToB.stream().anyMatch(x->x==null||x.length==0))throw new IllegalArgumentException("Troca inválida");
        connection.setAutoCommit(false);try{
            try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM smp_trade_commits WHERE id=?")){p.setString(1,tradeId.toString());try(ResultSet r=p.executeQuery()){if(r.next()){connection.rollback();return new TradeSettlement(true,"already_completed");}}}
            ensureAccount(playerA,nameA);ensureAccount(playerB,nameB);
            long balA,balB,recvA,recvB,spentA,spentB;
            try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received,total_spent FROM accounts WHERE id=?")){p.setString(1,playerA.toString());try(ResultSet r=p.executeQuery()){r.next();balA=r.getLong(1);recvA=r.getLong(2);spentA=r.getLong(3);}}
            try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received,total_spent FROM accounts WHERE id=?")){p.setString(1,playerB.toString());try(ResultSet r=p.executeQuery()){r.next();balB=r.getLong(1);recvB=r.getLong(2);spentB=r.getLong(3);}}
            if(balA<aPays||balB<bPays){connection.rollback();return new TradeSettlement(false,"insufficient_funds");}
            long nextA=Math.addExact(Math.subtractExact(balA,aPays),bPays),nextB=Math.addExact(Math.subtractExact(balB,bPays),aPays);
            Math.addExact(recvA,bPays);Math.addExact(recvB,aPays);Math.addExact(spentA,aPays);Math.addExact(spentB,bPays);
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=?,total_received=total_received+?,total_spent=total_spent+? WHERE id=?")){p.setLong(1,nextA);p.setLong(2,bPays);p.setLong(3,aPays);p.setString(4,playerA.toString());p.executeUpdate();p.setLong(1,nextB);p.setLong(2,aPays);p.setLong(3,bPays);p.setString(4,playerB.toString());p.executeUpdate();}
            long now=System.currentTimeMillis();String operation=tradeId.toString();
            if(aPays>0){addEntry(operation,playerA,-aPays,"TROCA",nameB,now);addEntry(operation,playerB,aPays,"TROCA",nameA,now);}
            if(bPays>0){addEntry(operation,playerB,-bPays,"TROCA",nameA,now);addEntry(operation,playerA,bPays,"TROCA",nameB,now);}
            for(byte[] item:itemsToA)insertMail(playerA,"Troca com "+nameB,item);for(byte[] item:itemsToB)insertMail(playerB,"Troca com "+nameA,item);
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO smp_trade_commits(id,created_at) VALUES(?,?)")){p.setString(1,tradeId.toString());p.setLong(2,now);p.executeUpdate();}
            connection.commit();return new TradeSettlement(true,null);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<Void> queueMailboxItem(UUID account,String name,String reason,byte[] itemData){return submit(()->{if(account==null||name==null||reason==null||itemData==null||itemData.length==0)throw new IllegalArgumentException("Item da caixa inválido");ensureAccount(account,name);insertMail(account,reason,itemData);return null;});}

    @Override public CompletableFuture<DailyResult> claimDaily(UUID account,String name,long cooldownMillis,long rewardCents,List<byte[]> items){return submit(()->{
        if(account==null||name==null||cooldownMillis<60_000||rewardCents<0||items==null||items.stream().anyMatch(x->x==null||x.length==0)||(rewardCents==0&&items.isEmpty()))throw new IllegalArgumentException("Recompensa diária inválida");
        connection.setAutoCommit(false);try{ensureAccount(account,name);long now=System.currentTimeMillis(),last=0;
            try(PreparedStatement p=connection.prepareStatement("SELECT last_claimed FROM smp_daily_claims WHERE account_id=? AND reward_key='daily'")){p.setString(1,account.toString());try(ResultSet r=p.executeQuery()){if(r.next())last=r.getLong(1);}}
            long next=last==0?now:Math.addExact(last,cooldownMillis);if(last>0&&now<next){connection.rollback();return new DailyResult(false,next,0,"cooldown");}
            if(rewardCents>0){long balance,received;try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")){p.setString(1,account.toString());try(ResultSet r=p.executeQuery()){r.next();balance=r.getLong(1);received=r.getLong(2);}}long updated=Math.addExact(balance,rewardCents);Math.addExact(received,rewardCents);try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=?,total_received=total_received+? WHERE id=?")){p.setLong(1,updated);p.setLong(2,rewardCents);p.setString(3,account.toString());p.executeUpdate();}addEntry(UUID.randomUUID().toString(),account,rewardCents,"RECOMPENSA_DIARIA","Orbit SMP",now);}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO smp_daily_claims(account_id,reward_key,last_claimed) VALUES(?,'daily',?) ON CONFLICT(account_id,reward_key) DO UPDATE SET last_claimed=excluded.last_claimed")){p.setString(1,account.toString());p.setLong(2,now);p.executeUpdate();}
            for(byte[] item:items)insertMail(account,"Recompensa diária",item);connection.commit();return new DailyResult(true,Math.addExact(now,cooldownMillis),rewardCents,null);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<BountyMutation> contributeBounty(UUID operationId,UUID sponsorId,String sponsorName,UUID targetId,String targetName,long cents,long minimum,long maxContribution,long sponsorCap,long targetCap,int maxContributions,long intervalMillis){return submit(()->{
        if(operationId==null||sponsorId==null||targetId==null||sponsorId.equals(targetId)||cents<minimum||cents<=0||cents>maxContribution||minimum<=0||maxContribution<minimum||sponsorCap<minimum||targetCap<minimum||maxContributions<1||intervalMillis<0)throw new IllegalArgumentException("Contribui\u00e7\u00e3o de ca\u00e7ada inv\u00e1lida");
        connection.setAutoCommit(false);try{long now=System.currentTimeMillis();ensureAccount(sponsorId,sponsorName);
            try(PreparedStatement p=connection.prepareStatement("SELECT total_cents,status FROM bounty_targets WHERE target_id=?")){p.setString(1,targetId.toString());try(ResultSet r=p.executeQuery()){if(r.next()&&r.getInt(2)==1){connection.rollback();return new BountyMutation("REVIEW",r.getLong(1),0);}}}
            Bounty old=readBounty(targetId);long targetTotal=old==null||old.status()==2?0:old.totalCents();if(Math.addExact(targetTotal,cents)>targetCap){connection.rollback();return new BountyMutation("TARGET_CAP",targetTotal,old==null?0:old.contributors());}
            try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM bounty_contributions WHERE id=?")){p.setString(1,operationId.toString());try(ResultSet r=p.executeQuery()){if(r.next()){Bounty b=readBounty(targetId);connection.commit();return new BountyMutation("DUPLICATE",b==null?0:b.totalCents(),b==null?0:b.contributors());}}}
            long last=0;try(PreparedStatement p=connection.prepareStatement("SELECT MAX(created_at) FROM bounty_contributions WHERE sponsor_id=? AND target_id=?")){p.setString(1,sponsorId.toString());p.setString(2,targetId.toString());try(ResultSet r=p.executeQuery()){if(r.next())last=r.getLong(1);}}
            if(last>0&&now-last<intervalMillis){connection.rollback();return new BountyMutation("COOLDOWN",0,0);}
            int recent=0;try(PreparedStatement p=connection.prepareStatement("SELECT COUNT(*) FROM bounty_contributions WHERE sponsor_id=? AND target_id=? AND created_at>=?")){p.setString(1,sponsorId.toString());p.setString(2,targetId.toString());p.setLong(3,now-intervalMillis);try(ResultSet r=p.executeQuery()){if(r.next())recent=r.getInt(1);}}
            if(recent>=maxContributions){connection.rollback();return new BountyMutation("RATE_LIMIT",0,0);}
            long ownReserved=0;try(PreparedStatement p=connection.prepareStatement("SELECT COALESCE(SUM(amount),0) FROM bounty_contributions WHERE sponsor_id=? AND target_id=? AND status=0")){p.setString(1,sponsorId.toString());p.setString(2,targetId.toString());try(ResultSet r=p.executeQuery()){if(r.next())ownReserved=r.getLong(1);}}
            if(Math.addExact(ownReserved,cents)>sponsorCap){connection.rollback();return new BountyMutation("SPONSOR_CAP",0,0);}
            long balance,spent;try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_spent FROM accounts WHERE id=?")){p.setString(1,sponsorId.toString());try(ResultSet r=p.executeQuery()){r.next();balance=r.getLong(1);spent=r.getLong(2);}}
            if(balance<cents){connection.rollback();return new BountyMutation("FUNDS",0,0);}Math.addExact(spent,cents);
            if(old==null){try(PreparedStatement p=connection.prepareStatement("INSERT INTO bounty_targets(target_id,target_name,total_cents,status,created_at,updated_at) VALUES(?,?,0,0,?,?)")){p.setString(1,targetId.toString());p.setString(2,targetName);p.setLong(3,now);p.setLong(4,now);p.executeUpdate();}}
            else if(old.status()==2){try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_targets SET target_name=?,total_cents=0,status=0,created_at=?,updated_at=? WHERE target_id=?")){p.setString(1,targetName);p.setLong(2,now);p.setLong(3,now);p.setString(4,targetId.toString());p.executeUpdate();}}
            else if(old.status()!=0){connection.rollback();return new BountyMutation("UNAVAILABLE",old.totalCents(),old.contributors());}
            try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=balance-?,total_spent=total_spent+? WHERE id=? AND balance>=?")){p.setLong(1,cents);p.setLong(2,cents);p.setString(3,sponsorId.toString());p.setLong(4,cents);if(p.executeUpdate()!=1){connection.rollback();return new BountyMutation("FUNDS",0,0);}}
            try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_targets SET target_name=?,total_cents=total_cents+?,updated_at=? WHERE target_id=? AND status=0")){p.setString(1,targetName);p.setLong(2,cents);p.setLong(3,now);p.setString(4,targetId.toString());if(p.executeUpdate()!=1)throw new SQLException("Recompensa deixou de estar ativa");}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO bounty_contributions(id,target_id,target_name,sponsor_id,sponsor_name,amount,status,source,created_at) VALUES(?,?,?,?,?,?,0,'PLAYER',?)")){p.setString(1,operationId.toString());p.setString(2,targetId.toString());p.setString(3,targetName);p.setString(4,sponsorId.toString());p.setString(5,sponsorName);p.setLong(6,cents);p.setLong(7,now);p.executeUpdate();}
            addEntry(operationId.toString(),sponsorId,-cents,"RESERVA_CACADA",targetName,now);auditBounty(sponsorId,sponsorName,"CONTRIBUTION",targetId,"operation="+operationId+"; amount="+cents+"; total="+Math.addExact(targetTotal,cents),now);Bounty result=readBounty(targetId);connection.commit();return new BountyMutation(old!=null&&old.status()==0?"INCREASED":"CREATED",result.totalCents(),result.contributors());
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<AccountLookup> findAccountByName(String name){return submit(()->{if(name==null||name.isBlank())return null;try(PreparedStatement p=connection.prepareStatement("SELECT id,last_name FROM accounts WHERE last_name=? COLLATE NOCASE ORDER BY created_at DESC LIMIT 1")){p.setString(1,name);try(ResultSet r=p.executeQuery()){return r.next()?new AccountLookup(UUID.fromString(r.getString(1)),r.getString(2)):null;}}});}

    @Override public CompletableFuture<BountySettlement> settleBounty(UUID deathId,UUID targetId,String targetName,UUID hunterId,String hunterName,String riskReason,long pairCooldownMillis){return submit(()->{
        if(deathId==null||targetId==null||hunterId==null||targetId.equals(hunterId)||pairCooldownMillis<0)throw new IllegalArgumentException("Abate de ca\u00e7ada inv\u00e1lido");
        connection.setAutoCommit(false);try{long now=System.currentTimeMillis();try(PreparedStatement p=connection.prepareStatement("SELECT status,amount FROM bounty_claims WHERE id=?")){p.setString(1,deathId.toString());try(ResultSet r=p.executeQuery()){if(r.next()){connection.rollback();return new BountySettlement("DUPLICATE",deathId,r.getLong(2),r.getInt(1)==0?"Pagamento em an\u00e1lise":"Ca\u00e7ada j\u00e1 processada");}}}
            Bounty bounty=readBounty(targetId);if(bounty==null||bounty.status()!=0||bounty.totalCents()<=0){connection.rollback();return new BountySettlement("NONE",null,0,null);}
            UUID[] pair=canonicalPair(hunterId,targetId);String reason=Objects.requireNonNullElse(riskReason,"");try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM bounty_contributions WHERE target_id=? AND sponsor_id=? AND status=0 LIMIT 1")){p.setString(1,targetId.toString());p.setString(2,hunterId.toString());try(ResultSet r=p.executeQuery()){if(r.next())reason=reason.isBlank()?"Caçador também financiou esta recompensa.":reason+"; caçador também financiou esta recompensa.";}}long last=0;try(PreparedStatement p=connection.prepareStatement("SELECT last_paid FROM bounty_pair_payouts WHERE hunter_id=? AND target_id=?")){p.setString(1,pair[0].toString());p.setString(2,pair[1].toString());try(ResultSet r=p.executeQuery()){if(r.next())last=r.getLong(1);}}
            if(last>0&&now-last<pairCooldownMillis)reason=reason.isBlank()?"Abates repetidos entre o mesmo ca\u00e7ador e alvo dentro do intervalo de prote\u00e7\u00e3o.":reason+"; abate repetido dentro do intervalo de prote\u00e7\u00e3o.";
            boolean review=!reason.isBlank();ensureAccount(hunterId,hunterName);
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO bounty_claims(id,target_id,target_name,hunter_id,hunter_name,amount,status,reason,created_at) VALUES(?,?,?,?,?,?,?,?,?)")){p.setString(1,deathId.toString());p.setString(2,targetId.toString());p.setString(3,targetName);p.setString(4,hunterId.toString());p.setString(5,hunterName);p.setLong(6,bounty.totalCents());p.setInt(7,review?0:1);p.setString(8,review?reason:"");p.setLong(9,now);p.executeUpdate();}
            if(review){try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_targets SET status=1,updated_at=? WHERE target_id=? AND status=0")){p.setLong(1,now);p.setString(2,targetId.toString());p.executeUpdate();}connection.commit();return new BountySettlement("REVIEW",deathId,bounty.totalCents(),reason);}
            creditBountyHunter(deathId,hunterId,hunterName,bounty.totalCents(),targetName,now);closeBounty(targetId,1,now);upsertBountyPair(hunterId,targetId,now);connection.commit();return new BountySettlement("PAID",deathId,bounty.totalCents(),null);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<BountySettlement> resolveBountyClaim(UUID claimId,UUID adminId,String adminName,boolean release){return submit(()->{
        if(claimId==null||adminId==null)throw new IllegalArgumentException("Revis\u00e3o administrativa inv\u00e1lida");connection.setAutoCommit(false);try{long now=System.currentTimeMillis();UUID target,hunter;String targetName,hunterName;long amount;int status;
            try(PreparedStatement p=connection.prepareStatement("SELECT target_id,target_name,hunter_id,hunter_name,amount,status FROM bounty_claims WHERE id=?")){p.setString(1,claimId.toString());try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return new BountySettlement("NOT_FOUND",claimId,0,null);}target=UUID.fromString(r.getString(1));targetName=r.getString(2);hunter=UUID.fromString(r.getString(3));hunterName=r.getString(4);amount=r.getLong(5);status=r.getInt(6);}}
            if(status!=0){connection.rollback();return new BountySettlement("ALREADY_RESOLVED",claimId,amount,null);}Bounty bounty=readBounty(target);if(bounty==null||bounty.status()!=1){connection.rollback();return new BountySettlement("NOT_FOUND",claimId,amount,null);}
            if(release){creditBountyHunter(claimId,hunter,hunterName,amount,targetName,now);closeBounty(target,1,now);upsertBountyPair(hunter,target,now);try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_claims SET status=1,reason=? WHERE id=? AND status=0")){p.setString(1,"Liberada por "+adminName);p.setString(2,claimId.toString());p.executeUpdate();}auditBounty(adminId,adminName,"CLAIM_RELEASE",target,"claim="+claimId+"; hunter="+hunter+"; amount="+amount,now);connection.commit();return new BountySettlement("PAID",claimId,amount,null);}
            refundBounty(target,adminName,now);try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_claims SET status=2,reason=? WHERE id=? AND status=0")){p.setString(1,"Cancelada por "+adminName);p.setString(2,claimId.toString());p.executeUpdate();}auditBounty(adminId,adminName,"CLAIM_CANCEL",target,"claim="+claimId+"; amount="+amount,now);connection.commit();return new BountySettlement("REFUNDED",claimId,amount,null);
        }catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    @Override public CompletableFuture<BountySettlement> cancelBounty(UUID targetId,UUID adminId,String adminName){return submit(()->{
        if(targetId==null||adminId==null)throw new IllegalArgumentException("Cancelamento inv\u00e1lido");connection.setAutoCommit(false);try{long now=System.currentTimeMillis();Bounty bounty=readBounty(targetId);if(bounty==null||bounty.status()==2){connection.rollback();return new BountySettlement("NOT_FOUND",null,0,null);}if(bounty.status()==1){connection.rollback();return new BountySettlement("REVIEW",null,bounty.totalCents(),"Resolva a an\u00e1lise administrativa primeiro.");}refundBounty(targetId,adminName,now);auditBounty(adminId,adminName,"BOUNTY_CANCEL",targetId,"amount="+bounty.totalCents(),now);connection.commit();return new BountySettlement("REFUNDED",null,bounty.totalCents(),null);}catch(Exception e){connection.rollback();throw e;}finally{connection.setAutoCommit(true);}
    });}

    private void creditBountyHunter(UUID operation,UUID hunter,String name,long amount,String targetName,long now)throws SQLException{ensureAccount(hunter,name);long balance,received;try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")){p.setString(1,hunter.toString());try(ResultSet r=p.executeQuery()){r.next();balance=r.getLong(1);received=r.getLong(2);}}long next=Math.addExact(balance,amount);Math.addExact(received,amount);try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=?,total_received=total_received+? WHERE id=?")){p.setLong(1,next);p.setLong(2,amount);p.setString(3,hunter.toString());p.executeUpdate();}addEntry(operation.toString(),hunter,amount,"RECOMPENSA_CACADA",targetName,now);}
    private void closeBounty(UUID target,int contributionStatus,long now)throws SQLException{try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_targets SET status=2,updated_at=? WHERE target_id=?")){p.setLong(1,now);p.setString(2,target.toString());p.executeUpdate();}try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_contributions SET status=? WHERE target_id=? AND status=0")){p.setInt(1,contributionStatus);p.setString(2,target.toString());p.executeUpdate();}}
    private void refundBounty(UUID target,String adminName,long now)throws SQLException{List<Refund> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,sponsor_id,sponsor_name,amount FROM bounty_contributions WHERE target_id=? AND status=0 ORDER BY created_at,id")){p.setString(1,target.toString());try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new Refund(r.getString(1),UUID.fromString(r.getString(2)),r.getString(3),r.getLong(4)));}}for(Refund row:rows){long next,received;try(PreparedStatement p=connection.prepareStatement("SELECT balance,total_received FROM accounts WHERE id=?")){p.setString(1,row.sponsor().toString());try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Conta de financiador ausente: "+row.sponsor());next=Math.addExact(r.getLong(1),row.amount());received=Math.addExact(r.getLong(2),row.amount());}}try(PreparedStatement p=connection.prepareStatement("UPDATE accounts SET balance=?,total_received=? WHERE id=?")){p.setLong(1,next);p.setLong(2,received);p.setString(3,row.sponsor().toString());p.executeUpdate();}addEntry("refund:"+row.id(),row.sponsor(),row.amount(),"REEMBOLSO_CACADA",adminName,now);try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_contributions SET status=2 WHERE id=? AND status=0")){p.setString(1,row.id());p.executeUpdate();}}try(PreparedStatement p=connection.prepareStatement("UPDATE bounty_targets SET status=2,total_cents=0,updated_at=? WHERE target_id=?")){p.setLong(1,now);p.setString(2,target.toString());p.executeUpdate();}}
    private UUID[] canonicalPair(UUID a,UUID b){return a.toString().compareTo(b.toString())<=0?new UUID[]{a,b}:new UUID[]{b,a};}
    private void upsertBountyPair(UUID hunter,UUID target,long now)throws SQLException{UUID[] pair=canonicalPair(hunter,target);try(PreparedStatement p=connection.prepareStatement("INSERT INTO bounty_pair_payouts(hunter_id,target_id,last_paid) VALUES(?,?,?) ON CONFLICT(hunter_id,target_id) DO UPDATE SET last_paid=excluded.last_paid")){p.setString(1,pair[0].toString());p.setString(2,pair[1].toString());p.setLong(3,now);p.executeUpdate();}}
    private void auditBounty(UUID actor,String name,String action,UUID target,String detail,long now)throws SQLException{try(PreparedStatement p=connection.prepareStatement("INSERT INTO bounty_audit(actor_id,actor_name,action,target_id,detail,created_at) VALUES(?,?,?,?,?,?)")){p.setString(1,actor.toString());p.setString(2,name);p.setString(3,action);p.setString(4,target.toString());p.setString(5,detail);p.setLong(6,now);p.executeUpdate();}}
    private record Refund(String id,UUID sponsor,String name,long amount){}
    private Bounty readBounty(UUID target)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT target_id,target_name,total_cents,status,created_at,updated_at,(SELECT COUNT(DISTINCT sponsor_id) FROM bounty_contributions c WHERE c.target_id=bounty_targets.target_id AND c.status=0) FROM bounty_targets WHERE target_id=?")){p.setString(1,target.toString());try(ResultSet r=p.executeQuery()){return r.next()?new Bounty(UUID.fromString(r.getString(1)),r.getString(2),r.getLong(3),r.getInt(7),r.getInt(4),r.getLong(5),r.getLong(6)):null;}}}
    @Override public CompletableFuture<Bounty> bounty(UUID target){return submit(()->readBounty(target));}
    @Override public CompletableFuture<List<Bounty>> bounties(int limit,int offset,String order){return submit(()->{String sort=switch(Objects.requireNonNullElse(order,"value").toLowerCase(Locale.ROOT)){case "recent"->"updated_at DESC";case "oldest"->"created_at ASC";default->"total_cents DESC,updated_at DESC";};List<Bounty> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT target_id FROM bounty_targets WHERE status=0 AND total_cents>0 ORDER BY "+sort+" LIMIT ? OFFSET ?")){p.setInt(1,Math.max(1,Math.min(50,limit)));p.setInt(2,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next()){Bounty b=readBounty(UUID.fromString(r.getString(1)));if(b!=null)rows.add(b);}}}return rows;});}
    @Override public CompletableFuture<List<BountyContribution>> bountyContributions(UUID account,int limit,int offset){return submit(()->{List<BountyContribution> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,target_id,target_name,sponsor_id,sponsor_name,amount,status,source,created_at FROM bounty_contributions WHERE sponsor_id=? ORDER BY created_at DESC LIMIT ? OFFSET ?")){p.setString(1,account.toString());p.setInt(2,Math.max(1,Math.min(50,limit)));p.setInt(3,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new BountyContribution(UUID.fromString(r.getString(1)),UUID.fromString(r.getString(2)),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(7),r.getString(8),r.getLong(9)));}}return rows;});}
    @Override public CompletableFuture<List<BountyClaim>> bountyClaims(UUID account,int limit,int offset){return submit(()->{List<BountyClaim> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,target_id,target_name,hunter_id,hunter_name,amount,status,reason,created_at FROM bounty_claims WHERE hunter_id=? OR target_id=? ORDER BY created_at DESC LIMIT ? OFFSET ?")){p.setString(1,account.toString());p.setString(2,account.toString());p.setInt(3,Math.max(1,Math.min(50,limit)));p.setInt(4,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(readBountyClaim(r));}}return rows;});}
    @Override public CompletableFuture<List<BountyClaim>> pendingBountyClaims(int limit,int offset){return submit(()->{List<BountyClaim> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,target_id,target_name,hunter_id,hunter_name,amount,status,reason,created_at FROM bounty_claims WHERE status=0 ORDER BY created_at LIMIT ? OFFSET ?")){p.setInt(1,Math.max(1,Math.min(50,limit)));p.setInt(2,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(readBountyClaim(r));}}return rows;});}
    @Override public CompletableFuture<List<BountyAdminRecord>> bountyAdminHistory(long since,String actorFilter,String targetFilter,int limit,int offset){return submit(()->{List<BountyAdminRecord> rows=new ArrayList<>();String sql="SELECT id,action,actor_name,target_name,amount,status,detail,created_at FROM ("+
        "SELECT id,'CONTRIBUTION' action,sponsor_name actor_name,target_name,amount,status,source detail,created_at FROM bounty_contributions UNION ALL "+
        "SELECT id,'CLAIM' action,hunter_name actor_name,target_name,amount,status,reason detail,created_at FROM bounty_claims UNION ALL "+
        "SELECT CAST(id AS TEXT) id,action,actor_name,COALESCE((SELECT target_name FROM bounty_targets b WHERE b.target_id=bounty_audit.target_id),target_id) target_name,0 amount,-1 status,detail,created_at FROM bounty_audit WHERE action<>'CONTRIBUTION') h "+
        "WHERE created_at>=? AND (?='' OR LOWER(actor_name) LIKE LOWER(?)) AND (?='' OR LOWER(target_name) LIKE LOWER(?)) ORDER BY created_at DESC LIMIT ? OFFSET ?";
        try(PreparedStatement p=connection.prepareStatement(sql)){String actor=Objects.requireNonNullElse(actorFilter,"").trim(),target=Objects.requireNonNullElse(targetFilter,"").trim();p.setLong(1,Math.max(0,since));p.setString(2,actor);p.setString(3,"%"+actor+"%");p.setString(4,target);p.setString(5,"%"+target+"%");p.setInt(6,Math.max(1,Math.min(50,limit)));p.setInt(7,Math.max(0,offset));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new BountyAdminRecord(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getLong(5),r.getInt(6),r.getString(7),r.getLong(8)));}}return rows;});}
    private BountyClaim readBountyClaim(ResultSet r)throws SQLException{return new BountyClaim(UUID.fromString(r.getString(1)),UUID.fromString(r.getString(2)),r.getString(3),UUID.fromString(r.getString(4)),r.getString(5),r.getLong(6),r.getInt(7),r.getString(8),r.getLong(9));}
    @Override public CompletableFuture<Void> saveBountySighting(BountySighting sighting,int retention){return submit(()->{try(PreparedStatement p=connection.prepareStatement("INSERT INTO bounty_sightings(id,target_id,target_name,world,dimension,x,z,seen_at,published_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?,?)")){p.setString(1,sighting.id().toString());p.setString(2,sighting.targetId().toString());p.setString(3,sighting.targetName());p.setString(4,sighting.world());p.setString(5,sighting.dimension());p.setInt(6,sighting.x());p.setInt(7,sighting.z());p.setLong(8,sighting.seenAt());p.setLong(9,sighting.publishedAt());p.setLong(10,sighting.expiresAt());p.executeUpdate();}try(PreparedStatement p=connection.prepareStatement("DELETE FROM bounty_sightings WHERE target_id=? AND id NOT IN (SELECT id FROM bounty_sightings WHERE target_id=? ORDER BY published_at DESC LIMIT ?)")){p.setString(1,sighting.targetId().toString());p.setString(2,sighting.targetId().toString());p.setInt(3,Math.max(1,retention));p.executeUpdate();}return null;});}
    @Override public CompletableFuture<List<BountySighting>> bountySightings(UUID target,int limit){return submit(()->{List<BountySighting> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,target_id,target_name,world,dimension,x,z,seen_at,published_at,expires_at FROM bounty_sightings WHERE target_id=? AND expires_at>? ORDER BY published_at DESC LIMIT ?")){p.setString(1,target.toString());p.setLong(2,System.currentTimeMillis());p.setInt(3,Math.max(1,Math.min(50,limit)));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(readBountySighting(r));}}return rows;});}
    @Override public CompletableFuture<List<BountySighting>> recentBountySightings(int limit){return submit(()->{List<BountySighting> rows=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,target_id,target_name,world,dimension,x,z,seen_at,published_at,expires_at FROM bounty_sightings WHERE expires_at>? ORDER BY published_at DESC LIMIT ?")){p.setLong(1,System.currentTimeMillis());p.setInt(2,Math.max(1,Math.min(50,limit)));try(ResultSet r=p.executeQuery()){while(r.next())rows.add(readBountySighting(r));}}return rows;});}
    private BountySighting readBountySighting(ResultSet r)throws SQLException{return new BountySighting(UUID.fromString(r.getString(1)),UUID.fromString(r.getString(2)),r.getString(3),r.getString(4),r.getString(5),r.getInt(6),r.getInt(7),r.getLong(8),r.getLong(9),r.getLong(10));}
    private void insertMail(UUID account,String reason,byte[] itemData)throws SQLException{try(PreparedStatement p=connection.prepareStatement("INSERT INTO smp_mail(id,account_id,reason,item_data,status,created_at) VALUES(?,?,?,?,0,?)")){p.setString(1,UUID.randomUUID().toString());p.setString(2,account.toString());p.setString(3,reason);p.setBytes(4,itemData);p.setLong(5,System.currentTimeMillis());p.executeUpdate();}}
    private Auction readAuction(UUID id)throws SQLException{try(PreparedStatement p=connection.prepareStatement("SELECT id,seller_id,seller_name,material,item_name,item_data,price,expires_at FROM auctions WHERE id=?")){p.setString(1,id.toString());try(ResultSet r=p.executeQuery()){return r.next()?readAuction(r):null;}}}
    private Auction readAuction(ResultSet r)throws SQLException{return new Auction(UUID.fromString(r.getString(1)),UUID.fromString(r.getString(2)),r.getString(3),r.getString(4),r.getString(5),r.getLong(7),r.getLong(8),r.getBytes(6));}

    private List<ItemLine> readItems(UUID orderId)throws SQLException{
        List<ItemLine> items=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT material,amount FROM market_order_items WHERE order_id=?")){p.setString(1,orderId.toString());try(ResultSet r=p.executeQuery()){while(r.next())items.add(new ItemLine(r.getString(1),r.getInt(2)));}}return items;
    }

    private void ensureAccount(UUID id,String name) throws SQLException {
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO accounts(id,last_name,balance,created_at) VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET last_name=excluded.last_name")){ p.setString(1,id.toString()); p.setString(2,name); p.setLong(3,startingBalance); p.setLong(4,System.currentTimeMillis()); p.executeUpdate(); }
    }
    private void addEntry(String operation,UUID id,long delta,String type,String other,long at) throws SQLException {
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO transactions(operation_id,account_id,delta,type,other_name,created_at) VALUES(?,?,?,?,?,?)")){ p.setString(1,operation);p.setString(2,id.toString());p.setLong(3,delta);p.setString(4,type);p.setString(5,other);p.setLong(6,at);p.executeUpdate(); }
    }
    private <T> CompletableFuture<T> submit(SqlTask<T> task) { return CompletableFuture.supplyAsync(() -> { try{return task.run();}catch(Exception e){throw new CompletionException(e);} },db); }
    @FunctionalInterface private interface SqlTask<T>{T run() throws Exception;}
    @Override public void close(){
        db.shutdown();
        try { if(!db.awaitTermination(3,TimeUnit.SECONDS)) db.shutdownNow(); }
        catch(InterruptedException e){Thread.currentThread().interrupt();db.shutdownNow();}
        try{connection.close();}catch(SQLException ignored){}
    }
}
