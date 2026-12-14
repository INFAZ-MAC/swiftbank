package lk.ijse.swiftbanksystem.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;
import lk.ijse.swiftbanksystem.db.DBConnection;   
import lk.ijse.swiftbanksystem.tm.LoanTM;

import java.io.File;
import java.io.PrintWriter;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class LoanController {

    // ---------- FXML fields ----------
    @FXML private Button btnAccounts, btnApply, btnAtm, btnCalculate, btnCheques, btnClear,
            btnCustomers, btnDashboard, btnDelete, btnExport, btnLoans, btnLogout, btnNext,
            btnPage1, btnPage2, btnPage3, btnPrev, btnTransactions, btnUpdate;

    @FXML private ComboBox<String> cmbLoanType;

    @FXML private TableView<LoanTM> tblLoans;
    @FXML private TableColumn<LoanTM, Integer> colLoanId, colCustomerId, colTerm;
    @FXML private TableColumn<LoanTM, String> colType, colStatus;
    @FXML private TableColumn<LoanTM, Double> colAmount, colRate, colInstallment;

    @FXML private DatePicker dpStart;
    @FXML private Label lblBranch, lblDate, lblInitials, lblSelected, lblShowing, lblTotal,
            lblUserName, lblUserRole;

    @FXML private MenuButton mbFilter;
    @FXML private MenuItem miActive, miAll, miPending, miSettled;

    @FXML private TextField txtAmount, txtCustomerId, txtDuration, txtInstallment,
            txtLoanId, txtRate, txtSearch;

    // ---------- state ----------
    private static final int PAGE_SIZE = 10;

    private static final Map<String, Double> DEFAULT_RATES = Map.of(
            "Personal", 14.0,
            "Housing", 9.5,
            "Vehicle", 12.0,
            "Education", 7.5,
            "Business", 13.0
    );

    private final ObservableList<LoanTM> allLoans = FXCollections.observableArrayList();
    private List<LoanTM> filteredLoans = new ArrayList<>();
    private String statusFilter = "All";
    private int currentPage = 1;

    // ---------- status mapping (DB enum <-> UI text) ----------
    private static String toDisplay(String db) {
        if (db == null) return "Pending";
        return switch (db) {
            case "APPROVED" -> "Active";
            case "CLOSED" -> "Settled";
            case "REJECTED" -> "Rejected";
            default -> "Pending";
        };
    }

    // ---------- init ----------
    @FXML
    public void initialize() {
        setupTable();
        setupInputs();
        setupFilterMenu();
        setupButtons();

        lblDate.setText(LocalDate.now().toString());
        loadLoans();
        clearForm();
    }

    private void setupTable() {
        colLoanId.setCellValueFactory(new PropertyValueFactory<>("loanId"));
        colCustomerId.setCellValueFactory(new PropertyValueFactory<>("customerId"));
        colType.setCellValueFactory(new PropertyValueFactory<>("type"));
        colAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
        colRate.setCellValueFactory(new PropertyValueFactory<>("rate"));
        colTerm.setCellValueFactory(new PropertyValueFactory<>("term"));
        colInstallment.setCellValueFactory(new PropertyValueFactory<>("installment"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        tblLoans.getSelectionModel().selectedItemProperty().addListener((obs, old, sel) -> {
            if (sel != null) fillForm(sel);
        });
    }

    private void setupInputs() {
        cmbLoanType.setItems(FXCollections.observableArrayList(
                DEFAULT_RATES.keySet().stream().sorted().toList()));
        cmbLoanType.setOnAction(e -> {
            Double r = DEFAULT_RATES.get(cmbLoanType.getValue());
            if (r != null) txtRate.setText(String.valueOf(r));
        });

        txtLoanId.setEditable(false);
        txtLoanId.setPromptText("Auto");
        txtInstallment.setEditable(false);

        txtSearch.textProperty().addListener((obs, o, n) -> { currentPage = 1; applyFilter(); });
    }

    private void setupFilterMenu() {
        miAll.setOnAction(e -> setFilter("All"));
        miActive.setOnAction(e -> setFilter("Active"));
        miPending.setOnAction(e -> setFilter("Pending"));
        miSettled.setOnAction(e -> setFilter("Settled"));
    }

    private void setupButtons() {
        btnCalculate.setOnAction(e -> calculateInstallment());
        btnApply.setOnAction(e -> applyLoan());
        btnUpdate.setOnAction(e -> updateLoan());
        btnDelete.setOnAction(e -> deleteLoan());
        btnClear.setOnAction(e -> clearForm());
        btnExport.setOnAction(e -> exportCsv());

        btnPrev.setOnAction(e -> goToPage(currentPage - 1));
        btnNext.setOnAction(e -> goToPage(currentPage + 1));
        btnPage1.setOnAction(e -> goToPage(Integer.parseInt(btnPage1.getText())));
        btnPage2.setOnAction(e -> goToPage(Integer.parseInt(btnPage2.getText())));
        btnPage3.setOnAction(e -> goToPage(Integer.parseInt(btnPage3.getText())));
    }

    // ---------- database ----------
    private void loadLoans() {
        allLoans.clear();
        String sql = "SELECT loan_id, customer_id, loan_type, principal, interest_rate, term_months, " +
                "total_payable, status, applied_date FROM loan ORDER BY loan_id DESC";
        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int term = rs.getInt("term_months");
                double installment = term > 0 ? rs.getDouble("total_payable") / term : 0;
                allLoans.add(new LoanTM(
                        rs.getInt("loan_id"),
                        rs.getInt("customer_id"),
                        rs.getString("loan_type"),
                        rs.getDouble("principal"),
                        rs.getDouble("interest_rate"),
                        term,
                        installment,
                        toDisplay(rs.getString("status")),
                        rs.getDate("applied_date").toLocalDate()));
            }
        } catch (SQLException ex) {
            error("Failed to load loans: " + ex.getMessage());
        }
        applyFilter();
    }

    private boolean customerExists(int id) throws SQLException {
        String sql = "SELECT 1 FROM customer WHERE customer_id = ?";
        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ---------- actions ----------
    private void calculateInstallment() {
        try {
            double p = Double.parseDouble(txtAmount.getText().trim());
            double annualRate = Double.parseDouble(txtRate.getText().trim());
            int n = Integer.parseInt(txtDuration.getText().trim());
            if (p <= 0 || n <= 0 || annualRate < 0) throw new NumberFormatException();

            double r = annualRate / 12 / 100;
            double emi = (r == 0) ? p / n
                    : p * r * Math.pow(1 + r, n) / (Math.pow(1 + r, n) - 1);
            txtInstallment.setText(String.format("%.2f", emi));
        } catch (NumberFormatException ex) {
            txtInstallment.clear();
            warn("Enter a valid amount, interest rate and duration (months).");
        }
    }

    private boolean validateForm() {
        if (txtCustomerId.getText().isBlank() || cmbLoanType.getValue() == null
                || txtAmount.getText().isBlank() || txtRate.getText().isBlank()
                || txtDuration.getText().isBlank() || dpStart.getValue() == null) {
            warn("Please fill in all fields.");
            return false;
        }
        try {
            Integer.parseInt(txtCustomerId.getText().trim());
        } catch (NumberFormatException ex) {
            warn("Customer ID must be a number.");
            return false;
        }
        calculateInstallment();
        return !txtInstallment.getText().isBlank();
    }

    private void applyLoan() {
        if (!validateForm()) return;
        try {
            int custId = Integer.parseInt(txtCustomerId.getText().trim());
            if (!customerExists(custId)) {
                warn("Customer " + custId + " does not exist.");
                return;
            }
            int term = Integer.parseInt(txtDuration.getText().trim());
            double totalPayable = Math.round(Double.parseDouble(txtInstallment.getText()) * term * 100) / 100.0;

            String sql = "INSERT INTO loan (customer_id, loan_type, principal, interest_rate, term_months, " +
                    "total_payable, outstanding, status, applied_date) VALUES (?,?,?,?,?,?,?,?,?)";
            try (Connection con = DBConnection.getInstance().getConnection();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, custId);
                ps.setString(2, cmbLoanType.getValue());
                ps.setDouble(3, Double.parseDouble(txtAmount.getText().trim()));
                ps.setDouble(4, Double.parseDouble(txtRate.getText().trim()));
                ps.setInt(5, term);
                ps.setDouble(6, totalPayable);
                ps.setDouble(7, totalPayable);          
                ps.setString(8, "PENDING");
                ps.setDate(9, Date.valueOf(dpStart.getValue()));
                ps.executeUpdate();
            }
            info("Loan application submitted.");
            loadLoans();
            clearForm();
        } catch (SQLException ex) {
            error("Failed to save loan: " + ex.getMessage());
        }
    }

    private void updateLoan() {
        LoanTM sel = tblLoans.getSelectionModel().getSelectedItem();
        if (sel == null) { warn("Select a loan from the table first."); return; }
        if (!sel.getStatus().equals("Pending")) {
            warn("Only pending loans can be edited.");
            return;
        }
        if (!validateForm()) return;
        try {
            int custId = Integer.parseInt(txtCustomerId.getText().trim());
            if (!customerExists(custId)) {
                warn("Customer " + custId + " does not exist.");
                return;
            }
            int term = Integer.parseInt(txtDuration.getText().trim());
            double totalPayable = Math.round(Double.parseDouble(txtInstallment.getText()) * term * 100) / 100.0;

            String sql = "UPDATE loan SET customer_id=?, loan_type=?, principal=?, interest_rate=?, " +
                    "term_months=?, total_payable=?, outstanding=?, applied_date=? WHERE loan_id=?";
            try (Connection con = DBConnection.getInstance().getConnection();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, custId);
                ps.setString(2, cmbLoanType.getValue());
                ps.setDouble(3, Double.parseDouble(txtAmount.getText().trim()));
                ps.setDouble(4, Double.parseDouble(txtRate.getText().trim()));
                ps.setInt(5, term);
                ps.setDouble(6, totalPayable);
                ps.setDouble(7, totalPayable);
                ps.setDate(8, Date.valueOf(dpStart.getValue()));
                ps.setInt(9, sel.getLoanId());
                ps.executeUpdate();
            }
            info("Loan updated.");
            loadLoans();
            clearForm();
        } catch (SQLException ex) {
            error("Failed to update loan: " + ex.getMessage());
        }
    }

    private void deleteLoan() {
        LoanTM sel = tblLoans.getSelectionModel().getSelectedItem();
        if (sel == null) { warn("Select a loan from the table first."); return; }
        if (!sel.getStatus().equals("Pending") && !sel.getStatus().equals("Rejected")) {
            warn("Only pending or rejected loans can be deleted.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete loan " + sel.getLoanId() + "?", ButtonType.YES, ButtonType.NO);
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;

        try (Connection con = DBConnection.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM loan WHERE loan_id=?")) {
            ps.setInt(1, sel.getLoanId());
            ps.executeUpdate();
            loadLoans();
            clearForm();
        } catch (SQLException ex) {
            error("Failed to delete loan: " + ex.getMessage());
        }
    }

    private void clearForm() {
        tblLoans.getSelectionModel().clearSelection();
        txtLoanId.clear();
        txtCustomerId.clear();
        cmbLoanType.getSelectionModel().clearSelection();
        txtAmount.clear();
        txtRate.clear();
        txtDuration.clear();
        txtInstallment.clear();
        dpStart.setValue(LocalDate.now());
        lblSelected.setText("None");
    }

    private void fillForm(LoanTM l) {
        txtLoanId.setText(String.valueOf(l.getLoanId()));
        txtCustomerId.setText(String.valueOf(l.getCustomerId()));
        cmbLoanType.setValue(l.getType());
        txtAmount.setText(String.valueOf(l.getAmount()));
        txtRate.setText(String.valueOf(l.getRate()));
        txtDuration.setText(String.valueOf(l.getTerm()));
        txtInstallment.setText(String.format("%.2f", l.getInstallment()));
        dpStart.setValue(l.getAppliedDate());
        lblSelected.setText("Loan " + l.getLoanId());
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
        filteredLoans = allLoans.stream()
                .filter(l -> statusFilter.equals("All") || l.getStatus().equalsIgnoreCase(statusFilter))
                .filter(l -> q.isEmpty()
                        || String.valueOf(l.getLoanId()).contains(q)
                        || String.valueOf(l.getCustomerId()).contains(q)
                        || (l.getType() != null && l.getType().toLowerCase().contains(q)))
                .toList();
        showPage();
    }

    private int totalPages() {
        return Math.max(1, (int) Math.ceil(filteredLoans.size() / (double) PAGE_SIZE));
    }

    private void goToPage(int page) {
        if (page < 1 || page > totalPages()) return;
        currentPage = page;
        showPage();
    }

    private void showPage() {
        if (currentPage > totalPages()) currentPage = totalPages();

        int from = (currentPage - 1) * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, filteredLoans.size());
        tblLoans.setItems(FXCollections.observableArrayList(filteredLoans.subList(from, to)));

        lblTotal.setText(String.valueOf(allLoans.size()));
        lblShowing.setText(filteredLoans.isEmpty() ? "Showing 0 of 0"
                : "Showing " + (from + 1) + "-" + to + " of " + filteredLoans.size());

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
        fc.setTitle("Export Loans");
        fc.setInitialFileName("loans.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        File file = fc.showSaveDialog(btnExport.getScene().getWindow());
        if (file == null) return;

        try (PrintWriter pw = new PrintWriter(file)) {
            pw.println("Loan ID,Customer ID,Type,Amount,Rate,Term (months),Installment,Applied Date,Status");
            for (LoanTM l : filteredLoans) {
                pw.printf("%d,%d,%s,%.2f,%.2f,%d,%.2f,%s,%s%n",
                        l.getLoanId(), l.getCustomerId(), l.getType(), l.getAmount(), l.getRate(),
                        l.getTerm(), l.getInstallment(), l.getAppliedDate(), l.getStatus());
            }
            info("Exported " + filteredLoans.size() + " loans.");
        } catch (Exception ex) {
            error("Export failed: " + ex.getMessage());
        }
    }

    // ---------- alerts ----------
    private void info(String m)  { new Alert(Alert.AlertType.INFORMATION, m).show(); }
    private void warn(String m)  { new Alert(Alert.AlertType.WARNING, m).show(); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m).show(); }
}