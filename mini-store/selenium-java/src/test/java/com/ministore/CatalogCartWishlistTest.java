package com.ministore;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CatalogCartWishlistTest extends UiTest {
    @Test
    @DisplayName("TC-047 Product catalog displays spinner then products")
    void catalogShowsLoadingSpinner() {
        loginStandard();
        assertTrue(driver.findElements(testId("loading-spinner")).size() > 0);
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("product-card")));
        assertTrue(driver.findElements(testId("loading-spinner")).isEmpty());
    }

    @Test
    @DisplayName("TC-048 Product card displays required catalog fields")
    void productCardHasExpectedDetails() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("product-card")));
        WebElement card = driver.findElement(testId("product-card"));
        assertFalse(card.findElement(testId("product-name")).getText().isBlank());
        assertFalse(card.findElement(testId("product-category")).getText().isBlank());
        assertFalse(card.findElement(testId("product-rating")).getText().isBlank());
        assertTrue(card.findElement(testId("product-price")).getText().startsWith("$"));
        assertTrue(card.findElement(testId("product-stock")).getText().contains("stock"));
    }

    @Test
    @DisplayName("TC-049, TC-050, TC-051, TC-052, TC-053 Search behavior and debounce")
    void searchFiltersDebouncesIsCaseInsensitiveAndClears() {
        loginStandard();
        wait.until(d -> d.findElements(testId("product-card")).size() == 12);
        ((org.openqa.selenium.JavascriptExecutor) driver).executeScript(
                "const input=document.querySelector('[data-testid=\"search-input\"]');"
                        + "input.value='H'; input.dispatchEvent(new Event('input',{bubbles:true}));");
        assertEquals(12, driver.findElements(testId("product-card")).size(), "Results should wait for debounce");
        setSearch("Hub");
        wait.until(d -> productNames().equals(List.of("USB-C Hub")));
        setSearch("hub");
        wait.until(d -> productNames().equals(List.of("USB-C Hub")));
        setSearch("zzzzz");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("no-results")));
        setSearch("");
        wait.until(d -> driver.findElements(testId("product-card")).size() == 12);
    }

    @Test
    @DisplayName("TC-054, TC-055, TC-056 Category filters combine with search")
    void categoryFiltersAndComposesWithSearch() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("product-card")));
        for (String category : List.of("electronics", "fashion", "home", "sports", "books")) {
            select("category-select", category);
            wait.until(d -> !d.findElements(testId("product-card")).isEmpty()
                    && d.findElements(testId("product-card")).stream()
                    .allMatch(card -> card.findElement(testId("product-category")).getText().equals(category)));
        }
        select("category-select", "");
        wait.until(d -> d.findElements(testId("product-card")).size() == 12);
        select("category-select", "electronics");
        setSearch("Hub");
        wait.until(d -> productNames().equals(List.of("USB-C Hub")));
        setSearch("zzzzz");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("no-results")));
    }

    @Test
    @DisplayName("TC-057, TC-058, TC-059, TC-060 Product sort options")
    void productsCanBeSorted() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("product-card")));
        for (String sort : List.of("price-asc", "price-desc", "rating")) {
            select("sort-select", sort);
            wait.until(d -> d.findElements(testId("product-card")).size() == 12);
            List<Double> values = driver.findElements(testId("product-rating")).stream()
                    .map(el -> Double.parseDouble(el.getText())).toList();
            if (sort.equals("rating")) {
                assertSorted(values, false);
            } else {
                values = driver.findElements(testId("product-price")).stream().map(el ->
                        Double.parseDouble(el.getText().replace("$", ""))).toList();
                assertSorted(values, sort.equals("price-asc"));
            }
        }
    }

    @Test
    @DisplayName("TC-061 Product 3 is out of stock and unavailable")
    void outOfStockProductCannotBeAdded() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-3")));
        assertTrue(productStock(3).contains("Out of stock"));
        assertFalse(element("add-to-cart-3").isEnabled());
        assertEquals("Unavailable", text("add-to-cart-3"));
    }

    @Test
    @DisplayName("TC-062 and TC-063 Adding products updates cart and respects stock")
    void addToCartUpdatesCountAndStopsAtStock() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-1")));
        for (int qty = 1; qty <= 25; qty++) {
            click("add-to-cart-1");
            final int expected = qty;
            wait.until(d -> text("cart-count").equals(String.valueOf(expected)));
        }
        assertFalse(element("add-to-cart-1").isEnabled());
        assertTrue(productStock(1).contains("Out of stock"));
    }

    @Test
    @DisplayName("TC-064 and TC-069 Wishlist add is confirmed and duplicate-safe")
    void wishlistAddDoesNotDuplicate() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-wishlist-1")));
        click("add-to-wishlist-1");
        wait.until(d -> text("wishlist-count").equals("1"));
        click("add-to-wishlist-1");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("toast")));
        assertEquals("1", text("wishlist-count"));
    }

    @Test
    @DisplayName("TC-065, TC-067, TC-068 Wishlist content, out-of-stock action, remove")
    void wishlistShowsItemBlocksUnavailableMoveAndRemoves() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-wishlist-1")));
        click("add-to-wishlist-1");
        click("add-to-wishlist-3");
        click("nav-wishlist");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("wishlist-row")));
        assertEquals(2, driver.findElements(testId("wishlist-row")).size());
        assertFalse(element("wishlist-move-to-cart-3").isEnabled());
        click("wishlist-remove-1");
        wait.until(d -> d.findElements(testId("wishlist-row")).size() == 1);
        assertEquals("1", text("wishlist-count"));
    }

    @Test
    @DisplayName("TC-066 Wishlist item can move into cart")
    void wishlistItemMovesToCart() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-wishlist-1")));
        click("add-to-wishlist-1");
        click("nav-wishlist");
        click("wishlist-move-to-cart-1");
        wait.until(d -> text("cart-count").equals("1"));
    }

    @Test
    @DisplayName("TC-070 Empty wishlist state")
    void emptyWishlistShowsEmptyState() {
        loginStandard();
        click("nav-wishlist");
        assertTrue(visible("wishlist-empty"));
        assertEquals("0", text("wishlist-count"));
    }

    @Test
    @DisplayName("TC-071, TC-072, TC-073 Cart summary and quantity controls")
    void cartTotalsRecalculateWithQuantity() {
        loginStandard();
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("add-to-cart-1")));
        addProduct(1);
        click("nav-cart");
        assertEquals("1", text("qty-value-1"));
        assertEquals("$19.99", text("cart-subtotal"));
        click("qty-plus-1");
        wait.until(d -> text("qty-value-1").equals("2"));
        assertEquals("$39.98", text("line-total-1"));
        assertEquals("$39.98", text("cart-subtotal"));
        click("qty-minus-1");
        wait.until(d -> text("qty-value-1").equals("1"));
        assertEquals("$19.99", text("cart-subtotal"));
    }

    @Test
    @DisplayName("TC-074 Decreasing quantity below one is blocked")
    void quantityCannotDropBelowOne() {
        loginStandard();
        openProducts();
        addProduct(1);
        click("nav-cart");
        click("qty-minus-1");
        assertTrue(lastText("toast").contains("at least 1"));
        assertEquals("1", text("qty-value-1"));
    }

    @Test
    @DisplayName("TC-075 Increasing cart quantity beyond stock is blocked")
    void cartQuantityCannotExceedStock() {
        loginStandard();
        openProducts();
        addProduct(1);
        click("nav-cart");
        for (int qty = 2; qty <= 25; qty++) {
            click("qty-plus-1");
            final int expected = qty;
            wait.until(d -> String.valueOf(expected).equals(((org.openqa.selenium.JavascriptExecutor) d)
                    .executeScript("return document.querySelector('[data-testid=\"qty-value-1\"]')?.textContent?.trim()")));
        }
        click("qty-plus-1");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("toast")));
        assertTrue(lastText("toast").contains("stock"));
        assertEquals("25", text("qty-value-1"));
    }

    @Test
    @DisplayName("TC-076 and TC-077 Cart remove modal cancel and confirm")
    void removeModalCanCancelOrConfirm() {
        loginStandard();
        openProducts();
        addProduct(1);
        click("nav-cart");
        click("remove-1");
        click("modal-cancel");
        assertFalse(visible("confirm-modal"));
        assertEquals("1", text("qty-value-1"));
        click("remove-1");
        click("modal-confirm");
        wait.until(ExpectedConditions.presenceOfElementLocated(testId("cart-empty")));
        assertEquals("0", text("cart-count"));
    }

    @Test
    @DisplayName("TC-078 Empty cart state")
    void emptyCartShowsEmptyState() {
        loginStandard();
        click("nav-cart");
        element("cart-empty");
        assertFalse(visible("checkout-button"));
    }

    private void assertSorted(List<Double> values, boolean ascending) {
        List<Double> expected = new ArrayList<>(values);
        expected.sort(ascending ? Double::compareTo : (left, right) -> Double.compare(right, left));
        assertEquals(expected, values);
    }

    private String productStock(int id) {
        return driver.findElement(By.cssSelector("[data-product-id='" + id + "'] [data-testid='product-stock']")).getText();
    }

    private void setSearch(String value) {
        ((org.openqa.selenium.JavascriptExecutor) driver).executeScript(
                "const input=document.querySelector('[data-testid=\"search-input\"]');"
                        + "input.value=arguments[0]; input.dispatchEvent(new Event('input',{bubbles:true}));", value);
    }
}
