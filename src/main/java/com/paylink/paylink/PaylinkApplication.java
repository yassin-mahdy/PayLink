package com.paylink.paylink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PaylinkApplication {

	public static void main(String[] args) {
		SpringApplication.run(PaylinkApplication.class, args);
	}

}
