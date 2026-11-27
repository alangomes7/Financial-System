package br.com.financial.supplier;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = SupplierTaxDocumentValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSupplierTaxDocument {

  String message() default "Tax document must be a valid CPF or CNPJ";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
