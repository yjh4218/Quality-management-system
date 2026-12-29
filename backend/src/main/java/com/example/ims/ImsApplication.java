package com.example.ims;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@ComponentScan(basePackages = "com.example.ims")
@EnableJpaRepositories(basePackages = "com.example.ims.repository")
@org.springframework.cache.annotation.EnableCaching
@org.springframework.scheduling.annotation.EnableScheduling
@org.springframework.data.jpa.repository.config.EnableJpaAuditing
@org.springframework.scheduling.annotation.EnableAsync
public class ImsApplication {

	public static void main(String[] args) {
		// DB 연결이 만들어지기 전에 정해야 날짜가 밀리지 않는다.
		java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Seoul"));
		SpringApplication.run(ImsApplication.class, args);
	}

}
// Deployment Trigger v8 - Force Rebuild for TimeZone Alignment