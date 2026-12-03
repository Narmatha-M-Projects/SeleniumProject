package com.ministore;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuthProfileTest extends UiTest {
    private static final String REGISTERED_USER_EMAIL = "selenium-test@gmail.com";
    private static final String REGISTERED_USER_PHONE = "9876543210";

    @Test
    @DisplayName("TC-001 Register with valid details")
    void registersAndCanSignIn() {
        open("#/register");
        enter("email-input", REGISTERED_USER_EMAIL);
        enter("phone-input", REGISTERED_USER_PHONE);
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@1234");
        click("register-button");
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        assertTrue(visible("flash-message"));
        loginAs(REGISTERED_USER_EMAIL, "Test@1234");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TC-002 non-Gmail domain,user@yahoo.com",
            "TC-003 malformed email,abc@",
            "TC-003 malformed email,@gmail.com",
            "TC-003 malformed email,abc@gmail"
    })
    void rejectsInvalidRegistrationEmail(String caseName, String email) {
        open("#/register");
        enter("email-input", email);
        enter("phone-input", "9876543210");
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@1234");
        click("phone-input");
        assertInlineError("email");
        assertTrue(element("register-button").isDisplayed());
        assertTrue(element("register-button").isEnabled() == false);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TC-004 nine digits,987654321",
            "TC-005 eleven digits,98765432101",
            "TC-006 letters,98765abcde",
            "TC-006 punctuation,98765-4321"
    })
    void rejectsInvalidPhone(String caseName, String phone) {
        open("#/register");
        enter("email-input", "valid@gmail.com");
        enter("phone-input", phone);
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@1234");
        click("password-input");
        assertInlineError("phone");
        assertFalse(element("register-button").isEnabled());
    }

    @Test
    @DisplayName("TC-007 Password shorter than eight characters")
    void rejectsShortPassword() {
        open("#/register");
        enter("email-input", "valid@gmail.com");
        enter("phone-input", "9876543210");
        enter("password-input", "Abc1234");
        enter("confirmPassword-input", "Abc1234");
        assertInlineError("password");
        assertFalse(element("register-button").isEnabled());
    }

    @Test
    @DisplayName("TC-008 Eight-character password with letter and number is accepted")
    void acceptsEightCharacterPassword() {
        open("#/register");
        enter("email-input", "valid@gmail.com");
        enter("phone-input", "9876543210");
        enter("password-input", "Abcd1234");
        enter("confirmPassword-input", "Abcd1234");
        assertEquals("", text("error-password"));
        assertTrue(element("register-button").isEnabled());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TC-009 letters only,Abcdefgh,must contain a letter and a number",
            "TC-010 numbers only,12345678,must contain a letter and a number"
    })
    void rejectsPasswordMissingCharacterClass(String caseName, String password, String message) {
        open("#/register");
        enter("email-input", "valid@gmail.com");
        enter("phone-input", "9876543210");
        enter("password-input", password);
        enter("confirmPassword-input", password);
        assertTrue(text("error-password").contains(message));
        assertFalse(element("register-button").isEnabled());
    }

    @Test
    @DisplayName("TC-011 Confirm password mismatch")
    void rejectsMismatchedConfirmPassword() {
        open("#/register");
        enter("email-input", "valid@gmail.com");
        enter("phone-input", "9876543210");
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@12345");
        assertTrue(text("error-confirmPassword").contains("do not match"));
        assertFalse(element("register-button").isEnabled());
    }

    @Test
    @DisplayName("TC-012 Empty registration remains disabled without showing errors")
    void emptyRegistrationIsDisabled() {
        open("#/register");
        assertFalse(element("register-button").isEnabled());
        assertEquals("", text("error-email"));
    }

    @Test
    @DisplayName("TC-013 Live validation clears after correction")
    void liveValidationClearsAfterCorrection() {
        open("#/register");
        enter("email-input", "valid@gmail.com");
        enter("phone-input", "123");
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@1234");
        assertInlineError("phone");
        enter("phone-input", "9876543210");
        wait.until(ExpectedConditions.textToBe(testId("error-phone"), ""));
        assertTrue(element("register-button").isEnabled());
    }

    @Test
    @DisplayName("TC-014 Password and confirmation show/hide toggles")
    void passwordToggleChangesInputVisibility() {
        open("#/register");
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@1234");
        click("password-toggle");
        assertEquals("text", element("password-input").getAttribute("type"));
        click("confirmPassword-toggle");
        assertEquals("text", element("confirmPassword-input").getAttribute("type"));
        click("password-toggle");
        assertEquals("password", element("password-input").getAttribute("type"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TC-015 Weak,abc123,Weak",
            "TC-016 Medium,Abcd1234,Medium",
            "TC-017 Strong,Abcd@1234!Xy,Strong"
    })
    void reportsPasswordStrength(String caseName, String password, String strength) {
        open("#/register");
        enter("password-input", password);
        assertEquals(strength, text("password-strength"));
    }

    @Test
    @DisplayName("TC-018 Password strength updates in both directions")
    void strengthUpdatesDynamically() {
        open("#/register");
        enter("password-input", "abc123");
        assertEquals("Weak", text("password-strength"));
        enter("password-input", "Abcd1234");
        assertEquals("Medium", text("password-strength"));
        enter("password-input", "Abcd@1234!Xy");
        assertEquals("Strong", text("password-strength"));
        enter("password-input", "abc");
        assertEquals("Weak", text("password-strength"));
    }

    @Test
    @DisplayName("TC-019 Duplicate registration is rejected")
    void rejectsDuplicateRegistration() {
        open("#/register");
        register(REGISTERED_USER_EMAIL, REGISTERED_USER_PHONE);
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        open("#/register");
        register(REGISTERED_USER_EMAIL, REGISTERED_USER_PHONE);
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("toast")));
        assertTrue(lastText("toast").toLowerCase().contains("already exists"));
    }

    @Test
    @DisplayName("TC-020 Login with standard username")
    void loginWithUsername() {
        loginStandard();
        assertTrue(driver.getCurrentUrl().contains("#/products"));
    }

    @Test
    @DisplayName("TC-021 Login with standard user's email")
    void loginWithEmail() {
        loginAs("standard_user@gmail.com", "Secret@123");
        assertTrue(driver.getCurrentUrl().contains("#/products"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TC-022 Wrong password,standard_user,Wrong@123",
            "TC-023 Unknown user,ghost_user,Secret@123"
    })
    void rejectsInvalidCredentials(String caseName, String username, String password) {
        open("#/login");
        enter("username-input", username);
        enter("password-input", password);
        click("login-button");
        assertTrue(text("login-error").contains("Invalid"));
        assertTrue(driver.getCurrentUrl().contains("#/login"));
    }

    @Test
    @DisplayName("TC-024 Empty login shows required-field validation")
    void emptyLoginShowsRequiredFields() {
        open("#/login");
        assertFalse(element("login-button").isEnabled());
        assertEquals("", text("error-username"));
        assertEquals("", text("error-password"));
    }

    @Test
    @DisplayName("TC-025 Locked user is rejected")
    void lockedUserIsRejected() {
        open("#/login");
        enter("username-input", "locked_user");
        enter("password-input", "Secret@123");
        click("login-button");
        assertTrue(text("login-error").contains("locked"));
        assertFalse(visible("nav-user"));
    }

    @Test
    @DisplayName("TC-026 Slow user login completes after the intentional delay")
    void slowUserLoginWaitsForServer() {
        open("#/login");
        enter("username-input", "slow_user");
        enter("password-input", "Secret@123");
        long start = System.nanoTime();
        click("login-button");
        wait.until(d -> d.getCurrentUrl().contains("#/products"));
        long seconds = Duration.ofNanos(System.nanoTime() - start).toSeconds();
        assertTrue(seconds >= 3, "Expected the server's intentional ~3s login delay");
    }

    @Test
    @DisplayName("TC-027 Session persists after refresh")
    void sessionPersistsAfterRefresh() {
        loginStandard();
        driver.navigate().refresh();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("nav-user")));
        assertTrue(driver.getCurrentUrl().contains("#/products"));
    }

    @Test
    @DisplayName("TC-028 Logout clears session")
    void logoutClearsSession() {
        loginStandard();
        click("logout-button");
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        assertFalse(visible("nav-user"));
    }

    @Test
    @DisplayName("TC-029 Protected routes redirect after logout")
    void protectedRoutesRequireLogin() {
        loginStandard();
        click("logout-button");
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        for (String route : List.of("#/profile", "#/cart", "#/orders")) {
            driver.get(ApiClient.BASE_URL + "/" + route);
            wait.until(d -> d.getCurrentUrl().contains("#/login"));
        }
    }

    @Test
    @DisplayName("TC-030 Browser back cannot restore protected page after logout")
    void browserBackAfterLogoutDoesNotRestoreSession() {
        loginStandard();
        click("logout-button");
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        driver.navigate().back();
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        assertFalse(visible("nav-user"));
    }

    @Test
    @DisplayName("TC-031 Password reset with matching email and phone")
    void resetsPasswordWithVerifiedIdentity() {
        open("#/forgot");
        enter("email-input", "standard_user@gmail.com");
        enter("phone-input", "9876543210");
        click("verify-button");
        element("reset-form");
        enter("newPassword-input", "NewPass@123");
        enter("confirmNewPassword-input", "NewPass@123");
        click("reset-button");
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        loginAs("standard_user", "NewPass@123");
    }

    @Test
    @DisplayName("TC-032 Password reset rejects a mismatched phone")
    void resetRejectsMismatchedPhone() {
        open("#/forgot");
        enter("email-input", "standard_user@gmail.com");
        enter("phone-input", "0000000000");
        click("verify-button");
        assertTrue(text("forgot-error").contains("do not match"));
    }

    @Test
    @DisplayName("TC-033 Password reset rejects unregistered email")
    void resetRejectsUnknownEmail() {
        open("#/forgot");
        enter("email-input", "nouser@gmail.com");
        enter("phone-input", "9876543210");
        click("verify-button");
        element("forgot-error");
    }

    @ParameterizedTest(name = "TC-034 weak reset password {0}")
    @CsvSource({"short1", "onlyletters", "12345678"})
    void resetRejectsWeakPassword(String weakPassword) {
        open("#/forgot");
        enter("email-input", "standard_user@gmail.com");
        enter("phone-input", "9876543210");
        click("verify-button");
        element("reset-form");
        enter("newPassword-input", weakPassword);
        enter("confirmNewPassword-input", weakPassword);
        assertFalse(element("reset-button").isEnabled());
        assertInlineError("newPassword");
    }

    @Test
    @DisplayName("TC-035 Profile displays accurate seeded user details")
    void profileShowsSeededUserDetails() {
        loginStandard();
        click("nav-profile");
        assertEquals("standard_user", text("profile-username"));
        assertEquals("standard_user@gmail.com", text("profile-email"));
        assertEquals("9876543210", text("profile-phone"));
    }

    @Test
    @DisplayName("TC-036 and TC-037 API token generation returns unique credentials")
    void tokenCredentialsAreUnique() {
        loginStandard();
        click("nav-profile");
        click("create-token-button");
        String firstId = text("client-id-value");
        String firstSecret = text("client-secret-value");
        click("create-token-button");
        wait.until(d -> !text("client-id-value").equals(firstId));
        assertNotEquals(firstSecret, text("client-secret-value"));
    }

    @Test
    @DisplayName("TC-038 Newly registered user can generate API token")
    void newUserCanGenerateApiToken() {
        open("#/register");
        register(REGISTERED_USER_EMAIL, REGISTERED_USER_PHONE);
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        loginAs(REGISTERED_USER_EMAIL, "Test@1234");
        click("nav-profile");
        click("create-token-button");
        assertTrue(text("client-id-value").startsWith("cid_"));
        assertTrue(text("client-secret-value").startsWith("csec_"));
    }

    @Test
    @DisplayName("TC-106 Account deletion is not exposed in the UI")
    void accountDeletionIsNotOfferedInUi() {
        loginStandard();
        for (String route : List.of("#/profile", "#/products", "#/wishlist", "#/cart", "#/orders")) {
            open(route);
            assertTrue(driver.findElements(By.xpath("//*[contains(translate(., 'DELETEACCOUNT', 'deleteaccount'), 'delete account')]")).isEmpty());
        }
    }

    private void register(String email, String phone) {
        open("#/register");
        enter("email-input", email);
        enter("phone-input", phone);
        enter("password-input", "Test@1234");
        enter("confirmPassword-input", "Test@1234");
        click("register-button");
    }
}
