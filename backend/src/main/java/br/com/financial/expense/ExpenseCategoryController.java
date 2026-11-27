package br.com.financial.expense;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/expense-categories")
public class ExpenseCategoryController {

  private final ExpenseService expenseService;

  public ExpenseCategoryController(ExpenseService expenseService) {
    this.expenseService = expenseService;
  }

  @GetMapping
  public ResponseEntity<List<ExpenseCategoryResponse>> getCategories(
      @RequestParam(required = false) Boolean active) {
    return ResponseEntity.ok(expenseService.getCategories(active));
  }

  @PostMapping
  public ResponseEntity<ExpenseCategoryResponse> createCategory(
      @Valid @RequestBody ExpenseCategoryRequest request, Authentication authentication) {
    ExpenseCategoryResponse created =
        expenseService.createCategory(request, UUID.fromString(authentication.getName()));
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PutMapping("/{id}")
  public ResponseEntity<ExpenseCategoryResponse> updateCategory(
      @PathVariable UUID id,
      @Valid @RequestBody ExpenseCategoryRequest request,
      Authentication authentication) {
    return ResponseEntity.ok(
        expenseService.updateCategory(id, request, UUID.fromString(authentication.getName())));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deactivateCategory(
      @PathVariable UUID id, Authentication authentication) {
    expenseService.deactivateCategory(id, UUID.fromString(authentication.getName()));
    return ResponseEntity.noContent().build();
  }
}
