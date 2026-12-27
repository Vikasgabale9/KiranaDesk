package com.kirana.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtTokenService {
    private static final Set<String> ALLOWED_ROLES=Set.of("OWNER","MANAGER","STAFF");
    private final JwtProperties properties; private final SecretKey signingKey; private final Clock clock;
    public JwtTokenService(JwtProperties properties,Clock clock){this.properties=properties;this.clock=clock;byte[] key=properties.secret().getBytes(StandardCharsets.UTF_8);if(key.length<32)throw new IllegalArgumentException("JWT signing secret must contain at least 32 UTF-8 bytes");this.signingKey=Keys.hmacShaKeyFor(key);}
    public String issueAccessToken(UUID userId,UUID activeShopId,Collection<String> roles){
        return issueAccessToken(userId,activeShopId,roles,0);
    }
    public String issueAccessToken(UUID userId,UUID activeShopId,Collection<String> roles,int tokenVersion){
        if(userId==null)throw new IllegalArgumentException("userId is required");
        if(tokenVersion<0)throw new IllegalArgumentException("tokenVersion must not be negative");
        Set<String> safeRoles=normalizeRoles(roles);
        if(activeShopId!=null&&safeRoles.isEmpty())throw new IllegalArgumentException("An active shop token requires a role");
        Instant issued=clock.instant(); var builder=Jwts.builder().issuer(properties.issuer()).subject(userId.toString()).claim("roles",safeRoles).claim("token_version",tokenVersion).issuedAt(Date.from(issued)).expiration(Date.from(issued.plusSeconds(properties.accessTokenTtlSeconds())));
        if(activeShopId!=null)builder.claim("shop_id",activeShopId.toString());
        return builder.signWith(signingKey,Jwts.SIG.HS256).compact();
    }
    public KiranaPrincipal parseAccessToken(String token){
        if(token==null||token.isBlank())throw new MalformedJwtException("Token is empty");
        Claims claims=Jwts.parser().clock(()->Date.from(clock.instant())).verifyWith(signingKey).requireIssuer(properties.issuer()).build().parseSignedClaims(token).getPayload();
        UUID userId; UUID shopId=null;
        try{userId=UUID.fromString(claims.getSubject());String raw=claims.get("shop_id",String.class);if(raw!=null&&!raw.isBlank())shopId=UUID.fromString(raw);}catch(RuntimeException ex){throw new MalformedJwtException("Token identity claims are invalid");}
        Object rawRoles=claims.get("roles"); if(!(rawRoles instanceof List<?> list))throw new MalformedJwtException("Token roles claim is invalid");
        Set<String> roles=new LinkedHashSet<>(); for(Object role:list){if(!(role instanceof String name)||!ALLOWED_ROLES.contains(name))throw new MalformedJwtException("Token contains an unsupported role");roles.add(name);}
        if(shopId!=null&&roles.isEmpty())throw new MalformedJwtException("Active shop token has no role");
        Integer tokenVersion=claims.get("token_version",Integer.class);
        if(tokenVersion==null||tokenVersion<0)throw new MalformedJwtException("Token version claim is invalid");
        return new KiranaPrincipal(userId,shopId,roles,false,tokenVersion);
    }
    private Set<String> normalizeRoles(Collection<String> roles){if(roles==null)return Set.of();Set<String> normalized=new LinkedHashSet<>();for(String role:roles){if(role==null||!ALLOWED_ROLES.contains(role.trim().toUpperCase(Locale.ROOT)))throw new IllegalArgumentException("Unsupported role");normalized.add(role.trim().toUpperCase(Locale.ROOT));}return Set.copyOf(normalized);}
}
