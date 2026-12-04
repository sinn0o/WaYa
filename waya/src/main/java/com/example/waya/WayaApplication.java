package com.example.waya;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class WayaApplication {

	public static void main(String[] args) {
		loadDotEnv();
		SpringApplication.run(WayaApplication.class, args);
	}

	/**
	 * Loads .env (if present in the working directory) into system properties before Spring
	 * starts, so the various ${JUSO_API_KEY:}-style placeholders in application.yml resolve no
	 * matter how the app is launched (gradlew, an IDE run button, a packaged jar) — not only
	 * when started through a special script. Real environment variables always take precedence.
	 */
	private static void loadDotEnv() {
		Path envFile = Path.of(".env");
		if (!Files.exists(envFile)) {
			return;
		}
		try {
			List<String> lines = Files.readAllLines(envFile);
			for (String line : lines) {
				String trimmed = line.trim();
				if (trimmed.isEmpty() || trimmed.startsWith("#")) {
					continue;
				}
				int eq = trimmed.indexOf('=');
				if (eq <= 0) {
					continue;
				}
				String key = trimmed.substring(0, eq).trim();
				String value = trimmed.substring(eq + 1).trim();
				if (!value.isEmpty() && System.getProperty(key) == null && System.getenv(key) == null) {
					System.setProperty(key, value);
				}
			}
		} catch (IOException e) {
			System.err.println("[waya] Failed to read .env: " + e.getMessage());
		}
	}

}
