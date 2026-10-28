package dev.agentscope.app;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

@Configuration
public class SecurityConfiguration {
    @Bean PasswordEncoder passwordEncoder() {return new BCryptPasswordEncoder();}
    @Bean UserDetailsService users(PasswordEncoder encoder) {
        return new InMemoryUserDetailsManager(
            User.withUsername("emad").password(encoder.encode("agentscope-local")).roles("USER").build(),
            User.withUsername("reviewer").password(encoder.encode("agentscope-local")).roles("USER").build());
    }
    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a->a.requestMatchers("/api/auth","/error","/","/index.html","/assets/**","/favicon.ico").permitAll().anyRequest().authenticated())
            .csrf(c->c.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .formLogin(f->f.loginProcessingUrl("/api/login").successHandler((q,s,a)->s.setStatus(204))
                .failureHandler((q,s,e)->s.sendError(401,"Invalid local username or password")))
            .logout(l->l.logoutUrl("/api/logout").logoutSuccessHandler((q,s,a)->s.setStatus(204)))
            .exceptionHandling(e->e.authenticationEntryPoint((q,s,x)->s.sendError(401,"Sign in required")));
        return http.build();
    }
}
