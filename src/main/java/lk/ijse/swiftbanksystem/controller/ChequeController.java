package lk.ijse.swiftbanksystem.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;
import lk.ijse.swiftbanksystem.db.DBConnection;
import lk.ijse.swiftbanksystem.tm.ChequeTM;

import java.io.File;
import java.io.PrintWriter;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ChequeController {

    // ---------- change these if your account table is named differently ----------
    private static final String ACC_TABLE = "bank_account";
    private static final String ACC_ID = "account_id";
    private static final String ACC_NO = "account_no";

    // ---------- FXML fields ----------
    @FXML private Button btnAccounts, btnAtm, btnCancel, btnCheques, btnClear, btnClearCheque,
            btnCustomers, btnDashboard, btnExport, btnIssue, btnLoans, btnLogout, btnNext,
            btnPage1, btnPage2, btnPage3, btnPrev, btnTransactions;

    @FXML private ComboBox<String> cmbStatus;

    @FXML private TableView<ChequeTM> tblCheques;
    @FXML private TableColumn<ChequeTM, String> colAccountNo, colChequeNo, colPayee, colStatus;
    @FXML private TableColumn<ChequeTM, Double> colAmount;
    @FXML private TableColumn<ChequeTM, LocalDate> colDate;

    @FXML private DatePicker dpChequeDate;
    @FXML private Label lblBranch, lblDate, lblInitials, lblSelected, lblShowing, lblTotal,
            lblUserName, lblUserRole;

    @FXML private MenuButton mbFilter;
    @FXML private MenuItem miAll, miBounced, miCleared, miPending;

    @FXML private TextField txtAccountNo, txtAmount, txtBank, txtChequeNo, txtMemo, txtPayee, txtSearch;

    // ---------- state ----------
    private static final int PAGE_SIZE = 10;
    private final ObservableList<ChequeTM> allCheques = FXCollections.observableArrayList();
    private List<ChequeTM> filtered = new ArrayList<>();
    private String statusFilter = "All";
    private int currentPage = 1;

    // ---------- status mapping (DB enum <-> UI text) ----------
    private static String toDisplay(String db) {
        if (db == null) return "Pending";
        return switch (db) {
            case "CLEARED" -> "Cleared";
            case "BOUNCED" -> "Bounced";
            case "CANCELLED" -> "Cancelled";
            default -> "Pending";   // ISSUED
        };
    }

    // ---------- init ----------
    @FXML
    public void initialize() {
        colChequeNo.setCellValueFactory(new PropertyValueFactory<>("chequeNo"));
        colAccountNo.setCellValueFactory(new PropertyValueFactory<>("accountNo"));
        colPayee.setCellValueFactory(new PropertyValueFactory<>("payee"));
        colAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
        colDate.setCellValueFactory(new PropertyValueFactory<>("issueDate"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        tblCheques.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
            if (sel != null) fillForm(sel);
        });

        cmbStatus.setItems(FXCollections.observableArrayList("Pending", "Cleared", "Bounced", "Cancelled"));
        txtSearch.textProperty().addListener((obs, o, n) -> { currentPage = 1; applyFilter(); });

        miAll.setOnAction(e -> setFilter("All"));
        miPending.setOnAction(e -> setFilter("Pending"));
        miCleared.setOnAction(e -> setFilter("Cleared"));
        miBounced.setOnAction(e -> setFilter("Bounced"));

        btnIssue.setOnAction(e -> issueCheque());
        btnClearCheque.setOnAction(e -> markCleared());
        btnCancel.setOnAction(e -> changeStatus("CANCELLED", "Cancel"));
        btnClear.setOnAction(e -> clearForm());
        btnExport.setOnAction(e -> exportCsv());

        btnPrev.setOnAction(e -> goToPage(currentPage - 1));
        btnNext.setOnAction(e -> goToPage(currentPage + 1));
        btnPage1.setOnAction(e -> goToPage(Integer.parseInt(btnPage1.getText())));
        btnPage2.setOnAction(e -> goToPage(Integer.parseInt(btnPage2.getText())));
        btnPage3.setOnAction(e -> goToPage(Integer.parseInt(btnPage3.getText())));

        txtChequeNo.setEditable(false);
        txtChequeNo.setPromptText("Auto");
        lblDate.setText(LocalDate.now().toString());
        loadCheques();
        clearForm();
    }

    // ---------- database ----------
    private void loadCheques() {
        allCheques.clear();
        String sql = "SELECT c.cheque_id, c.cheque_no, a." + ACC_NO + " AS acc_no, c.payee, c.amount, " +
                "c.issue_date, c.status FROM cheque c JOIN " + ACC_TABLE + " a ON c.account_id = a." + ACC_ID +
                " ORDER BY c.cheque_id DESC";
        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date d = rs.getDate("issue_date");
                allCheques.add(new ChequeTM(
                        rs.getInt("cheque_id"),
                        rs.getString("cheque_no"),
                        rs.getString("acc_no"),
                        rs.getString("payee"),
                        rs.getDouble("amount"),
                        d == null ? null : d.toLocalDate(),
                        toDisplay(rs.getString("status"))));
            }
        } catch (SQLException ex) {
            error("Failed to load cheques: " + ex.getMessage());
        }
        applyFilter();
    }

    private Integer findAccountId(String accountNo) throws SQLException {
        String sql = "SELECT " + ACC_ID + " FROM " + ACC_TABLE + " WHERE " + ACC_NO + " = ?";
        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, accountNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private String nextChequeNo() {
        String sql = "SELECT COALESCE(MAX(cheque_id), 0) + 1 FROM cheque";
        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return String.format("CHQ%06d", rs.getInt(1));
        } catch (SQLException ex) {
            error("Could not generate cheque no: " + ex.getMessage());
        }
        return "CHQ000001";
    }

    // ---------- actions ----------
    private void issueCheque() {
        if (txtAccountNo.getText().isBlank()
                || txtPayee.getText().isBlank() || txtAmount.getText().isBlank()
                || dpChequeDate.getValue() == null) {
            warn("Please fill in account no, payee, amount and date.");
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(txtAmount.getText().trim());
            if (amount <= 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            warn("Enter a valid amount.");
            return;
        }

        try {
            Integer accId = findAccountId(txtAccountNo.getText().trim());
            if (accId == null) {
                warn("Account " + txtAccountNo.getText().trim() + " not found.");
                return;
            }
            String chequeNo = nextChequeNo();   // must run before the insert opens its connection
            String sql = "INSERT INTO cheque (cheque_no, account_id, payee, amount, issue_date, status) " +
                    "VALUES (?,?,?,?,?,?)";
            try (Connection con = DBConnection.getInstance().getConnection();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, chequeNo);
                ps.setInt(2, accId);
                ps.setString(3, txtPayee.getText().trim());
                ps.setDouble(4, amount);
                ps.setDate(5, Date.valueOf(dpChequeDate.getValue()));
                ps.setString(6, "ISSUED");
                ps.executeUpdate();
            }
            info("Cheque issued.");
            loadCheques();
            clearForm();
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) warn("Cheque number already exists.");
            else error("Failed to issue cheque: " + ex.getMessage());
        }
    }

    // "Clear cheque" button: uses the status combo (Cleared or Bounced); defaults to Cleared
    private void markCleared() {
        String chosen = cmbStatus.getValue();
        if ("Bounced".equals(chosen)) changeStatus("BOUNCED", "Bounce");
        else changeStatus("CLEARED", "Clear");
    }

    private void changeStatus(String newStatus, String verb) {
        ChequeTM sel = tblCheques.getSelectionModel().getSelectedItem();
        if (sel == null) { warn("Select a cheque from the table first."); return; }
        if (!sel.getStatus().equals("Pending")) {
            warn("Only pending cheques can be changed.");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                verb + " cheque " + sel.getChequeNo() + "?", ButtonType.YES, ButtonType.NO);
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;

        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE cheque SET status=? WHERE cheque_id=?")) {
            ps.setString(1, newStatus);
            ps.setInt(2, sel.getChequeId());
            ps.executeUpdate();
            loadCheques();
            clearForm();
        } catch (SQLException ex) {
            error("Failed: " + ex.getMessage());
        }
    }

    private void clearForm() {
        tblCheques.getSelectionModel().clearSelection();
        txtChequeNo.setText(nextChequeNo());
        txtAccountNo.clear();
        txtPayee.clear();
        txtAmount.clear();
        txtBank.clear();
        txtMemo.clear();
        dpChequeDate.setValue(LocalDate.now());
        cmbStatus.getSelectionModel().clearSelection();
        lblSelected.setText("none");
    }

    private void fillForm(ChequeTM c) {
        txtChequeNo.setText(c.getChequeNo());
        txtAccountNo.setText(c.getAccountNo());
        txtPayee.setText(c.getPayee());
        txtAmount.setText(String.valueOf(c.getAmount()));
        dpChequeDate.setValue(c.getIssueDate());
        cmbStatus.setValue(c.getStatus());
        lblSelected.setText(c.getChequeNo());
    }

    // ---------- filter + search + paging ----------
    private void setFilter(String status) {
        statusFilter = status;
        mbFilter.setText(status);
        currentPage = 1;
        applyFilter();
    }

    private void applyFilter() {
        String q = txtSearch.getText() == null ? "" : txtSearch.getText().trim().toLowerCase();
        filtered = allCheques.stream()
                .filter(c -> statusFilter.equals("All") || c.getStatus().equalsIgnoreCase(statusFilter))
                .filter(c -> q.isEmpty()
                        || c.getChequeNo().toLowerCase().contains(q)
                        || (c.getAccountNo() != null && c.getAccountNo().toLowerCase().contains(q))
                        || (c.getPayee() != null && c.getPayee().toLowerCase().contains(q)))
                .toList();
        showPage();
    }

    private int totalPages() {
        return Math.max(1, (int) Math.ceil(filtered.size() / (double) PAGE_SIZE));
    }

    private void goToPage(int page) {
        if (page < 1 || page > totalPages()) return;
        currentPage = page;
        showPage();
    }

    private void showPage() {
        if (currentPage > totalPages()) currentPage = totalPages();
        int from = (currentPage - 1) * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, filtered.size());
        tblCheques.setItems(FXCollections.observableArrayList(filtered.subList(from, to)));

        lblTotal.setText(String.valueOf(allCheques.size()));
        lblShowing.setText(filtered.isEmpty() ? "Showing 0 of 0"
                : "Showing " + (from + 1) + "-" + to + " of " + filtered.size());

        int start = ((currentPage - 1) / 3) * 3 + 1;
        Button[] btns = {btnPage1, btnPage2, btnPage3};
        for (int i = 0; i < 3; i++) {
            int p = start + i;
            btns[i].setText(String.valueOf(p));
            btns[i].setVisible(p <= totalPages());
            btns[i].setManaged(p <= totalPages());
            btns[i].setStyle(p == currentPage ? "-fx-font-weight: bold;" : "");
        }
        btnPrev.setDisable(currentPage == 1);
        btnNext.setDisable(currentPage == totalPages());
    }

    // ---------- export ----------
    private void exportCsv() {
        FileChooser fc = new FileChooser();
        fc.setInitialFileName("cheques.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        File file = fc.showSaveDialog(btnExport.getScene().getWindow());
        if (file == null) return;
        try (PrintWriter pw = new PrintWriter(file)) {
            pw.println("Cheque No,Account No,Payee,Amount,Date,Status");
            for (ChequeTM c : filtered) {
                pw.printf("%s,%s,\"%s\",%.2f,%s,%s%n", c.getChequeNo(), c.getAccountNo(),
                        c.getPayee(), c.getAmount(), c.getIssueDate(), c.getStatus());
            }
            info("Exported " + filtered.size() + " cheques.");
        } catch (Exception ex) {
            error("Export failed: " + ex.getMessage());
        }
    }

    // ---------- alerts ----------
    private void info(String m)  { new Alert(Alert.AlertType.INFORMATION, m).show(); }
    private void warn(String m)  { new Alert(Alert.AlertType.WARNING, m).show(); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m).show(); }
}