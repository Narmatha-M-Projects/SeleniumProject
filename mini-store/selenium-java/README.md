# Mini Store Selenium Java Automation

This Maven project automates the demo store's browser journeys with Selenium WebDriver and JUnit 5. API-only scenarios from `FEAT-101_Manual_Test_Cases.xlsx` use Java's built-in HTTP client; UI scenarios use the app's `data-testid` selectors.

## Requirements

- Node.js 22.13+
- Java 21+
- Maven 3.9+
- Google Chrome

## Run

From the mini-store workspace root, start the app:

```bash
npm start
```

In another terminal:

```bash
cd selenium-java
mvn verify
```

Tests use `http://localhost:3000` by default and reset the app through `POST /api/reset` before and after each test, so test-created accounts and data are cleared. Chrome runs visibly by default; Selenium Manager resolves the matching ChromeDriver.
`mvn verify` runs the tests and generates the Allure HTML report at `target/site/allure-maven-plugin/index.html`.
When a UI test fails, Allure includes the browser screenshot and page source as attachments.

Configuration can be overridden:

```bash
mvn verify -DbaseUrl=http://localhost:3000 -Dheadless=true
```

Surefire results are written to `target/surefire-reports/`, and raw Allure results to `target/allure-results/`. If tests fail before Maven reaches the `verify` phase, generate a report from the results collected so far with `mvn allure:report`.

## Test organization

- `AuthProfileTest`: TC-001–038 and TC-106
- `CatalogCartWishlistTest`: TC-047–078
- `CheckoutOrdersTest`: TC-079–095 and TC-097–098, TC-100
- `ApiSecurityResetTest`: TC-039–046, TC-060, TC-101–105, TC-107–114

Methods use spreadsheet test-case IDs in their JUnit display names. Parameterized tests consolidate related boundary values while producing separate reported invocations.

## Known app/test-case gaps

- TC-060's Name sort is supported by the products API but is not offered in the UI sort selector. The suite verifies the API behavior; the UI-only manual step cannot currently be driven.
- TC-063's product-card Add button becomes disabled at the stock limit, so an extra UI click (and toast) is impossible. The suite verifies the disabled UI state and the API's stock-limit response.
- TC-084 expired-card handling is not specified by the app; the app validates the `MM/YY` shape and month range only.
- TC-096 is conditional in the workbook. The app does not reduce catalog inventory after checkout, so no stock-decrement assertion is made.
