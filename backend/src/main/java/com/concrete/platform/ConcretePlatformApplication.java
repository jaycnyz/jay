package com.concrete.platform;

import com.concrete.platform.framework.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class ConcretePlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConcretePlatformApplication.class, args);
    }
}
