package lk.ijse.swiftbanksystem.controller;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lk.ijse.swiftbanksystem.dao.TransactionDAO;
import lk.ijse.swiftbanksystem.model.Txn;

public class TransactionController {

    @FXML private Button btnAccounts;
    @FXML private Button btnAtm;
    @FXML private Button btnCheques;
    @FXML private Button btnClear;
    @FXML private Button btnCustomers;
    @FXML private Button btnDashboard;
    @FXML private Button btnExport;
    @FXML private Button btnLoans;
    @FXML private Button btnLogout;
    @FXML private Button btnNext;
    @FXML private Button btnPage1;
    @FXML private Button btnPage2;
    @FXML private Button btnPage3;
    @FXML private Button btnPrev;
    @FXML private Button btnSubmit;
    @FXML private Button btnTransactions;

    @FXML private ComboBox<String> cmbType;

    @FXML private TableColumn<Txn, String> colAmount;
    @FXML private TableColumn<Txn, String> colDate;
    @FXML private TableColumn<Txn, String> colFrom;
    @FXML private TableColumn<Txn, String> colStatus;
    @FXML private TableColumn<Txn, String> colTo;
    @FXML private TableColumn<Txn, String> colTxnId;
    @FXML private TableColumn<Txn, String> colType;

    @FXML private DatePicker dpDate;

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
    @FXML private MenuItem miDeposits;
    @FXML private MenuItem miTransfers;
    @FXML private MenuItem miWithdrawals;

    @FXML private TableView<Txn> tblTransactions;

    @FXML private TextField txtAmount;
    @FXML private TextField txtDescription;
    @FXML private TextField txtFromAccount;
    @FXML private TextField txtSearch;
    @FXML private TextField txtToAccount;
    @FXML private TextField txtTxnId;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TransactionDAO dao = new TransactionDAO();
    private final ObservableList<Txn> data = FXCollections.observableArrayList();
    private Txn selected;

    @FXML
    public void initialize() {
        cmbType.setItems(FXCollections.observableArrayList("DEPOSIT", "WITHDRAW", "TRANSFER"));

        colTxnId.setCellValueFactory(c -> new SimpleStringProperty(String.format("TXN-%06d", c.getValue().getTxnId())));
        colDate.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDate() == null ? "" : c.getValue().getDate().format(FMT)));
        colType.setCellValueFactory(c -> new SimpleStringProperty(displayType(c.getValue())));
        colFrom.setCellValueFactory(c -> new SimpleStringProperty(fromOf(c.getValue())));
        colTo.setCellValueFactory(c -> new SimpleStringProperty(toOf(c.getValue())));
        colAmount.setCellValueFactory(c -> new SimpleStringProperty(String.format("%,.2f", c.getValue().getAmount())));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty("Completed"));
        tblTransactions.setItems(data);

        txtTxnId.setEditable(false);
        dpDate.setDisable(true);   // the database stamps the real date and time

        btnSubmit.setOnAction(e -> safe("Submit", this::submit));
        btnClear.setOnAction(e -> safe("Clear", this::clearForm));

        miAll.setOnAction(e -> loadAll());
        miDeposits.setOnAction(e -> runList(() -> dao.getByType("DEPOSIT")));
        miWithdrawals.setOnAction(e -> runList(() -> dao.getByType("WITHDRAW")));
        miTransfers.setOnAction(e -> runList(() -> dao.getRecent(1000).stream()
                .filter(t -> isTransfer(t)).collect(Collectors.toList())));

        txtSearch.textProperty().addListener((obs, old, text) -> {
            if (text == null || text.trim().isEmpty()) {
                loadAll();
            } else {
                runList(() -> dao.search(text.trim()));
            }
        });

        tblTransactions.getSelectionModel().selectedItemProperty().addListener((obs, old, t) -> {
            if (t != null) {
                selected = t;
                txtTxnId.setText(String.format("TXN-%06d", t.getTxnId()));
                lblSelected.setText("Selected record · " + String.format("TXN-%06d", t.getTxnId()));
            }
        });

        clearForm();
        loadAll();
    }

    // ---------- submit ----------
    private void submit() {
        if (selected != null) {
            warn("A history row is selected. Click Clear first to enter a new transaction.");
            return;
        }
        String type = cmbType.getValue();
        if (type == null) { warn("Select a transaction type."); return; }

        BigDecimal amount = readAmount();
        if (amount == null) return;

        String from = normalize(txtFromAccount.getText());
        String to = normalize(txtToAccount.getText());
        String desc = txtDescription.getText().trim();

        try {
            switch (type) {
                case "DEPOSIT":
                    if (to.isEmpty()) { warn("Enter the To account for a deposit."); return; }
                    dao.deposit(to, amount, desc);
                    info("Deposit of LKR " + amount.toPlainString() + " saved to " + to + ".");
                    break;
                case "WITHDRAW":
                    if (from.isEmpty()) { warn("Enter the From account for a withdrawal."); return; }
                    dao.withdraw(from, amount, desc);
                    info("Withdrawal of LKR " + amount.toPlainString() + " saved from " + from + ".");
                    break;
                default:
                    if (from.isEmpty() || to.isEmpty()) { warn("Enter both From and To accounts for a transfer."); return; }
                    dao.transfer(from, to, amount, desc);
                    info("Transferred LKR " + amount.toPlainString() + " from " + from + " to " + to + ".");
                    break;
            }
            clearForm();
            loadAll();
        } catch (IllegalArgumentException ex) {
            warn(ex.getMessage());          // business rule: low balance, closed account...
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    // ---------- helpers ----------
    private BigDecimal readAmount() {
        String text = txtAmount.getText().trim().replace(",", "");
        if (text.isEmpty()) { warn("Enter the amount."); return null; }
        try {
            BigDecimal b = new BigDecimal(text);
            if (b.compareTo(BigDecimal.ZERO) <= 0) { warn("Amount must be more than 0."); return null; }
            if (b.scale() > 2) { warn("Amount can have at most 2 decimal places."); return null; }
            return b;
        } catch (NumberFormatException ex) {
            warn("Amount must be a number.");
            return null;
        }
    }

    // accepts ACC-000001, acc-000001, or just 1
    private String normalize(String s) {
        String t = s == null ? "" : s.trim().toUpperCase();
        if (t.isEmpty()) return "";
        if (t.matches("\\d+")) {
            return String.format("ACC-%06d", Integer.parseInt(t));
        }
        return t;
    }

    private boolean isTransfer(Txn t) {
        String d = t.getDescription();
        return d != null && d.startsWith("Transfer");
    }

    private String displayType(Txn t) {
        return isTransfer(t) ? "TRANSFER" : t.getType();
    }

    // "Transfer to ACC-000002 - note"  ->  ACC-000002
    private String otherAccount(String desc) {
        String[] parts = desc.split(" ");
        return parts.length >= 3 ? parts[2] : "-";
    }

    private String fromOf(Txn t) {
        if ("DEPOSIT".equals(t.getType())) {
            return isTransfer(t) ? otherAccount(t.getDescription()) : "-";
        }
        return t.getAccountNo();
    }

    private String toOf(Txn t) {
        if ("DEPOSIT".equals(t.getType())) {
            return t.getAccountNo();
        }
        return isTransfer(t) ? otherAccount(t.getDescription()) : "-";
    }

    private void clearForm() {
        selected = null;
        txtTxnId.clear();
        txtTxnId.setPromptText("Auto");
        cmbType.setValue(null);
        txtFromAccount.clear();
        txtToAccount.clear();
        txtAmount.clear();
        txtDescription.clear();
        dpDate.setValue(java.time.LocalDate.now());
        tblTransactions.getSelectionModel().clearSelection();
        lblSelected.setText("Selected record · none");
    }

    // ---------- loading ----------
    private interface ListLoader {
        List<Txn> load() throws SQLException;
    }

    private void runList(ListLoader loader) {
        try {
            data.setAll(loader.load());
            lblShowing.setText("Showing " + data.size() + " transactions");
            lblTotal.setText(data.size() + " transactions");
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void loadAll() { runList(() -> dao.getRecent(500)); }

    // ---------- messages ----------
    private void safe(String name, Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            ex.printStackTrace();
            new Alert(Alert.AlertType.ERROR, name + " failed: " + ex).show();
        }
    }

    private void handleSql(SQLException ex) {
        ex.printStackTrace();
        new Alert(Alert.AlertType.ERROR, "Database error: " + ex.getMessage()).show();
    }

    private void info(String m) { new Alert(Alert.AlertType.INFORMATION, m).show(); }
    private void warn(String m) { new Alert(Alert.AlertType.WARNING, m).show(); }
}

