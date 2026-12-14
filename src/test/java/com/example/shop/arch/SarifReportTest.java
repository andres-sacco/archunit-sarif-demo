package com.example.shop.arch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SarifReportTest {

    @Test
    void methodCallKeepsTheSymbolsWithoutPackagesOrSourceSuffix() {
        assertEquals(
            "LAYER-01: Method OrderController.get(String) calls method OrderRepository.findById(String)",
            SarifReport.summary("LAYER-01",
                "Method <com.example.shop.controller.OrderController.get(java.lang.String)> calls method "
                    + "<com.example.shop.repository.OrderRepository.findById(java.lang.String)> in (OrderController.java:14)"));
    }

    @Test
    void constructorsReadAsTheClassName() {
        assertEquals(
            "CLIENT-01: Constructor OrderController() calls constructor PaymentClient()",
            SarifReport.summary("CLIENT-01",
                "Constructor <com.example.shop.controller.OrderController.<init>()> calls constructor "
                    + "<com.example.shop.client.PaymentClient.<init>()> in (OrderController.java:10)"));
    }

    @Test
    void fieldTypeAndClassViolationsWithoutLine() {
        assertEquals(
            "LAYER-01: Field OrderController.repository has type OrderRepository",
            SarifReport.summary("LAYER-01",
                "Field <com.example.shop.controller.OrderController.repository> has type "
                    + "<com.example.shop.repository.OrderRepository> in (OrderController.java:0)"));
        assertEquals(
            "NAMING-01: Class PriceCalculator does not have simple name ending with 'Service'",
            SarifReport.summary("NAMING-01",
                "Class <com.example.shop.service.PriceCalculator> does not have simple name ending with 'Service' "
                    + "in (PriceCalculator.java:0)"));
    }

    @Test
    void genericTypesKeepTheirBrackets() {
        assertEquals(
            "R-01: Field Holder.items has generic type List<String>",
            SarifReport.summary("R-01",
                "Field <com.example.Holder.items> has generic type <java.util.List<java.lang.String>> in (Holder.java:7)"));
    }
}
