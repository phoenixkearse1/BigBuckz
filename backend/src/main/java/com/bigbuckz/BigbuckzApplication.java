package com.bigbuckz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BigbuckzApplication {

	public static void main(String[] args) {
		SpringApplication.run(BigbuckzApplication.class, args);
	}

}

