package org.budget.budgetbackend.model;


import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "transaction")
public class Transaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate date;
    private BigDecimal amount;
    private String description;

    @ManyToOne
    @JoinColumn(name = "budget_from_id")
    //private Category budgetFrom; //IT WAS THIS BEFORE ADDING BUDGET MGT***
    private Budget budgetFrom;

    //private String accountFrom;
    private String recurrence; // e.g., "daily", "weekly", "monthly"

    @ManyToOne
    @JoinColumn(name = "account_from_id") //foreign key column in db. account_from_id
    //will store the reference to the Account.
    private Account accountFrom;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "transaction_categories",
            joinColumns = @JoinColumn(name = "transaction_id"), //transaction_id
            //column in transaction_categories table will store ID's of Transaction entities.
            inverseJoinColumns = @JoinColumn(name = "category_id") // category_id column in
            //transaction_categories table will store ID's of Category entities.
    )
    private List<Category> categories = new ArrayList<>();

    private String transactionType; // checking, savings

    @ManyToOne // many recurring items per parent
    @JoinColumn(name = "recurring_parent_id")
    private Transaction recurringParent;

    @ElementCollection //means does not represent a relationship to another entity.
    private List<String> tags = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;


    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }


    public Budget getBudgetFrom() {
        return budgetFrom;
    }

    public void setBudgetFrom(Budget budgetFrom) {
        this.budgetFrom = budgetFrom;
    }

    public Account getAccountFrom() {
        return accountFrom;
    }

    public void setAccountFrom(Account accountFrom) {
        this.accountFrom = accountFrom;
    }

    public String getRecurrence() {
        return recurrence;
    }

    public void setRecurrence(String recurrence) {
        this.recurrence = recurrence;
    }

    public List<Category> getCategories() {
        return categories;
    }

    public void setCategories(List<Category> categories) {
        this.categories = categories;
    }

    public String getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(String transactionType) {
        this.transactionType = transactionType;
    }

    public Transaction getRecurringParent() {
        return recurringParent;
    }

    public void setRecurringParent(Transaction recurringParent) {
        this.recurringParent = recurringParent;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }
}


