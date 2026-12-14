package lk.ijse.swiftbanksystem.controller;

import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;



public class DashboardController {

   

  
    private static final double HOVER_SCALE = 1.06;   // size when mouse is over the button
    private static final double PRESS_SCALE = 0.93;   // size while the mouse is held down
    private static final double POP_MILLIS = 110;     // speed of the animation

    // true  = pages are loaded once and reused (faster), but they will not reload
    //         their data when opened again unless the page refreshes itself
    // false = page is loaded fresh every time (always up to date)
    private static final boolean CACHE_PAGES = false;

    // ===================== FXML FIELDS =====================

    @FXML private HBox rootBox;
    @FXML private Button btnAccounts;
    @FXML private Button btnAtm;
    @FXML private Button btnCheques;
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
    @FXML private Button btnQuickAccount;
    @FXML private Button btnQuickAtm;
    @FXML private Button btnQuickCustomer;
    @FXML private Button btnQuickLoan;
    @FXML private Button btnQuickTxn;
    @FXML private Button btnTransactions;

    @FXML private BarChart<?, ?> chartWeekly;

    @FXML private TableColumn<?, ?> colAmount;
    @FXML private TableColumn<?, ?> colDate;
    @FXML private TableColumn<?, ?> colFrom;
    @FXML private TableColumn<?, ?> colStatus;
    @FXML private TableColumn<?, ?> colTo;
    @FXML private TableColumn<?, ?> colTxnId;
    @FXML private TableColumn<?, ?> colType;

    @FXML private Label lblAccounts;
    @FXML private Label lblAccountsSub;
    @FXML private Label lblCustomers;
    @FXML private Label lblCustomersSub;
    @FXML private Label lblDate;
    @FXML private Label lblInitials;
    @FXML private Label lblLoans;
    @FXML private Label lblLoansSub;
    @FXML private Label lblShowing;
    @FXML private Label lblTotal;
    @FXML private Label lblTxnToday;
    @FXML private Label lblTxnTodaySub;
    @FXML private Label lblUserName;
    @FXML private Label lblUserRole;

    @FXML private MenuButton mbFilter;
    @FXML private MenuItem miAll;
    @FXML private MenuItem miDeposits;
    @FXML private MenuItem miTransfers;
    @FXML private MenuItem miWithdrawals;

    @FXML private TableView<?> tblRecent;
    @FXML private TextField txtSearch;

    // ===================== INTERNAL STATE =====================

    // original dashboard main area, saved so the "Dashboard" button can restore it
    private Node homeContent;

    // the outer HBox is found once and reused (no tree walking on every click)
    private HBox cachedRootBox;

    // pages kept in memory when CACHE_PAGES = true
    private final Map<String, Node> pageCache = new HashMap<>();

    // ===================== INIT =====================

    @FXML
    public void initialize() {
        
        bind(btnDashboard, this::showDashboard);
        bind(btnCustomers, () -> loadPage("Customer.fxml"));
        bind(btnAccounts, () -> loadPage("Account.fxml"));
        bind(btnLoans, () -> loadPage("Loan.fxml"));
        bind(btnAtm, () -> loadPage("ATM.fxml"));
        bind(btnCheques, () -> loadPage("Cheque.fxml"));
        bind(btnTransactions, () -> loadPage("Transaction.fxml"));
        bind(btnLogout, this::logout);

        bind(btnQuickCustomer, () -> loadPage("Customer.fxml"));
        bind(btnQuickAccount, () -> loadPage("Account.fxml"));
        bind(btnQuickLoan, () -> loadPage("Loan.fxml"));
        bind(btnQuickAtm, () -> loadPage("ATM.fxml"));
        bind(btnQuickTxn, () -> loadPage("Transaction.fxml"));

      
        Button[] popButtons = {
                btnDashboard, btnCustomers, btnAccounts, btnLoans, btnAtm, btnCheques,
                btnTransactions, btnLogout, btnExport,
                btnQuickCustomer, btnQuickAccount, btnQuickLoan, btnQuickAtm, btnQuickTxn,
                btnPrev, btnNext, btnPage1, btnPage2, btnPage3
        };
        for (Button b : popButtons) {
            addPopEffect(b);
        }

        // save the dashboard's own main area once the screen is ready
        Platform.runLater(this::saveHomeContent);
    }

    private void bind(Button button, Runnable action) {
        if (button != null) {
            button.setOnAction(e -> action.run());
        }
    }

    // ===================== BUTTON POP EFFECT =====================

    private void addPopEffect(Button button) {
        if (button == null) {
            return;
        }
        ScaleTransition anim = new ScaleTransition(Duration.millis(POP_MILLIS), button);

        button.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> animateTo(anim, HOVER_SCALE));
        button.addEventHandler(MouseEvent.MOUSE_EXITED, e -> animateTo(anim, 1.0));
        button.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> animateTo(anim, PRESS_SCALE));
        button.addEventHandler(MouseEvent.MOUSE_RELEASED,
                e -> animateTo(anim, button.isHover() ? HOVER_SCALE : 1.0));
    }

    private void animateTo(ScaleTransition anim, double target) {
        anim.stop();
        anim.setToX(target);
        anim.setToY(target);
        anim.playFromStart();
    }

    // ===================== METHODS THAT Dashboard.fxml POINTS TO (On Action) =====================

    @FXML private void openDashboard(ActionEvent e)        { showDashboard(); }
    @FXML private void openCustomer(ActionEvent e)         { loadPage("Customer.fxml"); }
    @FXML private void openCustomers(ActionEvent e)        { loadPage("Customer.fxml"); }
    @FXML private void openAccount(ActionEvent e)          { loadPage("Account.fxml"); }
    @FXML private void openLoan(ActionEvent e)             { loadPage("Loan.fxml"); }
    @FXML private void openAtm(ActionEvent e)              { loadPage("ATM.fxml"); }
    @FXML private void openCheque(ActionEvent e)           { loadPage("Cheque.fxml"); }
    @FXML private void openTransaction(ActionEvent e)      { loadPage("Transaction.fxml"); }
    @FXML private void handleLogout(ActionEvent e)         { logout(); }
    @FXML private void quickNewCustomer(ActionEvent e)     { loadPage("Customer.fxml"); }
    @FXML private void quickOpenAccount(ActionEvent e)     { loadPage("Account.fxml"); }
    @FXML private void quickApplyLoan(ActionEvent e)       { loadPage("Loan.fxml"); }
    @FXML private void quickAtmWithdrawal(ActionEvent e)   { loadPage("ATM.fxml"); }
    @FXML private void quickNewTransaction(ActionEvent e)  { loadPage("Transaction.fxml"); }

    // ---- Extra names (plural) so old FXML names still match ----
    @FXML private void openAccounts(ActionEvent e)         { loadPage("Account.fxml"); }
    @FXML private void openLoans(ActionEvent e)            { loadPage("Loan.fxml"); }
    @FXML private void openCheques(ActionEvent e)          { loadPage("Cheque.fxml"); }
    @FXML private void openTransactions(ActionEvent e)     { loadPage("Transaction.fxml"); }

    // ===================== NAVIGATION =====================

    private void loadPage(String fxmlName) {
        try {
            HBox box = rootHBox();
            if (box == null || box.getChildren().size() < 2) {
                throw new IllegalStateException("Dashboard layout not found");
            }
            saveHomeContent();

            Node main = CACHE_PAGES ? pageCache.get(fxmlName) : null;
            if (main == null) {
                main = loadMain(fxmlName);
                if (CACHE_PAGES) {
                    pageCache.put(fxmlName, main);
                }
            }

            HBox.setHgrow(main, Priority.ALWAYS);
            box.getChildren().set(1, main);
        } catch (Exception ex) {
            showError(fxmlName, ex);
        }
    }

    private void showDashboard() {
        HBox box = rootHBox();
        if (box != null && homeContent != null && box.getChildren().size() >= 2) {
            box.getChildren().set(1, homeContent);
        }
    }

    // ===================== HELPERS =====================

    // loads an FXML page and keeps only its main area (skips the page's own sidebar)
    private Node loadMain(String fxmlName) throws IOException {
        URL url = getClass().getResource("/view/" + fxmlName);
        if (url == null) {
            throw new IOException("File not found: /view/" + fxmlName);
        }
        Parent page = FXMLLoader.load(url);

        Node main = page;
        HBox pageBox = findFirstHBox(page);
        if (pageBox != null && pageBox.getChildren().size() >= 2) {
            main = pageBox.getChildren().get(1);
            pageBox.getChildren().remove(main);
        }
        return main;
    }

    private void saveHomeContent() {
        if (homeContent == null) {
            HBox box = rootHBox();
            if (box != null && box.getChildren().size() >= 2) {
                homeContent = box.getChildren().get(1);
            }
        }
    }

    // finds the outer HBox once, then reuses it
    private HBox rootHBox() {
        if (cachedRootBox == null) {
            cachedRootBox = findRootBox();
        }
        return cachedRootBox;
    }

    private HBox findRootBox() {
        HBox found = null;
        Node n = btnDashboard;
        while (n != null) {
            if (n instanceof HBox) {
                found = (HBox) n;
            }
            n = n.getParent();
        }
        return found;
    }

    // finds the first HBox inside a loaded page (the one holding sidebar + main area)
    private HBox findFirstHBox(Node node) {
        if (node instanceof HBox) {
            return (HBox) node;
        }
        if (node instanceof Parent) {
            for (Node child : ((Parent) node).getChildrenUnmodifiable()) {
                HBox found = findFirstHBox(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void showError(String fxmlName, Exception ex) {
        ex.printStackTrace();
        Throwable root = ex;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        new Alert(Alert.AlertType.ERROR, "Cannot open " + fxmlName + ": " + root).show();
    }

    // ===================== LOGOUT =====================

    private void logout() {
        try {
            pageCache.clear();
            UserSession.getInstance().clear();
            Stage stage = (Stage) btnLogout.getScene().getWindow();
            Parent root = FXMLLoader.load(getClass().getResource("/view/login.fxml"));
            stage.setScene(new Scene(root));
            stage.show();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}