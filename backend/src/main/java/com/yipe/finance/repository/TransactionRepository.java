package com.yipe.finance.repository;

import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<Transaction> {

    List<Transaction> findByDataBetweenOrderByDataDesc(LocalDate start, LocalDate end);

    @Query("SELECT COALESCE(SUM(t.valor), 0) FROM Transaction t WHERE t.tipo IN :tipos")
    BigDecimal sumByTipoIn(@Param("tipos") List<TransactionType> tipos);

    @Query("SELECT COALESCE(SUM(t.valor), 0) FROM Transaction t WHERE t.tipo IN :tipos AND YEAR(t.data) = :year AND MONTH(t.data) = :month")
    BigDecimal sumByTipoInAndMonth(@Param("tipos") List<TransactionType> tipos,
                                   @Param("year") int year, @Param("month") int month);

    @Query("SELECT t FROM Transaction t WHERE YEAR(t.data) = :year AND MONTH(t.data) = :month AND t.tipo NOT IN :exclude ORDER BY t.data")
    List<Transaction> findByYearAndMonthExcluding(@Param("year") int year, @Param("month") int month,
                                                   @Param("exclude") List<TransactionType> exclude);

    @Query("SELECT t FROM Transaction t WHERE "
         + "(:year IS NULL OR YEAR(t.data) = :year) AND "
         + "(:month IS NULL OR MONTH(t.data) = :month) AND "
         + "(:day IS NULL OR DAY(t.data) = :day) AND "
         + "(:tipo IS NULL OR t.tipo = :tipo) AND "
         + "(:categoria IS NULL OR t.categoria = :categoria) "
         + "ORDER BY t.data DESC")
    List<Transaction> findFiltered(
            @Param("year") Integer year,
            @Param("month") Integer month,
            @Param("day") Integer day,
            @Param("tipo") TransactionType tipo,
            @Param("categoria") String categoria);

    @Query("SELECT t FROM Transaction t WHERE t.tipo IN :tipos")
    List<Transaction> findByTipoIn(@Param("tipos") List<TransactionType> tipos);

    @Query("SELECT t FROM Transaction t WHERE t.data = :date")
    List<Transaction> findByData(@Param("date") LocalDate date);

    @Query("SELECT t FROM Transaction t WHERE t.conta = :conta AND t.tipo = :tipo ORDER BY t.data")
    List<Transaction> findByContaAndTipo(@Param("conta") String conta, @Param("tipo") TransactionType tipo);

    @Query("SELECT t FROM Transaction t WHERE YEAR(t.data) = :year AND t.tipo NOT IN :exclude AND t.tipo IN :types ORDER BY t.data")
    List<Transaction> findByYearAndTypes(@Param("year") int year,
                                          @Param("exclude") List<TransactionType> exclude,
                                          @Param("types") List<TransactionType> types);

    @Query("SELECT DISTINCT YEAR(t.data) FROM Transaction t ORDER BY YEAR(t.data) DESC")
    List<Integer> findDistinctYears();

    @Query("SELECT t FROM Transaction t WHERE t.conta = :conta AND t.tipo = :tipo AND YEAR(t.data) = :year AND MONTH(t.data) = :month ORDER BY t.data")
    List<Transaction> findByContaAndTipoAndPeriod(@Param("conta") String conta,
                                                   @Param("tipo") TransactionType tipo,
                                                   @Param("year") int year,
                                                   @Param("month") int month);

    @Query("SELECT t FROM Transaction t WHERE t.parcela LIKE '%/%' ORDER BY t.data")
    List<Transaction> findInstallments();

    @Query("SELECT t FROM Transaction t WHERE t.descricao = :descricao AND t.conta = :conta AND t.valor = :valor ORDER BY t.data")
    List<Transaction> findInstallmentGroup(
            @Param("descricao") String descricao,
            @Param("conta") String conta,
            @Param("valor") BigDecimal valor);

    List<Transaction> findByTipoAndDescricao(TransactionType tipo, String descricao);

    long countByConta(String conta);

    long countByCategoria(String categoria);

    @Modifying
    @Query("UPDATE Transaction t SET t.conta = :novo WHERE t.conta = :antigo")
    int renameConta(@Param("antigo") String antigo, @Param("novo") String novo);

    @Modifying
    @Query("UPDATE Transaction t SET t.categoria = :novo WHERE t.categoria = :antigo")
    int renameCategoria(@Param("antigo") String antigo, @Param("novo") String novo);

    @Query("SELECT t.idExterno FROM Transaction t WHERE t.conta = :conta AND t.idExterno IN :ids")
    List<String> findExistingIdsExternos(@Param("conta") String conta, @Param("ids") java.util.Collection<String> ids);

    @Query("SELECT t FROM Transaction t WHERE t.categoria IS NOT NULL AND t.data >= :desde ORDER BY t.data DESC, t.id DESC")
    List<Transaction> findCategorizedSince(@Param("desde") LocalDate desde);
}
