package lk.ijse.swiftbanksystem.controller;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lk.ijse.swiftbanksystem.dao.AccountDAO;
import lk.ijse.swiftbanksystem.db.DBConnection;
import lk.ijse.swiftbanksystem.model.Account;

public class AccountController {

    private static final BigDecimal MIN_OPENING = new BigDecimal("1000");

    @FXML private Button btnAccounts;
    @FXML private Button btnAtm;
    @FXML private Button btnCheques;
    @FXML private Button btnClear;
    @FXML private Button btnClose;
    @FXML private Button btnCustomers;
    @FXML private Button btnDashboard;
    @FXML private Button btnExport;
    @FXML private Button btnIssueCard;
    @FXML private Button btnLoans;
    @FXML private Button btnLogout;
    @FXML private Button btnNext;
    @FXML private Button btnOpen;
    @FXML private Button btnPage1;
    @FXML private Button btnPage2;
    @FXML private Button btnPage3;
    @FXML private Button btnPrev;
    @FXML private Button btnTransactions;
    @FXML private Button btnUpdate;

    @FXML private ComboBox<String> cmbAccountType;
    @FXML private ComboBox<String> cmbStatus;

    @FXML private TableColumn<Account, String> colAccountNo;
    @FXML private TableColumn<Account, String> colBalance;
    @FXML private TableColumn<Account, String> colCustomerId;
    @FXML private TableColumn<Account, String> colCustomerName;
    @FXML private TableColumn<Account, String> colOpened;
    @FXML private TableColumn<Account, String> colStatus;
    @FXML private TableColumn<Account, String> colType;

    @FXML private DatePicker dpOpened;

    @FXML private Label lblBranch;
    @FXML private Label lblDate;
    @FXML private Label lblInitials;
    @FXML private Label lblSelected;
    @FXML private Label lblShowing;
    @FXML private Label lblTotal;
    @FXML private Label lblUserName;
    @FXML private Label lblUserRole;

    @FXML private MenuButton mbFilter;
    @FXML private MenuItem miAll;
    @FXML private MenuItem miCurrent;
    @FXML private MenuItem miFixed;
    @FXML private MenuItem miSavings;

    @FXML private TableView<Account> tblAccounts;

    @FXML private TextField txtAccountNo;
    @FXML private TextField txtBalance;
    @FXML private TextField txtCustomerId;
    @FXML private TextField txtRemarks;
    @FXML private TextField txtSearch;

    private final AccountDAO dao = new AccountDAO();
    private final ObservableList<Account> data = FXCollections.observableArrayList();
    private Account selected;

    @FXML
    public void initialize() {
        cmbAccountType.setItems(FXCollections.observableArrayList("SAVINGS", "CURRENT"));
        cmbStatus.setItems(FXCollections.observableArrayList("ACTIVE", "CLOSED", "FROZEN"));

        colAccountNo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAccountNo()));
        colCustomerId.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getCustomerId())));
        colCustomerName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCustomerName()));
        colType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAccountType()));
        colBalance.setCellValueFactory(c -> new SimpleStringProperty(String.format("%,.2f", c.getValue().getBalance())));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus()));
        colOpened.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getOpenedDate() == null ? "" : c.getValue().getOpenedDate().toString()));
        tblAccounts.setItems(data);

        txtAccountNo.setEditable(false);
        txtRemarks.setDisable(true);          // bank_account has no remarks column
        txtRemarks.setPromptText("Not stored");
        miFixed.setVisible(false);            // only SAVINGS and CURRENT exist in the database

        btnOpen.setOnAction(e -> openAccount());
        btnUpdate.setOnAction(e -> updateAccount());
        btnClose.setOnAction(e -> closeAccount());
        btnClear.setOnAction(e -> clearForm());
        btnIssueCard.setOnAction(e -> issueAtmCard());

        miAll.setOnAction(e -> loadAll());
        miSavings.setOnAction(e -> runList(() -> dao.getByType("SAVINGS")));
        miCurrent.setOnAction(e -> runList(() -> dao.getByType("CURRENT")));

        txtSearch.textProperty().addListener((obs, old, text) -> {
            if (text == null || text.trim().isEmpty()) {
                loadAll();
            } else {
                runList(() -> dao.search(text.trim()));
            }
        });

        tblAccounts.getSelectionModel().selectedItemProperty().addListener((obs, old, a) -> {
            if (a != null) {
                fillForm(a);
            }
        });

        clearForm();
        loadAll();
    }

    // ---------- actions ----------
    private void openAccount() {
        System.out.println("OPEN CLICKED");
        if (selected != null) {
            warn("An account is selected. Click Clear first to open a new one.");
            return;
        }
        int customerId = readCustomerId();
        if (customerId < 0) return;

        String type = cmbAccountType.getValue();
        if (type == null) { warn("Select an account type."); return; }

        BigDecimal balance = readBalance();
        if (balance == null) return;
        if (balance.compareTo(MIN_OPENING) < 0) {
            warn("Minimum opening balance is LKR 1,000.");
            return;
        }
        LocalDate opened = dpOpened.getValue() == null ? LocalDate.now() : dpOpened.getValue();

        try {
            if (!dao.customerExists(customerId)) {
                warn("Customer " + customerId + " does not exist. Add the customer first.");
                return;
            }
            String no = dao.open(customerId, type, balance, opened);
            info("Account opened. Account No = " + no);
            clearForm();
            loadAll();
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void updateAccount() {
        if (selected == null) { warn("Select an account from the table first."); return; }
        String type = cmbAccountType.getValue();
        String status = cmbStatus.getValue();
        if (type == null || status == null) { warn("Select the type and status."); return; }
        try {
            dao.update(selected.getAccountId(), type, status);
            info("Account updated.");
            clearForm();
            loadAll();
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void closeAccount() {
        if (selected == null) { warn("Select an account from the table first."); return; }
        if (selected.getBalance().compareTo(BigDecimal.ZERO) > 0) {
            warn("Balance must be 0 before closing. Withdraw the money first.");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Close account " + selected.getAccountNo() + "?", ButtonType.YES, ButtonType.NO);
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        try {
            dao.close(selected.getAccountId());
            info("Account closed.");
            clearForm();
            loadAll();
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    // ---------- ATM card ----------
    private void issueAtmCard() {
        if (selected == null) { warn("Select an account from the table first."); return; }
        if (!"ACTIVE".equals(selected.getStatus())) {
            warn("Only active accounts can get an ATM card.");
            return;
        }
        try {
            Connection con = DBConnection.getInstance().getConnection();

            // one active card per account
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT COUNT(*) FROM atm_card WHERE account_id = ? AND status = 'ACTIVE'")) {
                ps.setInt(1, selected.getAccountId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        warn("This account already has an active ATM card.");
                        return;
                    }
                }
            }

            SecureRandom rnd = new SecureRandom();
            String pin = String.format("%04d", rnd.nextInt(10000));
            String pinHash = sha256(pin);
            LocalDate expiry = LocalDate.now().plusYears(5);

            for (int attempt = 0; attempt < 5; attempt++) {
                String cardNo = "4000" + String.format("%012d",
                        Math.floorMod(rnd.nextLong(), 1_000_000_000_000L));
                try (PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO atm_card (card_no, account_id, pin_hash, expiry_date) VALUES (?,?,?,?)")) {
                    ps.setString(1, cardNo);
                    ps.setInt(2, selected.getAccountId());
                    ps.setString(3, pinHash);
                    ps.setDate(4, java.sql.Date.valueOf(expiry));
                    ps.executeUpdate();

                    new Alert(Alert.AlertType.INFORMATION,
                            "ATM card issued.\n\nCard No: " + cardNo + "\nPIN: " + pin
                            + "\nExpiry: " + expiry
                            + "\n\nNote the PIN now. It is not stored and cannot be shown again.")
                            .showAndWait();
                    return;
                } catch (SQLException ex) {
                    if (ex.getErrorCode() != 1062) throw ex;   // 1062 = duplicate card number, try another
                }
            }
            warn("Could not generate a unique card number. Try again.");
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    // same SHA-256 hex hash that AtmController checks the PIN against
    private String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder hex = new StringBuilder();
            for (byte b : md.digest(text.getBytes(StandardCharsets.UTF_8))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---------- form helpers ----------
    private int readCustomerId() {
        String text = txtCustomerId.getText().trim().replaceAll("[^0-9]", "");
        if (text.isEmpty()) { warn("Enter the customer ID."); return -1; }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            warn("Customer ID is not valid.");
            return -1;
        }
    }

    private BigDecimal readBalance() {
        String text = txtBalance.getText().trim().replace(",", "");
        if (text.isEmpty()) { warn("Enter the opening balance."); return null; }
        try {
            BigDecimal b = new BigDecimal(text);
            if (b.scale() > 2) { warn("Balance can have at most 2 decimal places."); return null; }
            return b;
        } catch (NumberFormatException ex) {
            warn("Balance must be a number.");
            return null;
        }
    }

    private void fillForm(Account a) {
        selected = a;
        txtAccountNo.setText(a.getAccountNo());
        txtCustomerId.setText(String.valueOf(a.getCustomerId()));
        txtCustomerId.setEditable(false);
        cmbAccountType.setValue(a.getAccountType());
        cmbStatus.setValue(a.getStatus());
        dpOpened.setValue(a.getOpenedDate());
        dpOpened.setDisable(true);
        txtBalance.setText(a.getBalance().toPlainString());
        txtBalance.setEditable(false);
        lblSelected.setText("Selected record · " + a.getAccountNo());
    }

    private void clearForm() {
        selected = null;
        txtAccountNo.clear();
        txtAccountNo.setPromptText("Auto");
        txtCustomerId.clear();
        txtCustomerId.setEditable(true);
        cmbAccountType.setValue(null);
        cmbStatus.setValue("ACTIVE");
        dpOpened.setValue(null);
        dpOpened.setDisable(false);
        txtBalance.clear();
        txtBalance.setEditable(true);
        txtRemarks.clear();
        tblAccounts.getSelectionModel().clearSelection();
        lblSelected.setText("Selected record · none");
    }

    // ---------- loading ----------
    private interface ListLoader {
        List<Account> load() throws SQLException;
    }

    private void runList(ListLoader loader) {
        try {
            data.setAll(loader.load());
            lblShowing.setText("Showing " + data.size() + " accounts");
            lblTotal.setText(dao.count() + " accounts");
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void loadAll() { runList(dao::getAll); }

    // ---------- messages ----------
    private void handleSql(SQLException ex) {
        ex.printStackTrace();
        new Alert(Alert.AlertType.ERROR, "Database error: " + ex.getMessage()).show();
    }

    private void info(String m) { new Alert(Alert.AlertType.INFORMATION, m).show(); }
    private void warn(String m) { new Alert(Alert.AlertType.WARNING, m).show(); }
}