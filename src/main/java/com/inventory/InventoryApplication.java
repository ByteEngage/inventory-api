package com.inventory;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@org.springframework.scheduling.annotation.EnableAsync
@OpenAPIDefinition(
    info = @Info(
        title = "Inventory Management API",
        version = "1.0.0",
        description = """
            A full-featured Inventory Management REST API powered by Claude AI.
            
            Features:
            - Product & Category CRUD management
            - Sales recording and history tracking
            - AI-powered sales & revenue predictions (Claude Sonnet)
            - Restock alerts with intelligent quantity suggestions
            - Dashboard analytics and KPIs
            - JWT-based authentication
            
            AI Prediction Endpoint uses Claude to analyze historical sales data
            and predict future sales volumes and revenue per product/category.
            """,
        contact = @Contact(name = "Inventory API", email = "admin@inventory.com"),
        license = @License(name = "MIT")
    )
)
public class InventoryApplication {
    public static void main(String[] args) {
        SpringApplication.run(InventoryApplication.class, args);
    }
}
