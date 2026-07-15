package com.smartpay.budget;

import com.smartpay.auth.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BudgetRepository extends JpaRepository<Budget, Long> {
    Optional<Budget> findByUserAndCategoryIgnoreCaseAndMonthValueAndYearValue(AppUser user, String category,
                                                                               int monthValue, int yearValue);

    List<Budget> findByUser(AppUser user);
}
