package com.banglestore.banglestorebackend.security;

import com.banglestore.banglestorebackend.repository.AdminRepository;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final AdminRepository adminRepository;
    private final CustomerRepository customerRepository;

    public CustomUserDetailsService(AdminRepository adminRepository, CustomerRepository customerRepository) {
        this.adminRepository = adminRepository;
        this.customerRepository = customerRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        var customerOpt = customerRepository.findByEmailIgnoreCase(email);
        if (customerOpt.isPresent()) {
            var c = customerOpt.get();
            return new User(
                    c.getEmail(),
                    c.getPasswordHash(),
                    "ACTIVE".equals(c.getStatus()),
                    true,
                    true,
                    !"LOCKED".equals(c.getStatus()),
                    List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
            );
        }

        var adminOpt = adminRepository.findByEmailIgnoreCase(email);
        if (adminOpt.isPresent()) {
            var a = adminOpt.get();
            return new User(
                    a.getEmail(),
                    a.getPasswordHash(),
                    "ACTIVE".equals(a.getStatus()),
                    true,
                    true,
                    !"LOCKED".equals(a.getStatus()),
                    List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            );
        }

        throw new UsernameNotFoundException("Account not found");
    }
}
