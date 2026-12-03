package com.ministore;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;

import java.util.Scanner;

public class sample {
    public static void main(String[] args) {
        WebDriver driver = launchBrowser();
        System.out.println("Mini Store opened. Press Enter to close the browser.");
        try (Scanner input = new Scanner(System.in)) {
            input.nextLine();
        } finally {
            driver.quit();
        }
    }

    public static WebDriver launchBrowser() {
        WebDriver driver = new ChromeDriver();
        driver.get("http://localhost:3000");
        return driver;
    }
}
