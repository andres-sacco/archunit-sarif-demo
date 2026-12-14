package com.example.shop.repository;

public class OrderRepository {
    public String findById(String id) {
        return "order-" + id;
    }
}
