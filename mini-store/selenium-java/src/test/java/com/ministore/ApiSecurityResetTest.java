package com.ministore;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;

class ApiSecurityResetTest {
    @BeforeEach
    void resetApp() {
        ApiClient.reset();
    }

    @AfterEach
    void cleanUpTestData() {
        ApiClient.reset();
    }

    @Test
    @DisplayName("TC-039 OAuth token exchange returns fresh user-bound access tokens")
    void exchangesCredentialsForUniqueTokens() {
        JsonNode credentials = loginDetails("standard_user", "Secret@123");
        ApiClient.Response first = exchange(credentials);
        ApiClient.Response second = exchange(credentials);
        assertEquals(200, first.status());
        assertEquals("standard_user", first.body().path("username").asText());
        assertNotEquals(first.body().path("access_token").asText(), second.body().path("access_token").asText());
    }

    @Test
    @DisplayName("TC-040 Invalid token-exchange credentials are rejected")
    void invalidOAuthCredentialsAreRejected() {
        ApiClient.Response response = ApiClient.request("POST", "/tokens",
                ApiClient.json("{\"client_id\":\"invalid\",\"client_secret\":\"invalid\"}"), null);
        assertEquals(401, response.status());
    }

    @Test
    @DisplayName("TC-041 Missing token-exchange fields are rejected")
    void missingOAuthCredentialsAreRejected() {
        ApiClient.Response response = ApiClient.request("POST", "/tokens", ApiClient.json("{}"), null);
        assertEquals(401, response.status());
    }

    @Test
    @DisplayName("TC-042 to TC-046 API resources are isolated by user token")
    void userTokensScopeWishlistAndCartResources() {
        String userAToken = oauthToken("standard_user", "Secret@123");
        register("userb@gmail.com", "9876543210");
        String userBToken = oauthToken("userb@gmail.com", "Test@1234");

        assertEquals(200, ApiClient.request("POST", "/api/wishlist",
                ApiClient.json("{\"id\":1}"), userAToken).status());
        assertEquals(1, ApiClient.request("GET", "/api/wishlist", null, userAToken)
                .body().path("count").asInt());
        assertEquals(0, ApiClient.request("GET", "/api/wishlist", null, userBToken)
                .body().path("count").asInt());

        ApiClient.Response added = ApiClient.request("POST", "/api/cart",
                ApiClient.json("{\"id\":1}"), userAToken);
        assertEquals(200, added.status());
        assertEquals(1, ApiClient.request("GET", "/api/cart", null, userAToken)
                .body().path("count").asInt());
        assertEquals(0, ApiClient.request("GET", "/api/cart", null, userBToken)
                .body().path("count").asInt());

        assertEquals(200, ApiClient.request("PUT", "/api/wishlist/2", ApiClient.json("{}"), userAToken).status());
        assertEquals(200, ApiClient.request("DELETE", "/api/wishlist/1", null, userAToken).status());
        assertEquals(0, ApiClient.request("GET", "/api/wishlist", null, userBToken)
                .body().path("count").asInt());

        ApiClient.Response order = ApiClient.request("POST", "/api/checkout", validCheckout(), userAToken);
        assertEquals(201, order.status());
        assertEquals(1, ApiClient.request("GET", "/api/orders", null, userAToken)
                .body().path("orders").size());
        assertEquals(0, ApiClient.request("GET", "/api/orders", null, userBToken)
                .body().path("orders").size());
    }

    @ParameterizedTest(name = "TC-101 to TC-104 unauthenticated {0}")
    @ValueSource(strings = {"GET", "POST", "PUT", "DELETE"})
    void protectedMethodsRejectUnauthenticatedRequests(String method) {
        String path = switch (method) {
            case "GET" -> "/api/cart";
            case "POST" -> "/api/cart";
            case "PUT" -> "/api/wishlist/1";
            default -> "/api/cart/1";
        };
        ApiClient.Response response = ApiClient.request(method, path, ApiClient.json("{}"), null);
        assertEquals(401, response.status());
    }

    @Test
    @DisplayName("TC-105 Tampered access token is rejected")
    void invalidAccessTokenIsRejected() {
        assertEquals(401, ApiClient.request("GET", "/api/cart", null, "invalid123").status());
    }

    @Test
    @DisplayName("TC-060 Product API supports alphabetical name sort")
    void productApiSupportsNameSort() {
        String token = ApiClient.login("standard_user", "Secret@123");
        ApiClient.Response response = ApiClient.request("GET", "/api/products?sort=name-asc", null, token);
        assertEquals(200, response.status());
        var names = response.body().path("products").findValuesAsText("name");
        assertEquals(names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), names);
    }

    @Test
    @DisplayName("TC-063 API rejects cart quantities beyond available stock")
    void cartApiRejectsQuantityAboveStock() {
        String token = ApiClient.login("standard_user", "Secret@123");
        for (int qty = 0; qty < 25; qty++) {
            assertEquals(200, ApiClient.request("POST", "/api/cart",
                    ApiClient.json("{\"id\":1}"), token).status());
        }
        ApiClient.Response rejected = ApiClient.request("POST", "/api/cart",
                ApiClient.json("{\"id\":1}"), token);
        assertEquals(409, rejected.status());
        assertEquals(25, ApiClient.request("GET", "/api/cart", null, token).body().path("count").asInt());
    }

    @Test
    @DisplayName("TC-107 DELETE user requires matching email and phone and disables subsequent login")
    void deleteUserWithMatchingIdentity() {
        register("delete-me@gmail.com", "9876543210");
        ApiClient.Response deleted = ApiClient.request("DELETE", "/api/users",
                ApiClient.json("{\"email\":\"delete-me@gmail.com\",\"phone\":\"9876543210\"}"), null);
        assertEquals(200, deleted.status());
        ApiClient.Response login = ApiClient.request("POST", "/api/login",
                ApiClient.json("{\"username\":\"delete-me@gmail.com\",\"password\":\"Test@1234\"}"), null);
        assertEquals(401, login.status());
    }

    @Test
    @DisplayName("TC-108 DELETE user rejects missing identity fields")
    void deleteUserRequiresBothFields() {
        for (String body : new String[]{"{}", "{\"email\":\"standard_user@gmail.com\"}",
                "{\"phone\":\"9876543210\"}"}) {
            assertEquals(400, ApiClient.request("DELETE", "/api/users", ApiClient.json(body), null).status());
        }
    }

    @Test
    @DisplayName("TC-109 and TC-110 DELETE user rejects mismatched and unknown users")
    void deleteUserRejectsUnmatchedIdentity() {
        assertEquals(404, ApiClient.request("DELETE", "/api/users",
                ApiClient.json("{\"email\":\"standard_user@gmail.com\",\"phone\":\"0000000000\"}"), null).status());
        assertEquals(404, ApiClient.request("DELETE", "/api/users",
                ApiClient.json("{\"email\":\"unknown@gmail.com\",\"phone\":\"0000000000\"}"), null).status());
    }

    @Test
    @DisplayName("TC-111 to TC-114 Reset clears user data and invalidates sessions and API tokens")
    void resetClearsDynamicDataAndInvalidatesTokens() {
        String sessionToken = ApiClient.login("standard_user", "Secret@123");
        ApiClient.request("POST", "/api/cart", ApiClient.json("{\"id\":1}"), sessionToken);
        ApiClient.request("POST", "/api/wishlist", ApiClient.json("{\"id\":1}"), sessionToken);
        ApiClient.Response profile = ApiClient.request("POST", "/api/profile/api-token",
                ApiClient.json("{}"), sessionToken);
        assertEquals(200, profile.status());
        String oldAccessToken = exchange(profile.body()).body().path("access_token").asText();
        ApiClient.Response order = ApiClient.request("POST", "/api/checkout", validCheckout(), sessionToken);
        assertEquals(201, order.status());
        register("reset-me@gmail.com", "9123456789");

        assertEquals(200, ApiClient.reset().status());
        assertEquals(401, ApiClient.request("GET", "/api/cart", null, sessionToken).status());
        assertEquals(401, ApiClient.request("GET", "/api/cart", null, oldAccessToken).status());
        assertEquals(401, ApiClient.request("POST", "/api/login",
                ApiClient.json("{\"username\":\"reset-me@gmail.com\",\"password\":\"Test@1234\"}"), null).status());
        assertEquals(200, ApiClient.request("POST", "/api/login",
                ApiClient.json("{\"username\":\"standard_user\",\"password\":\"Secret@123\"}"), null).status());
        assertEquals(403, ApiClient.request("POST", "/api/login",
                ApiClient.json("{\"username\":\"locked_user\",\"password\":\"Secret@123\"}"), null).status());
        assertEquals(200, ApiClient.request("POST", "/api/login",
                ApiClient.json("{\"username\":\"slow_user\",\"password\":\"Secret@123\"}"), null).status());
    }

    private JsonNode loginDetails(String username, String password) {
        ApiClient.Response response = ApiClient.request("POST", "/api/login",
                ApiClient.json("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"), null);
        assertEquals(200, response.status());
        return response.body();
    }

    private ApiClient.Response exchange(JsonNode credentials) {
        return ApiClient.request("POST", "/tokens", ApiClient.json("{\"client_id\":\""
                + credentials.path("client_id").asText() + "\",\"client_secret\":\""
                + credentials.path("client_secret").asText() + "\"}"), null);
    }

    private String oauthToken(String username, String password) {
        ApiClient.Response response = exchange(loginDetails(username, password));
        assertEquals(200, response.status());
        return response.body().path("access_token").asText();
    }

    private void register(String email, String phone) {
        ApiClient.Response response = ApiClient.request("POST", "/api/register",
                ApiClient.json("{\"email\":\"" + email + "\",\"phone\":\"" + phone
                        + "\",\"password\":\"Test@1234\",\"confirmPassword\":\"Test@1234\"}"), null);
        assertEquals(201, response.status());
    }

    private JsonNode validCheckout() {
        return ApiClient.json("{\"fullName\":\"Test User\",\"email\":\"test@example.com\","
                + "\"address\":\"123 Main Street\",\"city\":\"Chennai\",\"zip\":\"600001\","
                + "\"cardNumber\":\"4111111111111111\",\"expiry\":\"12/28\",\"cvv\":\"123\","
                + "\"terms\":true,\"coupon\":\"\"}");
    }
}
