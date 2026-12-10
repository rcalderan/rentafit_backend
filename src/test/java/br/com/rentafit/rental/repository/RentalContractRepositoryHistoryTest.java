package br.com.rentafit.rental.repository;

import br.com.rentafit.rental.domain.RentalContract;
import br.com.rentafit.rental.domain.RentalContractItem;
import br.com.rentafit.rental.domain.enums.ContractStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@DisplayName("RentalContractRepository - histórico por item")
class RentalContractRepositoryHistoryTest {

    @Autowired
    private RentalContractRepository repository;

    private RentalContract buildContract(String legacyId, ContractStatus status, LocalDate eventDate, UUID... itemIds) {
        RentalContract contract = RentalContract.builder()
                .legacyId(legacyId)
                .customerId(UUID.randomUUID())
                .customerName("Cliente " + legacyId)
                .customerDocument("12345678901")
                .pickupDate(eventDate.minusDays(2))
                .eventDate(eventDate)
                .returnDate(eventDate.plusDays(2))
                .status(status)
                .returned(status == ContractStatus.CLOSED)
                .build();
        for (UUID itemId : itemIds) {
            contract.getItems().add(RentalContractItem.builder()
                    .contract(contract)
                    .rentalItemId(itemId)
                    .legacyProductCode("1024")
                    .description("Vestido Renda")
                    .value(BigDecimal.valueOf(350))
                    .delivered(false)
                    .build());
        }
        return repository.saveAndFlush(contract);
    }

    @Test
    @DisplayName("findHistoryByRentalItemId traz CLOSED, SUPERSEDED e SIGNED sem duplicar contratos, ordenado desc")
    void findHistoryByRentalItemId_returnsAllStatusesOrderedDescWithoutDuplicates() {
        UUID targetItem = UUID.randomUUID();
        UUID otherItem = UUID.randomUUID();

        buildContract("CTR-CLOSED", ContractStatus.CLOSED, LocalDate.of(2025, 3, 10), targetItem);
        buildContract("CTR-SUPERSEDED", ContractStatus.SUPERSEDED, LocalDate.of(2025, 8, 20), targetItem, targetItem);
        buildContract("CTR-SIGNED", ContractStatus.SIGNED, LocalDate.of(2026, 6, 15), targetItem);
        buildContract("CTR-OTHER", ContractStatus.SIGNED, LocalDate.of(2026, 7, 1), otherItem);

        PageRequest pageable = PageRequest.of(
                0, 10, Sort.by(Sort.Order.desc("eventDate"), Sort.Order.desc("createdAt")));
        Page<RentalContract> result = repository.findHistoryByRentalItemId(targetItem, pageable);

        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getContent())
                .extracting(RentalContract::getLegacyId)
                .containsExactly("CTR-SIGNED", "CTR-SUPERSEDED", "CTR-CLOSED");
    }

    @Test
    @DisplayName("findHistoryByRentalItemIdAndStatuses filtra apenas os status informados")
    void findHistoryByRentalItemIdAndStatuses_filtersByStatuses() {
        UUID targetItem = UUID.randomUUID();

        buildContract("CTR-CLOSED-2", ContractStatus.CLOSED, LocalDate.of(2025, 3, 10), targetItem);
        buildContract("CTR-SIGNED-2", ContractStatus.SIGNED, LocalDate.of(2026, 6, 15), targetItem);

        PageRequest pageable = PageRequest.of(0, 10, Sort.by(Sort.Order.desc("eventDate")));
        Page<RentalContract> result = repository.findHistoryByRentalItemIdAndStatuses(
                targetItem, List.of(ContractStatus.SIGNED), pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().getLegacyId()).isEqualTo("CTR-SIGNED-2");
    }
}
