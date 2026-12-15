package com.microservices.demo.model;

import java.time.Instant;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name="customer_address_history")
@Getter @Setter @NoArgsConstructor
public class CustomerAddressHistory {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private long id;
    @Column(nullable=false) private int customerId;
    @Column(nullable=false) private String addressType;
    private int doorNo;
    private String streetName;
    private String layout;
    private String city;
    private int pincode;
    @Column(nullable=false) private Instant archivedAt;
}
