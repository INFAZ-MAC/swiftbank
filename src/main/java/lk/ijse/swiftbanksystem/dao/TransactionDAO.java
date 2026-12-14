package lk.ijse.swiftbanksystem.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import lk.ijse.swiftbanksystem.db.DBConnection;
import lk.ijse.swiftbanksystem.model.Txn;

public class TransactionDAO {

    // Business-rule problems (low balance, closed account...) are thrown as IllegalArgumentException
    private static class Acc {
        int id;
        String no;
        BigDecimal balance;
        String status;
    }

    private interface Work {
        void run(Connection con) throws SQLException;
    }

    private static final String SELECT =
            "SELECT t.txn_id, a.account_no, t.txn_type, t.amount, t.balance_after, t.description, t.txn_date "
          + "FROM transactions t JOIN bank_account a ON a.account_id = t.account_id ";

    private Connection con() throws SQLException {
        return DBConnection.getInstance().getConnection();
    }

    // ---------- operations ----------
    public void deposit(String accountNo, BigDecimal amount, String desc) throws SQLException {
        inTx(c -> {
            Acc a = lock(c, accountNo);
            apply(c, a, amount, "DEPOSIT", desc);
        });
    }

    public void withdraw(String accountNo, BigDecimal amount, String desc) throws SQLException {
        inTx(c -> {
            Acc a = lock(c, accountNo);
            apply(c, a, amount.negate(), "WITHDRAW", desc);
        });
    }

    public void transfer(String fromNo, String toNo, BigDecimal amount, String desc) throws SQLException {
        if (fromNo.equals(toNo)) {
            throw new IllegalArgumentException("From and To accounts must be different.");
        }
        inTx(c -> {
            Acc from = lock(c, fromNo);
            Acc to = lock(c, toNo);
            String note = (desc == null || desc.isEmpty()) ? "" : " - " + desc;
            apply(c, from, amount.negate(), "WITHDRAW", "Transfer to " + toNo + note);
            apply(c, to, amount, "DEPOSIT", "Transfer from " + fromNo + note);
        });
    }

    // ---------- internals ----------
    private void inTx(Work work) throws SQLException {
        Connection c = con();
        boolean old = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            work.run(c);
            c.commit();
        } catch (SQLException | RuntimeException ex) {
            c.rollback();
            throw ex;
        } finally {
            c.setAutoCommit(old);
        }
    }

    private Acc lock(Connection c, String accountNo) throws SQLException {
        String sql = "SELECT account_id, account_no, balance, status FROM bank_account "
                   + "WHERE account_no = ? FOR UPDATE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, accountNo);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Account " + accountNo + " does not exist.");
                }
                Acc a = new Acc();
                a.id = rs.getInt("account_id");
                a.no = rs.getString("account_no");
                a.balance = rs.getBigDecimal("balance");
                a.status = rs.getString("status");
                return a;
            }
        }
    }

    // signed amount: positive adds money, negative removes it
    private void apply(Connection c, Acc a, BigDecimal signed, String type, String desc) throws SQLException {
        if (!"ACTIVE".equals(a.status)) {
            throw new IllegalArgumentException("Account " + a.no + " is " + a.status + ", not ACTIVE.");
        }
        BigDecimal newBalance = a.balance.add(signed);
        if (newBalance.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Insufficient balance in " + a.no
                    + ". Available: " + a.balance.toPlainString());
        }
        try (PreparedStatement ps = c.prepareStatement("UPDATE bank_account SET balance=? WHERE account_id=?")) {
            ps.setBigDecimal(1, newBalance);
            ps.setInt(2, a.id);
            ps.executeUpdate();
        }
        String sql = "INSERT INTO transactions (account_id, txn_type, amount, balance_after, description) "
                   + "VALUES (?,?,?,?,?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, a.id);
            ps.setString(2, type);
            ps.setBigDecimal(3, signed.abs());
            ps.setBigDecimal(4, newBalance);
            ps.setString(5, desc == null || desc.isEmpty() ? null : desc);
            ps.executeUpdate();
        }
        a.balance = newBalance;
    }

    // ---------- reading ----------
    public List<Txn> getRecent(int limit) throws SQLException {
        return query(SELECT + "ORDER BY t.txn_id DESC LIMIT " + limit, null);
    }

    public List<Txn> getByType(String type) throws SQLException {
        return query(SELECT + "WHERE t.txn_type = ? ORDER BY t.txn_id DESC", new String[]{type});
    }

    public List<Txn> search(String text) throws SQLException {
        String like = "%" + text + "%";
        return query(SELECT + "WHERE CAST(t.txn_id AS CHAR) LIKE ? OR a.account_no LIKE ? "
                + "OR t.description LIKE ? ORDER BY t.txn_id DESC", new String[]{like, like, like});
    }

    public int countToday() throws SQLException {
        try (PreparedStatement ps = con().prepareStatement(
                "SELECT COUNT(*) FROM transactions WHERE DATE(txn_date) = CURDATE()");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private List<Txn> query(String sql, String[] params) throws SQLException {
        List<Txn> list = new ArrayList<>();
        try (PreparedStatement ps = con().prepareStatement(sql)) {
            if (params != null) {
                for (int i = 0; i < params.length; i++) {
                    ps.setString(i + 1, params[i]);
                }
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Txn t = new Txn();
                    t.setTxnId(rs.getInt("txn_id"));
                    t.setAccountNo(rs.getString("account_no"));
                    t.setType(rs.getString("txn_type"));
                    t.setAmount(rs.getBigDecimal("amount"));
                    t.setBalanceAfter(rs.getBigDecimal("balance_after"));
                    t.setDescription(rs.getString("description"));
                    Timestamp ts = rs.getTimestamp("txn_date");
                    t.setDate(ts == null ? null : ts.toLocalDateTime());
                    list.add(t);
                }
            }
        }
        return list;
    }
}