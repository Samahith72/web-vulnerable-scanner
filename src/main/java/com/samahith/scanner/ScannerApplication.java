package com.samahith.scanner;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the web vulnerability scanner.
 *
 * <p>Scans run only against targets listed in {@code scanner.targets}; see
 * {@link com.samahith.scanner.config.ScannerProperties}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ScannerApplication {

    /** Version shown in reports and sent in the scanner's User-Agent. */
    public static final String VERSION = "2.0.0";

    public static void main(String[] args) {
        SpringApplication.run(ScannerApplication.class, args);
    }
}
