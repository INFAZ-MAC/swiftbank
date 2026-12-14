
package lk.ijse.swiftbanksystem.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import lk.ijse.swiftbanksystem.db.DBConnection;
import lk.ijse.swiftbanksystem.model.Account;

public class AccountDAO {

    private static final String SELECT =
            "SELECT a.account_id, a.account_no, a.customer_id, c.full_name, a.account_type, "
          + "a.balance, a.status, a.opened_date "
          + "FROM bank_account a JOIN customer c ON c.customer_id = a.customer_id ";

    private Connection con() throws SQLException {
        return DBConnection.getInstance().getConnection();
    }

    private Account map(ResultSet rs) throws SQLException {
        Account a = new Account();
        a.setAccountId(rs.getInt("account_id"));
        a.setAccountNo(rs.getString("account_no"));
        a.setCustomerId(rs.getInt("customer_id"));
        a.setCustomerName(rs.getString("full_name"));
        a.setAccountType(rs.getString("account_type"));
        a.setBalance(rs.getBigDecimal("balance"));
        a.setStatus(rs.getString("status"));
        Date d = rs.getDate("opened_date");
        a.setOpenedDate(d == null ? null : d.toLocalDate());
        return a;
    }

    public boolean customerExists(int customerId) throws SQLException {
        try (PreparedStatement ps = con().prepareStatement("SELECT 1 FROM customer WHERE customer_id=?")) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // returns the first branch id, or -1 if the branch table is empty
    private int firstBranchId() throws SQLException {
        try (PreparedStatement ps = con().prepareStatement("SELECT MIN(branch_id) FROM branch");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                int id = rs.getInt(1);
                return rs.wasNull() ? -1 : id;
            }
            return -1;
        }
    }

    // opens an account and returns the new account number (ACC-000001 style)
    public String open(int customerId, String type, BigDecimal balance, java.time.LocalDate opened)
            throws SQLException {
        int branchId = firstBranchId();
        if (branchId == -1) {
            throw new SQLException("No branch found. Add a row to the branch table first.");
        }
        BigDecimal interest = "SAVINGS".equals(type) ? new BigDecimal("4.00") : null;
        BigDecimal overdraft = "CURRENT".equals(type) ? new BigDecimal("0.00") : null;

        String sql = "INSERT INTO bank_account (account_no, customer_id, branch_id, account_type, balance, "
                   + "interest_rate, overdraft_limit, status, opened_date) VALUES (?,?,?,?,?,?,?,'ACTIVE',?)";
        String temp = "T" + System.currentTimeMillis();
        int id;
        try (PreparedStatement ps = con().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, temp);
            ps.setInt(2, customerId);
            ps.setInt(3, branchId);
            ps.setString(4, type);
            ps.setBigDecimal(5, balance);
            ps.setBigDecimal(6, interest);
            ps.setBigDecimal(7, overdraft);
            ps.setDate(8, Date.valueOf(opened));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                id = keys.getInt(1);
            }
        }
        String accountNo = String.format("ACC-%06d", id);
        try (PreparedStatement ps = con().prepareStatement("UPDATE bank_account SET account_no=? WHERE account_id=?")) {
            ps.setString(1, accountNo);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
        return accountNo;
    }

    public boolean update(int accountId, String type, String status) throws SQLException {
        String sql = "UPDATE bank_account SET account_type=?, status=? WHERE account_id=?";
        try (PreparedStatement ps = con().prepareStatement(sql)) {
            ps.setString(1, type);
            ps.setString(2, status);
            ps.setInt(3, accountId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean close(int accountId) throws SQLException {
        try (PreparedStatement ps = con().prepareStatement(
                "UPDATE bank_account SET status='CLOSED' WHERE account_id=?")) {
            ps.setInt(1, accountId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<Account> getAll() throws SQLException {
        return query(SELECT + "ORDER BY a.account_id DESC", null);
    }

    public List<Account> getByType(String type) throws SQLException {
        return query(SELECT + "WHERE a.account_type = ? ORDER BY a.account_id DESC", new String[]{type});
    }

    public List<Account> search(String text) throws SQLException {
        String like = "%" + text + "%";
        return query(SELECT + "WHERE a.account_no LIKE ? OR CAST(a.customer_id AS CHAR) LIKE ? "
                + "OR c.full_name LIKE ? ORDER BY a.account_id DESC", new String[]{like, like, like});
    }

    public int count() throws SQLException {
        try (PreparedStatement ps = con().prepareStatement("SELECT COUNT(*) FROM bank_account");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private List<Account> query(String sql, String[] params) throws SQLException {
        List<Account> list = new ArrayList<>();
        try (PreparedStatement ps = con().prepareStatement(sql)) {
            if (params != null) {
                for (int i = 0; i < params.length; i++) {
                    ps.setString(i + 1, params[i]);
                }
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }
}