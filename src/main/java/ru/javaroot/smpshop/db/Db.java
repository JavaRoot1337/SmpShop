package ru.javaroot.smpshop.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.Plugin;
import ru.javaroot.smpshop.cfg.Cfg;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public final class Db {
    private final Plugin plug;
    private final String fileName;
    private final int timeoutSec;
    private final int shutdownTimeoutSec;
    private final Cfg.DbCfg dbCfg;
    private volatile Thread worker;
    private final ExecutorService queue = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(runnable, "SmpShop-SQLite");
        t.setDaemon(true);
        worker = t;
        return t;
    });
    private final ExecutorService mysqlExec;
    private final Object lock = new Object();
    private HikariDataSource sqlitePool;
    private HikariDataSource mysqlPool;
    private volatile State state = State.NEW;

    public Db(Plugin plug, String fileName, int timeoutSec, int shutdownTimeoutSec) {
        this(plug, fileName, timeoutSec, shutdownTimeoutSec, null);
    }

    public Db(Plugin plug, Cfg cfg) {
        this(plug, cfg.sqliteFile(), cfg.txTimeoutSec(), cfg.shutdownTimeoutSec(), cfg.dbCfg());
    }

    private Db(Plugin plug, String fileName, int timeoutSec, int shutdownTimeoutSec, Cfg.DbCfg dbCfg) {
        this.plug = plug;
        this.fileName = fileName;
        this.timeoutSec = timeoutSec;
        this.shutdownTimeoutSec = shutdownTimeoutSec;
        this.dbCfg = dbCfg;
        if (dbCfg != null && dbCfg.isMysql()) {
            AtomicInteger idx = new AtomicInteger(1);
            int threads = Math.min(4, dbCfg.poolSize());
            this.mysqlExec = Executors.newFixedThreadPool(threads, r -> {
                Thread t = new Thread(r, "SmpShop-MySQL-" + idx.getAndIncrement());
                t.setDaemon(true);
                return t;
            });
        } else {
            this.mysqlExec = null;
        }
    }

    public boolean isMysql() {
        return dbCfg != null && dbCfg.isMysql();
    }

    public CompletableFuture<Void> start() {
        synchronized (lock) {
            if (state != State.NEW) {
                return CompletableFuture.failedFuture(new IllegalStateException("База данных уже запущена"));
            }
            state = State.STARTING;
            return CompletableFuture.runAsync(this::init, queue);
        }
    }

    private void init() {
        try {
            File file = new File(plug.getDataFolder(), fileName);
            File parent = file.getParentFile();
            if (!parent.exists() && !parent.mkdirs()) {
                throw new SQLException("Не удалось создать папку базы данных");
            }
            Path dbFile = file.toPath().toAbsolutePath().normalize();
            HikariConfig hc = new HikariConfig();
            hc.setPoolName("SmpShop-SQLite");
            hc.setDriverClassName("org.sqlite.JDBC");
            hc.setJdbcUrl("jdbc:sqlite:" + dbFile);
            hc.setMaximumPoolSize(1);
            hc.setMinimumIdle(1);
            hc.setConnectionTimeout(Math.max(5000L, timeoutSec * 1000L));
            hc.setConnectionInitSql("PRAGMA foreign_keys = ON; PRAGMA busy_timeout = " + (timeoutSec * 1000L));

            sqlitePool = new HikariDataSource(hc);
            try (Connection c = sqlitePool.getConnection()) {
                configureSqlite(c);
                new DbMig().apply(c, dbFile);
            }

            if (isMysql()) {
                initMysql();
            }

            synchronized (lock) {
                if (state == State.CLOSING || state == State.CLOSED) {
                    closeResources();
                    return;
                }
                state = State.READY;
            }
        } catch (Throwable ex) {
            closeResources();
            synchronized (lock) {
                if (state != State.CLOSING && state != State.CLOSED) {
                    state = State.FAILED;
                }
            }
            throw new CompletionException(new IllegalStateException("Не удалось запустить базу данных", ex));
        }
    }

    private void initMysql() throws SQLException {
        HikariConfig mc = new HikariConfig();
        mc.setPoolName("SmpShop-MySQL");
        mc.setDriverClassName(com.mysql.cj.jdbc.Driver.class.getName());
        String url = "jdbc:mysql://" + dbCfg.host() + ":" + dbCfg.port() + "/" + dbCfg.database()
                + "?useSSL=" + dbCfg.useSsl() + "&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        mc.setJdbcUrl(url);
        mc.setUsername(dbCfg.user());
        mc.setPassword(dbCfg.password());
        mc.setMaximumPoolSize(dbCfg.poolSize());
        mc.setMinimumIdle(Math.min(2, dbCfg.poolSize()));
        mc.setMaxLifetime(dbCfg.maxLifetimeMin() * 60_000L);
        mc.setConnectionTimeout(Math.max(5000L, timeoutSec * 1000L));
        mc.addDataSourceProperty("cachePrepStmts", "true");
        mc.addDataSourceProperty("prepStmtCacheSize", "250");
        mc.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        mc.addDataSourceProperty("useServerPrepStmts", "true");
        mc.addDataSourceProperty("rewriteBatchedStatements", "true");

        mysqlPool = new HikariDataSource(mc);
        try (Connection c = mysqlPool.getConnection()) {
            DbMig.applySrvMysql(c);
        }
    }

    public <T> CompletableFuture<T> submit(SqlWork<T> work) {
        return submitOn(queue, sqlitePool, work, "SQLite");
    }

    public <T> CompletableFuture<T> submitSrv(SqlWork<T> work) {
        if (isMysql()) {
            return submitOn(mysqlExec, mysqlPool, work, "MySQL");
        }
        return submit(work);
    }

    private <T> CompletableFuture<T> submitOn(ExecutorService exec, HikariDataSource pool,
                                              SqlWork<T> work, String label) {
        synchronized (lock) {
            if (state != State.READY) {
                return CompletableFuture.failedFuture(new IllegalStateException(label + " не готов к работе"));
            }
        }
        try {
            return CompletableFuture.supplyAsync(() -> {
                if (pool == null || pool.isClosed()) {
                    throw new IllegalStateException("Пул " + label + " закрыт");
                }
                try (Connection c = pool.getConnection()) {
                    return work.run(c);
                } catch (SQLException ex) {
                    throw new IllegalStateException("Ошибка запроса " + label, ex);
                }
            }, exec);
        } catch (RejectedExecutionException ex) {
            return CompletableFuture.failedFuture(new IllegalStateException(label + " останавливается", ex));
        }
    }

    public <T> T tx(Connection c, TxWork<T> action) throws SQLException {
        boolean autoCommit = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            T res = action.run();
            c.commit();
            return res;
        } catch (SQLException | RuntimeException ex) {
            try {
                c.rollback();
            } catch (SQLException rollbackEx) {
                ex.addSuppressed(rollbackEx);
            }
            throw ex;
        } finally {
            try {
                c.setAutoCommit(autoCommit);
            } catch (SQLException restoreEx) {
                plug.getLogger().log(Level.WARNING, "Не удалось вернуть autoCommit в БД", restoreEx);
            }
        }
    }

    public void close() {
        synchronized (lock) {
            if (state == State.CLOSING || state == State.CLOSED) {
                return;
            }
            state = State.CLOSING;
        }
        shutdownPoolExec(mysqlExec, "MySQL");
        if (Thread.currentThread() == worker) {
            closeResources();
            queue.shutdown();
            synchronized (lock) {
                state = State.CLOSED;
            }
            return;
        }
        if (!queue.isShutdown()) {
            try {
                queue.submit(this::closeResources);
                queue.shutdown();
                if (!queue.awaitTermination(shutdownTimeoutSec, TimeUnit.SECONDS)) {
                    queue.shutdownNow();
                    closeResources();
                    plug.getLogger().warning("Таймаут остановки очереди БД");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                queue.shutdownNow();
                closeResources();
            }
        }
        synchronized (lock) {
            state = State.CLOSED;
        }
    }

    private void shutdownPoolExec(ExecutorService exec, String label) {
        if (exec == null || exec.isShutdown()) {
            return;
        }
        exec.shutdown();
        try {
            if (!exec.awaitTermination(shutdownTimeoutSec, TimeUnit.SECONDS)) {
                exec.shutdownNow();
                plug.getLogger().warning("Таймаут остановки очереди " + label);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            exec.shutdownNow();
        }
    }

    private void configureSqlite(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA journal_mode = WAL");
            st.execute("PRAGMA synchronous = NORMAL");
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = " + timeoutSec * 1000L);
        }
    }

    private void closeResources() {
        closePool(mysqlPool, "MySQL");
        mysqlPool = null;
        closePool(sqlitePool, "SQLite");
        sqlitePool = null;
    }

    private void closePool(HikariDataSource pool, String label) {
        if (pool != null && !pool.isClosed()) {
            try {
                pool.close();
            } catch (RuntimeException ex) {
                plug.getLogger().log(Level.WARNING, "Не удалось закрыть пул " + label, ex);
            }
        }
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T run(Connection c) throws SQLException;
    }

    @FunctionalInterface
    public interface TxWork<T> {
        T run() throws SQLException;
    }

    private enum State {
        NEW, STARTING, READY, FAILED, CLOSING, CLOSED
    }
}
