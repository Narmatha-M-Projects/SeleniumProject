package com.ministore;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.support.ui.ExpectedConditions;

import static org.junit.jupiter.api.Assertions.*;

class CheckoutOrdersTest extends UiTest {
    @Test
    @DisplayName("TC-079 Checkout requires a full name of at least three characters")
    void checkoutValidatesNameLength() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("fullName-input", "Ab");
        click("place-order-button");
        assertInlineError("fullName");
    }

    @Test
    @DisplayName("TC-080 Checkout validates email format")
    void checkoutValidatesEmail() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("email-input", "abc@");
        click("place-order-button");
        assertInlineError("email");
    }

    @Test
    @DisplayName("TC-081 Address and city are required")
    void checkoutRequiresAddressAndCity() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("address-input", "");
        enter("city-input", "");
        click("place-order-button");
        assertInlineError("address");
        assertInlineError("city");
    }

    @Test
    @DisplayName("TC-082 ZIP accepts five and six digits and rejects invalid values")
    void checkoutValidatesZipBoundaries() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("zip-input", "1234");
        click("place-order-button");
        assertInlineError("zip");
        enter("zip-input", "12ab5");
        click("place-order-button");
        assertInlineError("zip");
        enter("zip-input", "12345");
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        assertTrue(text("order-id").startsWith("ORD-"));
    }

    @Test
    @DisplayName("TC-083 Card number must contain exactly 16 digits")
    void checkoutValidatesCardLength() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("cardNumber-input", "411111111111111");
        click("place-order-button");
        assertInlineError("cardNumber");
        enter("cardNumber-input", "41111111111111111");
        click("place-order-button");
        assertInlineError("cardNumber");
        enter("cardNumber-input", "4111111111111111");
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
    }

    @Test
    @DisplayName("TC-084 Expiry requires a valid MM/YY format")
    void checkoutValidatesExpiryFormat() {
        prepareCheckout();
        fillValidCheckout(true);
        for (String invalid : new String[]{"1228", "13/28", "12/2028", "ab/cd"}) {
            enter("expiry-input", invalid);
            click("place-order-button");
            assertInlineError("expiry");
        }
        enter("expiry-input", "12/28");
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
    }

    @Test
    @DisplayName("TC-085 CVV must contain exactly three digits")
    void checkoutValidatesCvv() {
        prepareCheckout();
        fillValidCheckout(true);
        for (String invalid : new String[]{"12", "1234", "ab1"}) {
            enter("cvv-input", invalid);
            click("place-order-button");
            assertInlineError("cvv");
        }
        enter("cvv-input", "123");
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
    }

    @Test
    @DisplayName("TC-086 Terms and conditions are mandatory")
    void checkoutRequiresTerms() {
        prepareCheckout();
        fillValidCheckout(false);
        click("place-order-button");
        assertInlineError("terms");
        assertTrue(driver.getCurrentUrl().contains("#/checkout"));
    }

    @Test
    @DisplayName("TC-087 SAVE10 applies a ten-percent discount")
    void validCouponDiscountsOrder() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("coupon-input", "SAVE10");
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        String confirmation = text("order-confirmation");
        assertTrue(confirmation.contains("Discount: $2.00"));
        assertTrue(confirmation.contains("Total: $23.98"));
    }

    @Test
    @DisplayName("TC-088 Invalid coupon is rejected")
    void invalidCouponIsRejected() {
        prepareCheckout();
        fillValidCheckout(true);
        enter("coupon-input", "SAVE20");
        click("place-order-button");
        assertInlineError("coupon");
        assertTrue(driver.getCurrentUrl().contains("#/checkout"));
    }

    @Test
    @DisplayName("TC-089 and TC-090 and TC-091 Shipping threshold is based on pre-discount subtotal")
    void shippingCostUsesSubtotalThreshold() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-1")));
        click("add-to-cart-1");
        click("nav-cart");
        click("checkout-button");
        fillValidCheckout(true);
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        assertTrue(text("order-confirmation").contains("Shipping: $5.99"));

        click("nav-products");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-10")));
        for (int qty = 1; qty <= 8; qty++) {
            click("add-to-cart-10");
            int expected = qty;
            wait.until(d -> text("cart-count").equals(String.valueOf(expected)));
        }
        click("nav-cart");
        click("checkout-button");
        fillValidCheckout(true);
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/ORD-"));
        assertTrue(text("order-confirmation").contains("Shipping: $0.00"));

        click("nav-products");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-4")));
        click("add-to-cart-4");
        click("nav-cart");
        click("checkout-button");
        fillValidCheckout(true);
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        assertTrue(text("order-confirmation").contains("Shipping: $0.00"));
    }

    @Test
    @DisplayName("TC-092 Discount does not remove free shipping at pre-discount subtotal over $100")
    void discountKeepsFreeShippingForHighSubtotal() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-4")));
        click("add-to-cart-4");
        click("nav-cart");
        click("checkout-button");
        fillValidCheckout(true);
        enter("coupon-input", "SAVE10");
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        assertTrue(text("order-confirmation").contains("Shipping: $0.00"));
    }

    @Test
    @DisplayName("TC-093, TC-095, TC-097 and TC-100 Valid order is confirmed, clears cart and appears in history")
    void successfulOrderCanBeReviewed() {
        prepareCheckout();
        fillValidCheckout(true);
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        assertTrue(text("order-id").startsWith("ORD-"));
        assertEquals("Confirmed", text("order-status"));
        click("nav-cart");
        assertTrue(visible("cart-empty"));
        click("nav-orders");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("order-row")));
        assertTrue(text("order-row-id").startsWith("ORD-"));
    }

    @Test
    @DisplayName("TC-094 Repeated clicks during processing create one order")
    void doubleSubmitCreatesSingleOrder() {
        prepareCheckout();
        fillValidCheckout(true);
        ((org.openqa.selenium.JavascriptExecutor) driver).executeScript(
                "document.querySelector('[data-testid=\"place-order-button\"]').click();"
                        + "document.querySelector('[data-testid=\"place-order-button\"]').click();");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        click("nav-orders");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("order-row")));
        assertEquals(1, driver.findElements(testId("order-row")).size());
    }

    @Test
    @DisplayName("TC-098 Multiple orders are listed")
    void multipleOrdersAppearInHistory() {
        loginStandard();
        placeSimpleOrder();
        click("nav-products");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-1")));
        click("add-to-cart-1");
        click("nav-cart");
        click("checkout-button");
        fillValidCheckout(true);
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
        click("nav-orders");
        wait.until(d -> d.findElements(testId("order-row")).size() == 2);
    }

    private void placeSimpleOrder() {
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-1")));
        click("add-to-cart-1");
        click("nav-cart");
        click("checkout-button");
        fillValidCheckout(true);
        click("place-order-button");
        wait.until(d -> d.getCurrentUrl().contains("#/confirmation/"));
    }
}
