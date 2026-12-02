package com.yipe.finance.repository;

import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Filtros combináveis da busca de lançamentos (todos opcionais). */
public final class TransactionSpecs {

    private TransactionSpecs() {}

    public record Filter(LocalDate from, LocalDate to, Collection<TransactionType> types, String category,
                         String account, String query) {}

    public static Specification<Transaction> matching(Filter f) {
        return (root, cq, cb) -> {
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            if (f.from() != null) p.add(cb.greaterThanOrEqualTo(root.get("data"), f.from()));
            if (f.to() != null) p.add(cb.lessThanOrEqualTo(root.get("data"), f.to()));
            if (f.types() != null && !f.types().isEmpty()) p.add(root.get("tipo").in(f.types()));
            if (f.category() != null && !f.category().isBlank()) p.add(cb.equal(root.get("categoria"), f.category()));
            if (f.account() != null && !f.account().isBlank()) p.add(cb.equal(root.get("conta"), f.account()));
            if (f.query() != null && !f.query().isBlank()) {
                String like = "%" + f.query().trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                p.add(cb.like(cb.lower(root.get("descricao")), like, '\\'));
            }
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
