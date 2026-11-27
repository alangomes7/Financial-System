package br.com.financial.user;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class FinancialUserDetailsService implements UserDetailsService {

  private final UserRepository userRepository;

  public FinancialUserDetailsService(UserRepository userRepository) {
    this.userRepository = userRepository;
  }

  @Override
  public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
    UserModel user =
        userRepository
            .findByEmailIgnoreCase(email)
            .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password"));

    return User.withUsername(user.getEmail())
        .password(user.getPasswordHash())
        .roles(user.getRoles().stream().map(role -> role.getName()).toArray(String[]::new))
        .disabled(!user.isActive())
        .build();
  }
}
