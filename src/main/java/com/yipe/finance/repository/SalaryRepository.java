package com.yipe.finance.repository;

import com.yipe.finance.entity.Salary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalaryRepository extends JpaRepository<Salary, Long> {

    long countByConta(String conta);

    @Modifying
    @Query("UPDATE Salary s SET s.conta = :novo WHERE s.conta = :antigo")
    int renameConta(@Param("antigo") String antigo, @Param("novo") String novo);
}
