package br.com.rentafit.rental.controller;

import br.com.rentafit.common.exception.ResourceNotFoundException;
import br.com.rentafit.common.exception.ValidationException;
import br.com.rentafit.rental.domain.enums.ContractStatus;
import br.com.rentafit.rental.dto.*;
import br.com.rentafit.rental.service.ItemReservationService;
import br.com.rentafit.rental.service.RentalContractService;
import br.com.rentafit.rental.service.WithdrawalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RentalContractController - Unit Tests")
class RentalContractControllerTest {

    @Mock private RentalContractService contractService;
    @Mock private ItemReservationService itemReservations;
    @Mock private WithdrawalService withdrawalService;

    @InjectMocks
    private RentalContractController controller;

    private UUID contractId;
    private UUID customerId;
    private String legacyId;
    private RentalContractDetailsDTO detailsDTO;
    private RentalContractDetailsDTO detailsDTOWithWarnings;
    private RentalContractSummaryDTO summaryDTO;
    private CreateRentalContractDTO createDTO;
    private UpdateRentalContractDTO updateDTO;

    @BeforeEach
    void setUp() {
        contractId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        legacyId = "CTR001";

        detailsDTO = RentalContractDetailsDTO.builder()
                .id(contractId).status(0).statusDescription("Proposta")
                .customerId(customerId).customerName("Ana Lima")
                .totalValue(BigDecimal.valueOf(500)).paidValue(BigDecimal.ZERO)
                .remainingValue(BigDecimal.valueOf(500))
                .items(List.of()).payments(List.of()).warnings(null)
                .build();

        detailsDTOWithWarnings = RentalContractDetailsDTO.builder()
                .id(contractId).status(1).statusDescription("Assinado")
                .customerId(customerId).customerName("Ana Lima")
                .totalValue(BigDecimal.valueOf(500)).paidValue(BigDecimal.ZERO)
                .remainingValue(BigDecimal.valueOf(500))
                .items(List.of()).payments(List.of())
                .warnings(List.of("Item 'Vestido' próximo de reserva em 2026-06-05"))
                .build();

        summaryDTO = RentalContractSummaryDTO.builder()
                .id(contractId).status("DRAFT").statusDescription("Proposta")
                .customerId(customerId).customerName("Ana Lima")
                .totalValue(BigDecimal.valueOf(500)).paidValue(BigDecimal.ZERO)
                .build();

        createDTO = new CreateRentalContractDTO(
                customerId, null, null,
                LocalDate.now().plusDays(5),
                LocalDate.now().plusDays(7),
                LocalDate.now().plusDays(9),
                "Observação teste",
                List.of(new ContractItemInputDTO(UUID.randomUUID(), "001", "Vestido",
                        BigDecimal.valueOf(500), UUID.randomUUID(), List.of())),
                List.of(new RentalPaymentInputDTO(1, LocalDate.now().plusDays(5),
                        "PIX", BigDecimal.valueOf(500), 1, null, "PENDING"))
        );

        updateDTO = new UpdateRentalContractDTO(
                0, null,
                LocalDate.now().plusDays(5),
                LocalDate.now().plusDays(7),
                LocalDate.now().plusDays(9),
                "Observação atualizada",
                List.of(new ContractItemInputDTO(UUID.randomUUID(), "001", "Vestido",
                        BigDecimal.valueOf(500), UUID.randomUUID(), List.of())),
                List.of(new RentalPaymentInputDTO(1, LocalDate.now().plusDays(5),
                        "PIX", BigDecimal.valueOf(500), 1, null, "PENDING"))
        );
    }

    // ── findAll ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("GET / deve retornar 200 com página de contratos")
    void testFindAll_returns200() {
        Page<RentalContractSummaryDTO> page = new PageImpl<>(List.of(summaryDTO));
        when(contractService.search(isNull(), isNull(), any())).thenReturn(page);

        ResponseEntity<Page<RentalContractSummaryDTO>> response = controller.findAll(null, null, PageRequest.of(0, 10));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
    }

    // ── findById ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("GET /{id} deve retornar 200 com contrato")
    void testFindById_returns200() {
        when(contractService.findById(contractId)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.findById(contractId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(contractId);
    }

    @Test
    @DisplayName("GET /{id} deve propagar ResourceNotFoundException quando não encontrado")
    void testFindById_notFound() {
        when(contractService.findById(contractId)).thenThrow(
                new ResourceNotFoundException("RentalContract", "id", contractId.toString()));

        assertThatThrownBy(() -> controller.findById(contractId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("GET /byLegacy/{id} deve retornar 200 com contrato")
    void testFindByLegacyId_returns200() {
        when(contractService.findByLegacyId(legacyId, null)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.findByLegacyId(legacyId, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(contractId);
    }

    // ── create ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("POST / deve retornar 201 com contrato criado")
    void testCreate_returns201() {
        when(contractService.create(createDTO)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.create(createDTO);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(0);
    }

    @Test
    @DisplayName("POST / deve propagar ValidationException em dados inválidos")
    void testCreate_validationError() {
        when(contractService.create(any())).thenThrow(new ValidationException("Cliente não encontrado"));

        assertThatThrownBy(() -> controller.create(createDTO))
                .isInstanceOf(ValidationException.class);
    }

    // ── update ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PUT /{id} deve retornar 200 com contrato atualizado")
    void testUpdate_returns200() {
        when(contractService.update(contractId, updateDTO)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.update(contractId, updateDTO);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ── sign ──────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PATCH /{id}/sign deve retornar 200 com contrato assinado")
    void testSign_returns200() {
        when(contractService.sign(contractId, null)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.sign(contractId, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("PATCH /{id}/sign deve persistir o template informado")
    void testSign_persistsPrintTemplateId() {
        String printTemplateId = "template-contrato-locacao-legado-v2";
        SignRentalContractDTO request = new SignRentalContractDTO(printTemplateId);
        RentalContractDetailsDTO signed = detailsDTO.toBuilder()
                .status(1)
                .statusDescription("Assinado")
                .printTemplateId(printTemplateId)
                .build();
        when(contractService.sign(contractId, printTemplateId)).thenReturn(signed);

        ResponseEntity<RentalContractDetailsDTO> response = controller.sign(contractId, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().printTemplateId()).isEqualTo(printTemplateId);
        verify(contractService).sign(contractId, printTemplateId);
    }

    @Test
    @DisplayName("PATCH /{id}/sign deve retornar 200 com warnings quando há conflito de proximidade")
    void testSign_returns200WithWarnings() {
        when(contractService.sign(contractId, null)).thenReturn(detailsDTOWithWarnings);

        ResponseEntity<RentalContractDetailsDTO> response = controller.sign(contractId, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().warnings()).isNotEmpty();
        assertThat(response.getBody().warnings().get(0)).contains("Vestido");
    }

    @Test
    @DisplayName("PATCH /{id}/sign deve propagar ValidationException em conflito bloqueante")
    void testSign_blockingConflict() {
        when(contractService.sign(contractId, null))
                .thenThrow(new ValidationException("Conflito de reserva: Item 'Vestido' — BLOQUEIO"));

        assertThatThrownBy(() -> controller.sign(contractId, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("BLOQUEIO");
    }

    // ── finalize ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("PATCH /{id}/finalize deve retornar 200 com contrato finalizado")
    void testFinalize_returns200() {
        when(contractService.finalize(contractId)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.finalize(contractId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("PATCH /{id}/finalize deve retornar 200 com warnings quando há conflito de proximidade")
    void testFinalize_returns200WithWarnings() {
        when(contractService.finalize(contractId)).thenReturn(detailsDTOWithWarnings);

        ResponseEntity<RentalContractDetailsDTO> response = controller.finalize(contractId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().warnings()).isNotEmpty();
        assertThat(response.getBody().warnings().get(0)).contains("Vestido");
    }

    @Test
    @DisplayName("PATCH /{id}/finalize deve propagar ValidationException em conflito bloqueante")
    void testFinalize_blockingConflict() {
        when(contractService.finalize(contractId))
                .thenThrow(new ValidationException("Conflito de reserva: Item 'Vestido' — BLOQUEIO"));

        assertThatThrownBy(() -> controller.finalize(contractId))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("BLOQUEIO");
    }

    // ── processReturn ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("PATCH /{id}/return deve retornar 200 com devolução processada")
    void testProcessReturn_returns200() {
        ReturnContractDTO returnDTO = new ReturnContractDTO(LocalDate.now(), null);
        when(contractService.processReturn(contractId, returnDTO)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.processReturn(contractId, returnDTO);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ── duplicate ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("POST /{id}/duplicate deve retornar 201 com novo DRAFT")
    void testDuplicate_returns201() {
        when(contractService.duplicate(contractId)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.duplicate(contractId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
    }

    // ── revise ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("POST /{id}/revise deve retornar 201 com revisão criada")
    void testRevise_returns201() {
        RentalContractDetailsDTO revisionDTO = RentalContractDetailsDTO.builder()
                .id(UUID.randomUUID()).status(3).statusDescription("Revisão")
                .customerId(customerId).customerName("Ana Lima")
                .parentContractId(contractId)
                .totalValue(BigDecimal.valueOf(500)).paidValue(BigDecimal.ZERO)
                .remainingValue(BigDecimal.valueOf(500))
                .items(List.of()).payments(List.of()).build();
        when(contractService.revise(contractId)).thenReturn(revisionDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.revise(contractId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().parentContractId()).isEqualTo(contractId);
    }

    @Test
    @DisplayName("POST /{id}/revise deve propagar ValidationException se não está SIGNED")
    void testRevise_wrongStatus() {
        when(contractService.revise(contractId))
                .thenThrow(new ValidationException("Status esperado: SIGNED"));

        assertThatThrownBy(() -> controller.revise(contractId))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("SIGNED");
    }

    // ── deliverItem ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("PATCH /{id}/items/{itemId}/deliver deve retornar 200 com entrega confirmada")
    void testDeliverItem_returns200() {
        UUID itemId = UUID.randomUUID();
        UUID attendantId = UUID.randomUUID();
        when(contractService.deliverItem(contractId, itemId, attendantId)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.deliverItem(contractId, itemId, attendantId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ── findItemReservations ───────────────────────────────────────────────────

    @Test
    @DisplayName("GET /byItem/{rentalItemId} deve retornar 200 com reservas ativas do item")
    void testFindItemReservations_returns200() {
        UUID rentalItemId = UUID.randomUUID();
        UUID excludeId = UUID.randomUUID();
        List<ItemReservationDTO> reservations = List.of(new ItemReservationDTO(
                contractId, legacyId, customerId, "Ana Lima", 101,
                LocalDate.now().plusDays(7), LocalDate.now().plusDays(5), LocalDate.now().plusDays(9),
                "SIGNED", "Assinado", false));
        when(itemReservations.findReservationsByItem(rentalItemId, excludeId, false)).thenReturn(reservations);

        ResponseEntity<List<ItemReservationDTO>> response =
                controller.findItemReservations(rentalItemId, excludeId, false);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsExactlyElementsOf(reservations);
        verify(itemReservations).findReservationsByItem(rentalItemId, excludeId, false);
    }

    @Test
    @DisplayName("GET /byItem/{rentalItemId}?includePendingReturn=true repassa a flag ao service")
    void testFindItemReservations_forwardsIncludePendingReturn() {
        UUID rentalItemId = UUID.randomUUID();
        when(itemReservations.findReservationsByItem(rentalItemId, null, true)).thenReturn(List.of());

        ResponseEntity<List<ItemReservationDTO>> response =
                controller.findItemReservations(rentalItemId, null, true);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(itemReservations).findReservationsByItem(rentalItemId, null, true);
    }

    @Test
    @DisplayName("GET /byItemLegacy/{legacyId} deve retornar 200 com histórico paginado do item")
    void testFindByItemLegacyId_returns200() {
        Page<RentalContractSummaryDTO> page = new PageImpl<>(List.of(summaryDTO));
        List<ContractStatus> statuses = List.of(ContractStatus.SIGNED, ContractStatus.CLOSED);
        PageRequest pageable = PageRequest.of(0, 20);
        when(contractService.findByItemLegacyId(1024, statuses, pageable)).thenReturn(page);

        ResponseEntity<Page<RentalContractSummaryDTO>> response =
                controller.findByItemLegacyId(1024, statuses, pageable);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).containsExactly(summaryDTO);
        verify(contractService).findByItemLegacyId(1024, statuses, pageable);
    }

    @Test
    @DisplayName("GET /byItemLegacy/{legacyId} deve propagar ResourceNotFoundException quando item não existe")
    void testFindByItemLegacyId_notFound() {
        PageRequest pageable = PageRequest.of(0, 20);
        when(contractService.findByItemLegacyId(9999, null, pageable))
                .thenThrow(new ResourceNotFoundException("RentalItem", "legacyId", 9999));

        assertThatThrownBy(() -> controller.findByItemLegacyId(9999, null, pageable))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ── withdraw (desistência) ────────────────────────────────────────────────

    @Test
    @DisplayName("POST /{id}/withdraw deve retornar 200 com contrato cancelado")
    void testWithdraw_returns200() {
        UUID employeeId = UUID.randomUUID();
        WithdrawContractDTO dto = new WithdrawContractDTO(
                employeeId, BigDecimal.valueOf(300), true, BigDecimal.valueOf(150));
        RentalContractDetailsDTO cancelled = detailsDTO.toBuilder()
                .status(6).statusDescription("Desistência").build();
        when(withdrawalService.withdraw(contractId, dto)).thenReturn(cancelled);

        ResponseEntity<RentalContractDetailsDTO> response = controller.withdraw(contractId, dto);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(6);
        verify(withdrawalService).withdraw(contractId, dto);
    }

    @Test
    @DisplayName("POST /{id}/withdraw deve propagar ValidationException em status inelegível")
    void testWithdraw_wrongStatus() {
        UUID employeeId = UUID.randomUUID();
        WithdrawContractDTO dto = new WithdrawContractDTO(employeeId, null, false, null);
        when(withdrawalService.withdraw(contractId, dto))
                .thenThrow(new ValidationException("Desistência disponível apenas para SIGNED ou FINALIZED"));

        assertThatThrownBy(() -> controller.withdraw(contractId, dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("SIGNED ou FINALIZED");
    }

    // ── warnings field ────────────────────────────────────────────────────────

    @Test
    @DisplayName("Response sem conflitos NÃO deve ter campo warnings")
    void testNoWarnings_fieldIsNull() {
        when(contractService.sign(contractId, null)).thenReturn(detailsDTO);

        ResponseEntity<RentalContractDetailsDTO> response = controller.sign(contractId, null);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().warnings()).isNull();
    }
}

