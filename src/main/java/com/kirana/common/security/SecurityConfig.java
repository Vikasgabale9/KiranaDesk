package com.kirana.common.security;

import com.kirana.shop.infrastructure.ShopMembershipRepository;
import com.kirana.identity.infrastructure.UserAccountRepository;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.Arrays;
import java.util.List;

@Configuration @EnableMethodSecurity
public class SecurityConfig {
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http,JwtTokenService tokenService,ShopMembershipRepository memberships,
            UserAccountRepository users,SecurityErrorResponseWriter responseWriter,
            ApiAuthenticationEntryPoint entryPoint,ApiAccessDeniedHandler deniedHandler)throws Exception{
        JwtAuthenticationFilter filter=new JwtAuthenticationFilter(tokenService,memberships,users,responseWriter);
        return http.csrf(AbstractHttpConfigurer::disable).cors(Customizer.withDefaults())
                .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable).logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(e->e.authenticationEntryPoint(entryPoint).accessDeniedHandler(deniedHandler))
                .authorizeHttpRequests(a->a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS,"/**").permitAll()
                        .requestMatchers("/api/v1/auth/register","/api/v1/auth/login","/api/v1/auth/refresh","/api/v1/auth/logout","/api/v1/auth/accept-invitation").permitAll()
                        .requestMatchers("/actuator/health","/actuator/health/**","/actuator/info","/swagger-ui.html","/swagger-ui/**","/v3/api-docs","/v3/api-docs.yaml","/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/**").authenticated().anyRequest().denyAll())
                .addFilterBefore(filter,UsernamePasswordAuthenticationFilter.class)
                .headers(h->h.frameOptions(f->f.deny())
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(r->r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicy(p->p.policy("camera=(), microphone=(), geolocation=()"))).build();
    }
    @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder(12);}
    @Bean UserDetailsService noPasswordBasedUserDetailsService(){
        return username -> { throw new UsernameNotFoundException("Username/password authentication is not enabled."); };
    }
    @Bean CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins:}")String allowedOrigins){
        CorsConfiguration c=new CorsConfiguration();c.setAllowedOriginPatterns(Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(s->!s.isBlank()).toList());
        c.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));c.setAllowedHeaders(List.of("Authorization","Content-Type","Accept","X-Request-ID"));c.setExposedHeaders(List.of("X-Request-ID"));c.setAllowCredentials(false);c.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source=new UrlBasedCorsConfigurationSource();source.registerCorsConfiguration("/**",c);return source;
    }
}
