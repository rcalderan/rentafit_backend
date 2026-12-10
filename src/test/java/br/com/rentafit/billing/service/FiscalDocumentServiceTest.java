package br.com.rentafit.billing.service;

import br.com.rentafit.billing.domain.FiscalDocument;
import br.com.rentafit.billing.domain.enums.FiscalDocumentStatus;
import br.com.rentafit.billing.domain.enums.FiscalDocumentType;
import br.com.rentafit.billing.domain.enums.FiscalOrigin;
import br.com.rentafit.billing.dto.FiscalDocumentSyncRequest;
import br.com.rentafit.billing.repository.FiscalDocumentRepository;
import br.com.rentafit.common.exception.ConflictException;
import br.com.rentafit.common.exception.ResourceNotFoundException;
import br.com.rentafit.people.repository.CustomerRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("FiscalDocumentService - CRUD e consultas")
class FiscalDocumentServiceTest {

    @Mock
    FiscalDocumentRepository repository;

    @Mock
    CustomerRepository customerRepository;

    @InjectMocks
    FiscalDocumentService service;

    @Test
    @DisplayName("save() persiste e retorna o documento")
    void save_persisteERetorna() {
        FiscalDocument doc = documentNfse();
        when(repository.save(doc)).thenReturn(doc);

        FiscalDocument result = service.save(doc);

        assertThat(result).isSameAs(doc);
        verify(repository).save(doc);
    }

    @Test
    @DisplayName("getById() retorna documento quando existe")
    void getById_encontrado() {
        UUID id = UUID.randomUUID();
        FiscalDocument doc = documentNfse();
        when(repository.findById(id)).thenReturn(Optional.of(doc));

        FiscalDocument result = service.getById(id);

        assertThat(result).isSameAs(doc);
    }

    @Test
    @DisplayName("getById() lança ResourceNotFoundException quando não existe")
    void getById_naoEncontrado_throwsResourceNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("FiscalDocument");
    }

    @Test
    @DisplayName("getByAccessKey() retorna documento quando encontrado")
    void getByAccessKey_retorna() {
        String chave = "CHAVE-50-DIGITOS-TEST";
        FiscalDocument doc = documentNfse();
        when(repository.findByAccessKey(chave)).thenReturn(Optional.of(doc));

        FiscalDocument result = service.getByAccessKey(chave);

        assertThat(result).isSameAs(doc);
    }

    @Test
    @DisplayName("getByAccessKey() lança ResourceNotFoundException quando não encontrado")
    void getByAccessKey_naoEncontrado_throwsResourceNotFound() {
        when(repository.findByAccessKey("INEXISTENTE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByAccessKey("INEXISTENTE"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("accessKey");
    }

    @Test
    @DisplayName("saveFromSync() persiste documento fiscal emitido externamente")
    void saveFromSync_persisteDocumentoExterno() {
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFE", "SALES", UUID.randomUUID(), "12345678901234567890123456789012345678901234",
                123L, "1", "123456789012345", "AUTHORIZED", BigDecimal.valueOf(200),
                "Cliente Teste", "12345678901", "teste@example.com",
                OffsetDateTime.now(), "<xml/>", null, null, null, null, null, null, null);
        FiscalDocument doc = documentNfe();
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.save(any(FiscalDocument.class))).thenReturn(doc);

        FiscalDocument result = service.saveFromSync(request);

        assertThat(result).isSameAs(doc);
        verify(repository).save(any(FiscalDocument.class));
    }

    @Test
    @DisplayName("saveFromSync() usa MANUAL quando origin não é informado")
    void saveFromSync_originNulo_usaManual() {
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFE", null, UUID.randomUUID(), "12345678901234567890123456789012345678901234",
                123L, "1", "123456789012345", "AUTHORIZED", BigDecimal.valueOf(200),
                "Cliente Teste", "12345678901", "teste@example.com",
                OffsetDateTime.now(), "<xml/>", null, null, null, null, null, null, null);
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.save(any(FiscalDocument.class))).thenReturn(documentNfe());

        service.saveFromSync(request);

        var captor = forClass(FiscalDocument.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getOrigin()).isEqualTo(FiscalOrigin.MANUAL);
    }

    @Test
    @DisplayName("saveFromSync() persiste NFC-e com modelo 65")
    void saveFromSync_persisteNfceComModelo65() {
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFCE", "SALES", UUID.randomUUID(), "12345678901234567890123456789012345678901234",
                123L, "1", "123456789012345", "AUTHORIZED", BigDecimal.valueOf(200),
                "Cliente Teste", "12345678901", "teste@example.com",
                OffsetDateTime.now(), "<xml/>", null, null, null, null, null, null, null);
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.save(any(FiscalDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FiscalDocument result = service.saveFromSync(request);

        assertThat(result.getType()).isEqualTo(FiscalDocumentType.NFCE);
        assertThat(result.getModel()).isEqualTo(65);
    }

    @Test
    @DisplayName("saveFromSync() atualiza documento existente pelo accessKey")
    void saveFromSync_atualizaExistente() {
        FiscalDocument existing = documentNfe();
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFE", "SALES", UUID.randomUUID(), existing.getAccessKey(),
                existing.getNumber(), "1", "135260007307799", "CANCELLED", existing.getTotalValue(),
                null, null, null,
                existing.getIssueDate(), existing.getAuthorizedXml(), "Serviço atualizado", null, "Erro de teste",
                OffsetDateTime.now(), "135260007307800", null, null);
        when(repository.findByAccessKey(existing.getAccessKey())).thenReturn(Optional.of(existing));
        when(repository.save(any(FiscalDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FiscalDocument result = service.saveFromSync(request);

        assertThat(result.getStatus()).isEqualTo(FiscalDocumentStatus.CANCELLED);
        assertThat(result.getServiceDescription()).isEqualTo("Serviço atualizado");
        assertThat(result.getCancelReason()).isEqualTo("Erro de teste");
        assertThat(result.getCancelProtocol()).isEqualTo("135260007307800");
    }

    @Test
    @DisplayName("saveFromSync() reproduz request real de NFC-e em produção")
    void saveFromSync_reproduzNfceProducao() {
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFCE", "SALES", UUID.fromString("4f256a54-775c-4a2b-ae2e-e2457c6c0ea1"),
                "35260808299621000120650015537722991305519557",
                553772299L, "1", "13526000011249345", "AUTHORIZED", BigDecimal.valueOf(200),
                "Joao Bolão", "657.003.260-78", null,
                OffsetDateTime.parse("2026-08-22T11:22:36.408Z"),
                "<nfeProc/>", null, null, null, null, null, null, null);

        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.save(any(FiscalDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FiscalDocument result = service.saveFromSync(request);

        assertThat(result.getType()).isEqualTo(FiscalDocumentType.NFCE);
        assertThat(result.getModel()).isEqualTo(65);
        assertThat(result.getStatus()).isEqualTo(FiscalDocumentStatus.AUTHORIZED);
        assertThat(result.getTotalValue()).isEqualByComparingTo(BigDecimal.valueOf(200));
    }

    // ── helper ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("saveFromSync() persiste vínculo da parcela (paymentId + installmentNumber)")
    void saveFromSync_persisteVinculoParcela() {
        UUID paymentId = UUID.randomUUID();
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFSE", "RENTAL", UUID.randomUUID(), "NFSE-CHAVE-PARCELA-01",
                10L, "1", "DPS-PROTO-01", "AUTHORIZED", BigDecimal.valueOf(150),
                "Cliente Teste", "12345678901", null,
                OffsetDateTime.now(), "<xml/>", null, null, null, null, null, paymentId, 2);
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.save(any(FiscalDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FiscalDocument result = service.saveFromSync(request);

        assertThat(result.getPaymentId()).isEqualTo(paymentId);
        assertThat(result.getInstallmentNumber()).isEqualTo(2);
    }

    @Test
    @DisplayName("saveFromSync() rejeita duplicidade de parcela com nota ativa")
    void saveFromSync_parcelaComNotaAtiva_throwsConflict() {
        UUID originId = UUID.randomUUID();
        FiscalDocumentSyncRequest request = syncRequestParcela(originId, 1);
        FiscalDocument existente = documentNfse();
        existente.setStatus(FiscalDocumentStatus.AUTHORIZED);
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.findByOriginAndOriginIdAndInstallmentNumber(FiscalOrigin.RENTAL, originId, 1))
                .thenReturn(java.util.List.of(existente));

        assertThatThrownBy(() -> service.saveFromSync(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("parcela 1")
                .hasMessageContaining(originId.toString());
        verify(repository, never()).save(any(FiscalDocument.class));
    }

    @Test
    @DisplayName("saveFromSync() permite reemissão de parcela com nota cancelada ou rejeitada")
    void saveFromSync_parcelaComNotaCancelada_permiteReemissao() {
        UUID originId = UUID.randomUUID();
        FiscalDocumentSyncRequest request = syncRequestParcela(originId, 1);
        FiscalDocument cancelada = documentNfse();
        cancelada.setStatus(FiscalDocumentStatus.CANCELLED);
        FiscalDocument rejeitada = documentNfse();
        rejeitada.setStatus(FiscalDocumentStatus.REJECTED);
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.findByOriginAndOriginIdAndInstallmentNumber(FiscalOrigin.RENTAL, originId, 1))
                .thenReturn(java.util.List.of(cancelada, rejeitada));
        when(repository.save(any(FiscalDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        FiscalDocument result = service.saveFromSync(request);

        assertThat(result).isNotNull();
        verify(repository).save(any(FiscalDocument.class));
    }

    @Test
    @DisplayName("saveFromSync() sem installmentNumber não consulta duplicidade")
    void saveFromSync_semParcela_naoVerificaDuplicidade() {
        FiscalDocumentSyncRequest request = new FiscalDocumentSyncRequest(
                "NFE", "SALES", UUID.randomUUID(), "12345678901234567890123456789012345678901234",
                123L, "1", "123456789012345", "AUTHORIZED", BigDecimal.valueOf(200),
                "Cliente Teste", "12345678901", "teste@example.com",
                OffsetDateTime.now(), "<xml/>", null, null, null, null, null, null, null);
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.empty());
        when(repository.save(any(FiscalDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        service.saveFromSync(request);

        verify(repository, never()).findByOriginAndOriginIdAndInstallmentNumber(any(), any(), any());
    }

    @Test
    @DisplayName("saveFromSync() atualização por accessKey não verifica duplicidade")
    void saveFromSync_updateExistente_naoVerificaDuplicidade() {
        UUID originId = UUID.randomUUID();
        FiscalDocumentSyncRequest request = syncRequestParcela(originId, 1);
        FiscalDocument existente = documentNfse();
        when(repository.findByAccessKey(request.accessKey())).thenReturn(Optional.of(existente));
        when(repository.save(any(FiscalDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        service.saveFromSync(request);

        verify(repository, never()).findByOriginAndOriginIdAndInstallmentNumber(any(), any(), any());
    }

    private FiscalDocumentSyncRequest syncRequestParcela(UUID originId, int parcela) {
        return new FiscalDocumentSyncRequest(
                "NFSE", "RENTAL", originId, "3526120829962100012099000000001" + parcela + "000000000000001",
                10L, "1", "proto-1", "AUTHORIZED", BigDecimal.valueOf(50),
                "Cliente Teste", "12345678901", "teste@example.com",
                OffsetDateTime.now(), "<xml/>", "Servico", null, null, null, null,
                UUID.randomUUID(), parcela);
    }

    private FiscalDocument documentNfse() {
        return FiscalDocument.builder()
                .id(UUID.randomUUID())
                .type(FiscalDocumentType.NFSE)
                .status(FiscalDocumentStatus.AUTHORIZED)
                .accessKey("CHAVE-TEST")
                .origin(FiscalOrigin.SALES)
                .originId(UUID.randomUUID())
                .issueDate(OffsetDateTime.now())
                .totalValue(BigDecimal.valueOf(200))
                .build();
    }

    private FiscalDocument documentNfe() {
        return FiscalDocument.builder()
                .id(UUID.randomUUID())
                .type(FiscalDocumentType.NFE)
                .status(FiscalDocumentStatus.AUTHORIZED)
                .accessKey("12345678901234567890123456789012345678901234")
                .origin(FiscalOrigin.SALES)
                .originId(UUID.randomUUID())
                .issueDate(OffsetDateTime.now())
                .totalValue(BigDecimal.valueOf(200))
                .build();
    }
}
