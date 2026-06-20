package com.OAUTH.Service;
import com.fasterxml.jackson.databind.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.http.HttpHeaders; // ✅ CORRECT

import org.springframework.http.MediaType; // ✅ CORRECT
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.*;
import java.util.Date;
import com.OAUTH.DTO.GoogleTokenResponse;
import com.OAUTH.oauthProperties.*;
import com.OAUTH.userInfo.GoogleUserInfo;;
@Service
public class StatelessGoogleOAuthService {

    private static final String GOOGLE_USER_INFO_URL = "https://www.googleapis.com/oauth2/v2/userinfo";
    private static final String GOOGLE_TOKEN_INFO_URL = "https://oauth2.googleapis.com/tokeninfo";

    @Autowired
    private GoogleOAuthProperties oAuthProperties;

    @Autowired
    private RestTemplate restTemplate;
    private String redirectURI="https://oauth-service-fyrc.onrender.com/api/stateless-oauth/google/callback";

    @Value("${ClientID}")
    private String cliendID;
    @Value("${ClientSecret}")
    private String clientSECRET;
    /**
     * Generate Google OAuth authorization URL
     */
    public String getAuthorizationUrl() {
        return "https://accounts.google.com/o/oauth2/auth?" +
                "client_id=" +cliendID+
//               "client_id=" + oAuthProperties.getClientId() +
                "&redirect_uri=" + redirectURI+
//               "&redirect_uri=" + oAuthProperties.getRedirectUri() +
               "&scope=openid profile email" +
               "&response_type=code" +
               "&access_type=offline";
    }

    /**
     * Exchange authorization code for access token
     */
    public GoogleTokenResponse getAccessToken(String code) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("code", code);
        params.add("client_id", cliendID);
        params.add("client_secret", clientSECRET);
        params.add("redirect_uri", redirectURI); // must match Google Console
        params.add("grant_type", "authorization_code");

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);
        ResponseEntity<String> response = restTemplate.exchange(
                "https://oauth2.googleapis.com/token",
                HttpMethod.POST,
                request,
                String.class
        );


        // Convert JSON to DTO manually
        ObjectMapper mapper = new ObjectMapper();
        try {
            return mapper.readValue(response.getBody(), GoogleTokenResponse.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse Google token response", e);
        }
    }



    /**
     * Validate token and get user info - Called on EVERY request
     */
    public GoogleUserInfo validateTokenAndGetUser(String accessToken) {
        // First validate the token
        if (!isTokenValid(accessToken)) {
            throw new RuntimeException("Invalid or expired token");
        }

        // Then get user info
        return getUserInfo(accessToken);
    }

    /**
     * Validate token with Google
     */
    public boolean isTokenValid(String accessToken) {
        try {
            String url = GOOGLE_TOKEN_INFO_URL + "?access_token=" + accessToken;
            ResponseEntity<Map> response = restTemplate.getForEntity(url, Map.class);

            return response.getStatusCode().is2xxSuccessful() &&
                   response.getBody() != null &&
                   response.getBody().containsKey("email");
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Get user info from Google
     */
    public GoogleUserInfo getUserInfo(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        HttpEntity<String> entity = new HttpEntity<>(headers);

        ResponseEntity<GoogleUserInfo> response = restTemplate.exchange(
            GOOGLE_USER_INFO_URL,
            HttpMethod.GET,
            entity,
            GoogleUserInfo.class
        );

        return response.getBody();
    }
}
