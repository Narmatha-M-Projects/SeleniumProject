package com.ministore;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import io.qameta.allure.Allure;

abstract class UiTest {
    protected WebDriver driver;
    protected WebDriverWait wait;

    @RegisterExtension
    protected final TestExecutionExceptionHandler allureFailureAttachments = (context, failure) -> {
        if (driver != null) {
            String testName = context.getDisplayName();
            if (driver instanceof TakesScreenshot screenshotDriver) {
                try {
                    byte[] screenshot = screenshotDriver.getScreenshotAs(OutputType.BYTES);
                    Allure.addAttachment("Failure screenshot - " + testName, "image/png",
                            new ByteArrayInputStream(screenshot), ".png");
                } catch (RuntimeException attachmentFailure) {
                    failure.addSuppressed(attachmentFailure);
                }
            }
            try {
                byte[] pageSource = driver.getPageSource().getBytes(StandardCharsets.UTF_8);
                Allure.addAttachment("Failure page source - " + testName, "text/html",
                        new ByteArrayInputStream(pageSource), ".html");
            } catch (RuntimeException attachmentFailure) {
                failure.addSuppressed(attachmentFailure);
            }
        }
        throw failure;
    };

    @BeforeEach
    void startBrowser() {
        ApiClient.reset();
        ChromeOptions options = new ChromeOptions();
        if (Boolean.parseBoolean(System.getProperty("headless", "false"))) {
            options.addArguments("--headless=new");
        }
        options.addArguments("--window-size=1440,1000", "--disable-dev-shm-usage", "--no-sandbox");
        driver = new org.openqa.selenium.chrome.ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(8));
        driver.get(ApiClient.BASE_URL + "/");
        wait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("[data-testid='brand']")));
    }

    @AfterEach
    void stopBrowser() {
        try {
            if (driver != null) {
                driver.quit();
            }
        } finally {
            ApiClient.reset();
        }
    }

    protected By testId(String id) {
        return By.cssSelector("[data-testid='" + id + "']");
    }

    protected WebElement element(String id) {
        return wait.until(ExpectedConditions.presenceOfElementLocated(testId(id)));
    }

    protected void click(String id) {
        wait.until(ExpectedConditions.elementToBeClickable(testId(id))).click();
    }

    protected void enter(String id, String value) {
        WebElement input = element(id);
        input.clear();
        input.sendKeys(value);
    }

    protected String text(String id) {
        return element(id).getText().trim();
    }

    protected String lastText(String id) {
        return wait.until(d -> {
            List<WebElement> found = d.findElements(testId(id));
            return found.isEmpty() ? null : found.getLast().getText().trim();
        });
    }

    protected boolean visible(String id) {
        List<WebElement> found = driver.findElements(testId(id));
        return !found.isEmpty() && found.getFirst().isDisplayed();
    }

    protected void open(String route) {
        ((JavascriptExecutor) driver).executeScript("window.location.hash = arguments[0]", route);
        wait.until(d -> d.getCurrentUrl().contains(route));
    }

    protected void loginAs(String username, String password) {
        driver.get(ApiClient.BASE_URL + "/#/login");
        wait.until(d -> d.getCurrentUrl().contains("#/login"));
        element("login-form");
        enter("username-input", username);
        wait.until(d -> username.equals(d.findElement(testId("username-input")).getDomProperty("value")));
        enter("password-input", password);
        wait.until(d -> password.equals(d.findElement(testId("password-input")).getDomProperty("value")));
        wait.until(d -> d.findElement(testId("login-button")).isEnabled());
        wait.until(ExpectedConditions.elementToBeClickable(testId("login-button")));
        click("login-button");
        wait.until(d -> d.getCurrentUrl().contains("#/products"));
    }

    protected void loginStandard() {
        loginAs("standard_user", "Secret@123");
    }

    protected void openProducts() {
        click("nav-products");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("product-card")));
    }

    protected void addProduct(int id) {
        click("add-to-cart-" + id);
        wait.until(d -> text("cart-count").equals("1"));
    }

    protected void prepareCheckout() {
        loginStandard();
        openProducts();
        addProduct(1);
        click("nav-cart");
        click("checkout-button");
        element("checkout-form");
    }

    protected void fillValidCheckout(boolean acceptTerms) {
        enter("fullName-input", "Test User");
        enter("email-input", "test@example.com");
        enter("address-input", "123 Main Street");
        enter("city-input", "Chennai");
        enter("zip-input", "600001");
        enter("cardNumber-input", "4111111111111111");
        enter("expiry-input", "12/28");
        enter("cvv-input", "123");
        if (acceptTerms && !element("terms-checkbox").isSelected()) {
            click("terms-checkbox");
        }
    }

    protected List<String> productNames() {
        return driver.findElements(testId("product-name")).stream().map(WebElement::getText).toList();
    }

    protected void assertInlineError(String id) {
        assertTrue(Boolean.TRUE.equals(
                wait.until(d -> !d.findElement(testId("error-" + id)).getText().isBlank())),
                "Expected inline error for " + id);
    }

    protected void select(String id, String value) {
        new Select(element(id)).selectByValue(value);
    }
}
