package com.yipe.finance.repository;

import com.yipe.finance.entity.BudgetSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetSettingsRepository extends JpaRepository<BudgetSettings, Long> {
}
