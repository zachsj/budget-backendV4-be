package org.budget.budgetbackend.service;

import jakarta.transaction.Transactional;
import org.budget.budgetbackend.dto.TransactionFilter;
import org.budget.budgetbackend.exception.TransactionNotFoundException;
import org.budget.budgetbackend.exception.UserNotFoundException;
import org.budget.budgetbackend.model.*;
import org.budget.budgetbackend.repository.AccountRepository;
import org.budget.budgetbackend.repository.BudgetRepository;
import org.budget.budgetbackend.repository.TransactionRepository;
import org.budget.budgetbackend.repository.CategoryRepository;
import org.budget.budgetbackend.repository.RecurringSkipRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TransactionService {
    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final AccountRepository accountRepository;
    private final BudgetRepository budgetRepository;
    private final RecurringSkipRepository recurringSkipRepository;
    private final UserService userService;

    public TransactionService(TransactionRepository transactionRepository,
                              CategoryRepository categoryRepository,
                              AccountRepository accountRepository,
                              BudgetRepository budgetRepository,
                              RecurringSkipRepository recurringSkipRepository,
                              UserService userService

    ) {
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
        this.accountRepository = accountRepository;
        this.budgetRepository = budgetRepository;
        this.recurringSkipRepository = recurringSkipRepository;
        this.userService = userService;
    }

    public Transaction addTransaction(Transaction transaction, String token) {
        User user = userService.findBySessionToken(token)
                .orElseThrow(() -> new UserNotFoundException("User not found or token expired"));
        transaction.setUser(user);

        // Handle budgetFrom ONLY if it's not income
        if (!"INCOME".equalsIgnoreCase(transaction.getTransactionType())) {
            if (transaction.getBudgetFrom() != null && transaction.getBudgetFrom().getId() != null) {
                /*Category budgetCategory = categoryRepository.findById(transaction.getBudgetFrom().getId())
                        .orElseThrow(() -> new IllegalArgumentException("Invalid budget category ID: " + transaction.getBudgetFrom().getId()));
                transaction.setBudgetFrom(budgetCategory); */
                Budget budget = budgetRepository.findById(transaction.getBudgetFrom().getId())
                        .orElseThrow(() -> new IllegalArgumentException("Invalid budget category ID: " + transaction.getBudgetFrom().getId()));
                transaction.setBudgetFrom(budget);
            } else {
                throw new IllegalArgumentException("budgetFrom is required for non-income transactions");
            }
        } else {
            transaction.setBudgetFrom(null); // if it's an income trans, don't use BudgetFrom
        }

        // Handle categories (optional tags)
        if (transaction.getCategories() != null && !transaction.getCategories().isEmpty()) {
            List<Long> seenIds = new ArrayList<>();
            List<Category> categories = transaction.getCategories().stream()
                    .filter(cat -> cat.getId() != null)
                    .filter(cat -> {
                        // Skip if same as budgetFrom
                        return transaction.getBudgetFrom() == null || !cat.getId().equals(transaction.getBudgetFrom().getId());
                    })
                    .map(cat -> categoryRepository.findById(cat.getId())
                            .orElseThrow(() -> new IllegalArgumentException("Invalid category ID: " + cat.getId())))
                    .collect(Collectors.toList());

            transaction.setCategories(categories);
        }

        // Handle recurrence
        if ("none".equalsIgnoreCase(transaction.getRecurrence())) {
            transaction.setRecurrence("none");
        }

        Account account = null;

        // Update account balance based on transaction type
        if (transaction.getAccountFrom() != null) {
            account = accountRepository.findById(transaction.getAccountFrom().getId())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid account ID: " + transaction.getAccountFrom().getId()));

            // Adjust balance based on transaction type
            if ("INCOME".equalsIgnoreCase(transaction.getTransactionType())) {
                // Increase balance for income
                account.setBalance(account.getBalance().add(transaction.getAmount()));
            } else if ("EXPENSE".equalsIgnoreCase(transaction.getTransactionType())) {
                // Deduct from account balance for expense
                BigDecimal newBalance = account.getBalance().subtract(transaction.getAmount());
                if (newBalance.compareTo(BigDecimal.ZERO) < 0) {
                    throw new IllegalArgumentException("Insufficient funds in the account.");
                }
                account.setBalance(newBalance);
            }

            accountRepository.save(account); // Save the updated account
        }

        // Save transaction first
        Transaction saved = transactionRepository.save(transaction);

        // Reload full fields for response
        if (account != null) {
            saved.setAccountFrom(account); // full account from above
        }
        if (saved.getBudgetFrom() != null && saved.getBudgetFrom().getId() != null) {
            saved.setBudgetFrom(
                    budgetRepository.findById(saved.getBudgetFrom().getId()).orElse(null));
        }


        return saved;

        //return transactionRepository.save(transaction);
    }

    public Transaction editTransaction(Long id, Transaction transaction) {
        // Find the existing transaction
        Transaction existingTransaction = transactionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));

        // Store the old amount and transaction type
        BigDecimal oldAmount = existingTransaction.getAmount();
        String oldTransactionType = existingTransaction.getTransactionType();

        // Update basic fields
        existingTransaction.setDate(transaction.getDate());
        existingTransaction.setAmount(transaction.getAmount());
        existingTransaction.setDescription(transaction.getDescription());

        // Handle recurrence
        if ("none".equalsIgnoreCase(transaction.getRecurrence())) {
            existingTransaction.setRecurrence("none");
        } else {
            existingTransaction.setRecurrence(transaction.getRecurrence());
        }

        // Handle categories and budgetFrom only for expenses
        if ("EXPENSE".equalsIgnoreCase(transaction.getTransactionType())) {
            // Handle budgetFrom
            if (transaction.getBudgetFrom() != null && transaction.getBudgetFrom().getId() != null) {
                /*Category budgetCategory = categoryRepository.findById(transaction.getBudgetFrom().getId())
                        .orElseThrow(() -> new IllegalArgumentException("Invalid budget category ID: " + transaction.getBudgetFrom().getId()));
                existingTransaction.setBudgetFrom(budgetCategory); */
                Budget budget = budgetRepository.findById(transaction.getBudgetFrom().getId())
                        .orElseThrow(() -> new IllegalArgumentException("Invalid budget category ID: " + transaction.getBudgetFrom().getId()));
                existingTransaction.setBudgetFrom(budget);
            }

            // Handle categories
            if (transaction.getCategories() != null && !transaction.getCategories().isEmpty()) {
                List<Category> categories = transaction.getCategories().stream() //stream
                        //allows you to work w/collections(lists, sets, maps)
                        .map(cat -> categoryRepository.findById(cat.getId())
                                .orElseThrow(() -> new IllegalArgumentException("Invalid category ID: " + cat.getId())))
                        .collect(Collectors.toList()); //collect method is included in the
                //Stream interface. Collectors is a utility class in the stream package.
                existingTransaction.setCategories(categories);
            }
        }

        // Set the transaction type before balance logic
        existingTransaction.setTransactionType(transaction.getTransactionType());

// Adjust the account balance
        if (existingTransaction.getAccountFrom() != null) {
            Account account = accountRepository.findById(existingTransaction.getAccountFrom().getId())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid account ID: " + existingTransaction.getAccountFrom().getId()));

            // Reverse the old transaction effect
            if ("INCOME".equalsIgnoreCase(oldTransactionType)) {
                account.setBalance(account.getBalance().subtract(oldAmount));
            } else if ("EXPENSE".equalsIgnoreCase(oldTransactionType)) {
                account.setBalance(account.getBalance().add(oldAmount));
            }

            // Apply the new transaction amount using the (now updated) transaction type
            if ("INCOME".equalsIgnoreCase(existingTransaction.getTransactionType())) {
                account.setBalance(account.getBalance().add(existingTransaction.getAmount()));
            } else if ("EXPENSE".equalsIgnoreCase(existingTransaction.getTransactionType())) {
                account.setBalance(account.getBalance().subtract(existingTransaction.getAmount()));
            }

            accountRepository.save(account);
        }
        // Save the updated transaction
        return transactionRepository.save(existingTransaction);
    }

    private void validateAccountType(AccountType accountType) {
        if (accountType == null) {
            throw new IllegalArgumentException("Invalid account type");
        }
    }

    @Transactional // a series of operations completed successfully or not at all.
    public void deleteTransaction(Long id) {
        // Find the transaction to delete
        Transaction transaction = transactionRepository.findById(id)
                .orElseThrow(() -> new TransactionNotFoundException("Transaction not found"));

        // Get the account associated with the transaction, so can update balance.
        Account account = transaction.getAccountFrom();

        // Normalize the string to avoid case issues (e.g., "income", "INCOME", etc.)
        String type = transaction.getTransactionType() != null ? transaction.getTransactionType().toUpperCase() : "";
        LocalDate today = LocalDate.now();

        //ensures a future transaction cannot adjust the balance.
        if (!transaction.getDate().isAfter(today)) {
            switch (type) {
                case "EXPENSE":
                    // Revert expense → Add amount back
                    account.setBalance(account.getBalance().add(transaction.getAmount()));
                    break;
                case "INCOME":
                    // Revert income → Subtract amount
                    account.setBalance(account.getBalance().subtract(transaction.getAmount()));
                    break;
                default:
                    // Optional: throw if unexpected type
                    throw new IllegalArgumentException("Unsupported transaction type: " + type);
            }

            // Save the updated account w new balance.
            accountRepository.save(account);
        }

        // if not null, means it has a parent, so it's not the parent so proceed
        if (transaction.getRecurringParent() != null) {
            Transaction parent = transaction.getRecurringParent();
            LocalDate date = transaction.getDate();
            //if skip record does not exist for that date
            if (!recurringSkipRepository.existsByParentAndDate(parent, date)) {
                //then create & save a new recurringSkip entry, to indicate to skip it
                //in future processing.
                recurringSkipRepository.save(new RecurringSkip(parent, date));
            }
        }

        //if null, means it doesn't have a parent, so it is the parent, so delete children
        if (transaction.getRecurringParent() == null) {
        List<Transaction> children = transactionRepository.findByRecurringParent(transaction);
            transactionRepository.deleteAll(children);
        }

        //if null, means it doesn't have a parent, so it is the parent, so delete all skips
        if (transaction.getRecurringParent() == null) {
            recurringSkipRepository.deleteByParent(transaction);
        }

        // Delete the transaction from the repository.
        transactionRepository.delete(transaction);
    }


    public Page<Transaction> viewTransactions(TransactionFilter filter, Pageable pageable, String token) {
        User user = userService.findBySessionToken(token)
                .orElseThrow(() -> new UserNotFoundException("User not found or token expired"));

        LocalDate startDate = filter.getStartDate() != null ? LocalDate.parse(filter.getStartDate()) : null;
        LocalDate endDate = filter.getEndDate() != null ? LocalDate.parse(filter.getEndDate()) : null;
        AccountType accountFrom = filter.getAccountFrom();

        //  Generate future recurring transactions up to the requested end date
        if (endDate != null && endDate.isAfter(LocalDate.now())) {
            generateRecurringTransactionsUntil(endDate); // <-- This method must be added in TransactionService
        }

        // Start with base query
        List<Transaction> allTransactions = transactionRepository.findByUser(user);
        List<Transaction> filtered = allTransactions.stream()
                .filter(t -> {
                    LocalDate date = t.getDate(); //date of trans

                    // not null or date is on or after startDate
                    boolean dateMatch = (startDate == null || !date.isBefore(startDate)) &&
                            (endDate == null || !date.isAfter(endDate)); //on or before endDate

                    // checks if transaction matches specified account type
                    boolean accountMatch = (accountFrom == null || t.getAccountFrom().
                            getType().equals(accountFrom));

                    return dateMatch && accountMatch;
                })
                .collect(Collectors.toList());

        // Apply category filter if present
        /*if (filter.getCategoryId() != null) {
            Category category = categoryRepository.findById(filter.getCategoryId()).orElse(null);
            if (category != null) {
                filtered = filtered.stream()
                        .filter(t -> (t.getCategories() != null && t.getCategories().contains(category)) ||
                                (t.getBudgetFrom() != null && category.equals(t.getBudgetFrom())))
                        .collect(Collectors.toList());
            }
        }*/

        if (filter.getBudgetFromId() != null) {
            filtered = filtered.stream()
                    .filter(t -> t.getBudgetFrom() != null && t.getBudgetFrom()
                            .getId().equals(filter.getBudgetFromId()))
                    .collect(Collectors.toList());
        }

        // Creates a comparator the compares trans using their date. Descending order.
        // :: method reference, tells Comparator to use getDate method w/o invoking directly.
        filtered.sort(Comparator.comparing(Transaction::getDate).reversed());

        int start = (int) pageable.getOffset(); //retrieves starting index
        int end = Math.min(start + pageable.getPageSize(), filtered.size()); // Math.min
        //ensures end index does not exceed size of filtered list.

        //if start > size of filtered return empty list.
        List<Transaction> pageContent = (start > filtered.size()) ? Collections
                .emptyList() : filtered.subList(start, end);
        return new PageImpl<>(pageContent, pageable, filtered.size());

    }

    // This method generates up to user specified date,
    // maxDate specifies latest date until which recurring trans should be generated.
    public void generateRecurringTransactionsUntil(LocalDate maxDate) {
        List<Transaction> recurringParents = transactionRepository.findAll().stream()
                .filter(t -> t.getRecurrence() != null && !"none".equalsIgnoreCase(t.getRecurrence())
                && t.getRecurringParent() == null) //means it's a parent transaction.
                .toList();

        // retrieves most recent date associated w/current parent transaction. Avoid duplication.
        for (Transaction parent : recurringParents) { //iterates over parent transactions
            LocalDate latestGeneratedDate = transactionRepository.findMaxDateByRecurringParent(parent.getId())
                    .orElse(parent.getDate()); //if no dates found use parent date

            // calcs next date based on most recent generated and if daily/weekly/monthly.
            LocalDate nextDate = calculateNextDate(latestGeneratedDate, parent.getRecurrence());

            while (!nextDate.isAfter(maxDate)) { //nextDate to generate not > calendar date
                //if in the skip table
                if (recurringSkipRepository.existsByParentAndDate(parent, nextDate)) {
                    //move to the next date
                    nextDate = calculateNextDate(nextDate, parent.getRecurrence()); //added
                    continue; // jump back to start of while loop
                }
                // checks if a child trans already exists for date & parent
                boolean alreadyExists = transactionRepository.existsByDateAndRecurringParent_Id(nextDate, parent.getId());
                if (!alreadyExists) { // if doesn't exist clone a new trans from parent.
                    Transaction newTransaction = createNewTransaction(parent, nextDate);
                    newTransaction.setRecurringParent(parent); //set recurringParent pointer to the parent
                    transactionRepository.save(newTransaction); //save to DB
                }
                //move to next date and back to start of while loop.
                nextDate = calculateNextDate(nextDate, parent.getRecurrence());
            }
        }
    }

    // Generates transactions 2yrs ahead.
    /*public void generateRecurringTransactions() {
        List<Transaction> recurringParents = transactionRepository.findAll().stream()
                .filter(t -> t.getRecurrence() != null && !"none".equalsIgnoreCase(t.getRecurrence())
                        && t.getRecurringParent() == null)
                .toList();

        for (Transaction parent : recurringParents) {
            // Find the latest already-generated transaction for this parent
            LocalDate latestGeneratedDate = transactionRepository.findMaxDateByRecurringParent(parent.getId())
                    .orElse(parent.getDate());

            // Generate up to 2 years ahead
            LocalDate nextDate = calculateNextDate(latestGeneratedDate, parent.getRecurrence());
            LocalDate twoYearsFromNow = LocalDate.now().plusYears(2);

            while (!nextDate.isAfter(twoYearsFromNow)) {

                if (recurringSkipRepository.existsByParentAndDate(parent, nextDate)) {
                    continue; // skip this one
                }

                boolean alreadyExists = transactionRepository.existsByDateAndRecurringParent_Id(nextDate, parent.getId());
                if (!alreadyExists) {
                    Transaction newTransaction = createNewTransaction(parent, nextDate);
                    newTransaction.setRecurringParent(parent);
                    transactionRepository.save(newTransaction);
                }
                nextDate = calculateNextDate(nextDate, parent.getRecurrence());
            }
        }
    }*/

    //creates a new recurring transaction
    private Transaction createNewTransaction(Transaction transaction, LocalDate nextDate) {
        Transaction newTransaction = new Transaction();
        newTransaction.setDate(nextDate);
        newTransaction.setAmount(transaction.getAmount());
        newTransaction.setDescription(transaction.getDescription());
        newTransaction.setAccountFrom(transaction.getAccountFrom());
        newTransaction.setBudgetFrom(transaction.getBudgetFrom());

        newTransaction.setTransactionType(transaction.getTransactionType());

        // Handle recurrence: Only set if it's not "none"
        if (!"none".equalsIgnoreCase(transaction.getRecurrence())) {
            newTransaction.setRecurrence(transaction.getRecurrence());
        } else {
            newTransaction.setRecurrence(null);
        }

        // Copy the categories from the original transaction
        if (transaction.getCategories() != null) {
            System.out.println("Parent transaction categories:");
            transaction.getCategories().forEach(cat ->
                    System.out.println(" - ID: " + cat.getId() + ", Name: " + cat.getName())
            );

            List<Category> newCategories = transaction.getCategories().stream()
                    .map(cat -> categoryRepository.findById(cat.getId())
                            .orElseThrow(() -> new RuntimeException("Invalid category ID: " + cat.getId())))
                    .toList();

            System.out.println("New categories assigned to child:");
            newCategories.forEach(cat ->
                    System.out.println(" - ID: " + cat.getId() + ", Name: " + cat.getName())
            );


            newTransaction.setCategories(newCategories);
        }
        else {
            System.out.println("Parent transaction has no categories.");
            newTransaction.setCategories(new ArrayList<>());
        }

        return newTransaction;
    }


    private LocalDate calculateNextDate(LocalDate date, String recurrence) {
        return switch (recurrence.toLowerCase()) {
            case "daily" -> date.plusDays(1);
            case "weekly" -> date.plusWeeks(1);
            case "monthly" -> date.plusMonths(1);
            default -> date;
        };
    }


    public List<Transaction> getFilteredTransactions(String startDateStr, String endDateStr) {
        LocalDate startDate = (startDateStr != null && !startDateStr.isEmpty())
                ? LocalDate.parse(startDateStr)
                : null;
        LocalDate endDate = (endDateStr != null && !endDateStr.isEmpty())
                ? LocalDate.parse(endDateStr)
                : null;

        if (startDate != null && endDate != null) {
            return transactionRepository.findByDateBetween(startDate, endDate);
        } else if (startDate != null) {
            return transactionRepository.findByDateAfter(startDate.minusDays(1)); // inclusive startDate
        } else if (endDate != null) {
            return transactionRepository.findByDateBefore(endDate.plusDays(1)); // inclusive endDate
        } else {
            return transactionRepository.findAll();
        }
    }

}


