package org.budget.budgetbackend.repository;


import org.budget.budgetbackend.model.*;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    List<Transaction> findByDateBetweenAndAccountFrom(
            LocalDate startDate, LocalDate endDate,
            Account accountFrom);

    List<Transaction> findByDateBetweenAndBudgetFromAndAccountFrom(
            LocalDate startDate, LocalDate endDate,
            Category category, Account accountFrom);

    List<Transaction> findByDateBetweenAndCategoriesContainingAndAccountFrom(
            LocalDate startDate, LocalDate endDate,
            Category category, Account accountFrom);

    Page<Transaction> findByDateBetween(LocalDate startDate, LocalDate endDate, Pageable pageable);


    boolean existsByDateAndAccountFromAndDescriptionAndAmount(
            LocalDate date, Account accountFrom,
            String description, BigDecimal amount);

    boolean existsByDateAndRecurringParent_Id(LocalDate date,
                                           Long recurringParentId); //**added

    @Query("SELECT MAX(t.date) FROM Transaction t WHERE t.recurringParent.id = :parentId")
    Optional<LocalDate> findMaxDateByRecurringParent(@Param("parentId") Long parentId);

    List<Transaction> findByDateBetween(LocalDate startDate, LocalDate endDate);
    List<Transaction> findByDateAfter(LocalDate startDate);
    List<Transaction> findByDateBefore(LocalDate endDate);

    List<Transaction> findByBudgetFromAndDateBetween(Budget budget, LocalDate startDate, LocalDate endDate);
    List<Transaction> findByRecurringParent(Transaction parent);
    List<Transaction> findAll();
    List<Transaction> findByUser(User user);

}
