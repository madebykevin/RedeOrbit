package net.redeorbit.creative;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

final class PlotStore implements AutoCloseable {
    record Plot(long id, int gx, int gz, UUID owner, String mergeId, String name,
                String description, boolean isPublic, double entryX, double entryY,
                double entryZ, float yaw, float pitch) {}
    record Member(UUID player, String role) {}

    private final Connection db;

    PlotStore(Path file) throws Exception {
        Files.createDirectories(file.getParent());
        Class.forName("org.sqlite.JDBC");
        db = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = db.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=5000");
            s.execute("CREATE TABLE IF NOT EXISTS plots (id INTEGER PRIMARY KEY AUTOINCREMENT, gx INTEGER NOT NULL, gz INTEGER NOT NULL, owner TEXT, merge_id TEXT, name TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', is_public INTEGER NOT NULL DEFAULT 0, entry_x REAL, entry_y REAL, entry_z REAL, yaw REAL NOT NULL DEFAULT 0, pitch REAL NOT NULL DEFAULT 0, UNIQUE(gx,gz))");
            s.execute("CREATE INDEX IF NOT EXISTS idx_plots_owner ON plots(owner)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_plots_merge ON plots(merge_id)");
            s.execute("CREATE TABLE IF NOT EXISTS members (plot_id INTEGER NOT NULL REFERENCES plots(id) ON DELETE CASCADE, player_uuid TEXT NOT NULL, role TEXT NOT NULL, PRIMARY KEY(plot_id,player_uuid))");
            s.execute("CREATE INDEX IF NOT EXISTS idx_members_player ON members(player_uuid)");
            s.execute("CREATE TABLE IF NOT EXISTS merges (merge_id TEXT PRIMARY KEY, owner TEXT NOT NULL, cells TEXT NOT NULL, formation TEXT NOT NULL, active INTEGER NOT NULL, created_at TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS audit (id INTEGER PRIMARY KEY AUTOINCREMENT, actor TEXT NOT NULL, action TEXT NOT NULL, target TEXT NOT NULL, created_at TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS operations (id TEXT PRIMARY KEY, kind TEXT NOT NULL, state TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT NOT NULL)");
        }
    }

    synchronized Plot at(int gx, int gz) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("SELECT * FROM plots WHERE gx=? AND gz=?")) {
            p.setInt(1, gx); p.setInt(2, gz);
            try (ResultSet r = p.executeQuery()) { return r.next() ? read(r) : null; }
        }
    }

    synchronized Plot byId(long id) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("SELECT * FROM plots WHERE id=?")) {
            p.setLong(1, id);
            try (ResultSet r = p.executeQuery()) { return r.next() ? read(r) : null; }
        }
    }

    synchronized List<Plot> owned(UUID owner) throws SQLException {
        List<Plot> out = new ArrayList<>();
        try (PreparedStatement p = db.prepareStatement("SELECT * FROM plots WHERE owner=? ORDER BY id")) {
            p.setString(1, owner.toString());
            try (ResultSet r = p.executeQuery()) { while (r.next()) out.add(read(r)); }
        }
        return out;
    }

    synchronized List<Plot> merged(String mergeId) throws SQLException {
        List<Plot> out = new ArrayList<>();
        try (PreparedStatement p = db.prepareStatement("SELECT * FROM plots WHERE merge_id=? ORDER BY gz,gx")) {
            p.setString(1, mergeId);
            try (ResultSet r = p.executeQuery()) { while (r.next()) out.add(read(r)); }
        }
        return out;
    }

    synchronized List<Plot> all() throws SQLException {
        List<Plot> out = new ArrayList<>();
        try (PreparedStatement p = db.prepareStatement("SELECT * FROM plots WHERE owner IS NOT NULL ORDER BY id"); ResultSet r = p.executeQuery()) {
            while (r.next()) out.add(read(r));
        }
        return out;
    }

    synchronized Plot ensureCell(int gx,int gz) throws SQLException {
        Plot plot=at(gx,gz);
        if(plot!=null)return plot;
        try(PreparedStatement p=db.prepareStatement("INSERT OR IGNORE INTO plots(gx,gz,owner,name) VALUES(?,?,NULL,'')")){
            p.setInt(1,gx);p.setInt(2,gz);p.executeUpdate();
        }
        return at(gx,gz);
    }

    synchronized Plot claim(int gx, int gz, UUID owner, String name) throws SQLException {
        Plot existing=at(gx,gz);
        if(existing!=null){
            if(existing.owner()!=null)throw new SQLException("plot already owned");
            try(PreparedStatement p=db.prepareStatement("UPDATE plots SET owner=?,name=? WHERE id=? AND owner IS NULL")){
                p.setString(1,owner.toString());p.setString(2,name);p.setLong(3,existing.id());
                if(p.executeUpdate()!=1)throw new SQLException("plot was claimed concurrently");
            }
            return byId(existing.id());
        }
        try (PreparedStatement p = db.prepareStatement("INSERT INTO plots(gx,gz,owner,name,entry_x,entry_y,entry_z) VALUES(?,?,?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            p.setInt(1, gx); p.setInt(2, gz); p.setString(3, owner.toString()); p.setString(4, name);
            p.setDouble(5, gx); p.setDouble(6, 64); p.setDouble(7, gz);
            p.executeUpdate();
            try (ResultSet k = p.getGeneratedKeys()) { return k.next() ? byId(k.getLong(1)) : at(gx, gz); }
        }
    }

    synchronized int countOwned(UUID owner) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("SELECT COUNT(*) FROM plots WHERE owner=?")) {
            p.setString(1, owner.toString()); try (ResultSet r = p.executeQuery()) { return r.next() ? r.getInt(1) : 0; }
        }
    }

    synchronized void merge(List<Plot> cells, String mergeId, String formation) throws SQLException {
        if (cells.isEmpty()) throw new SQLException("empty merge");
        String owner = cells.getFirst().owner().toString();
        String ids = cells.stream().map(p -> Long.toString(p.id())).reduce((a,b) -> a + "," + b).orElse("");
        db.setAutoCommit(false);
        try {
            Set<String> previousMerges = new HashSet<>();
            for (Plot cell : cells) if (cell.mergeId() != null) previousMerges.add(cell.mergeId());
            for (String previous : previousMerges) try (PreparedStatement p = db.prepareStatement("UPDATE merges SET active=0 WHERE merge_id=?")) {
                p.setString(1, previous); p.executeUpdate();
            }
            for (Plot cell : cells) {
                try (PreparedStatement p = db.prepareStatement("UPDATE plots SET merge_id=? WHERE id=? AND owner=?")) {
                    p.setString(1, mergeId); p.setLong(2, cell.id()); p.setString(3, owner);
                    if (p.executeUpdate() != 1) throw new SQLException("plot changed during merge");
                }
            }
            try (PreparedStatement p = db.prepareStatement("INSERT INTO merges(merge_id,owner,cells,formation,active,created_at) VALUES(?,?,?,?,1,?)")) {
                p.setString(1, mergeId); p.setString(2, owner); p.setString(3, ids); p.setString(4, formation); p.setString(5, java.time.Instant.now().toString()); p.executeUpdate();
            }
            db.commit();
        } catch (SQLException ex) { db.rollback(); throw ex; }
        finally { db.setAutoCommit(true); }
    }

    synchronized void unmerge(String mergeId) throws SQLException {
        db.setAutoCommit(false);
        try {
            try (PreparedStatement p = db.prepareStatement("UPDATE plots SET merge_id=NULL WHERE merge_id=?")) { p.setString(1, mergeId); p.executeUpdate(); }
            try (PreparedStatement p = db.prepareStatement("UPDATE merges SET active=0 WHERE merge_id=?")) { p.setString(1, mergeId); p.executeUpdate(); }
            db.commit();
        } catch (SQLException ex) { db.rollback(); throw ex; }
        finally { db.setAutoCommit(true); }
    }

    synchronized String mergeIdFor(long plotId) throws SQLException {
        Plot p = byId(plotId); return p == null ? null : p.mergeId();
    }

    synchronized String activeMerges() throws SQLException {
        StringBuilder out = new StringBuilder();
        try (Statement s = db.createStatement(); ResultSet r = s.executeQuery("SELECT merge_id,cells FROM merges WHERE active=1")) {
            while (r.next()) out.append(r.getString(1)).append('|').append(r.getString(2)).append('\n');
        }
        return out.toString();
    }

    synchronized String inactiveMerges() throws SQLException {
        StringBuilder out = new StringBuilder();
        try (Statement s = db.createStatement(); ResultSet r = s.executeQuery("SELECT merge_id,cells FROM merges WHERE active=0")) {
            while (r.next()) out.append(r.getString(1)).append('|').append(r.getString(2)).append('\n');
        }
        return out.toString();
    }

    synchronized void trust(List<Plot> cells, UUID player, String role) throws SQLException {
        db.setAutoCommit(false);
        try {
            for (Plot cell : cells) try (PreparedStatement p = db.prepareStatement("INSERT INTO members(plot_id,player_uuid,role) VALUES(?,?,?) ON CONFLICT(plot_id,player_uuid) DO UPDATE SET role=excluded.role")) {
                p.setLong(1, cell.id()); p.setString(2, player.toString()); p.setString(3, role); p.executeUpdate();
            }
            db.commit();
        } catch (SQLException ex) { db.rollback(); throw ex; }
        finally { db.setAutoCommit(true); }
    }

    synchronized void untrust(List<Plot> cells, UUID player) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("DELETE FROM members WHERE plot_id=? AND player_uuid=?")) {
            for (Plot cell : cells) { p.setLong(1, cell.id()); p.setString(2, player.toString()); p.addBatch(); }
            p.executeBatch();
        }
    }

    synchronized String memberRole(long plotId, UUID player) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("SELECT role FROM members WHERE plot_id=? AND player_uuid=?")) {
            p.setLong(1, plotId); p.setString(2, player.toString()); try (ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : null; }
        }
    }

    synchronized Set<UUID> members(long plotId) throws SQLException {
        Set<UUID> out = new LinkedHashSet<>();
        try (PreparedStatement p = db.prepareStatement("SELECT player_uuid FROM members WHERE plot_id=? ORDER BY player_uuid")) {
            p.setLong(1, plotId); try (ResultSet r = p.executeQuery()) { while (r.next()) out.add(UUID.fromString(r.getString(1))); }
        }
        return out;
    }

    synchronized boolean membersEqual(List<Plot> cells) throws SQLException {
        if (cells.size() < 2) return true;
        Set<UUID> base = members(cells.getFirst().id());
        for (int i = 1; i < cells.size(); i++) if (!base.equals(members(cells.get(i).id()))) return false;
        return true;
    }

    synchronized void rename(List<Plot> cells, String name) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("UPDATE plots SET name=? WHERE id=?")) {
            for (Plot cell : cells) { p.setString(1, name); p.setLong(2, cell.id()); p.addBatch(); } p.executeBatch();
        }
    }

    synchronized void setPublic(List<Plot> cells, boolean value) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("UPDATE plots SET is_public=? WHERE id=?")) {
            for (Plot cell : cells) { p.setInt(1, value ? 1 : 0); p.setLong(2, cell.id()); p.addBatch(); } p.executeBatch();
        }
    }

    synchronized void setEntry(List<Plot> cells, double x, double y, double z, float yaw, float pitch) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("UPDATE plots SET entry_x=?,entry_y=?,entry_z=?,yaw=?,pitch=? WHERE id=?")) {
            for (Plot cell : cells) { p.setDouble(1,x); p.setDouble(2,y); p.setDouble(3,z); p.setFloat(4,yaw); p.setFloat(5,pitch); p.setLong(6,cell.id()); p.addBatch(); } p.executeBatch();
        }
    }

    synchronized void transfer(List<Plot> cells, UUID owner) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("UPDATE plots SET owner=? WHERE id=?")) {
            for (Plot cell : cells) { p.setString(1,owner.toString()); p.setLong(2,cell.id()); p.addBatch(); } p.executeBatch();
        }
    }

    synchronized void release(List<Plot> cells) throws SQLException {
        if(cells.isEmpty())throw new SQLException("empty plot release");
        db.setAutoCommit(false);
        try{
            Set<String> merges=new HashSet<>();
            for(Plot cell:cells){
                if(cell.mergeId()!=null)merges.add(cell.mergeId());
                try(PreparedStatement p=db.prepareStatement("DELETE FROM members WHERE plot_id=?")){p.setLong(1,cell.id());p.executeUpdate();}
                try(PreparedStatement p=db.prepareStatement("UPDATE plots SET owner=NULL,merge_id=NULL,name='',description='',is_public=0,entry_x=NULL,entry_y=NULL,entry_z=NULL,yaw=0,pitch=0 WHERE id=?")){p.setLong(1,cell.id());if(p.executeUpdate()!=1)throw new SQLException("plot disappeared during release");}
            }
            for(String merge:merges)try(PreparedStatement p=db.prepareStatement("UPDATE merges SET active=0 WHERE merge_id=?")){p.setString(1,merge);p.executeUpdate();}
            db.commit();
        }catch(SQLException ex){db.rollback();throw ex;}
        finally{db.setAutoCommit(true);}
    }

    synchronized void audit(UUID actor, String action, String target) throws SQLException {
        try (PreparedStatement p = db.prepareStatement("INSERT INTO audit(actor,action,target,created_at) VALUES(?,?,?,?)")) {
            p.setString(1,actor.toString()); p.setString(2,action); p.setString(3,target); p.setString(4,java.time.Instant.now().toString()); p.executeUpdate();
        }
    }

    synchronized long count() throws SQLException {
        try (Statement s = db.createStatement(); ResultSet r = s.executeQuery("SELECT COUNT(*) FROM plots")) { return r.next() ? r.getLong(1) : 0; }
    }

    private Plot read(ResultSet r) throws SQLException {
        String owner = r.getString("owner");
        double x = r.getDouble("entry_x"), y = r.getDouble("entry_y"), z = r.getDouble("entry_z");
        return new Plot(r.getLong("id"),r.getInt("gx"),r.getInt("gz"),owner==null?null:UUID.fromString(owner),r.getString("merge_id"),r.getString("name"),r.getString("description"),r.getInt("is_public")!=0,x,y,z,r.getFloat("yaw"),r.getFloat("pitch"));
    }

    @Override public synchronized void close() throws SQLException { db.close(); }
}
