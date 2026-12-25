package com.cj.cms;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * CJ CMS 1.0 后端应用入口。
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.cj.cms.mapper")
public class CjCmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(CjCmsApplication.class, args);
    }
}
