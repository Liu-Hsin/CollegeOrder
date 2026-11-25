package com.collegeorder;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 校园订餐系统后端入口。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class CollegeOrderApplication {

    public static void main(String[] args) {
        SpringApplication.run(CollegeOrderApplication.class, args);
    }
}
