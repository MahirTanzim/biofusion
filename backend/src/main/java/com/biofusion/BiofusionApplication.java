package com.biofusion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BiofusionApplication {

	public static void main(String[] args) {
		SpringApplication.run(BiofusionApplication.class, args);
	}

}
