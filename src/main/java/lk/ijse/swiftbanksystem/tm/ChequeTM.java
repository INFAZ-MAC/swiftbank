package lk.ijse.swiftbanksystem.tm;

import java.time.LocalDate;

public class ChequeTM {
    private int chequeId;
    private String chequeNo;
    private String accountNo;
    private String payee;
    private double amount;
    private LocalDate issueDate;
    private String status;   // Pending / Cleared / Bounced / Cancelled

    public ChequeTM(int chequeId, String chequeNo, String accountNo, String payee,
                    double amount, LocalDate issueDate, String status) {
        this.chequeId = chequeId;
        this.chequeNo = chequeNo;
        this.accountNo = accountNo;
        this.payee = payee;
        this.amount = amount;
        this.issueDate = issueDate;
        this.status = status;
    }

    public int getChequeId() { return chequeId; }
    public String getChequeNo() { return chequeNo; }
    public String getAccountNo() { return accountNo; }
    public String getPayee() { return payee; }
    public double getAmount() { return amount; }
    public LocalDate getIssueDate() { return issueDate; }
    public String getStatus() { return status; }
}