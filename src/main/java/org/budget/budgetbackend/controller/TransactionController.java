package org.budget.budgetbackend.controller;

import org.budget.budgetbackend.exception.UserNotFoundException;
import org.budget.budgetbackend.model.Account;
import org.budget.budgetbackend.model.AccountType;
import org.budget.budgetbackend.model.Transaction;
import org.budget.budgetbackend.model.User;
import org.budget.budgetbackend.repository.AccountRepository;
import org.budget.budgetbackend.service.TransactionService;
import org.budget.budgetbackend.dto.TransactionFilter;
import org.budget.budgetbackend.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService transactionService;
    private final AccountRepository accountRepository;
    private final UserService userService;

    // Constructor injection
    public TransactionController(TransactionService transactionService, AccountRepository accountRepository, UserService userService) {
        this.transactionService = transactionService;
        this.accountRepository = accountRepository;
        this.userService = userService;
    }

    @PostMapping public ResponseEntity<Transaction> addTransaction(
            @RequestBody Transaction transaction,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader) {

        String token = authorizationHeader.replace("Bearer ", "");

        Transaction createdTransaction = transactionService.addTransaction(transaction, token);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdTransaction);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Transaction> editTransaction(
            @PathVariable Long id,
            @RequestBody Transaction transaction) {
        transaction.setId(id);
        Transaction updatedTransaction = transactionService.editTransaction(id, transaction);
        return ResponseEntity.ok(updatedTransaction);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTransaction(@PathVariable Long id) {
        transactionService.deleteTransaction(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping public ResponseEntity<Page<Transaction>> viewTransactions(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            //@RequestParam(required = false) Long categoryId,
             @RequestParam(required = false) Long budgetFromId,
             @RequestParam(required = false) Long accountFromId,
             @RequestParam(defaultValue = "0") int page,
             @RequestParam(defaultValue = "10") int size,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader
        ) {

        String token = authorizationHeader.replace("Bearer ", "");

        TransactionFilter filter = new TransactionFilter();
        filter.setStartDate(startDate);
        filter.setEndDate(endDate);
        //filter.setCategoryId(categoryId);
        filter.setBudgetFromId(budgetFromId);

        if (accountFromId != null) {
             Optional<Account> optionalAccountType = accountRepository.findById(accountFromId);
             if (optionalAccountType.isPresent()) {
                 Account account = optionalAccountType.get();
                 filter.setAccountFrom(account.getType());
             } else {
                 // Handle the case where the account is not found (optional)
                 filter.setAccountFrom(null);
             }
            }

        Pageable pageable = PageRequest.of(page, size, Sort.by("date").descending());
        Page<Transaction> transactions = transactionService.viewTransactions(filter, pageable, token);
        return ResponseEntity.ok(transactions);
    }


    @PostMapping("/generate")
    public ResponseEntity<Void> generateFutureTransactions(@RequestParam("until") String untilDate) {
        transactionService.generateRecurringTransactionsUntil(LocalDate.parse(untilDate));
        return ResponseEntity.ok().build();
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportTransactionsCsv(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {

        // Simplest: fetch all or filtered transactions (adjust your service accordingly)
        List<Transaction> transactions = transactionService.getFilteredTransactions(startDate, endDate);

        // Convert to CSV (very minimal, no escaping)
        StringBuilder csv = new StringBuilder("Date,Description,Amount\n");
        for (Transaction t : transactions) {
            csv.append(t.getDate()).append(",");
            csv.append(t.getDescription()).append(",");
            csv.append(t.getAmount()).append("\n");
        }

        byte[] csvBytes = csv.toString().getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=transactions.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csvBytes);
    }



}


