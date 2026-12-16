package br.com.financial.customer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class CustomerAddress {

  @Column(name = "postal_code", length = 8)
  private String postalCode;

  @Column(name = "street", length = 150)
  private String street;

  @Column(name = "number", length = 20)
  private String number;

  @Column(name = "complement", length = 100)
  private String complement;

  @Column(name = "neighborhood", length = 100)
  private String neighborhood;

  @Column(name = "city", length = 100)
  private String city;

  @Column(name = "state", length = 2)
  private String state;
}
