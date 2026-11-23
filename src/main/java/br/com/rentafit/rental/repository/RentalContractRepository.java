package br.com.rentafit.rental.repository;

import br.com.rentafit.rental.domain.RentalContract;
import br.com.rentafit.rental.domain.enums.ContractStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RentalContractRepository extends JpaRepository<RentalContract, UUID> {

    Optional<RentalContract> findByLegacyId(String legacyId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT contract FROM RentalContract contract WHERE contract.id = :id")
    Optional<RentalContract> lockById(@Param("id") UUID id);

    @Query(value = "SELECT pg_advisory_xact_lock(1917463412)", nativeQuery = true)
    void lockLegacyIdGeneration();

    Page<RentalContract> findByCustomerId(UUID customerId, Pageable pageable);

    // contract_search_vec cobre legacy_id (B) e customer_name (A) — idx_contracts_fts (V39).
    @Query("""
            SELECT c FROM RentalContract c
            WHERE function('fts_match',
                    function('contract_search_vec', c.legacyId, c.customerName),
                    function('to_tsquery', 'pt_unaccent', :tsQuery)) = true
            ORDER BY function('fts_rank_boosted',
                    function('contract_search_vec', c.legacyId, c.customerName),
                    function('to_tsquery', 'pt_unaccent', :tsQuery),
                    function('to_tsquery', 'raw_unaccent', :exactTsQuery)) DESC, c.customerName ASC
            """)
    Page<RentalContract> searchByFullText(@Param("tsQuery") String tsQuery,
                                          @Param("exactTsQuery") String exactTsQuery,
                                          Pageable pageable);

    List<RentalContract> findByCustomerIdAndStatus(UUID customerId, ContractStatus status);

    @Query(value = "SELECT legacy_id FROM rental_contracts WHERE legacy_id LIKE :prefix || '%' "
            + "ORDER BY length(legacy_id) DESC, legacy_id DESC LIMIT 1", nativeQuery = true)
    Optional<String> findMaxLegacyIdByPrefix(@Param("prefix") String prefix);

    Optional<RentalContract> findByParentContractIdAndStatusNot(UUID parentContractId, ContractStatus excludeStatus);

    /**
     * Contratos com eventDate exato e status na lista, ordenados por nome do cliente.
     * Itens e metadata são carregados via @Fetch(SUBSELECT) nas entidades (evita N+1
     * sem causar MultipleBagFetchException).
     */
    List<RentalContract> findByEventDateAndStatusInOrderByCustomerNameAsc(
            LocalDate eventDate, List<ContractStatus> statuses);

    /**
     * Contratos cujo eventDate está entre startDate e endDate (ambos inclusivos),
     * com status na lista, ordenados por data do evento e depois por nome do cliente.
     */
    List<RentalContract> findByEventDateBetweenAndStatusInOrderByEventDateAscCustomerNameAsc(
            LocalDate startDate, LocalDate endDate, List<ContractStatus> statuses);

    /**
     * Contratos que reservam um item (status na lista, eventDate a partir de fromDate),
     * ordenados pelo evento mais próximo.
     *
     * <p>DISTINCT porque o mesmo rentalItemId pode aparecer em mais de um item do
     * mesmo contrato. A coleção items não é lida após o join — sem custo de SUBSELECT.</p>
     */
    @Query("""
            SELECT DISTINCT c FROM RentalContract c
            JOIN c.items i
            WHERE i.rentalItemId = :rentalItemId
              AND c.status IN :statuses
              AND c.eventDate >= :fromDate
            ORDER BY c.eventDate ASC
            """)
    List<RentalContract> findReservationsByRentalItemId(
            @Param("rentalItemId") UUID rentalItemId,
            @Param("statuses") List<ContractStatus> statuses,
            @Param("fromDate") LocalDate fromDate);

    /**
     * Contratos no status informado, ainda não devolvidos e com evento já passado —
     * a roupa está fisicamente com o cliente ("devolução pendente" no dashboard).
     * Ordenados pelo evento mais recente primeiro.
     */
    @Query("""
            SELECT DISTINCT c FROM RentalContract c
            JOIN c.items i
            WHERE i.rentalItemId = :rentalItemId
              AND c.status = :status
              AND c.returned = false
              AND c.eventDate < :today
            ORDER BY c.eventDate DESC
            """)
    List<RentalContract> findPendingReturnsByRentalItemId(
            @Param("rentalItemId") UUID rentalItemId,
            @Param("status") ContractStatus status,
            @Param("today") LocalDate today);

    /**
     * Histórico completo de contratos que contêm o item (inclui CLOSED, SUPERSEDED, etc.).
     * Usa EXISTS para evitar duplicatas na paginação quando o item se repete no contrato.
     */
    @Query("""
            SELECT c FROM RentalContract c
            WHERE EXISTS (
                SELECT 1 FROM RentalContractItem i
                WHERE i.contract = c AND i.rentalItemId = :rentalItemId
            )
            """)
    Page<RentalContract> findHistoryByRentalItemId(
            @Param("rentalItemId") UUID rentalItemId,
            Pageable pageable);

    @Query("""
            SELECT c FROM RentalContract c
            WHERE c.status IN :statuses
              AND EXISTS (
                  SELECT 1 FROM RentalContractItem i
                  WHERE i.contract = c AND i.rentalItemId = :rentalItemId
              )
            """)
    Page<RentalContract> findHistoryByRentalItemIdAndStatuses(
            @Param("rentalItemId") UUID rentalItemId,
            @Param("statuses") Collection<ContractStatus> statuses,
            Pageable pageable);

    /**
     * Agregado de valores por contrato para listagens paginadas.
     *
     * <p>Substitui o carregamento das coleções items/payments via SUBSELECT em findAll:
     * sem restrição na query raiz, o subselect ignorava o LIMIT e varria as tabelas
     * inteiras (~43k itens + ~49k pagamentos) para renderizar uma página de 5 DTOs.</p>
     */
    interface ContractValueTotal {
        UUID getContractId();
        BigDecimal getTotal();
    }

    @Query("""
            SELECT i.contract.id AS contractId, SUM(i.value) AS total
            FROM RentalContractItem i
            WHERE i.contract.id IN :contractIds
            GROUP BY i.contract.id
            """)
    List<ContractValueTotal> sumItemValuesByContractIds(@Param("contractIds") Collection<UUID> contractIds);

    @Query("""
            SELECT p.contract.id AS contractId, SUM(p.value) AS total
            FROM RentalPayment p
            WHERE p.contract.id IN :contractIds AND p.status = 'PAID'
            GROUP BY p.contract.id
            """)
    List<ContractValueTotal> sumPaidValuesByContractIds(@Param("contractIds") Collection<UUID> contractIds);
}

