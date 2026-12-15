package com.microservices.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.microservices.inventory.external.APIEndpoints.ProductServiceEndpoints;
import com.microservices.inventory.model.InventoryEntity;
import com.microservices.inventory.repository.InventoryRepository;
import com.microservices.inventory.repository.InventoryReservationLineRepository;
import com.microservices.inventory.repository.InventoryReservationRepository;

@DataJpaTest(properties = { "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect" })
@Import(InventoryService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InventoryReservationConcurrencyTest {
    @Autowired private InventoryService inventoryService;
    @Autowired private InventoryRepository inventoryRepository;
    @Autowired private InventoryReservationRepository reservationRepository;
    @Autowired private InventoryReservationLineRepository reservationLineRepository;
    @MockBean private ProductServiceEndpoints productServiceEndpoints;

    @BeforeEach
    void setUp() {
        reservationLineRepository.deleteAll();
        reservationRepository.deleteAll();
        inventoryRepository.deleteAll();
        InventoryEntity inventory = new InventoryEntity();
        inventory.setProductId(41);
        inventory.setQuantity(10);
        inventoryRepository.saveAndFlush(inventory);
    }

    @Test
    void simultaneousOrdersCannotReserveMoreThanAvailableStock() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = pool.submit(() -> reserveAfter(start, 1001));
            var second = pool.submit(() -> reserveAfter(start, 1002));
            start.countDown();

            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(results).containsExactlyInAnyOrder(
                    InventoryService.ReservationResult.RESERVED,
                    InventoryService.ReservationResult.REJECTED);
            assertThat(inventoryRepository.findByProductId(41).orElseThrow().getQuantity()).isEqualTo(3);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void paymentFailureRestoresOnceAndApprovalCommitsTheReservation() {
        assertThat(inventoryService.reserveOrderInventory(2001, orderLine(8)))
                .isEqualTo(InventoryService.ReservationResult.RESERVED);
        assertThat(inventoryService.reserveOrderInventory(2001, orderLine(8)))
                .isEqualTo(InventoryService.ReservationResult.ALREADY_RESERVED);
        assertThat(inventoryRepository.findByProductId(41).orElseThrow().getQuantity()).isEqualTo(2);
        assertThat(inventoryService.releaseOrderInventory(2001)).isEqualTo(InventoryService.ReservationResult.RELEASED);
        assertThat(inventoryService.releaseOrderInventory(2001)).isEqualTo(InventoryService.ReservationResult.ALREADY_RELEASED);
        assertThat(inventoryRepository.findByProductId(41).orElseThrow().getQuantity()).isEqualTo(10);

        assertThat(inventoryService.reserveOrderInventory(2002, orderLine(8)))
                .isEqualTo(InventoryService.ReservationResult.RESERVED);
        assertThat(inventoryService.commitOrderInventory(2002)).isEqualTo(InventoryService.ReservationResult.COMMITTED);
        assertThat(inventoryService.commitOrderInventory(2002)).isEqualTo(InventoryService.ReservationResult.ALREADY_COMMITTED);
        assertThat(inventoryService.releaseOrderInventory(2002)).isEqualTo(InventoryService.ReservationResult.ALREADY_FINALIZED);
        assertThat(inventoryRepository.findByProductId(41).orElseThrow().getQuantity()).isEqualTo(2);
    }

    @Test
    void rejectsNegativeOrZeroOrderQuantitiesWithoutChangingStock() {
        assertThatThrownBy(() -> inventoryService.reserveOrderInventory(3001, orderLine(0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(inventoryRepository.findByProductId(41).orElseThrow().getQuantity()).isEqualTo(10);
    }

    private InventoryService.ReservationResult reserveAfter(CountDownLatch start, int orderId) throws Exception {
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrency test start timed out");
        return inventoryService.reserveOrderInventory(orderId, orderLine(7));
    }

    private List<com.microservices.order.model.LineItem> orderLine(int quantity) {
        var item = new com.microservices.order.model.LineItem();
        item.setProductId(41);
        item.setQuantity(quantity);
        return List.of(item);
    }
}
