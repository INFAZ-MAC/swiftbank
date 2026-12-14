package lk.ijse.swiftbanksystem.tm;

import java.time.LocalDate;

public class LoanTM {
    private int loanId;
    private int customerId;
    private String type;
    private double amount;
    private double rate;
    private int term;
    private double installment;
    private String status;          // display text: Pending / Active / Rejected / Settled
    private LocalDate appliedDate;

    public LoanTM(int loanId, int customerId, String type, double amount, double rate,
                  int term, double installment, String status, LocalDate appliedDate) {
        this.loanId = loanId;
        this.customerId = customerId;
        this.type = type;
        this.amount = amount;
        this.rate = rate;
        this.term = term;
        this.installment = installment;
        this.status = status;
        this.appliedDate = appliedDate;
    }

    public int getLoanId() { return loanId; }
    public int getCustomerId() { return customerId; }
    public String getType() { return type; }
    public double getAmount() { return amount; }
    public double getRate() { return rate; }
    public int getTerm() { return term; }
    public double getInstallment() { return installment; }
    public String getStatus() { return status; }
    public LocalDate getAppliedDate() { return appliedDate; }
}