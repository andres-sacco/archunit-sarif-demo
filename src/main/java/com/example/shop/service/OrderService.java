package com.example.shop.service;

import com.example.shop.client.PaymentClient;
import com.example.shop.repository.OrderRepository;

public class OrderService {
    private final OrderRepository repository = new OrderRepository();
    private final PaymentClient payments = new PaymentClient();

    public String pay(String id) {
        String order = repository.findById(id);
        return payments.charge(order) ? order : null;
    }
}
