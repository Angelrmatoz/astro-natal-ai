package org.astronatalai.backend;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class BackendApplication {

    private static final Logger log = LoggerFactory.getLogger(BackendApplication.class);

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(BackendApplication.class, args);
        String port = context.getEnvironment().getProperty(
                "local.server.port",
                context.getEnvironment().getProperty("server.port", "8080"));
        log.info("Backend disponible en http://localhost:{}", port);
    }

}
