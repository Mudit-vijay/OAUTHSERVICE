package com.OAUTH.Controler;

import java.io.*;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.OAUTH.DTO.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.OAUTH.Service.StatelessGoogleOAuthService;
import com.OAUTH.userInfo.GoogleUserInfo;

@RestController
@RequestMapping("/api/stateless-oauth")
public class StatelessOAuthController {
    
    @Autowired
    private StatelessGoogleOAuthService oAuthService;
    
    // In-memory store for temporary codes (use Redis in production)
    private final Map<String, TokenData> tokenStore = new ConcurrentHashMap<>();
    
    static class TokenData {
        String token;
        long expiryTime;
        
        TokenData(String token) {
            this.token = token;
            this.expiryTime = System.currentTimeMillis() + 60000; // 60 seconds TTL
        }
        
        boolean isExpired() {
            return System.currentTimeMillis() > expiryTime;
        }
    }

    @Value("${ClientID}")
    private String clientID;

    @GetMapping("/google")
    public void googleLogin(HttpServletResponse response) throws IOException {
        System.out.println("Initiating Google OAuth login");
        String googleOauthUrl = "https://accounts.google.com/o/oauth2/v2/auth?" +
                "client_id=" + clientID + "&" +
                "redirect_uri=https://oauth-service-fyrc.onrender.com/api/stateless-oauth/google/callback&" +
                "response_type=code&" +
                "scope=email%20profile";

        System.out.println(googleOauthUrl);
        response.sendRedirect(googleOauthUrl);
    }
    
@GetMapping("/google/callback")
public void googleCallback(@RequestParam("code") String code,
                           HttpServletResponse response,
                           HttpSession session) throws IOException {
    GoogleTokenResponse tokenResponse = oAuthService.getAccessToken(code);
    session.setAttribute("access_token", tokenResponse.getAccess_token());

    // redirect with token in query param
    // response.sendRedirect("https://task-manager-1-5jlg.onrender.com/oauth-success?token=" + tokenResponse.getAccess_token());
    response.sendRedirect("https://task-manager-1-5jlg.onrender.com/oauth-success/" + tokenResponse.getAccess_token());
    // response.sendRedirect("http://localhost:5173/oauth-success/" + tokenResponse.getAccess_token());

}



    @GetMapping("/token")
    public ResponseEntity<?> getToken(@RequestParam(required = false) String code) {
        System.out.println("\n=== Token Retrieval Request ===");
        System.out.println("Requested with code: " + code);
        
        if (code == null || code.trim().isEmpty()) {
            System.out.println("No code parameter provided");
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Code parameter is required"));
        }
        
        // Retrieve and remove token (one-time use)
        TokenData tokenData = tokenStore.remove(code);
        
        if (tokenData == null) {
            System.out.println("Invalid or already used code");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid or already used code"));
        }
        
        if (tokenData.isExpired()) {
            System.out.println("Code has expired");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Code has expired. Please login again."));
        }
        
        System.out.println("Token retrieved successfully (length: " + tokenData.token.length() + ")");
        System.out.println("Remaining tokens in store: " + tokenStore.size());
        
        return ResponseEntity.ok(Map.of("access_token", tokenData.token));
    }

    @GetMapping("/user")
    public ResponseEntity<?> getCurrentUser(@RequestHeader("Authorization") String authorization) {
        try {
            String accessToken = authorization.replace("Bearer ", "");
            
            // Validate token with Google on EVERY request
            GoogleUserInfo userInfo = oAuthService.validateTokenAndGetUser(accessToken);
            
            return ResponseEntity.ok(userInfo);
            
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        }
    }
    
    @GetMapping("/protected-resource")
    public ResponseEntity<?> getProtectedResource(@RequestHeader("Authorization") String authorization) {
        try {
            String accessToken = authorization.replace("Bearer ", "");
            GoogleUserInfo user = oAuthService.validateTokenAndGetUser(accessToken);
            
            // Your business logic here
            Map<String, Object> data = new HashMap<>();
            data.put("message", "This is protected data for " + user.getName());
            data.put("timestamp", LocalDateTime.now());
            
            return ResponseEntity.ok(data);
            
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Access denied"));
        }
    }
}
