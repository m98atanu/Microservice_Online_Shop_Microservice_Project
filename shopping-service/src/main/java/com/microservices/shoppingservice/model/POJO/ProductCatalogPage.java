package com.microservices.shoppingservice.model.POJO;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductCatalogPage {
    private List<CatalogProduct> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
}
