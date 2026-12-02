package com.yipe.finance.api;

import com.yipe.finance.api.dto.PageDto;
import com.yipe.finance.api.dto.TransactionDtos.*;
import com.yipe.finance.dto.TransactionDTO;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.exception.ResourceNotFoundException;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.TransactionRepository;
import com.yipe.finance.repository.TransactionSpecs;
import com.yipe.finance.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Lançamentos")
public class TransactionsApiController {

    private static final int MAX_PAGE_SIZE = 200;

    private final TransactionService service;
    private final TransactionRepository repository;
    private final AccountRepository accounts;
    private final CardRepository cards;

    public TransactionsApiController(TransactionService service, TransactionRepository repository,
                                     AccountRepository accounts, CardRepository cards) {
        this.service = service;
        this.repository = repository;
        this.accounts = accounts;
        this.cards = cards;
    }

    @Operation(summary = "Busca lançamentos (mais recentes primeiro), com filtros opcionais e paginação")
    @GetMapping
    public PageDto<TransactionView> search(
            @Parameter(description = "Atalho de período: ano (com month, um mês; sem, o ano todo)")
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Um ou mais tipos (repita o parâmetro)")
            @RequestParam(required = false) List<TransactionType> type,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String account,
            @Parameter(description = "Texto na descrição (sem diferenciar maiúsculas)")
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if (year != null) {
            if (month != null) {
                YearMonth ym = YearMonth.of(year, month);
                from = ym.atDay(1);
                to = ym.atEndOfMonth();
            } else {
                from = LocalDate.of(year, 1, 1);
                to = LocalDate.of(year, 12, 31);
            }
        }
        var filter = new TransactionSpecs.Filter(from, to, type, category, account, q);
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("data"), Sort.Order.desc("id")));
        return PageDto.of(repository.findAll(TransactionSpecs.matching(filter), pageable), TransactionView::of);
    }

    @GetMapping("/{id}")
    public TransactionView get(@PathVariable Long id) {
        return service.findById(id).map(TransactionView::of)
                .orElseThrow(() -> new ResourceNotFoundException("Lançamento", id));
    }

    @Operation(summary = "Cria um lançamento; com recurrence, cria as parcelas ou repetições mensais")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<TransactionView> create(@Valid @RequestBody CreateTransaction body) {
        TransactionDTO dto = new TransactionDTO();
        dto.setTipo(body.type());
        dto.setData(body.date());
        dto.setValor(body.amount());
        dto.setCategoria(blankToNull(body.category()));
        dto.setConta(body.account());
        dto.setDescricao(body.description().trim());
        if (body.recurrence() != null) {
            dto.setRecorrente(true);
            dto.setQtdMeses(body.recurrence().months());
            dto.setTipoRecorrencia(body.recurrence().kind() == RecurrenceKind.INSTALLMENTS ? "parcelado" : "recorrente");
        }
        return service.create(dto).stream().map(TransactionView::of).toList();
    }

    @PutMapping("/{id}")
    public TransactionView update(@PathVariable Long id, @Valid @RequestBody UpdateTransaction body) {
        if (service.findById(id).isEmpty()) throw new ResourceNotFoundException("Lançamento", id);
        service.update(id, body.type(), body.date(), body.amount(), body.description().trim(), body.account(),
                blankToNull(body.category()));
        return get(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (service.findById(id).isEmpty()) throw new ResourceNotFoundException("Lançamento", id);
        service.delete(id);
    }

    @Operation(summary = "Muda conta e/ou categoria de vários lançamentos de uma vez")
    @PostMapping("/bulk-update")
    public BulkResult bulkUpdate(@Valid @RequestBody BulkUpdate body) {
        service.bulkUpdate(body.ids(), body.account(), body.category());
        return new BulkResult(repository.findAllById(body.ids()).size());
    }

    @Operation(summary = "Parcelas da mesma compra deste lançamento (vazio se não for parcelado)")
    @GetMapping("/{id}/installments")
    public List<TransactionView> installments(@PathVariable Long id) {
        var t = service.findById(id).orElseThrow(() -> new ResourceNotFoundException("Lançamento", id));
        return service.installmentGroupOf(t).stream().map(TransactionView::of).toList();
    }

    @Operation(summary = "Refaz as parcelas da compra deste lançamento (dia, quantidade, valor e conta/cartão)")
    @PostMapping("/{id}/installments/restructure")
    public List<TransactionView> restructure(@PathVariable Long id, @Valid @RequestBody RestructureInstallments body) {
        var t = service.findById(id).orElseThrow(() -> new ResourceNotFoundException("Lançamento", id));
        if (service.installmentGroupOf(t).isEmpty()) {
            throw new IllegalArgumentException("Este lançamento não é parcelado.");
        }
        if (!accounts.existsById(body.account()) && !cards.existsById(body.account())) {
            throw new IllegalArgumentException("Conta ou cartão não encontrado: " + body.account());
        }
        return service.restructure(t.getDescricao(), t.getConta(), t.getValor(), body.day(), body.count(),
                body.amount(), body.account()).stream().map(TransactionView::of).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
