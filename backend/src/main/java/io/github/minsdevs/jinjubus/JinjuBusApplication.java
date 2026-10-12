package io.github.minsdevs.jinjubus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class JinjuBusApplication {

	public static void main(String[] args) {
		SpringApplication.run(JinjuBusApplication.class, args);
	}

}
