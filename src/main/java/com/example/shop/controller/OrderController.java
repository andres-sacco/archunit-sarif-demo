package com.example.shop.controller;

import com.example.shop.client.PaymentClient;
import com.example.shop.repository.OrderRepository;
import com.example.shop.service.OrderService;

public class OrderController {
    private final OrderService service = new OrderService();
    private final OrderRepository repository = new OrderRepository();
    private final PaymentClient payments = new PaymentClient();

    public String get(String id) {
        // Intentional violation: the controller calls the repository without going through the service
        return repository.findById(id);
    }

    public String pay(String id) {
        // Intentional violation: the controller calls the external API
        payments.charge(id);
        return service.pay(id);
    }
}
