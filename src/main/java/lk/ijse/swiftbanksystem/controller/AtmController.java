package lk.ijse.swiftbanksystem.controller;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lk.ijse.swiftbanksystem.db.DBConnection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

public class AtmController {

    // ===================== SETTINGS =====================

    private static final int MAX_FAILED_ATTEMPTS = 3;                          // wrong PINs before the card is blocked
    private static final BigDecimal DEFAULT_DAILY_LIMIT = new BigDecimal("50000.00"); // used if the card has no limit
    private static final BigDecimal NOTE_STEP = new BigDecimal("100");         // amount must be a multiple of this

    // ===================== FXML FIELDS =====================

    @FXML
    private Button btnAccounts;

    @FXML
    private Button btnAtm;

    @FXML
    private Button btnCheques;

    @FXML
    private Button btnClear;

    @FXML
    private Button btnCustomers;

    @FXML
    private Button btnDashboard;

    @FXML
    private Button btnLoans;

    @FXML
    private Button btnLogout;

    @FXML
    private Button btnNext;

    @FXML
    private Button btnPage1;

    @FXML
    private Button btnPage2;

    @FXML
    private Button btnPage3;

    @FXML
    private Button btnPrev;

    @FXML
    private Button btnQuick10000;

    @FXML
    private Button btnQuick20000;

    @FXML
    private Button btnQuick5000;

    @FXML
    private Button btnQuick50000;

    @FXML
    private Button btnTransactions;

    @FXML
    private Button btnWithdraw;

    @FXML
    private TableColumn<Row, String> colAccountNo;

    @FXML
    private TableColumn<Row, String> colAmount;

    @FXML
    private TableColumn<Row, String> colDateTime;

    @FXML
    private TableColumn<Row, String> colStatus;

    @FXML
    private TableColumn<Row, String> colTxnId;

    @FXML
    private Label lblBalance;

    @FXML
    private Label lblBranch;

    @FXML
    private Label lblDate;

    @FXML
    private Label lblInitials;

    @FXML
    private Label lblLimit;

    @FXML
    private Label lblShowing;

    @FXML
    private Label lblTotal;

    @FXML
    private Label lblUserName;

    @FXML
    private Label lblUserRole;

    @FXML
    private MenuButton mbFilter;

    @FXML
    private MenuItem miAll;

    @FXML
    private MenuItem miFailed;

    @FXML
    private MenuItem miToday;

    @FXML
    private TableView<Row> tblWithdrawals;

    // NOTE: this box is used for the CARD NUMBER (the PIN belongs to the card)
    @FXML
    private TextField txtAccountNo;

    @FXML
    private TextField txtAmount;

    @FXML
    private PasswordField txtPin;

    @FXML
    private TextField txtSearch;

    // ===================== INTERNAL TYPES =====================

    private enum Filter { ALL, TODAY, FAILED }

    private Filter currentFilter = Filter.ALL;

    // one row of the withdrawals table
    public static class Row {
        final String txnId;
        final String accountNo;
        final String dateTime;
        final String amount;
        final String status;

        Row(String txnId, String accountNo, String dateTime, String amount, String status) {
            this.txnId = txnId;
            this.accountNo = accountNo;
            this.dateTime = dateTime;
            this.amount = amount;
            this.status = status;
        }
    }

    // a rule was broken (wrong PIN, no balance, ...). commit = keep the changes made so far
    // (needed to save a failed PIN attempt even though the withdrawal fails)
    private static class AtmException extends Exception {
        final boolean commit;

        AtmException(String message, boolean commit) {
            super(message);
            this.commit = commit;
        }
    }

    private static class Result {
        BigDecimal newBalance;
        BigDecimal dailyLimit;
        BigDecimal remainingToday;
    }

    // ===================== INIT =====================

    @FXML
    public void initialize() {
        setupTable();

        setAmountOnClick(btnQuick5000, "5000");
        setAmountOnClick(btnQuick10000, "10000");
        setAmountOnClick(btnQuick20000, "20000");
        setAmountOnClick(btnQuick50000, "50000");

        if (btnClear != null) {
            btnClear.setOnAction(e -> clearForm());
        }
        if (btnWithdraw != null) {
            btnWithdraw.setOnAction(e -> withdraw());
        }

        if (miAll != null) miAll.setOnAction(e -> setFilter(Filter.ALL, "All"));
        if (miToday != null) miToday.setOnAction(e -> setFilter(Filter.TODAY, "Today"));
        if (miFailed != null) miFailed.setOnAction(e -> setFilter(Filter.FAILED, "Failed"));

        if (txtSearch != null) {
            txtSearch.textProperty().addListener((obs, oldText, newText) -> loadTable());
        }

        loadTable();
    }

    private void setAmountOnClick(Button button, String amount) {
        if (button != null) {
            button.setOnAction(e -> {
                if (txtAmount != null) {
                    txtAmount.setText(amount);
                }
            });
        }
    }

    // ===================== TABLE =====================

    private void setupTable() {
        bindColumn(colTxnId, r -> r.txnId);
        bindColumn(colAccountNo, r -> r.accountNo);
        bindColumn(colDateTime, r -> r.dateTime);
        bindColumn(colAmount, r -> r.amount);
        bindColumn(colStatus, r -> r.status);
    }

    private void bindColumn(TableColumn<Row, String> column, Function<Row, String> getter) {
        if (column != null) {
            column.setCellValueFactory(cell -> new SimpleStringProperty(getter.apply(cell.getValue())));
        }
    }

    private void setFilter(Filter filter, String label) {
        currentFilter = filter;
        if (mbFilter != null) {
            mbFilter.setText(label);
        }
        loadTable();
    }

    private void loadTable() {
        if (tblWithdrawals == null) {
            return;
        }
        ObservableList<Row> rows = FXCollections.observableArrayList();

        // failed attempts are not stored in the transactions table, so "Failed" shows no rows
        if (currentFilter != Filter.FAILED) {
            String search = (txtSearch == null) ? "" : txtSearch.getText().trim();

            StringBuilder sql = new StringBuilder(
                    "SELECT t.txn_id, a.account_no, t.txn_date, t.amount "
                            + "FROM transactions t JOIN bank_account a ON a.account_id = t.account_id "
                            + "WHERE t.txn_type = 'ATM_WITHDRAW'");
            if (currentFilter == Filter.TODAY) {
                sql.append(" AND DATE(t.txn_date) = CURDATE()");
            }
            if (!search.isEmpty()) {
                sql.append(" AND (CAST(t.txn_id AS CHAR) LIKE ? OR a.account_no LIKE ?)");
            }
            sql.append(" ORDER BY t.txn_date DESC LIMIT 200");

            try {
                Connection con = DBConnection.getInstance().getConnection();
                try (PreparedStatement ps = con.prepareStatement(sql.toString())) {
                    if (!search.isEmpty()) {
                        String like = "%" + search + "%";
                        ps.setString(1, like);
                        ps.setString(2, like);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");
                        while (rs.next()) {
                            Timestamp ts = rs.getTimestamp("txn_date");
                            rows.add(new Row(
                                    String.valueOf(rs.getInt("txn_id")),
                                    rs.getString("account_no"),
                                    ts == null ? "-" : ts.toLocalDateTime().format(fmt),
                                    money(rs.getBigDecimal("amount")),
                                    "Success"));
                        }
                    }
                }
            } catch (SQLException ex) {
                ex.printStackTrace();
                showError("Cannot load withdrawals: " + ex.getMessage());
            }
        }

        tblWithdrawals.setItems(rows);
        if (lblShowing != null) {
            lblShowing.setText("Showing " + rows.size() + " withdrawals");
        }
    }

    // ===================== ACTIONS =====================

    private void clearForm() {
        if (txtAccountNo != null) txtAccountNo.clear();
        if (txtPin != null) txtPin.clear();
        if (txtAmount != null) txtAmount.clear();
        if (lblBalance != null) lblBalance.setText("-");
    }

    private void withdraw() {
        String cardNo = txtAccountNo.getText().trim();
        String pin = txtPin.getText();
        String amountText = txtAmount.getText().trim();

        // ---- input checks ----
        if (cardNo.isEmpty() || pin.isEmpty() || amountText.isEmpty()) {
            showWarning("Enter card number, PIN and amount.");
            return;
        }
        if (!cardNo.matches("\\d{16}")) {
            showWarning("Card number must be 16 digits.");
            return;
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(amountText).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            showWarning("Amount must be a number.");
            return;
        }
        if (amount.signum() <= 0) {
            showWarning("Amount must be more than 0.");
            return;
        }
        if (amount.remainder(NOTE_STEP).signum() != 0) {
            showWarning("Amount must be a multiple of " + NOTE_STEP.toPlainString() + ".");
            return;
        }

        // ---- database work ----
        try {
            Result result = processWithdrawal(cardNo, pin, amount);

            lblBalance.setText(money(result.newBalance));
            if (lblLimit != null) {
                lblLimit.setText(money(result.dailyLimit) + " (left today: " + money(result.remainingToday) + ")");
            }
            txtAmount.clear();
            txtPin.clear();
            loadTable();
            showInfo("Withdrawal successful.\nPay cash: " + money(amount) + "\nNew balance: " + money(result.newBalance));

        } catch (AtmException ex) {
            txtPin.clear();
            showWarning(ex.getMessage());
        } catch (Exception ex) {
            ex.printStackTrace();
            txtPin.clear();
            showError("Withdrawal failed: " + ex.getMessage());
        }
    }

    // does the whole withdrawal in ONE database transaction
    private Result processWithdrawal(String cardNo, String pin, BigDecimal amount) throws Exception {
        Connection con = DBConnection.getInstance().getConnection();
        boolean oldAutoCommit = con.getAutoCommit();
        con.setAutoCommit(false);

        try {
            // 1. find the card (row is locked until commit/rollback)
            int cardId = 0;
            int accountId = 0;
            String pinHash = null;
            Date expiry = null;
            BigDecimal dailyLimit = null;
            String cardStatus = null;
            int failedAttempts = 0;

            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT card_id, account_id, pin_hash, expiry_date, daily_limit, status, failed_attempts "
                            + "FROM atm_card WHERE card_no = ? FOR UPDATE")) {
                ps.setString(1, cardNo);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new AtmException("Card not found.", false);
                    }
                    cardId = rs.getInt("card_id");
                    accountId = rs.getInt("account_id");
                    pinHash = rs.getString("pin_hash");
                    expiry = rs.getDate("expiry_date");
                    dailyLimit = rs.getBigDecimal("daily_limit");
                    cardStatus = rs.getString("status");
                    failedAttempts = rs.getInt("failed_attempts");
                }
            }

            if (dailyLimit == null) {
                dailyLimit = DEFAULT_DAILY_LIMIT;
            }

            // 2. card status and expiry
            if ("BLOCKED".equals(cardStatus)) {
                throw new AtmException("This card is blocked.", false);
            }
            if ("EXPIRED".equals(cardStatus)) {
                throw new AtmException("This card has expired.", false);
            }
            if (expiry != null && expiry.toLocalDate().isBefore(LocalDate.now())) {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE atm_card SET status = 'EXPIRED' WHERE card_id = ?")) {
                    ps.setInt(1, cardId);
                    ps.executeUpdate();
                }
                throw new AtmException("This card has expired.", true);
            }

            // 3. PIN check (wrong PIN is counted and SAVED, even though the withdrawal fails)
            if (!pinMatches(pin, pinHash)) {
                int attempts = failedAttempts + 1;
                boolean block = attempts >= MAX_FAILED_ATTEMPTS;
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE atm_card SET failed_attempts = ?, status = ? WHERE card_id = ?")) {
                    ps.setInt(1, attempts);
                    ps.setString(2, block ? "BLOCKED" : "ACTIVE");
                    ps.setInt(3, cardId);
                    ps.executeUpdate();
                }
                if (block) {
                    throw new AtmException("Wrong PIN. The card is now blocked.", true);
                }
                throw new AtmException("Wrong PIN. Attempts left: " + (MAX_FAILED_ATTEMPTS - attempts), true);
            }
            if (failedAttempts > 0) {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE atm_card SET failed_attempts = 0 WHERE card_id = ?")) {
                    ps.setInt(1, cardId);
                    ps.executeUpdate();
                }
            }

            // 4. account (row is locked, so two withdrawals cannot run at the same time)
            BigDecimal balance = BigDecimal.ZERO;
            String accountStatus = null;
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT balance, status FROM bank_account WHERE account_id = ? FOR UPDATE")) {
                ps.setInt(1, accountId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new AtmException("Account not found for this card.", false);
                    }
                    balance = rs.getBigDecimal("balance");
                    accountStatus = rs.getString("status");
                }
            }
            if (accountStatus != null && !"ACTIVE".equals(accountStatus)) {
                throw new AtmException("Account is " + accountStatus.toLowerCase() + ". Withdrawal not allowed.", true);
            }

            // 5. daily limit (today's ATM withdrawals on this card)
            BigDecimal todayTotal = BigDecimal.ZERO;
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT COALESCE(SUM(amount), 0) FROM transactions "
                            + "WHERE card_id = ? AND txn_type = 'ATM_WITHDRAW' AND DATE(txn_date) = CURDATE()")) {
                ps.setInt(1, cardId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        todayTotal = rs.getBigDecimal(1);
                    }
                }
            }
            BigDecimal remaining = dailyLimit.subtract(todayTotal);
            if (amount.compareTo(remaining) > 0) {
                throw new AtmException("Daily limit exceeded.\nLeft today: " + money(remaining.max(BigDecimal.ZERO)), true);
            }

            // 6. balance
            if (amount.compareTo(balance) > 0) {
                throw new AtmException("Insufficient balance.", true);
            }

            // 7. reduce balance + save the transaction
            BigDecimal newBalance = balance.subtract(amount);
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE bank_account SET balance = ? WHERE account_id = ?")) {
                ps.setBigDecimal(1, newBalance);
                ps.setInt(2, accountId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO transactions (account_id, card_id, txn_type, amount, balance_after, description) "
                            + "VALUES (?, ?, 'ATM_WITHDRAW', ?, ?, ?)")) {
                ps.setInt(1, accountId);
                ps.setInt(2, cardId);
                ps.setBigDecimal(3, amount);
                ps.setBigDecimal(4, newBalance);
                ps.setString(5, "ATM withdrawal");
                ps.executeUpdate();
            }

            con.commit();

            Result result = new Result();
            result.newBalance = newBalance;
            result.dailyLimit = dailyLimit;
            result.remainingToday = remaining.subtract(amount);
            return result;

        } catch (AtmException ex) {
            if (ex.commit) {
                con.commit();
            } else {
                con.rollback();
            }
            throw ex;
        } catch (Exception ex) {
            con.rollback();
            throw ex;
        } finally {
            con.setAutoCommit(oldAutoCommit);   // always give the shared connection back as it was
        }
    }

    // ===================== PIN CHECK =====================

    // supports BCrypt hashes (start with $2) and SHA-256 hex hashes
    private boolean pinMatches(String pin, String storedHash) throws Exception {
        if (storedHash == null || storedHash.isEmpty()) {
            return false;
        }

        if (storedHash.startsWith("$2")) {
            try {
                Class<?> bcrypt = Class.forName("org.mindrot.jbcrypt.BCrypt");
                return (Boolean) bcrypt.getMethod("checkpw", String.class, String.class)
                        .invoke(null, pin, storedHash);
            } catch (ClassNotFoundException ex) {
                throw new IllegalStateException(
                        "PIN is stored with BCrypt but the jBCrypt library is missing. "
                                + "Add org.mindrot:jbcrypt:0.4 to pom.xml.");
            }
        }

        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(pin.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString().equalsIgnoreCase(storedHash);
    }

    // ===================== HELPERS =====================

    private String money(BigDecimal value) {
        if (value == null) {
            return "Rs. 0.00";
        }
        return String.format("Rs. %,.2f", value);
    }

    private void showWarning(String message) {
        new Alert(Alert.AlertType.WARNING, message).show();
    }

    private void showInfo(String message) {
        new Alert(Alert.AlertType.INFORMATION, message).show();
    }

    private void showError(String message) {
        new Alert(Alert.AlertType.ERROR, message).show();
    }
}