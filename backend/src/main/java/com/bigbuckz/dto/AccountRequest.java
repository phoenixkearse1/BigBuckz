package com.bigbuckz.dto;

import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;

public class AccountRequest {

    private String accountName;
    @JsonDeserialize(using = AccountNumberDeserializer.class)
    private Long accountNumber;
    private String accountDescription;
    private String normalSide;
    private Short categoryId;
    private Short subcategoryId;
    private BigDecimal initialBalance;
    private BigDecimal debit;
    private BigDecimal credit;
    private BigDecimal balance;
    private Integer displayOrder;
    private String statement;
    private String comment;

    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    public Long getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(Long accountNumber) {
        this.accountNumber = accountNumber;
    }

    // Convenience for existing Java callers; API validation still requires ten digits.
    public void setAccountNumber(Integer accountNumber) {
        this.accountNumber = accountNumber == null ? null : accountNumber.longValue();
    }

    public String getAccountDescription() {
        return accountDescription;
    }

    public void setAccountDescription(String accountDescription) {
        this.accountDescription = accountDescription;
    }

    public String getNormalSide() {
        return normalSide;
    }

    public void setNormalSide(String normalSide) {
        this.normalSide = normalSide;
    }

    public Short getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Short categoryId) {
        this.categoryId = categoryId;
    }

    public Short getSubcategoryId() {
        return subcategoryId;
    }

    public void setSubcategoryId(Short subcategoryId) {
        this.subcategoryId = subcategoryId;
    }

    public BigDecimal getInitialBalance() {
        return initialBalance;
    }

    public void setInitialBalance(BigDecimal initialBalance) {
        this.initialBalance = initialBalance;
    }

    public BigDecimal getDebit() {
        return debit;
    }

    public void setDebit(BigDecimal debit) {
        this.debit = debit;
    }

    public BigDecimal getCredit() {
        return credit;
    }

    public void setCredit(BigDecimal credit) {
        this.credit = credit;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    public Integer getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(Integer displayOrder) {
        this.displayOrder = displayOrder;
    }

    public String getStatement() {
        return statement;
    }

    public void setStatement(String statement) {
        this.statement = statement;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }
}
