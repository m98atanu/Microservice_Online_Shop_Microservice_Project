package com.microservices.payment_service.kafka;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import com.microservices.order.model.OrderEntity;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {
    @Mock private KafkaTemplate<String, OrderEntity> inventoryEvents;
    @InjectMocks private PaymentController paymentController;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(paymentController, "kafkaInventoryService", inventoryEvents);
    }

    @Test
    void approvedPaymentIsSentToInventoryCommitStage() {
        ReflectionTestUtils.setField(paymentController, "simulateFailure", false);
        OrderEntity order = order(811);

        paymentController.doPayment(order);

        verify(inventoryEvents).send("payment-approved", order);
    }

    @Test
    void declinedPaymentIsSentToInventoryReleaseStage() {
        ReflectionTestUtils.setField(paymentController, "simulateFailure", true);
        OrderEntity order = order(812);

        paymentController.doPayment(order);

        verify(inventoryEvents).send("payment-failed", order);
    }

    private OrderEntity order(int id) {
        OrderEntity order = new OrderEntity();
        order.setOrderId(id);
        return order;
    }
}
