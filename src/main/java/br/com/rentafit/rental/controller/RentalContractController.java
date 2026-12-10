package br.com.rentafit.rental.controller;

import br.com.rentafit.common.search.SearchMode;
import br.com.rentafit.rental.domain.enums.ContractStatus;
import br.com.rentafit.rental.dto.*;
import br.com.rentafit.rental.service.RentalContractService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rental/contracts")
@RequiredArgsConstructor
@Tag(name = "Rental Contracts", description = "Gerenciamento de contratos de locação")
public class RentalContractController {

    private final RentalContractService contractService;
    private final br.com.rentafit.rental.service.RentalRevisionService revisions;
    private final br.com.rentafit.rental.service.ItemReservationService itemReservations;
    private final br.com.rentafit.rental.service.WithdrawalService withdrawalService;

    @PostMapping("/{id}/revision-restart")
    public ResponseEntity<RentalContractDetailsDTO> restartRevision(@PathVariable UUID id) {
        return ResponseEntity.ok(revisions.restart(id));
    }

    @GetMapping
    @Operation(summary = "Listar contratos (paginado)",
            description = "q ativa full-text search (legacyId, nome do cliente) ordenada por relevância. "
                    + "mode=PREFIX_LAST (default) ou PREFIX_ALL.")
    @ApiResponse(responseCode = "200", description = "Contratos retornados com sucesso")
    public ResponseEntity<Page<RentalContractSummaryDTO>> findAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) SearchMode mode,
            Pageable pageable) {
        return ResponseEntity.ok(contractService.search(q, mode, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar contrato por ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contrato encontrado"),
            @ApiResponse(responseCode = "404", description = "Contrato não encontrado")
    })
    public ResponseEntity<RentalContractDetailsDTO> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(contractService.findById(id));
    }

    @GetMapping({"/legacyId/{legacyId}", "/byLegacy/{legacyId}"})
    @Operation(summary = "Buscar contrato por legacyId",
            description = "Retorna o contrato. Use o parâmetro installmentNumber para filtrar apenas uma parcela específica.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contrato encontrado"),
            @ApiResponse(responseCode = "404", description = "Contrato não encontrado")
    })
    public ResponseEntity<RentalContractDetailsDTO> findByLegacyId(
            @PathVariable String legacyId,
            @Parameter(description = "Filtrar pagamentos por número da parcela")
            @RequestParam(required = false) Integer installmentNumber) {
        return ResponseEntity.ok(contractService.findByLegacyId(legacyId, installmentNumber));
    }

    @GetMapping("/byCustomer/{customerId}")
    @Operation(summary = "Listar contratos de um cliente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contratos do cliente retornados"),
            @ApiResponse(responseCode = "404", description = "Cliente não encontrado")
    })
    public ResponseEntity<Page<RentalContractSummaryDTO>> findByCustomer(
            @PathVariable UUID customerId, Pageable pageable) {
        return ResponseEntity.ok(contractService.findByCustomer(customerId, pageable));
    }

    @GetMapping("/byItem/{rentalItemId}")
    @Operation(summary = "Listar reservas ativas de um item",
            description = "Retorna contratos SIGNED/FINALIZED com eventDate >= hoje que reservam o item. "
                    + "Usado pelo frontend para alertar o operador ao carregar um item já reservado. "
                    + "Com includePendingReturn=true, inclui contratos FINALIZED ainda não devolvidos "
                    + "mesmo com evento passado, marcados com pendingReturn=true.")
    @ApiResponse(responseCode = "200", description = "Reservas retornadas (lista vazia se nenhuma)")
    public ResponseEntity<List<ItemReservationDTO>> findItemReservations(
            @PathVariable UUID rentalItemId,
            @Parameter(description = "Contrato a excluir da lista (ex.: contrato em edição)")
            @RequestParam(required = false) UUID excludeContractId,
            @Parameter(description = "Inclui devoluções pendentes (FINALIZED não devolvido)")
            @RequestParam(defaultValue = "false") boolean includePendingReturn) {
        return ResponseEntity.ok(
                itemReservations.findReservationsByItem(rentalItemId, excludeContractId, includePendingReturn));
    }

    @GetMapping("/byItemLegacy/{legacyId}")
    @Operation(summary = "Listar histórico de contratos de um item pelo legacyId",
            description = "Resolve o item pelo legacyId do catálogo e retorna todos os contratos (incluindo CLOSED, "
                    + "SUPERSEDED, etc.) paginados e ordenados por eventDate DESC por padrão. "
                    + "Aceita filtro opcional por statuses.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Histórico de contratos do item retornado"),
            @ApiResponse(responseCode = "404", description = "Item não encontrado para o legacyId informado")
    })
    public ResponseEntity<Page<RentalContractSummaryDTO>> findByItemLegacyId(
            @PathVariable Integer legacyId,
            @Parameter(description = "Lista opcional de status (ex.: SIGNED,FINALIZED,CLOSED)")
            @RequestParam(required = false) List<ContractStatus> statuses,
            Pageable pageable) {
        return ResponseEntity.ok(contractService.findByItemLegacyId(legacyId, statuses, pageable));
    }

    @PostMapping
    @Operation(summary = "Criar proposta (DRAFT)",
            description = "Cria um contrato em rascunho validando conflitos de reserva dentro da janela configurada.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Proposta criada com sucesso"),
            @ApiResponse(responseCode = "400", description = "Dados inválidos"),
            @ApiResponse(responseCode = "422", description = "Regra de negócio violada (cliente/item não encontrado, datas inválidas ou conflito de reserva)")
    })
    public ResponseEntity<RentalContractDetailsDTO> create(@Valid @RequestBody CreateRentalContractDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contractService.create(dto));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar proposta (DRAFT ou REVISION)",
            description = "Atualiza os dados do contrato validando conflitos de reserva dentro da janela configurada. Bloqueado se status != DRAFT e != REVISION.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Proposta atualizada"),
            @ApiResponse(responseCode = "400", description = "Dados inválidos"),
            @ApiResponse(responseCode = "404", description = "Contrato não encontrado"),
            @ApiResponse(responseCode = "422", description = "Contrato não está em DRAFT/REVISION ou conflito de reserva")
    })
    public ResponseEntity<RentalContractDetailsDTO> update(
            @PathVariable UUID id, @Valid @RequestBody UpdateRentalContractDTO dto) {
        return ResponseEntity.ok(contractService.update(id, dto));
    }

    @PatchMapping("/{id}/sign")
    @Operation(summary = "Assinar contrato (DRAFT|REVISION → SIGNED)",
            description = "Executa checagem de conflitos de reserva dentro da janela configurada (rental.conflictWindowDays). Conflitos na janela bloqueiam (422).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contrato assinado. Pode conter warnings."),
            @ApiResponse(responseCode = "404", description = "Contrato não encontrado"),
            @ApiResponse(responseCode = "422", description = "Status inválido ou conflito bloqueante")
    })
    public ResponseEntity<RentalContractDetailsDTO> sign(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) SignRentalContractDTO request) {
        String printTemplateId = request == null ? null : request.printTemplateId();
        return ResponseEntity.ok(contractService.sign(id, printTemplateId));
    }

    @PatchMapping("/{id}/finalize")
    @Operation(summary = "Finalizar contrato (SIGNED → FINALIZED)",
            description = "Reserva itens e acessórios. Re-valida conflitos. Após FINALIZED só é permitido adicionar pagamentos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contrato finalizado. Pode conter warnings."),
            @ApiResponse(responseCode = "404", description = "Contrato não encontrado"),
            @ApiResponse(responseCode = "422", description = "Status inválido, conflito bloqueante ou contrato sem itens")
    })
    public ResponseEntity<RentalContractDetailsDTO> finalize(@PathVariable UUID id) {
        return ResponseEntity.ok(contractService.finalize(id));
    }

    @PatchMapping("/{id}/return")
    @Operation(summary = "Processar devolução",
            description = "Registra devolução e envia itens para manutenção. Disponível somente para contratos FINALIZED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Devolução processada"),
            @ApiResponse(responseCode = "400", description = "Dados inválidos"),
            @ApiResponse(responseCode = "404", description = "Contrato não encontrado"),
            @ApiResponse(responseCode = "422", description = "Status inválido ou devolução já processada")
    })
    public ResponseEntity<RentalContractDetailsDTO> processReturn(
            @PathVariable UUID id, @Valid @RequestBody ReturnContractDTO dto) {
        return ResponseEntity.ok(contractService.processReturn(id, dto));
    }

    @PatchMapping("/{id}/items/{itemId}/deliver")
    @Operation(summary = "Confirmar entrega de um item",
            description = "Marca um item como entregue (retirado pelo cliente) e atualiza status para RENTED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Entrega confirmada"),
            @ApiResponse(responseCode = "404", description = "Contrato ou item não encontrado"),
            @ApiResponse(responseCode = "422", description = "Contrato não está FINALIZED ou item já entregue")
    })
    public ResponseEntity<RentalContractDetailsDTO> deliverItem(
            @PathVariable UUID id,
            @PathVariable UUID itemId,
            @Parameter(description = "UUID do funcionário que registrou a entrega")
            @RequestParam(required = false) UUID attendantEmployeeId) {
        return ResponseEntity.ok(contractService.deliverItem(id, itemId, attendantEmployeeId));
    }

    @PostMapping("/{id}/withdraw")
    @Operation(summary = "Registrar desistência (SIGNED|FINALIZED → CANCELLED)",
            description = "Encerra o contrato por desistência do cliente. Deve ser chamado somente após o Termo de "
                    + "Desistência ter sido impresso e assinado. Registra o reembolso de refundAmount "
                    + "(limitado ao total pago), cancela parcelas pendentes, registra multa rescisória "
                    + "opcional e libera itens/estoque reservados.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Desistência registrada"),
            @ApiResponse(responseCode = "400", description = "Dados inválidos"),
            @ApiResponse(responseCode = "404", description = "Contrato ou funcionário não encontrado"),
            @ApiResponse(responseCode = "422", description = "Status inválido ou refundAmount excede o total pago")
    })
    public ResponseEntity<RentalContractDetailsDTO> withdraw(
            @PathVariable UUID id, @Valid @RequestBody WithdrawContractDTO dto) {
        return ResponseEntity.ok(withdrawalService.withdraw(id, dto));
    }

    @PostMapping("/{id}/revise")
    @Operation(summary = "Criar revisão de contrato assinado (SIGNED → REVISION)",
            description = "Cria uma cópia editável do contrato com mesmos itens e pagamentos. "
                    + "Parcelas PAID são preservadas e não podem ser alteradas na revisão. "
                    + "Ao assinar a revisão, o contrato original é marcado como SUPERSEDED.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Revisão criada com sucesso"),
            @ApiResponse(responseCode = "404", description = "Contrato original não encontrado"),
            @ApiResponse(responseCode = "422", description = "Contrato não está SIGNED ou já possui revisão ativa")
    })
    public ResponseEntity<RentalContractDetailsDTO> revise(@PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contractService.revise(id));
    }

    @PostMapping("/{id}/duplicate")
    @Operation(summary = "Duplicar contrato como novo DRAFT",
            description = "Clona o contrato com snapshot atualizado do cliente, mesmos itens e sem pagamentos.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Contrato duplicado como novo DRAFT"),
            @ApiResponse(responseCode = "404", description = "Contrato original não encontrado")
    })
    public ResponseEntity<RentalContractDetailsDTO> duplicate(@PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contractService.duplicate(id));
    }
}

