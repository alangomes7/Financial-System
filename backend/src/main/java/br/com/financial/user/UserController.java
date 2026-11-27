package br.com.financial.user;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  @PostMapping("/{id}/activate")
  public UserActivationResponse activate(@PathVariable UUID id, Authentication authentication) {
    return userService.activate(id, UUID.fromString(authentication.getName()));
  }

  @PostMapping("/{id}/deactivate")
  public UserActivationResponse deactivate(@PathVariable UUID id, Authentication authentication) {
    return userService.deactivate(id, UUID.fromString(authentication.getName()));
  }
}
