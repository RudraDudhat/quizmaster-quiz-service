package com.quizmaster.quiz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class QuizmasterQuizServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(QuizmasterQuizServiceApplication.class, args);
	}

}
