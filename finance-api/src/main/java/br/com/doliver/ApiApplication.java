package br.com.doliver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public final class ApiApplication {

    private ApiApplication() {}

    static void main() {
        SpringApplication.run(ApiApplication.class);
    }
}
