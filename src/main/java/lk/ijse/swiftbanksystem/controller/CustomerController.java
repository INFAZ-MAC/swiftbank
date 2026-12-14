package lk.ijse.swiftbanksystem.controller;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javax.swing.SwingUtilities;
import lk.ijse.swiftbanksystem.dao.CustomerDAO;
import lk.ijse.swiftbanksystem.model.Customer;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.view.JasperViewer;

public class CustomerController {

    @FXML private Button btnAccounts;
    @FXML private Button btnAdd;
    @FXML private Button btnAtm;
    @FXML private Button btnCheques;
    @FXML private Button btnClear;
    @FXML private Button btnCustomers;
    @FXML private Button btnDashboard;
    @FXML private Button btnDelete;
    @FXML private Button btnExport;
    @FXML private Button btnLoans;
    @FXML private Button btnLogout;
    @FXML private Button btnNext;
    @FXML private Button btnPage1;
    @FXML private Button btnPage2;
    @FXML private Button btnPage3;
    @FXML private Button btnPrev;
    @FXML private Button btnTransactions;
    @FXML private Button btnUpdate;

    @FXML private TableColumn<Customer, String> colCity;
    @FXML private TableColumn<Customer, String> colCustomerId;
    @FXML private TableColumn<Customer, String> colEmail;
    @FXML private TableColumn<Customer, String> colFullName;
    @FXML private TableColumn<Customer, String> colNic;
    @FXML private TableColumn<Customer, String> colPhone;

    @FXML private DatePicker dpDob;

    @FXML private Label lblBranch;
    @FXML private Label lblDate;
    @FXML private Label lblInitials;
    @FXML private Label lblSelected;
    @FXML private Label lblShowing;
    @FXML private Label lblTotalCustomers;
    @FXML private Label lblUserName;
    @FXML private Label lblUserRole;

    @FXML private MenuButton mbFilter;
    @FXML private MenuItem miAll;
    @FXML private MenuItem miRecent;

    @FXML private TableView<Customer> tblCustomers;

    @FXML private TextField txtAddress;
    @FXML private TextField txtCustomerId;
    @FXML private TextField txtEmail;
    @FXML private TextField txtFullName;
    @FXML private TextField txtNic;
    @FXML private TextField txtPhone;
    @FXML private TextField txtSearch;

    private final CustomerDAO dao = new CustomerDAO();
    private final ObservableList<Customer> data = FXCollections.observableArrayList();

    // Used only for the Jasper report
    private static final String DB_URL = "jdbc:mysql://localhost:3306/swiftbank";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD = "ijse@1234";
    private static final String REPORT_PATH = "reports/Customer_Report.jrxml";
    @FXML
    public void initialize() {
        colCustomerId.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getCustomerId())));
        colFullName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getFullName()));
        colNic.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNic()));
        colPhone.setCellValueFactory(c -> new SimpleStringProperty(nz(c.getValue().getPhone())));
        colEmail.setCellValueFactory(c -> new SimpleStringProperty(nz(c.getValue().getEmail())));
        colCity.setCellValueFactory(c -> new SimpleStringProperty(nz(c.getValue().getAddress())));
        tblCustomers.setItems(data);

        txtCustomerId.setEditable(false);
        txtCustomerId.setPromptText("Auto");

        btnAdd.setOnAction(e -> addCustomer());
        btnUpdate.setOnAction(e -> updateCustomer());
        btnDelete.setOnAction(e -> deleteCustomer());
        btnClear.setOnAction(e -> clearForm());

        miAll.setOnAction(e -> loadAll());
        miRecent.setOnAction(e -> loadRecent());

        txtSearch.textProperty().addListener((obs, old, text) -> {
            if (text == null || text.trim().isEmpty()) {
                loadAll();
            } else {
                runList(() -> dao.search(text.trim()));
            }
        });

        tblCustomers.getSelectionModel().selectedItemProperty().addListener((obs, old, c) -> {
            if (c != null) {
                fillForm(c);
            }
        });

        clearForm();
        loadAll();
    }

    // ---------- Export (SceneBuilder On Action = btnExportOnAction) ----------
    @FXML
    void btnExportOnAction(ActionEvent event) {
        File file = new File(REPORT_PATH);
        if (!file.exists()) {
            warn("Report file not found:\n" + file.getAbsolutePath());
            return;
        }
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD)) {
            JasperReport report = JasperCompileManager.compileReport(file.getAbsolutePath());
            JasperPrint print = JasperFillManager.fillReport(report, null, conn);
            SwingUtilities.invokeLater(() -> JasperViewer.viewReport(print, false));
        } catch (Exception ex) {
            ex.printStackTrace();
            new Alert(Alert.AlertType.ERROR, "Could not open report: " + ex.getMessage()).show();
        }
    }

    // ---------- actions ----------
    private void addCustomer() {
        Customer c = readForm(false);
        if (c == null) return;
        try {
            int id = dao.save(c);
            info("Customer saved. ID = " + id);
            clearForm();
            loadAll();
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void updateCustomer() {
        if (txtCustomerId.getText().isEmpty()) {
            warn("Select a customer from the table first.");
            return;
        }
        Customer c = readForm(true);
        if (c == null) return;
        try {
            if (dao.update(c)) {
                info("Customer updated.");
                clearForm();
                loadAll();
            } else {
                warn("Customer not found.");
            }
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void deleteCustomer() {
        if (txtCustomerId.getText().isEmpty()) {
            warn("Select a customer from the table first.");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete customer " + txtFullName.getText() + "?", ButtonType.YES, ButtonType.NO);
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        try {
            dao.delete(Integer.parseInt(txtCustomerId.getText()));
            info("Customer deleted.");
            clearForm();
            loadAll();
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1451) {
                warn("This customer has accounts or loans, so it cannot be deleted.");
            } else {
                handleSql(ex);
            }
        }
    }

    // ---------- form helpers ----------
    private Customer readForm(boolean withId) {
        String name = txtFullName.getText().trim();
        String nic = txtNic.getText().trim().toUpperCase();
        String phone = txtPhone.getText().trim();
        String email = txtEmail.getText().trim();
        String address = txtAddress.getText().trim();

        if (name.isEmpty()) { warn("Full name is required."); return null; }
        if (nic.isEmpty()) { warn("NIC is required."); return null; }
        if (!nic.matches("\\d{9}[VX]") && !nic.matches("\\d{12}")) {
            warn("NIC must be 12 digits, or 9 digits + V/X.");
            return null;
        }
        if (!phone.isEmpty() && !phone.matches("\\d{9,10}")) {
            warn("Phone must be 9 or 10 digits.");
            return null;
        }
        if (!email.isEmpty() && !email.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) {
            warn("Email is not valid.");
            return null;
        }

        Customer c = new Customer();
        if (withId) c.setCustomerId(Integer.parseInt(txtCustomerId.getText()));
        c.setFullName(name);
        c.setNic(nic);
        c.setDob(dpDob.getValue());
        c.setPhone(phone.isEmpty() ? null : phone);
        c.setEmail(email.isEmpty() ? null : email);
        c.setAddress(address.isEmpty() ? null : address);
        return c;
    }

    private void fillForm(Customer c) {
        txtCustomerId.setText(String.valueOf(c.getCustomerId()));
        txtFullName.setText(c.getFullName());
        txtNic.setText(c.getNic());
        dpDob.setValue(c.getDob());
        txtPhone.setText(nz(c.getPhone()));
        txtEmail.setText(nz(c.getEmail()));
        txtAddress.setText(nz(c.getAddress()));
        lblSelected.setText("Selected record · " + c.getFullName());
    }

    private void clearForm() {
        txtCustomerId.clear();
        txtFullName.clear();
        txtNic.clear();
        dpDob.setValue(null);
        txtPhone.clear();
        txtEmail.clear();
        txtAddress.clear();
        tblCustomers.getSelectionModel().clearSelection();
        lblSelected.setText("Selected record · none");
    }

    // ---------- loading ----------
    private interface ListLoader {
        List<Customer> load() throws SQLException;
    }

    private void runList(ListLoader loader) {
        try {
            data.setAll(loader.load());
            lblShowing.setText("Showing " + data.size() + " customers");
            lblTotalCustomers.setText(dao.count() + " customers");
        } catch (SQLException ex) {
            handleSql(ex);
        }
    }

    private void loadAll() { runList(dao::getAll); }
    private void loadRecent() { runList(dao::getRecent); }

    // ---------- messages ----------
    private void handleSql(SQLException ex) {
        ex.printStackTrace();
        if (ex.getErrorCode() == 1062) {
            warn("This NIC already exists.");
        } else {
            new Alert(Alert.AlertType.ERROR, "Database error: " + ex.getMessage()).show();
        }
    }

    private void info(String m) { new Alert(Alert.AlertType.INFORMATION, m).show(); }
    private void warn(String m) { new Alert(Alert.AlertType.WARNING, m).show(); }
    private String nz(String s) { return s == null ? "" : s; }
}