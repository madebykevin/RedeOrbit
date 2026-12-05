package net.redeorbit.smp.economy;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

/** Persistent SMP balances for currencies separate from Lumens. */
public final class WalletCurrencyStore implements AutoCloseable {
    public record Entry(String currency, long amount, String type, String otherName, long createdAt) {}

    private final ExecutorService db = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OrbitSMP-Wallet-SQLite");
        t.setDaemon(true);
        return t;
    });
    private final Connection connection;

    public WalletCurrencyStore(File file) throws SQLException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        try { Class.forName("org.sqlite.JDBC"); }
        catch (ClassNotFoundException e) { throw new SQLException("SQLite JDBC ausente", e); }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA busy_timeout=5000");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS wallet_balances (account_id TEXT NOT NULL, currency TEXT NOT NULL, last_name TEXT NOT NULL, balance INTEGER NOT NULL DEFAULT 0 CHECK(balance >= 0), PRIMARY KEY(account_id,currency))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS wallet_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, operation_id TEXT NOT NULL, account_id TEXT NOT NULL, currency TEXT NOT NULL, amount INTEGER NOT NULL, type TEXT NOT NULL, other_name TEXT NOT NULL, created_at INTEGER NOT NULL)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS wallet_transactions_account_time ON wallet_transactions(account_id,created_at DESC)");
        }
    }

    public CompletableFuture<Long> balance(UUID account, String name, String currency) {
        return submit(() -> {
            ensureAccount(account, name, currency);
            try (PreparedStatement p = connection.prepareStatement("SELECT balance FROM wallet_balances WHERE account_id=? AND currency=?")) {
                p.setString(1, account.toString()); p.setString(2, currency);
                try (ResultSet r = p.executeQuery()) { return r.next() ? r.getLong(1) : 0L; }
            }
        });
    }

    public CompletableFuture<Boolean> transfer(UUID from, String fromName, UUID to, String toName, String currency, long amount) {
        return submit(() -> {
            if (amount <= 0) throw new IllegalArgumentException("O valor precisa ser maior que zero.");
            if (from.equals(to)) throw new IllegalArgumentException("Não é possível transferir para si mesmo.");
            connection.setAutoCommit(false);
            try {
                ensureAccount(from, fromName, currency); ensureAccount(to, toName, currency);
                long current, recipient;
                try (PreparedStatement p = connection.prepareStatement("SELECT balance FROM wallet_balances WHERE account_id=? AND currency=?")) {
                    p.setString(1, from.toString()); p.setString(2, currency);
                    try (ResultSet r = p.executeQuery()) { r.next(); current = r.getLong(1); }
                }
                try (PreparedStatement p = connection.prepareStatement("SELECT balance FROM wallet_balances WHERE account_id=? AND currency=?")) {
                    p.setString(1, to.toString()); p.setString(2, currency);
                    try (ResultSet r = p.executeQuery()) { r.next(); recipient = r.getLong(1); }
                }
                if (current < amount) { connection.rollback(); return false; }
                Math.addExact(recipient, amount);
                try (PreparedStatement p = connection.prepareStatement("UPDATE wallet_balances SET balance=balance-? WHERE account_id=? AND currency=? AND balance>=?")) {
                    p.setLong(1, amount); p.setString(2, from.toString()); p.setString(3, currency); p.setLong(4, amount);
                    if (p.executeUpdate() != 1) { connection.rollback(); return false; }
                }
                try (PreparedStatement p = connection.prepareStatement("UPDATE wallet_balances SET balance=balance+? WHERE account_id=? AND currency=?")) {
                    p.setLong(1, amount); p.setString(2, to.toString()); p.setString(3, currency); p.executeUpdate();
                }
                String operation = UUID.randomUUID().toString(); long now = System.currentTimeMillis();
                addEntry(operation, from, currency, -amount, "TRANSFERÊNCIA", toName, now);
                addEntry(operation, to, currency, amount, "TRANSFERÊNCIA", fromName, now);
                connection.commit(); return true;
            } catch (Exception e) { connection.rollback(); throw e; }
            finally { connection.setAutoCommit(true); }
        });
    }

    public CompletableFuture<List<Entry>> history(UUID account, int limit) {
        return submit(() -> {
            List<Entry> rows = new ArrayList<>();
            try (PreparedStatement p = connection.prepareStatement("SELECT currency,amount,type,other_name,created_at FROM wallet_transactions WHERE account_id=? ORDER BY id DESC LIMIT ?")) {
                p.setString(1, account.toString()); p.setInt(2, Math.max(1, Math.min(50, limit)));
                try (ResultSet r = p.executeQuery()) { while (r.next()) rows.add(new Entry(r.getString(1), r.getLong(2), r.getString(3), r.getString(4), r.getLong(5))); }
            }
            return rows;
        });
    }

    private void ensureAccount(UUID account, String name, String currency) throws SQLException {
        try (PreparedStatement p = connection.prepareStatement("INSERT OR IGNORE INTO wallet_balances(account_id,currency,last_name,balance) VALUES(?,?,?,0)")) {
            p.setString(1, account.toString()); p.setString(2, currency); p.setString(3, name); p.executeUpdate();
        }
        try (PreparedStatement p = connection.prepareStatement("UPDATE wallet_balances SET last_name=? WHERE account_id=? AND currency=?")) {
            p.setString(1, name); p.setString(2, account.toString()); p.setString(3, currency); p.executeUpdate();
        }
    }

    private void addEntry(String operation, UUID account, String currency, long amount, String type, String other, long at) throws SQLException {
        try (PreparedStatement p = connection.prepareStatement("INSERT INTO wallet_transactions(operation_id,account_id,currency,amount,type,other_name,created_at) VALUES(?,?,?,?,?,?,?)")) {
            p.setString(1, operation); p.setString(2, account.toString()); p.setString(3, currency); p.setLong(4, amount); p.setString(5, type); p.setString(6, other); p.setLong(7, at); p.executeUpdate();
        }
    }

    private <T> CompletableFuture<T> submit(SqlTask<T> task) {
        return CompletableFuture.supplyAsync(() -> { try { return task.run(); } catch (Exception e) { throw new CompletionException(e); } }, db);
    }
    @FunctionalInterface private interface SqlTask<T> { T run() throws Exception; }

    @Override public void close() {
        db.shutdown();
        try { if (!db.awaitTermination(3, TimeUnit.SECONDS)) db.shutdownNow(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); db.shutdownNow(); }
        try { connection.close(); } catch (SQLException ignored) {}
    }
}
