package br.com.financial.inventory.controller;

import br.com.financial.inventory.dto.CreateStockMovementRequest;
import br.com.financial.inventory.dto.StockMovementResponse;
import br.com.financial.inventory.dto.StockValidationRequest;
import br.com.financial.inventory.dto.StockValidationResult;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.inventory.service.InventoryService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class InventoryController {

  private final InventoryService inventoryService;

  @GetMapping("/movements")
  public ResponseEntity<List<StockMovementResponse>> listMovements(
      @RequestParam(required = false) UUID productId,
      @RequestParam(required = false) StockMovementType movementType) {
    return ResponseEntity.ok(inventoryService.listMovements(productId, movementType));
  }

  @PostMapping("/movements")
  public ResponseEntity<StockMovementResponse> recordMovement(
      @Valid @RequestBody CreateStockMovementRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(inventoryService.recordManualMovement(request));
  }

  @PostMapping("/validate")
  public ResponseEntity<List<StockValidationResult>> validateStock(
      @Valid @RequestBody StockValidationRequest request) {
    return ResponseEntity.ok(inventoryService.validateStockAvailability(request.items()));
  }
}
